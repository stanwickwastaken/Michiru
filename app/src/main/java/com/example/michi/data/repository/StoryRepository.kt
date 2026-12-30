// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.data.repository

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Loads the Aozora reading format and keeps compatibility with the older annotated-story format.
 *
 * New pipeline records use:
 *   story: source_key, name, translation, difficulty, sentences
 *   sentence: text, display_text, unit_type, translation, decomposition [[start, end, wordId], ...]
 *
 * The reader renders display_text and uses the corresponding adjusted ranges for annotations.
 */
class StoryRepository(private val context: Context) {

    private val loadMutex = Mutex()


    private val _isLoadingStories = MutableStateFlow(true)
    val isLoadingStories: StateFlow<Boolean> = _isLoadingStories.asStateFlow()

    /**
     * Loads stories on demand when the Stories screen is opened.
     *
     * Parsing runs on Dispatchers.IO and publishes small immutable snapshots so the
     * menu can render early results while the remaining stories are parsed. A Mutex
     * makes this a single-flight operation if the screen is entered more than once.
     * The completed list remains cached for the lifetime of this repository.
     */
    suspend fun loadAllStories(): List<ReadingStory> = loadMutex.withLock {
        // The library holds hundreds of books: nothing is parsed here. The stories sit in a small database (one compressed row each);
        // a story is parsed when it is opened (getStory), with the last few kept in a small cache.
        // Opened already, by the reviews: there is nothing to wait for.
        if (storiesDatabase != null) { _isLoadingStories.value = false; return@withLock emptyList() }
        _isLoadingStories.value = true
        try {
            withContext(Dispatchers.IO) {
                // A new story set shipped with the app replaces what was remembered about the old one.
                if (storyPrefs.getInt("data_version", 0) != STORY_DATA_VERSION) {
                    storyPrefs.edit().remove("top_ids").putInt("data_version", STORY_DATA_VERSION).apply()
                }
                val count = storiesDb()?.rawQuery("SELECT COUNT(*) FROM stories", null)?.use { if (it.moveToFirst()) it.getInt(0) else 0 } ?: 0
                android.util.Log.i(TAG, "Story database ready: $count stories (parsed on demand)")
            }
        } finally {
            _isLoadingStories.value = false
        }
        emptyList()
    }

