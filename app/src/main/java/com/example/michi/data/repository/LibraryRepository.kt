// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.data.repository

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** A shelf entry of the library: one book that holds one story or a chain of stories (in a fixed order). */
data class LibrarySection(
    val id: String,
    val title: String,
    val titleEn: String,
    val glyph: String,
    val hue: Long,                 // 0xRRGGBB of the cover
    val summary: String,
    val storyIds: List<String>,
    val mine: Boolean = false,     // the reader's own imported stories
    val level: String = "",        // the hardest level of its stories (from the library index: known before the stories are parsed)
    val cards: List<StoryCard> = emptyList()
)

/** What a book page needs to show a story (title, sum-up, level) before the full story has been parsed. */
data class StoryCard(val id: String, val title: String, val titleEn: String, val summary: String, val level: String, val difficulty: Double?)

/** A story the user wrote or pasted. It is shown as plain text: no tokenizing, only a machine translation. */
data class UserStory(val id: String, val title: String, val text: String, val createdAt: Long)

/**
 * The library: sections from assets/library.json (the order there is the default shelf order), plus the
 * stories the user imported, which live in a last section of their own.
 */
class LibraryRepository(private val context: Context) {
    private val prefs = context.getSharedPreferences("michi_user_stories", Context.MODE_PRIVATE)

    /** Parsed once per process (at app start, in the background) and shared by every instance. */
    val sections: List<LibrarySection> get() = cachedSections ?: synchronized(LibraryRepository) {
        cachedSections ?: loadSections().also { cachedSections = it }
    }

