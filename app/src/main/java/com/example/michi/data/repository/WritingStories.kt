// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.data.repository

import android.content.Context
import com.example.michi.translate.TranslationService
import org.json.JSONArray
import org.json.JSONObject

/** One sentence of a story to write: [text] by language code ("en" always), the Japanese, its other wordings and its words. */
class StoryLine(val ja: String, val text: Map<String, String>, val also: List<String>, val vocab: List<VocabClue>, val startsParagraph: Boolean)

class WritingStory(val id: String, val level: String, val ja: String, val title: Map<String, String>, val about: Map<String, String>, val lines: List<StoryLine>)

/** What happened with one sentence: how many times it was failed and succeeded, and the last try (null: never tried). */
class LineScore(val failed: Int, val succeeded: Int, val lastGood: Boolean?)

/**
 * Stories to write sentence by sentence (assets/writing_stories.json, built by tools/writing_stories/build.py): shown in the
 * user's language, each sentence is written in Japanese and judged by the user. Scores are kept for good, in the
 * "michi_writing_stories" preferences (part of the backup).
 */
object WritingStories {
    @Volatile private var cache: List<WritingStory>? = null

    /** Call off the UI thread. */
    fun all(context: Context): List<WritingStory> = cache ?: synchronized(this) {
        cache ?: runCatching {
            val root = JSONArray(context.assets.open("writing_stories.json").bufferedReader(Charsets.UTF_8).use { it.readText() })
            List(root.length()) { story(root.getJSONObject(it)) }
        }.getOrDefault(emptyList()).also { cache = it }
    }

    private fun texts(o: JSONObject): Map<String, String> = o.keys().asSequence().associateWith(o::getString)
    private fun <T> JSONArray?.items(make: (Int) -> T): List<T> = this?.let { List(it.length(), make) }.orEmpty()

    private fun story(o: JSONObject) = WritingStory(
        o.getString("id"), o.getString("level"), o.getString("ja"), texts(o.getJSONObject("title")), texts(o.getJSONObject("about")),
        o.getJSONArray("lines").let { lines ->
            List(lines.length()) { i ->
                val l = lines.getJSONObject(i)
                val also = l.optJSONArray("also"); val vocab = l.optJSONArray("v")
                StoryLine(l.getString("ja"), texts(l.getJSONObject("t")), also.items { also!!.getString(it) },
                    vocab.items { vocab!!.getJSONArray(it).let { v -> VocabClue(v.getString(0), v.getString(1), v.getString(2)) } }, l.optBoolean("p"))
            }
        }
    )

    /** In the user's language when it was written by hand; otherwise the English, which the caller translates. */
    fun own(texts: Map<String, String>): String? = texts[TranslationService.targetCode]
    fun english(texts: Map<String, String>): String = texts["en"].orEmpty()

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("michi_writing_stories", Context.MODE_PRIVATE)

    fun score(context: Context, story: String, line: Int): LineScore {
        val p = prefs(context).getString("$story:$line", null)?.split(',') ?: return LineScore(0, 0, null)
        return LineScore(p.getOrNull(0)?.toIntOrNull() ?: 0, p.getOrNull(1)?.toIntOrNull() ?: 0, p.getOrNull(2)?.let { it == "1" })
    }

    fun record(context: Context, story: String, line: Int, good: Boolean) {
        val old = score(context, story, line)
        prefs(context).edit().putString("$story:$line",
            "${old.failed + if (good) 0 else 1},${old.succeeded + if (good) 1 else 0},${if (good) 1 else 0}").apply()
    }
}