    @Volatile private var storiesDatabase: SQLiteDatabase? = null
    @Volatile private var zdictStory = ByteArray(0)
    @Volatile private var zdictCtx = ByteArray(0)
    private val parsedCache = object : LinkedHashMap<String, ReadingStory>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ReadingStory>?): Boolean = size > 32
    }

    private val storyPrefs by lazy { context.getSharedPreferences("michi_story_cache", Context.MODE_PRIVATE) }

    /** The story database, copied out of the app once per install or update (SQLite needs a real file). */
    private fun storiesDb(): SQLiteDatabase? {
        storiesDatabase?.let { return it }
        return synchronized(this) { storiesDatabase ?: openStoriesDb().also { storiesDatabase = it } }
    }

    private fun openStoriesDb(): SQLiteDatabase? = runCatching {
        val target = File(context.filesDir, "stories.db")
        val stamp = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime }.getOrDefault(0L)
        if (!(stamp != 0L && target.isFile && target.length() > 0L && storyPrefs.getLong("stories_db_stamp", -1L) == stamp)) {
            val temp = File(context.filesDir, "stories.db.tmp")
            temp.delete()
            context.assets.open("stories.db").use { input -> temp.outputStream().buffered().use { input.copyTo(it) } }
            target.delete()
            check(temp.renameTo(target)) { "Could not install stories.db" }
            storyPrefs.edit().putLong("stories_db_stamp", stamp).apply()
        }
        // The old text copy of the stories, their position index and the per-story contextual files are not needed any more.
        File(context.filesDir, "story_cache").deleteRecursively()
        val db = SQLiteDatabase.openDatabase(target.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        fun blob(key: String) = db.rawQuery("SELECT value FROM meta WHERE key = ?", arrayOf(key)).use { if (it.moveToFirst()) it.getBlob(0) else ByteArray(0) }
        zdictStory = blob("zdict_story")
        zdictCtx = blob("zdict_ctx")
        db
    }.onFailure { android.util.Log.e(TAG, "Could not open the story database", it) }.getOrNull()

    private fun inflateRow(data: ByteArray, dictionary: ByteArray): String {
        val inflater = java.util.zip.Inflater()
        try {
            inflater.setInput(data)
            val out = java.io.ByteArrayOutputStream(data.size * 6)
            val buffer = ByteArray(8192)
            while (!inflater.finished()) {
                val n = inflater.inflate(buffer)
                if (n > 0) out.write(buffer, 0, n)
                else if (inflater.needsDictionary()) inflater.setDictionary(dictionary)
                else if (inflater.needsInput()) break
            }
            return out.toString("UTF-8")
        } finally { inflater.end() }
    }

    /** Parses the word suggestions ahead of the first story page. Call off the UI thread. */
    fun warmUp() {
        storiesDb()
    }

    /** A story already parsed, without touching the disk. */
    fun cachedStory(id: String): ReadingStory? = synchronized(parsedCache) { parsedCache[id] }

    /** Returns a story: from the small cache, or parsed from its line of the file (one story, not the whole library). */
    fun getStory(id: String): ReadingStory? {
        synchronized(parsedCache) { parsedCache[id]?.let { return it } }
        val db = storiesDb() ?: return null
        val story = runCatching {
            db.rawQuery("SELECT data FROM stories WHERE id = ?", arrayOf(id)).use { c ->
                if (c.moveToFirst()) parseStory(JSONObject(inflateRow(c.getBlob(0), zdictStory))) else null
            }
        }.getOrNull() ?: return null
        synchronized(parsedCache) { parsedCache[id] = story }
        return story
    }

    /** The story word entries, looked up in the database by id or by place (story|sentence|surface) instead of being held in memory. */
    private inner class SpIndex(private val column: String) {
        private val cache = object : LinkedHashMap<String, List<StorySpEntry>>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<StorySpEntry>>?): Boolean = size > 4096
        }
        operator fun get(key: String): List<StorySpEntry>? {
            synchronized(cache) { cache[key]?.let { return it.ifEmpty { null } } }
            val db = storiesDb() ?: return null
            val found = runCatching {
                db.rawQuery("SELECT data FROM sp WHERE $column = ? ORDER BY rowid", arrayOf(key)).use { c ->
                    buildList { while (c.moveToNext()) add(parseSpEntry(JSONObject(c.getString(0)))) }
                }
            }.getOrDefault(emptyList())
            synchronized(cache) { cache[key] = found }
            return found.ifEmpty { null }
        }
    }
    private val spById = SpIndex("id")
    private val spByLocation = SpIndex("loc")

    private class StoryContext(entries: List<StorySpEntry>) {
        val byId: Map<String, List<StorySpEntry>> = entries.filter { it.id != null }.groupBy { it.id!! }
        val byLocation: Map<String, List<StorySpEntry>> = entries
            .filter { it.sentenceId != null && it.surface != null }
            .groupBy { "${it.sentenceId}|${it.surface}" }
    }

    // There is one contextual word per particle of every story: far too many to hold at once.
    // They are kept in one compressed row per story and only the open stories' rows are read.
    private val contextCache = object : LinkedHashMap<String, StoryContext>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, StoryContext>?): Boolean = size > 8
    }

    private fun contextFor(storyId: String): StoryContext {
        synchronized(contextCache) { contextCache[storyId]?.let { return it } }
        val entries = runCatching {
            storiesDb()?.rawQuery("SELECT data FROM context WHERE story_id = ?", arrayOf(storyId))?.use { c ->
                if (!c.moveToFirst()) emptyList() else inflateRow(c.getBlob(0), zdictCtx).lines().filter { it.isNotBlank() }.mapNotNull { line ->
                    runCatching { parseSpEntry(JSONObject(line), contextualOnly = true) }.getOrNull()
                }
            }
        }.getOrNull().orEmpty()
        return StoryContext(entries).also { synchronized(contextCache) { contextCache[storyId] = it } }
    }

    fun findSpEntry(story: ReadingStory, sentence: ReadingSentence, annotation: StoryAnnotation): StorySpEntry? {
        val expectedKind = (annotation.matchedKind ?: annotation.kind).lowercase()
        val proposalId = annotation.spProposal?.id ?: annotation.entryId
        val local = contextFor(story.id)
        val byId = proposalId?.let { local.byId[it].orEmpty() + spById[it].orEmpty() }.orEmpty().filter { entry ->
            !entry.contextualOnly || (
                entry.sourceStoryId == story.id &&
                    entry.sentenceId == sentence.id &&
                    (entry.surface ?: entry.text) == annotation.surface
                )
        }
        val byLocation = local.byLocation["${sentence.id}|${annotation.surface}"].orEmpty() +
            spByLocation[locationKey(story.id, sentence.id, annotation.surface)].orEmpty()
        return (byId.ifEmpty { byLocation })?.sortedWith(
            compareByDescending<StorySpEntry> { entry ->
                val kind = entry.kind?.lowercase()
                when {
                    expectedKind == "vocab" && kind == "vocab" -> 3
                    expectedKind == "grammar" && kind == "grammar" -> 3
                    kind == expectedKind -> 2
                    kind == "vocab" || kind == "name" -> 1
                    else -> 0
                }
            }
        )?.firstOrNull() ?: annotation.spProposal?.takeIf { entry ->
            !entry.contextualOnly || (
                entry.sourceStoryId == story.id && entry.sentenceId == sentence.id &&
                    (entry.surface ?: entry.text) == annotation.surface
                )
        }
    }

    private fun parseStory(json: JSONObject): ReadingStory {
        // New pipeline schema uses source_key/name/translation; older data used id/title/title_en.
        val storyId = json.optString("id", "").ifBlank {
            json.optString("source_key", "").ifBlank { "story-${json.optInt("source_record", 0)}" }
        }
        val sentencesJson = json.optJSONArray("sentences") ?: JSONArray()
        val local = contextFor(storyId)
        val lookup: (String) -> StorySpEntry? = { id -> local.byId[id]?.firstOrNull() ?: spById[id]?.firstOrNull() }
        val sentences = buildList {
            for (index in 0 until sentencesJson.length()) {
                val sentenceJson = sentencesJson.optJSONObject(index) ?: continue
                val rawText = sentenceJson.optString("text", "")
                val displayText = sentenceJson.optString("display_text", rawText)
                // Decomposition offsets are relative to raw text. If display_text is a trimmed
                // substring, shift ranges so they refer to the text that the reader actually lays out.
                val displayOffset = rawText.indexOf(displayText).takeIf { it >= 0 } ?: 0
                val annotationsJson = sentenceJson.optJSONArray("annotations")
                val annotations = if (annotationsJson != null) {
                    parseLegacyAnnotations(annotationsJson, sentenceJson, storyId)
                } else {
                    parseDecomposition(
                        sentenceJson.optJSONArray("decomposition") ?: JSONArray(),
                        sentenceJson.optJSONArray("token_analysis") ?: JSONArray(),
                        displayText,
                        displayOffset,
                        lookup
                    )
                }
                add(
                    ReadingSentence(
                        id = sentenceJson.optString("id", "$storyId-s${index + 1}"),
                        text = displayText,
                        translationEn = sentenceJson.optNullableString("translation")
                            ?: sentenceJson.optNullableString("translation_en"),
                        annotations = annotations,
                        unitType = sentenceJson.optNullableString("unit_type"),
                        paragraphId = sentenceJson.optInt("paragraph_id", -1).takeIf { it >= 0 },
                        sentenceGroupId = sentenceJson.optInt("sentence_group_id", -1).takeIf { it >= 0 },
                        advancedAnalysis = parseAdvancedAnalysis(
                            sentenceJson.optJSONObject("advanced_analysis")
                                ?: sentenceJson.optJSONObject("sentence_analysis")
                        ),
                        speechParts = sentenceJson.optJSONArray("speech_parts")?.let { arr ->
                            (0 until arr.length()).mapNotNull { i ->
                                arr.optJSONObject(i)?.let { o ->
                                    SpeechPart(o.optString("text", ""), o.optNullableString("name_gender"), o.optNullableString("tone"), o.optNullableString("speaker"))
                                }
                            }
                        }.orEmpty(),
                        dialogue = sentenceJson.optJSONObject("dialogue")?.let { d ->
                            DialogueInfo(
                                isDialogue = d.optBoolean("is_dialogue", false),
                                gender = d.optNullableString("name_gender"),
                                tone = d.optNullableString("tone"),
                                speaker = d.optNullableString("speaker")
                            )
                        }
                    )
                )
            }
        }
        return ReadingStory(
            id = storyId,
            title = json.optString("title", "").ifBlank {
                json.optString("name", "Untitled story")
            },
            sentences = sentences,
            titleTranslationEn = json.optNullableString("title_en")
                ?: json.optNullableString("title_translation_en")
                ?: json.optNullableString("title_translation")
                ?: json.optNullableString("translation"),
            titleAnnotations = parseTitleTokens(
                json.optJSONArray("title_tokens") ?: JSONArray(),
                json.optString("title", "").ifBlank { json.optString("name", "Untitled story") },
                lookup
            ),
            titleAnalysis = parseAdvancedAnalysis(
                json.optJSONObject("title_analysis") ?: json.optJSONObject("title_advanced_analysis")
            ),
            difficulty = if (json.has("difficulty") && !json.isNull("difficulty")) {
                json.optDouble("difficulty").takeIf { it.isFinite() }?.coerceIn(0.0, 1.0)
            } else null,
            category = json.optNullableString("category"),
            categoryName = json.optNullableString("category_name"),
            learningLevel = json.optNullableString("level")
                ?: json.optNullableString("learning_level"),
            learningLevelLabel = json.optNullableString("level_label")
                ?: json.optNullableString("learning_level_label"),
            summary = json.optNullableString("summary")
        )
    }

    private fun describeConjugationStep(form: String, previousForm: String?, isFinal: Boolean): Pair<String, String> {
        if (previousForm == null) return "Dictionary form" to "The base form listed in the dictionary."
        val (label, explanation) = when {
            form.endsWith("なかった") -> "Past negative form" to "Adds the negative ending and marks the action as past."
            form.endsWith("ませんでした") -> "Polite past negative form" to "Expresses that the action did not happen, using polite speech."
            form.endsWith("ました") -> "Polite past form" to "Uses the polite ます form in the past tense."
            form.endsWith("ません") -> "Polite negative form" to "Uses the polite negative form."
            form.endsWith("ます") -> "Polite form" to "Changes the verb to the polite ます form."
            form.endsWith("ない") -> "Negative form" to "Negates the verb."
            form.endsWith("った") || form.endsWith("いた") || form.endsWith("した") || form.endsWith("んだ") ||
                form.endsWith("った。") || form.endsWith("いた。") || form.endsWith("した。") ||
                form.endsWith("んだ。") || form.endsWith("た") || form.endsWith("だ") ->
                "Plain past form" to "Changes the verb into its plain past form, describing a completed or past action."
            form.endsWith("て") || form.endsWith("で") -> "て-form" to "Uses the connective て-form to link actions or form grammatical constructions."
            form.endsWith("たい") -> "Desiderative form" to "Expresses the desire to perform the action."
            form.endsWith("られる") || form.endsWith("れる") -> "Passive / potential form" to "Uses a られる／れる construction; its exact function depends on context."
            form.endsWith("よう") || form.endsWith("おう") -> "Volitional form" to "Expresses intention or an invitation to perform the action."
            form.endsWith("ば") -> "Conditional form" to "Expresses a condition: if the action occurs."
            else -> "Conjugated form" to "The form changes from $previousForm to $form."
        }
        val qualifier = if (isFinal) " This is the form used in the sentence." else ""
        return label to (explanation + qualifier)
    }

    internal fun parseAdvancedAnalysis(json: JSONObject?): SentenceAdvancedAnalysis? {
        if (json == null) return null
        val chunks = mutableListOf<SentenceAnalysisChunk>()
        val decomposition = json.optJSONArray("decomposition") ?: json.optJSONArray("chunks")
        if (decomposition != null) {
            for (i in 0 until decomposition.length()) {
                val item = decomposition.optJSONObject(i)
                if (item != null) {
                    chunks += SentenceAnalysisChunk(
                        text = item.firstString("text", "chunk", "surface", "original"),
                        reading = item.firstString("reading", "kana_reading"),
                        meaning = item.firstString("meaning", "meaning_en", "translation"),
                        baseForm = item.firstString("base_form", "baseForm", "base_word", "lemma", "dictionary_form"),
                        conjugation = item.firstString("conjugation", "conjugation_details", "conjugation_and_effect", "form"),
                        grammar = item.firstString("grammar", "grammatical_role", "role", "function"),
                        contribution = item.firstString("contribution", "effect", "what_it_brings", "general_meaning", "explanation", "details")
                    )
                } else {
                    val text = decomposition.optString(i).takeIf { it.isNotBlank() && it != "null" }
                    if (text != null) chunks += SentenceAnalysisChunk(text = text)
                }
            }
        }
        val rows = mutableListOf<SentenceAnalysisRow>()
        val table = json.optJSONArray("sentence_structure_table")
            ?: json.optJSONArray("structure_table") ?: json.optJSONArray("table")
        if (table != null) for (i in 0 until table.length()) {
            val item = table.optJSONObject(i) ?: continue
            rows += SentenceAnalysisRow(
                chunk = item.firstString("chunk", "text", "part"),
                role = item.firstString("role", "grammatical_role", "function"),
                contribution = item.firstString("contribution", "meaning", "effect", "what_it_brings")
            )
        }
        val conjugations = mutableListOf<SentenceConjugationDetail>()
        val conjugationsJson = json.optJSONArray("conjugation_details")
        if (conjugationsJson != null) for (i in 0 until conjugationsJson.length()) {
            val item = conjugationsJson.optJSONObject(i) ?: continue
            val surfaceForm = item.optString("surface_form").takeIf { it.isNotBlank() && it != "null" }
            val baseWord = item.optString("base_word").takeIf { it.isNotBlank() && it != "null" }
            val stepsJson = item.optJSONArray("steps") ?: JSONArray()
            val parsedSteps = (0 until stepsJson.length()).mapNotNull { index ->
                val stepValue = stepsJson.opt(index)
                when (stepValue) {
                    is JSONObject -> {
                        val form = stepValue.firstString("form", "surface_form", "text")
                        if (form.isNullOrBlank()) null else SentenceConjugationStep(
                            form = form,
                            meaning = stepValue.firstString("meaning", "meaning_en", "translation"),
                            explanation = stepValue.firstString("explanation", "details")
                        )
                    }
                    is String -> stepValue.takeIf { it.isNotBlank() && it != "null" }?.let { form ->
                        // Backward compatibility for older sentence data where steps were strings.
                        val description = describeConjugationStep(form, null, false)
                        SentenceConjugationStep(form, description.first, description.second)
                    }
                    else -> null
                }
            }
            val steps = shownConjugationSteps(parsedSteps)
            if (steps.isEmpty()) continue
            conjugations += SentenceConjugationDetail(
                surfaceForm = surfaceForm,
                baseWord = baseWord,
                steps = steps,
                finalMeaningInContext = item.firstString("final_meaning_in_context")
            )
        }
        val contextJson = json.optJSONObject("context")
        val contextText = json.opt("context")?.let { value ->
            (value as? String)?.takeIf { it.isNotBlank() }
        }
        val context = SentenceAnalysisContext(
            summary = contextText ?: contextJson?.firstString("summary", "explanation", "overall_meaning"),
            intention = contextJson?.firstString("intention", "speaker_intention", "intent")
                ?: json.firstString("intention", "speaker_intention"),
            tone = contextJson?.firstString("tone", "register", "attitude") ?: json.firstString("tone"),
            nuance = contextJson?.firstString("nuance", "subtext") ?: json.firstString("nuance"),
            translationChoice = contextJson?.firstString("translation_choice", "translation_note")
                ?: json.firstString("translation_choice", "translation_note"),
            distinction = contextJson?.firstString("useful_distinction", "distinction")
                ?: json.firstString("useful_distinction", "distinction")
        )
        val original = json.firstString("original_sentence", "original", "sentence")
        val translation = json.firstString("translation", "translation_en", "natural_translation")
        if (original == null && translation == null && chunks.isEmpty() && rows.isEmpty() &&
            conjugations.isEmpty() && context.summary == null && context.intention == null &&
            context.tone == null && context.nuance == null) return null
        return SentenceAdvancedAnalysis(original, translation, chunks, rows, context, conjugations)
    }

    private fun JSONObject.firstString(vararg keys: String): String? =
        keys.firstNotNullOfOrNull { optNullableString(it) }

    /** Reuse the exact token-to-entry mapping used by story sentences for standalone examples. */
    internal fun parseStandaloneSentenceAnnotations(
        decomposition: JSONArray,
        tokenAnalysis: JSONArray,
        sentenceText: String
    ): List<StoryAnnotation> = parseDecomposition(
        decomposition = decomposition,
        tokenAnalysis = tokenAnalysis,
        displayText = sentenceText,
        displayOffset = 0,
        lookup = { id -> spById[id]?.firstOrNull() }
    )

    private fun parseDecomposition(
        decomposition: JSONArray,
        tokenAnalysis: JSONArray,
        displayText: String,
        displayOffset: Int,
        lookup: (String) -> StorySpEntry?
    ): List<StoryAnnotation> {
        val result = mutableListOf<StoryAnnotation>()

        // First load the established dictionary-backed decomposition ranges.
        for (index in 0 until decomposition.length()) {
            val part = decomposition.optJSONArray(index) ?: continue
            if (part.length() < 3) continue
            val rawStart = part.optInt(0, -1)
            val rawEnd = part.optInt(1, -1)
            val entryId = part.optString(2, "").takeIf { it.isNotBlank() }
            if (rawStart < 0 || rawEnd <= rawStart || entryId == null) continue

            val start = rawStart - displayOffset
            val end = rawEnd - displayOffset
            if (start < 0 || end > displayText.length || end <= start) continue
            val surface = displayText.substring(start, end)
            val entry = lookup(entryId)
            val token = (0 until tokenAnalysis.length())
                .asSequence()
                .mapNotNull { tokenAnalysis.optJSONObject(it) }
                .firstOrNull { tokenJson ->
                    tokenJson.optInt("start", -2) == rawStart &&
                        tokenJson.optInt("end", -2) == rawEnd
                }
            result += StoryAnnotation(
                surface = surface,
                start = start,
                end = end,
                kind = entry?.kind ?: "vocab",
                lemma = entry?.text ?: token?.optNullableString("lemma"),
                reading = entry?.reading ?: token?.optNullableString("reading"),
                meaningEn = entry?.meaningEn ?: token?.optNullableString("meaning_en"),
                entryId = entryId,
                matchedText = entry?.text ?: token?.optNullableString("lemma"),
                matchedKind = entry?.kind ?: "vocab",
                matchedLevel = entry?.level,
                pos = token?.optNullableString("pos"),
                needsReview = false,
                spProposal = entry,
                contextualReading = token?.optNullableString("reading"),
                contextualMeaningEn = token?.optNullableString("meaning_en"),
                contextVocab = if (token != null && token.has("vocab") && !token.isNull("vocab")) token.optBoolean("vocab") else null,
                contextId = token?.optNullableString("context_id"),
                dictionaryReadingIndex = token?.optInt("dictionary_reading_index", 1)?.coerceAtLeast(1) ?: 1
            )
        }

        // The decomposition intentionally contains only dictionary-linked entries.
        // Add context tokens omitted from it (notably particles such as が/は/を)
        // so their occurrence-specific glosses remain available to the reader.
        for (index in 0 until tokenAnalysis.length()) {
            val token = tokenAnalysis.optJSONObject(index) ?: continue
            val contextId = token.optNullableString("context_id") ?: continue
            val rawStart = token.optInt("start", -1)
            val rawEnd = token.optInt("end", -1)
            if (rawStart < 0 || rawEnd <= rawStart) continue

            val start = rawStart - displayOffset
            val end = rawEnd - displayOffset
            if (start < 0 || end > displayText.length || end <= start) continue
            if (result.any { it.start == start && it.end == end }) continue

            val surface = displayText.substring(start, end)
            val dictionaryId = token.optNullableString("dictionary_id")
            val entry = dictionaryId?.let(lookup)
                ?: lookup(contextId)

            result += StoryAnnotation(
                surface = surface,
                start = start,
                end = end,
                kind = entry?.kind ?: "vocab",
                lemma = token.optNullableString("lemma") ?: entry?.text,
                reading = entry?.reading ?: token.optNullableString("reading"),
                meaningEn = entry?.meaningEn ?: token.optNullableString("meaning_en"),
                entryId = dictionaryId,
                matchedText = entry?.text ?: token.optNullableString("lemma"),
                matchedKind = entry?.kind ?: "vocab",
                matchedLevel = entry?.level,
                pos = token.optNullableString("pos"),
                needsReview = false,
                spProposal = entry,
                contextualReading = token.optNullableString("reading"),
                contextualMeaningEn = token.optNullableString("meaning_en"),
                contextVocab = if (token.has("vocab") && !token.isNull("vocab")) token.optBoolean("vocab") else null,
                contextId = contextId,
                dictionaryReadingIndex = token.optInt("dictionary_reading_index", 1).coerceAtLeast(1)
            )
        }

        return result.sortedWith(compareBy<StoryAnnotation> { it.start }.thenBy { it.end })
    }

    private fun parseTitleTokens(
        tokens: JSONArray,
        title: String,
        lookup: (String) -> StorySpEntry?
    ): List<StoryAnnotation> = buildList {
        for (index in 0 until tokens.length()) {
            val token = tokens.optJSONObject(index) ?: continue
            val start = token.optInt("start", -1)
            val end = token.optInt("end", -1)
            if (start < 0 || end <= start || end > title.length) continue
            val surface = token.optString("surface", title.substring(start, end))
            if (title.substring(start, end) != surface) continue
            val dictionaryId = token.optNullableString("dictionary_id")
            val entry = dictionaryId?.let(lookup)
            add(
                StoryAnnotation(
                    surface = surface,
                    start = start,
                    end = end,
                    kind = entry?.kind ?: "vocab",
                    lemma = token.optNullableString("lemma") ?: entry?.text,
                    reading = entry?.reading ?: token.optNullableString("reading"),
                    meaningEn = entry?.meaningEn ?: token.optNullableString("meaning_en"),
                    entryId = dictionaryId,
                    matchedText = entry?.text ?: token.optNullableString("lemma"),
                    matchedKind = entry?.kind ?: "vocab",
                    matchedLevel = entry?.level,
                    pos = token.optNullableString("pos"),
                    needsReview = false,
                    spProposal = entry,
                    contextualReading = token.optNullableString("reading"),
                    contextualMeaningEn = token.optNullableString("meaning_en"),
                    contextVocab = if (token.has("vocab") && !token.isNull("vocab")) token.optBoolean("vocab") else null,
                    contextId = token.optNullableString("context_id"),
                    dictionaryReadingIndex = token.optInt("dictionary_reading_index", 1).coerceAtLeast(1)
                )
            )
        }
    }

    private fun parseLegacyAnnotations(
        annotationsJson: JSONArray,
        sentenceJson: JSONObject,
        storyId: String
    ): List<StoryAnnotation> = buildList {
        for (annotationIndex in 0 until annotationsJson.length()) {
            val annotationJson = annotationsJson.optJSONObject(annotationIndex) ?: continue
            val proposalJson = annotationJson.optJSONObject("sp_proposal")
            add(
                StoryAnnotation(
                    surface = annotationJson.optString("surface", ""),
                    start = annotationJson.optInt("start", 0),
                    end = annotationJson.optInt("end", 0),
                    kind = annotationJson.optString("kind", ""),
                    lemma = annotationJson.optNullableString("lemma"),
                    reading = annotationJson.optNullableString("reading")
                        ?: annotationJson.optNullableString("furigana"),
                    meaningEn = annotationJson.optNullableString("meaning_en"),
                    entryId = annotationJson.optNullableString("entry_id"),
                    matchedText = annotationJson.optNullableString("matched_text"),
                    matchedKind = annotationJson.optNullableString("matched_kind"),
                    matchedLevel = annotationJson.optNullableString("matched_level"),
                    pos = annotationJson.optNullableString("pos"),
                    needsReview = annotationJson.optBoolean("needs_review", false),
                    spProposal = proposalJson?.let {
                        parseSpEntry(
                            it,
                            defaultStoryId = storyId,
                            defaultSentenceId = sentenceJson.optString("id", ""),
                            defaultSurface = annotationJson.optString("surface", "")
                        )
                    }
                )
            )
        }
    }

    private fun parseSpEntry(
        json: JSONObject,
        defaultStoryId: String? = null,
        defaultSentenceId: String? = null,
        defaultSurface: String? = null,
        contextualOnly: Boolean = false
    ): StorySpEntry {
        val entry = StorySpEntry(
            id = json.optNullableString("id") ?: json.optNullableString("custom_id"),
            text = json.optNullableString("text") ?: json.optNullableString("tesxt")
                ?: json.optNullableString("surface") ?: json.optNullableString("source_text"),
            reading = json.optNullableString("reading"),
            kind = json.optNullableString("kind"),
            level = json.optNullableString("level"),
            meaningEn = json.optNullableString("meaning_en") ?: json.optNullableString("meaning"),
            note = json.optNullableString("note"),
            sourceStoryId = json.optNullableString("source_story_id") ?: json.optNullableString("story_id")
                ?: json.optNullableString("story_key") ?: json.optNullableString("source_key") ?: defaultStoryId,
            sentenceId = json.optNullableString("sentence_id") ?: json.optNullableString("target_sentence_id") ?: defaultSentenceId,
            surface = json.optNullableString("surface") ?: json.optNullableString("source_text") ?: defaultSurface,
            contextualOnly = contextualOnly || json.optBoolean("contextual_only", false) ||
                ((json.optNullableString("source_story_id") != null || json.optNullableString("story_id") != null || json.optNullableString("story_key") != null) &&
                    (json.optNullableString("sentence_id") != null || json.optNullableString("target_sentence_id") != null))
        )
        val own = entry.text?.let { DictionaryExtra[it] } ?: return entry
        return if (DictionaryExtra.isInflected(own, entry.reading, entry.meaningEn)) entry.copy(reading = own.reading, meaningEn = own.meaning) else entry
    }

    private fun locationKey(storyId: String, sentenceId: String, surface: String) =
        "$storyId|$sentenceId|$surface"

    private fun JSONObject.optNullableString(key: String): String? {
        if (!has(key) || isNull(key)) return null
        return optString(key).takeIf { it.isNotBlank() && it != "null" }
    }

    companion object {
        const val STORY_DATA_VERSION = 25
        private const val TAG = "StoryRepository"
    }
}