    private fun loadSections(): List<LibrarySection> = runCatching {
        val text = context.assets.open("library.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        val array = JSONObject(text).getJSONArray("sections")
        buildList {
            for (i in 0 until array.length()) {
                val s = array.getJSONObject(i)
                val ids = s.getJSONArray("stories")
                add(
                    LibrarySection(
                        id = s.getString("id"),
                        title = s.getString("title"),
                        titleEn = s.optString("title_en", s.getString("title")),
                        glyph = s.optString("glyph", "本"),
                        hue = s.optString("color", "6B4A8E").removePrefix("#").toLong(16),
                        summary = s.optString("summary", ""),
                        storyIds = List(ids.length()) { ids.getString(it) },
                        level = s.optString("level", ""),
                        cards = s.optJSONArray("stories_meta")?.let { m ->
                            List(m.length()) { j ->
                                val c = m.getJSONObject(j)
                                StoryCard(c.getString("id"), c.optString("title", ""), c.optString("title_en", ""), c.optString("summary", ""),
                                    c.optString("level", ""), if (c.isNull("difficulty")) null else c.optDouble("difficulty"))
                            }
                        }.orEmpty()
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    fun userStories(): List<UserStory> = runCatching {
        val array = JSONArray(prefs.getString("stories", "[]"))
        List(array.length()) { i ->
            val o = array.getJSONObject(i)
            UserStory(o.getString("id"), o.optString("title", ""), o.getString("text"), o.optLong("created", 0L))
        }
    }.getOrDefault(emptyList())

    fun addUserStory(title: String, text: String): UserStory {
        val now = System.currentTimeMillis()
        val name = title.trim().ifBlank { firstLine(text) }
        val parts = splitLongText(text.trim())
        val stories = parts.mapIndexed { i, part -> UserStory("mine-${now + i}", if (parts.size > 1) "$name (${i + 1})" else name, part, now + i) }
        save(userStories() + stories)
        return stories.first()
    }

    /** A whole chapter would make the reader very slow: it becomes several parts, cut between paragraphs or sentences. */
    private fun splitLongText(text: String): List<String> {
        val out = ArrayList<String>()
        var rest = text
        while (rest.length > MAX_PART) {
            val head = rest.take(MAX_PART)
            val cut = head.lastIndexOf("\n\n").takeIf { it > MAX_PART / 2 }
                ?: (head.lastIndexOfAny(charArrayOf('。', '！', '？', '!', '?', '\n')) + 1).takeIf { it > MAX_PART / 2 }
                ?: (if (head.last().isHighSurrogate()) MAX_PART - 1 else MAX_PART)
            out += rest.take(cut).trim()
            rest = rest.drop(cut).trim()
        }
        if (rest.isNotEmpty()) out += rest
        return out
    }

    fun deleteUserStory(id: String) = save(userStories().filterNot { it.id == id })

    private fun save(list: List<UserStory>) {
        val array = JSONArray()
        list.forEach { array.put(JSONObject().put("id", it.id).put("title", it.title).put("text", it.text).put("created", it.createdAt)) }
        prefs.edit().putString("stories", array.toString()).apply()
    }

    private fun firstLine(text: String): String =
        text.trim().lineSequence().firstOrNull().orEmpty().take(18).ifBlank { "My story" }

    /** The section holding the user's stories (always last on the shelf). */
    fun mineSection(stories: List<UserStory>): LibrarySection = LibrarySection(
        id = "mine", title = "わたしの本", titleEn = "My stories", glyph = "私", hue = 0x7A4B2A,
        summary = "Stories you wrote or pasted yourself. They are shown as plain text, with a machine translation of each sentence.",
        storyIds = stories.map { it.id }, mine = true
    )

    companion object {
        private const val MAX_PART = 3_000

        @Volatile private var cachedSections: List<LibrarySection>? = null

        /** A story that is not parsed yet, good enough to draw its page in a book. Never opened for reading. */
        fun stub(card: StoryCard): ReadingStory = ReadingStory(
            id = card.id, title = card.title, sentences = emptyList(), titleTranslationEn = card.titleEn.ifBlank { null },
            difficulty = card.difficulty, learningLevel = card.level.ifBlank { null }, summary = card.summary.ifBlank { null }
        )

        /** Splits imported text into paragraphs of sentences, keeping quoted speech with its sentence. */
        fun splitSentences(text: String): List<Pair<Int, String>> {
            val out = ArrayList<Pair<Int, String>>()
            var paragraph = 0
            for (block in text.replace("\r", "").split(Regex("\n\\s*\n"))) {
                val flat = block.replace('\n', ' ').trim()
                if (flat.isEmpty()) continue
                val current = StringBuilder()
                var depth = 0
                for (ch in flat) {
                    current.append(ch)
                    when (ch) {
                        '「', '『', '（', '(' -> depth++
                        '」', '』', '）', ')' -> if (depth > 0) depth--
                    }
                    if (depth == 0 && (ch == '。' || ch == '！' || ch == '？' || ch == '!' || ch == '?' || ch == '」' || ch == '』')) {
                        val s = current.toString().trim()
                        // A closing quote right after a full stop belongs to the sentence before it.
                        if (ch == '」' || ch == '』') {
                            val prev = s.dropLast(1).lastOrNull()
                            if (prev != null && prev !in "。！？!?") continue
                        }
                        if (s.isNotEmpty()) out += paragraph to s
                        current.clear()
                    }
                }
                val rest = current.toString().trim()
                if (rest.isNotEmpty()) out += paragraph to rest
                paragraph++
            }
            return out
        }

        fun toReadingStory(story: UserStory): ReadingStory {
            val sentences = splitSentences(story.text).mapIndexed { i, (paragraph, text) ->
                ReadingSentence(
                    id = "${story.id}-s${i + 1}", text = text, translationEn = null, annotations = emptyList(),
                    unitType = "imported", paragraphId = paragraph, sentenceGroupId = i
                )
            }
            return ReadingStory(id = story.id, title = story.title, sentences = sentences, learningLevelLabel = "Mine")
        }
    }
}

/** Translations of imported text, kept for as long as the app runs (the stories themselves are saved). */
object ImportedTranslations {
    private val memory = HashMap<String, String>()
    fun get(sentenceId: String): String? = synchronized(memory) { memory[sentenceId] }
    fun put(sentenceId: String, text: String) { synchronized(memory) { memory[sentenceId] = text } }
}