data class ReadingStory(
    val id: String,
    val title: String,
    val sentences: List<ReadingSentence>,
    val titleTranslationEn: String? = null,
    val titleAnnotations: List<StoryAnnotation> = emptyList(),
    val difficulty: Double? = null,
    val category: String? = null,
    val categoryName: String? = null,
    val learningLevel: String? = null,
    val learningLevelLabel: String? = null,
    val titleAnalysis: SentenceAdvancedAnalysis? = null,
    val summary: String? = null
) {
}

data class ReadingSentence(
    val id: String,
    val text: String,
    val translationEn: String?,
    val annotations: List<StoryAnnotation>,
    val unitType: String? = null,
    val paragraphId: Int? = null,
    val sentenceGroupId: Int? = null,
    val advancedAnalysis: SentenceAdvancedAnalysis? = null,
    val dialogue: DialogueInfo? = null,
    /** When one sentence is read by several voices (a quote inside narration): the parts in order, as marked in the story data. */
    val speechParts: List<SpeechPart> = emptyList()
)

/** One stretch of a sentence with its own voice: no gender and no speaker means the narrator. */
data class SpeechPart(val text: String, val gender: String?, val tone: String?, val speaker: String?)

/** Who is speaking a quoted sentence and how: gender is male / female / unknown, tone e.g. happy, sad, excited. */
data class DialogueInfo(val isDialogue: Boolean, val gender: String?, val tone: String?, val speaker: String? = null)

data class StoryAnnotation(
    val surface: String,
    val start: Int,
    val end: Int,
    val kind: String,
    val lemma: String?,
    val reading: String?,
    val meaningEn: String?,
    val entryId: String?,
    val matchedText: String?,
    val matchedKind: String?,
    val matchedLevel: String?,
    val pos: String? = null,
    val needsReview: Boolean = false,
    val spProposal: StorySpEntry?,
    val contextualReading: String? = null,
    val contextualMeaningEn: String? = null,
    val contextVocab: Boolean? = null,
    val contextId: String? = null,
    val dictionaryReadingIndex: Int = 1
)

data class StorySpEntry(
    val id: String?,
    val text: String?,
    val reading: String?,
    val kind: String?,
    val level: String?,
    val meaningEn: String?,
    val note: String?,
    val sourceStoryId: String?,
    val sentenceId: String?,
    val surface: String?,
    val contextualOnly: Boolean = false
)

data class SentenceAdvancedAnalysis(
    val originalSentence: String?,
    val translation: String?,
    val decomposition: List<SentenceAnalysisChunk>,
    val structureRows: List<SentenceAnalysisRow>,
    val context: SentenceAnalysisContext,
    val conjugationDetails: List<SentenceConjugationDetail> = emptyList()
)

data class SentenceAnalysisChunk(
    val text: String?,
    val reading: String? = null,
    val meaning: String? = null,
    val baseForm: String? = null,
    val conjugation: String? = null,
    val grammar: String? = null,
    val contribution: String? = null
)

data class SentenceConjugationStep(
    val form: String?,
    val meaning: String?,
    val explanation: String?
)

/**
 * The steps worth showing: those with a meaning. The others only repeat a step in another spelling (ねむれなかった after
 * 眠れなかった), and the word as written in the sentence is already the title above the steps.
 */
internal fun shownConjugationSteps(steps: List<SentenceConjugationStep>): List<SentenceConjugationStep> =
    steps.filter { !it.form.isNullOrBlank() && !it.meaning.isNullOrBlank() }

data class SentenceConjugationDetail(
    val surfaceForm: String?,
    val baseWord: String?,
    val steps: List<SentenceConjugationStep>,
    val finalMeaningInContext: String?
)

data class SentenceAnalysisRow(
    val chunk: String?,
    val role: String?,
    val contribution: String?
)

data class SentenceAnalysisContext(
    val summary: String? = null,
    val intention: String? = null,
    val tone: String? = null,
    val nuance: String? = null,
    val translationChoice: String? = null,
    val distinction: String? = null
)
