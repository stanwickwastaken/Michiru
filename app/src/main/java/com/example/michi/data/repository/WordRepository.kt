// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.data.repository

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.util.JsonReader
import android.util.JsonToken
import com.example.michi.data.model.JlptLevel
import com.example.michi.data.model.LearnCategory
import com.example.michi.data.model.MichiWord
import com.example.michi.data.model.MichiWordKind
import com.example.michi.data.model.WordReadingMeaning
import com.example.michi.data.model.ReviewRating
import com.example.michi.data.model.ReviewRelease
import com.example.michi.data.model.KanaWord
import com.example.michi.data.model.ReviewExampleSentence
import com.example.michi.data.model.VocabularyLevel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.json.JSONArray
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * SQLite-backed dictionary repository.
 *
 * The complete dictionary is kept on disk. JLPT entries, regular non-JLPT vocabulary/kanji (SP),
 * and words with review state are exposed through [words]; contextual story annotations are
 * resolved separately by StoryRepository.
 */
class WordRepository(private val context: Context) {
    companion object {
        private const val DATABASE_ASSET_FILE = "michi_words.db"
        private const val DATABASE_FILE = "michi_words.db"
        private const val SENTENCES_DATABASE_ASSET_FILE = "michi_words_sentences.db"
        private const val SENTENCES_DATABASE_FILE = "michi_words_sentences.db"
        private const val LEGACY_JSON_FILE = "michi_words.json"
        private const val REVIEW_LEVELS_ASSET_FILE = "review_levels.json"
        private const val PREFS = "michi_dictionary_migration"
        private const val PREF_MIGRATED = "legacy_progress_migrated"
        private const val DICTIONARY_PREFS = "michi_dictionary_settings"
        const val MIN_SRS = 1
        private const val EXTRA_PREFIX = "sw_lex:"
        /** Sentences of the lessons in sentence_examples.db: this and the sentence itself instead of a word's id. */
        private const val LESSON_PREFIX = "lesson:"
        const val MAX_SRS = 12
        private const val PREF_REVIEW_CLOCK_OFFSET_MS = "clock_offset_ms"
        private const val PREF_REVIEW_CLOCK_FROZEN_AT = "clock_frozen_at"
        private const val PREF_REVIEW_FUZZ_PERCENT = "review_fuzz_percent"
        private const val PREF_REVIEW_RELEASE = "review_release"
        const val MAX_REVIEW_FUZZ_PERCENT = 30
        /** SRS levels lost when a card is answered Again. */
        const val AGAIN_PENALTY = 2

        private const val WORD_COLUMNS =
            "id, sort_order, text, reading, kind, level, meaning_en, relevance, " +
            "raw_review_level, reading_level, srs, review_timeout, in_review, review_count"

        // Load all JLPT entries, plus only non-JLPT vocabulary/kanji explicitly added to
        // the review list. Do not materialize the hundreds of thousands of untouched SP rows
        // at startup; those remain available by ID for story dictionary actions.
        private const val VISIBLE_INDEX = "idx_words_visible_cover"
        private const val JLPT_LEVELS = "('N5','N4','N3','N2','N1')"
        private const val VISIBLE_WHERE =
            "(level IN ('N5','N4','N3','N2','N1') OR in_review = 1 OR srs > 1 OR " +
            "(srs > 0 AND kind IN ('grammar','name')))"
    }

    private val databaseFile = File(context.filesDir, DATABASE_FILE)
    private val legacyJsonFile = File(context.filesDir, LEGACY_JSON_FILE)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var database: SQLiteDatabase? = null
    @Volatile private var sentencesDatabase: SQLiteDatabase? = null

    private val dictionaryPrefs = context.getSharedPreferences(DICTIONARY_PREFS, Context.MODE_PRIVATE)
    private val reviewClockPrefs = context.getSharedPreferences("michi_review_clock", Context.MODE_PRIVATE)
    private val reviewSettingsPrefs = context.getSharedPreferences("michi_review_settings", Context.MODE_PRIVATE)
    private val contextReviewPrefs = context.getSharedPreferences("michi_context_review_entries", Context.MODE_PRIVATE)
    private val reviewClockLock = Any()
    private val _words = MutableStateFlow<List<MichiWord>>(emptyList())
    val words: StateFlow<List<MichiWord>> = _words.asStateFlow()

    private val _dueReady = MutableStateFlow(false)
    /** True once the review queue can be read (earlier than [ready]). */
    val dueReady: StateFlow<Boolean> = _dueReady.asStateFlow()

    private val _ready = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = _ready.asStateFlow()
    private val _initializationError = MutableStateFlow<String?>(null)
    val initializationError: StateFlow<String?> = _initializationError.asStateFlow()

    private val wordCache = object : LinkedHashMap<String, MichiWord>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, MichiWord>?): Boolean =
            size > 2048
    }

    private val publishLock = Any()
    private val refreshMutex = Mutex()
    private val wordsVersion = AtomicInteger()

    /** Ids known to have no visible entry, so sentences linking to them do not query again and again. */
    private val missingWordIds: MutableSet<String> = java.util.Collections.newSetFromMap(java.util.concurrent.ConcurrentHashMap())

    private val reviewDurationsMinutes: Map<Int, Long> = loadReviewDurations()

    init {
        ioScope.launch {
            try {
                val startedAt = android.os.SystemClock.elapsedRealtime()
                installDatabaseIfNeeded()
                val db = SQLiteDatabase.openDatabase(
                    databaseFile.absolutePath,
                    null,
                    SQLiteDatabase.OPEN_READWRITE
                )
                database = db
                ensureRelevanceColumn(db)
                ensureVisibleIndex(db)
                migrateLegacyProgressIfNeeded(db)
                countLearnedFromFirstReview(db)
                // Write-ahead logging lets the UI read while a rating is written or the word list is
                // queried; without it every query waits for the single connection. Set after the
                // migrations: it cannot be on while another database is attached.
                runCatching { db.enableWriteAheadLogging() }
                // The review queue only needs the open database, so the main menu can show
                // its due count now, before the word list and the example sentences load.
                _dueReady.value = true
                // Without room for the new copy the old one is still good, and without any the app works, minus the example sentences.
                runCatching { installSentencesDatabaseIfNeeded() }
                    .onFailure { android.util.Log.e("WordRepository", "Could not install the example sentences; tried again at the next start", it) }
                sentencesDatabase = runCatching {
                    SQLiteDatabase.openDatabase(File(context.filesDir, SENTENCES_DATABASE_FILE).absolutePath, null, SQLiteDatabase.OPEN_READONLY)
                }.onFailure { android.util.Log.e("WordRepository", "No example sentences", it) }.getOrNull()
                // Show the app as soon as the word rows are in; the per-reading meanings are
                // attached in a second pass right after (it only refines each word's detail).
                val contextWords = loadContextReviewWords().filter { it.inReview }
                val quick = queryVisibleWords(db, attachMeanings = false) + contextWords
                _words.value = quick
                synchronized(wordCache) {
                    wordCache.clear()
                    quick.forEach { wordCache[it.id] = it }
                }
                _ready.value = true
                android.util.Log.i("WordRepository", "Dictionary ready in ${android.os.SystemClock.elapsedRealtime() - startedAt} ms")
                ioScope.launch { runCatching { examplesDb() } }
                val fullById = (queryVisibleWords(db) + contextWords).associateBy { it.id }
                synchronized(publishLock) {
                    // Only the meanings are taken over, so a word rated in the meantime keeps its new state.
                    val merged = _words.value.map { word ->
                        fullById[word.id]?.let { word.copy(readingMeanings = it.readingMeanings) } ?: word
                    }
                    _words.value = merged
                    synchronized(wordCache) { merged.forEach { wordCache[it.id] = it } }
                }
            } catch (error: Throwable) {
                android.util.Log.e("WordRepository", "Dictionary database initialization failed", error)
                _initializationError.value =
                    error.message ?: "Unknown dictionary initialization error"
            }
        }
    }

    /** Add the optional column for databases created by older versions of words_to_db.py. */
    private fun ensureRelevanceColumn(db: SQLiteDatabase) {
        var hasRelevance = false
        db.rawQuery("PRAGMA table_info(words)", null).use { cursor ->
            val nameColumn = cursor.getColumnIndexOrThrow("name")
            while (cursor.moveToNext()) {
                if (cursor.getString(nameColumn) == "relevance") {
                    hasRelevance = true
                    break
                }
            }
        }
        if (!hasRelevance) db.execSQL("ALTER TABLE words ADD COLUMN relevance TEXT")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_words_relevance ON words(relevance)")
    }

    /** Entries the dictionary itself marks as not worth offering. */
    private fun relevanceWhere(): String = "(relevance IS NULL OR relevance != 'low')"

    private fun installDatabaseIfNeeded() {
        val stamp = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
        }.getOrDefault(0L)
        if (databaseFile.exists() && databaseFile.length() > 0L) {
            // Looked at only when the app was installed or updated since the last time.
            if (stamp != 0L && dictionaryPrefs.getLong("words_db_stamp", -1L) == stamp) return
            runCatching { updateDatabaseFromBundle() }
                .onSuccess { dictionaryPrefs.edit().putLong("words_db_stamp", stamp).apply() }
                .onFailure { android.util.Log.e("WordRepository", "Could not update the dictionary; it is tried again at the next start", it) }
            return
        }
        databaseFile.parentFile?.mkdirs()
        val temp = File(databaseFile.parentFile, "${databaseFile.name}.tmp")
        temp.delete()
        context.assets.open(DATABASE_ASSET_FILE).use { input ->
            temp.outputStream().buffered().use { output -> input.copyTo(output) }
        }
        databaseFile.delete()
        if (!temp.renameTo(databaseFile)) {
            temp.delete()
            error("Could not install $DATABASE_ASSET_FILE to ${databaseFile.absolutePath}")
        }
        dictionaryPrefs.edit().putLong("words_db_stamp", stamp).apply()
    }

    /** Takes over the words of a new version of the app, keeping the user's progress. Its own connection: attaching a file rules out write-ahead logging. */
    private fun updateDatabaseFromBundle() {
        val bundled = File(context.cacheDir, "michi_words_bundled.db")
        try {
            val crc = java.util.zip.CRC32()
            java.util.zip.CheckedInputStream(context.assets.open(DATABASE_ASSET_FILE), crc).use { input ->
                bundled.outputStream().buffered().use { output -> input.copyTo(output) }
            }
            val fingerprint = "${bundled.length()}-${crc.value}"
            SQLiteDatabase.openDatabase(databaseFile.absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
                if (DictionaryUpdate.fingerprint(db) == fingerprint) return
                ensureRelevanceColumn(db)
                DictionaryUpdate.run(db, bundled.absolutePath, fingerprint)
                android.util.Log.i("WordRepository", "Dictionary updated from the app")
            }
        } finally {
            bundled.delete()
        }
    }

    /** Statistics once counted a word as learned when it was added; see [Stats.startCountingFirstReviews]. */
    private fun countLearnedFromFirstReview(db: SQLiteDatabase) {
        if (Stats.countsFirstReviews()) return
        val reviewed = ArrayList<String>()
        var unreviewed = 0
        db.rawQuery("SELECT id, srs, review_count FROM words WHERE srs > 0 OR review_count > 0", null).use { c ->
            while (c.moveToNext()) if (c.getInt(1) > 1 || c.getInt(2) > 0) reviewed += c.getString(0) else unreviewed++
        }
        loadContextReviewWords().forEach { word ->
            if (word.srs > 1 || word.reviewCount > 0) reviewed += word.id else if (word.srs == 1) unreviewed++
        }
        Stats.startCountingFirstReviews(reviewed, unreviewed)
    }

    /**
     * Install the bundled examples database on each app initialization so updated
     * sentence content replaces the previous bundled copy on existing installations.
     */
    private fun installSentencesDatabaseIfNeeded() {
        val target = File(context.filesDir, SENTENCES_DATABASE_FILE)
        // Copy the 33 MB asset only when the app was installed or updated since the last copy.
        val stamp = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
        }.getOrDefault(0L)
        if (stamp != 0L && target.exists() && target.length() > 0L &&
            dictionaryPrefs.getLong("sentences_db_stamp", -1L) == stamp
        ) return
        target.parentFile?.mkdirs()
        val temp = File(target.parentFile, "${target.name}.tmp")
        temp.delete()
        context.assets.open(SENTENCES_DATABASE_ASSET_FILE).use { input ->
            temp.outputStream().buffered().use { output -> input.copyTo(output) }
        }
        if (target.exists() && !target.delete()) {
            temp.delete()
            error("Could not replace $SENTENCES_DATABASE_FILE")
        }
        if (!temp.renameTo(target)) {
            temp.delete()
            error("Could not install $SENTENCES_DATABASE_ASSET_FILE to ${target.absolutePath}")
        }
        dictionaryPrefs.edit().putLong("sentences_db_stamp", stamp).apply()
    }

    /** Random example sentences (with their translation) whose word passes [accept]; call off the UI thread. */
    fun sampleSentences(count: Int, accept: (elementId: String) -> Boolean = { true }): List<PracticeSentence> {
        val db = sentencesDatabase ?: return emptyList()
        if (count <= 0) return emptyList()
        // Row numbers first, shuffled here: any amount can be asked for, up to everything that matches.
        val rows = ArrayList<Long>()
        db.rawQuery("SELECT rowid, element_id FROM sentences WHERE length(sentence_en) > 0", null).use { c ->
            while (c.moveToNext()) if (accept(c.getString(1))) rows.add(c.getLong(0))
        }
        rows.shuffle()
        val result = ArrayList<PracticeSentence>()
        val seen = HashSet<String>()
        var from = 0
        while (result.size < count && from < rows.size) {
            val chunk = rows.subList(from, minOf(from + 500, rows.size))
            from += chunk.size
            val found = ArrayList<PracticeSentence>()
            db.rawQuery(
                "SELECT element_id, sentence_ja, sentence_en, target_form FROM sentences WHERE rowid IN (${chunk.joinToString(",")})", null
            ).use { c ->
                while (c.moveToNext()) {
                    if (seen.add(c.getString(1))) found.add(PracticeSentence(c.getString(0), c.getString(1), c.getString(2), c.getString(3)))
                }
            }
            found.shuffle()
            result.addAll(found.take(count - result.size))
        }
        return result
    }

    /**
     * The vocabulary (no particles or grammar words) used by an example sentence, as clues for writing it.
     * Uses the hand analysis of the sentence when there is one, else the morphological analyzer.
     * Call off the UI thread.
     */
    fun sentenceVocabulary(elementId: String, ja: String): List<VocabClue> {
        val id = elementId.ifBlank { elementIdOfSentence(ja) }
        val analysed = if (id.isBlank()) emptyList() else analysedVocabulary(id, ja)
        return analysed.ifEmpty {
            JapaneseReadingAnalyzer.morphemes(ja)
                .filter { it.pos in setOf("名詞", "動詞", "形容詞", "副詞") && it.posDetail !in setOf("非自立", "接尾", "数") }
                .filter { it.base !in GRAMMAR_VERBS }
                .mapNotNull { m -> dictionaryClue(m.base) }
        }.distinctBy { it.word }
    }

    private fun elementIdOfSentence(ja: String): String =
        sentencesDatabase?.rawQuery("SELECT element_id FROM sentences WHERE sentence_ja = ? LIMIT 1", arrayOf(ja))
            ?.use { if (it.moveToFirst()) it.getString(0) else "" }.orEmpty()

    private fun analysedVocabulary(elementId: String, ja: String): List<VocabClue> {
        return runCatching {
            run {
                for ((_, line) in examplesOf(elementId)) {
                    val json = JSONObject(line)
                    if (json.optString("text") != ja) continue
                    val tokens = json.optJSONArray("token_analysis") ?: break
                    return@run (0 until tokens.length()).map { tokens.getJSONObject(it) }
                        .filter { it.optBoolean("vocab") }
                        .filter { token -> CLUE_EXCLUDED_POS.none { token.optString("pos").startsWith(it) } }
                        .mapNotNull { token ->
                            val word = token.optString("lemma").ifBlank { token.optString("surface") }
                            if (word in GRAMMAR_VERBS) return@mapNotNull null
                            val entry = token.optString("dictionary_id").takeIf { it.isNotBlank() && it != "null" }?.let(::getWordById)
                            val reading = if (word == token.optString("surface")) token.optString("reading")
                                else entry?.takeIf { it.text == word }?.reading ?: JapaneseReadingAnalyzer.reading(word)
                            VocabClue(word, reading.takeIf { it != word }.orEmpty(), token.optString("meaning_en"))
                        }
                }
                emptyList()
            }
        }.getOrDefault(emptyList())
    }

    private fun dictionaryClue(word: String): VocabClue? =
        dbOrNull()?.rawQuery(
            "SELECT reading, meaning_en FROM words WHERE text = ? AND kind = 'vocab' AND length(meaning_en) > 0 LIMIT 1", arrayOf(word)
        )?.use { c ->
            if (!c.moveToFirst()) null
            else VocabClue(word, c.getString(0).orEmpty().takeIf { it != word }.orEmpty(), c.getString(1).orEmpty())
        }

    /** What the answer side of a card shows besides the word itself. */
    class CardData(val examples: List<ReviewExampleSentence>, val analyses: Map<String, ReadingSentence>) {
        fun analysis(elementId: String, sentenceJa: String): ReadingSentence? = analyses["$elementId|$sentenceJa"]
    }

    private fun <V> lru(max: Int) = object : LinkedHashMap<String, V>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, V>?): Boolean = size > max
    }

    private val examplesCache = lru<List<ReviewExampleSentence>>(64)
    private val cardCache = lru<CardData>(24)

    /** The card data if it was already loaded; never touches the disk. */
    fun cachedCardData(wordId: String): CardData? = synchronized(cardCache) { cardCache[wordId] }

    /** Loads the card data and everything its sentences link to. Call off the UI thread. */
    fun loadCardData(wordId: String): CardData {
        cachedCardData(wordId)?.let { return it }
        val card = CardData(getExampleSentences(wordId), analysesForWord(wordId))
        card.examples.forEach { example ->
            JapaneseReadingAnalyzer.tokenize(example.sentenceJa)
            card.analysis(wordId, example.sentenceJa)?.annotations?.forEach { it.entryId?.let(::getWordById) }
        }
        // Not kept while the sentence database is still being opened: it would stay empty.
        if (sentencesDatabase != null) synchronized(cardCache) { cardCache[wordId] = card }
        return card
    }

    /** Return examples in their source JSON order for the matching dictionary element ID. */
    fun getExampleSentences(elementId: String): List<ReviewExampleSentence> {
        val owner = examplesOwner(elementId)
        synchronized(examplesCache) { examplesCache[elementId]?.let { return it } }
        val db = sentencesDatabase ?: return emptyList()
        val result = ArrayList<ReviewExampleSentence>()
        db.query(
            "sentences",
            arrayOf("sentence_ja", "sentence_en", "target_form"),
            "element_id = ?",
            arrayOf(owner),
            null,
            null,
            "rowid"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(
                    ReviewExampleSentence(
                        sentenceJa = cursor.getString(0),
                        sentenceEn = cursor.getString(1),
                        targetForm = cursor.getString(2)
                    )
                )
            }
        }
        synchronized(examplesCache) { examplesCache[elementId] = result }
        return result
    }

    /**
     * The entry whose example sentences [id] shows. A word saved from a story or a sentence has an id of its own: it shows
     * those of the dictionary's entry for the same word.
     */
    private fun examplesOwner(id: String): String {
        if (id.startsWith("entry_") || id.startsWith("jmdict:") || id.startsWith("jmnedict:") || id.startsWith(EXTRA_PREFIX)) return id
        val word = getWordById(id) ?: return id
        val text = DictionaryExtra[word.text]?.let { it.keptAs ?: it.text }
        if (text != null && DictionaryExtra[text]?.searchable == true) return EXTRA_PREFIX + text
        return dbOrNull()?.rawQuery(
            "SELECT id FROM words WHERE text = ? ORDER BY (reading = ?) DESC, (level IS NULL), sort_order LIMIT 1", arrayOf(text ?: word.text, word.reading.orEmpty())
        )?.use { if (it.moveToFirst()) it.getString(0) else null } ?: id
    }

    private val lessonAnalyses = lru<ReadingSentence>(200)

    /** The same if it was read already; never touches the disk. */
    fun cachedLessonAnalysis(sentenceJa: String): ReadingSentence? = synchronized(lessonAnalyses) { lessonAnalyses[sentenceJa] }

    /** Tokens and analysis of a sentence of the grammar and expression lessons, or null. Call off the UI thread. */
    fun lessonAnalysis(sentenceJa: String): ReadingSentence? {
        synchronized(lessonAnalyses) { lessonAnalyses[sentenceJa]?.let { return it } }
        val found = examplesOf(LESSON_PREFIX + sentenceJa).firstOrNull()?.let { (line, json) -> parseAnalysisLine(json, line)?.second } ?: return null
        found.annotations.forEach { it.entryId?.let(::getWordById) }   // ready for the screen that colours them
        synchronized(lessonAnalyses) { lessonAnalyses[sentenceJa] = found }
        return found
    }

    /** Warm everything the answer side of a card needs. Safe to call from a background thread. */
    fun prefetchCardData(wordId: String) {
        runCatching {
            loadCardData(wordId)
            isEntryInReview(wordId)
        }
    }

    /** Load the first due cards ahead of time, so the review opens with its answers ready. */
    suspend fun warmUpReview() {
        ready.first { it }
        getDueWords().take(3).forEach { prefetchCardData(it.id) }
    }

    /** Load optional standalone sentence-pipeline output and return its advanced analysis. */
    fun getExampleSentenceAnalysis(elementId: String, sentenceJa: String): ReadingSentence? =
        analysesForWord(elementId)["$elementId|$sentenceJa"]

    // The app's own one: two of them could install the story database at the same time.
    private val analysisParser by lazy { (context.applicationContext as? com.example.michi.MichiApp)?.storyRepository ?: StoryRepository(context) }
    private val analysesByWord = object : LinkedHashMap<String, Map<String, ReadingSentence>>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Map<String, ReadingSentence>>?) = size > 200
    }
    @Volatile private var examplesDatabase: SQLiteDatabase? = null
    @Volatile private var examplesDict: ByteArray? = null

    /**
     * The analysed example sentences live in a small SQLite file (each sentence zlib-compressed, indexed by word), so only the
     * sentences of the word on screen are read. It is copied out of the app once per install or update.
     */
    private fun examplesDb(): SQLiteDatabase? {
        examplesDatabase?.let { return it }
        return synchronized(this) { examplesDatabase ?: openExamplesDb().also { examplesDatabase = it } }
    }

    private fun openExamplesDb(): SQLiteDatabase? = runCatching {
        val target = File(context.filesDir, "sentence_examples.db")
        val stamp = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
        }.getOrDefault(0L)
        if (!(stamp != 0L && target.isFile && target.length() > 0L && dictionaryPrefs.getLong("examples_db_stamp", -1L) == stamp)) {
            val temp = File(context.filesDir, "sentence_examples.db.tmp")
            temp.delete()
            context.assets.open("sentence_examples.db").use { input -> temp.outputStream().buffered().use { input.copyTo(it) } }
            target.delete()
            check(temp.renameTo(target)) { "Could not install sentence_examples.db" }
            dictionaryPrefs.edit().putLong("examples_db_stamp", stamp).apply()
        }
        // The old text copy of the examples (hundreds of MB) and its index are not needed any more.
        listOf("sentence_examples_cache.jsonl", "sentence_examples_cache.tmp", "sentence_examples_index.tsv", "sentence_examples_index.tmp")
            .forEach { File(context.filesDir, it).delete() }
        val db = SQLiteDatabase.openDatabase(target.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        examplesDict = db.rawQuery("SELECT value FROM meta WHERE key = 'zdict'", null).use { if (it.moveToFirst()) it.getBlob(0) else null }
        android.util.Log.i("WordRepository", "Sentence examples database ready")
        db
    }.onFailure { android.util.Log.w("WordRepository", "Could not open the sentence examples", it) }.getOrNull()

    private fun inflateExample(data: ByteArray): String {
        val inflater = java.util.zip.Inflater()
        try {
            inflater.setInput(data)
            val out = java.io.ByteArrayOutputStream(data.size * 6)
            val buffer = ByteArray(8192)
            while (!inflater.finished()) {
                val n = inflater.inflate(buffer)
                if (n > 0) out.write(buffer, 0, n)
                else if (inflater.needsDictionary()) inflater.setDictionary(examplesDict ?: ByteArray(0))
                else if (inflater.needsInput()) break
            }
            return out.toString("UTF-8")
        } finally { inflater.end() }
    }

    /** The analysed sentences of one word as (line number, JSON text). */
    private fun examplesOf(wordId: String): List<Pair<Int, String>> {
        val db = examplesDb() ?: return emptyList()
        return runCatching {
            db.rawQuery("SELECT line, data FROM examples WHERE word_id = ? ORDER BY line", arrayOf(wordId)).use { c ->
                buildList { while (c.moveToNext()) add(c.getInt(0) to inflateExample(c.getBlob(1))) }
            }
        }.getOrElse {
            android.util.Log.w("WordRepository", "Could not read sentence analyses for $wordId", it)
            emptyList()
        }
    }

    private fun analysesForWord(wordId: String): Map<String, ReadingSentence> {
        synchronized(analysesByWord) { analysesByWord[wordId]?.let { return it } }
        val parsed = HashMap<String, ReadingSentence>()
        for ((line, json) in examplesOf(examplesOwner(wordId))) {
            parseAnalysisLine(json, line)?.let { (_, sentence) -> parsed["$wordId|${sentence.text}"] = sentence }
        }
        synchronized(analysesByWord) { analysesByWord[wordId] = parsed }
        return parsed
    }

    /** Raw analysis records of the "Write sentences" sentences, by their text (assets/writing_analysis.jsonl). */
    private val writingAnalysisLines: Map<String, String> by lazy {
        runCatching {
            context.assets.open("writing_analysis.jsonl").bufferedReader(Charsets.UTF_8).useLines { lines ->
                lines.filter { it.isNotBlank() }.associateBy { JSONObject(it).optString("text") }
            }
        }.getOrDefault(emptyMap())
    }

    /**
     * Tokens and analysis of a sentence to write, or null if it has none: those of the writing practice, else of a lesson, an
     * example sentence or a story, where sentences can be added from. Call off the UI thread.
     */
    fun writingAnalysis(sentenceJa: String): ReadingSentence? =
        ownWritingAnalysis(sentenceJa) ?: lessonAnalysis(sentenceJa) ?: exampleAnalysis(sentenceJa) ?: storyAnalysis(sentenceJa)

    private fun exampleAnalysis(sentenceJa: String): ReadingSentence? =
        elementIdOfSentence(sentenceJa).takeIf { it.isNotEmpty() }?.let { getExampleSentenceAnalysis(it, sentenceJa) }

    /** Looked up in the small index of story sentences (table story_sentences of sentence_examples.db: a hash, the story's id). */
    private fun storyAnalysis(sentenceJa: String): ReadingSentence? {
        fun flat(text: String) = text.filterNot { it == '\r' || it == '\n' }.trim()
        val wanted = flat(sentenceJa)
        val digest = java.security.MessageDigest.getInstance("SHA-1").digest(wanted.toByteArray(Charsets.UTF_8))
        val hash = java.nio.ByteBuffer.wrap(digest).long
        val stories = runCatching {
            examplesDb()?.rawQuery("SELECT story FROM story_sentences WHERE hash = ?", arrayOf(hash.toString()))
                ?.use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }
        }.getOrNull().orEmpty()
        for (id in stories) {
            val story = analysisParser.getStory(id) ?: continue
            val sentence = story.sentences.firstOrNull { flat(it.text) == wanted } ?: continue
            // A word that only has the story's own entry carries it along, as in the story.
            return sentence.copy(annotations = sentence.annotations.map { a ->
                if (a.spProposal != null || a.entryId?.let(::getWordById) != null) a
                else a.copy(spProposal = analysisParser.findSpEntry(story, sentence, a))
            })
        }
        return null
    }

    private fun ownWritingAnalysis(sentenceJa: String): ReadingSentence? =
        writingAnalysisLines[sentenceJa]?.let { parseAnalysisLine(it, 0)?.second }?.let { sentence ->
            sentence.copy(annotations = sentence.annotations.map { a ->
                val own = a.entryId?.let(writingEntries::get)
                if (own == null) a else a.copy(spProposal = own, reading = own.reading, meaningEn = own.meaningEn, matchedText = own.text)
            })
        }

    /** Entries for the words of the writing sentences that the dictionary lacks (assets/writing_entries.json). */
    private val writingEntries: Map<String, StorySpEntry> by lazy {
        runCatching {
            val root = JSONObject(context.assets.open("writing_entries.json").bufferedReader(Charsets.UTF_8).use { it.readText() })
            root.keys().asSequence().associateWith { id ->
                val o = root.getJSONObject(id)
                StorySpEntry(id = id, text = o.getString("text"), reading = o.getString("reading"), kind = "vocab",
                    level = "SP", meaningEn = o.getString("meaning_en"), note = null, sourceStoryId = null,
                    sentenceId = null, surface = null, contextualOnly = false)
            }
        }.getOrDefault(emptyMap())
    }

    private fun parseAnalysisLine(line: String, index: Int): Pair<String, ReadingSentence>? {
        if (line.isBlank()) return null
        return try {
            val json = JSONObject(line)
            val sourceWord = json.optJSONObject("source_word")
            val wordId = sourceWord?.optString("word_id")?.takeIf { !it.isNullOrBlank() }
                ?: json.optString("word_id").takeIf { it.isNotBlank() }
                ?: return null
            val text = json.optString("text").takeIf { it.isNotBlank() }
                ?: json.optString("sentence_ja").takeIf { it.isNotBlank() }
                ?: return null
            val translation = json.optString("translation").takeIf { it.isNotBlank() && it != "null" }
                ?: json.optString("sentence_en").takeIf { it.isNotBlank() && it != "null" }
            val analysisJson = json.optJSONObject("advanced_analysis")
                ?: json.optJSONObject("sentence_analysis")
            val analysis = analysisParser.parseAdvancedAnalysis(analysisJson) ?: return null
            val annotations = analysisParser.parseStandaloneSentenceAnnotations(
                decomposition = json.optJSONArray("decomposition") ?: JSONArray(),
                tokenAnalysis = json.optJSONArray("token_analysis") ?: JSONArray(),
                sentenceText = text
            )
            wordId to ReadingSentence(
                id = json.optString("sentence_id").ifBlank {
                    json.optString("id").ifBlank { "example-$wordId-$index" }
                },
                text = text,
                translationEn = translation,
                annotations = annotations,
                advancedAnalysis = analysis
            )
        } catch (error: Exception) {
            android.util.Log.w("WordRepository", "Skipping invalid sentence analysis line ${index + 1}", error)
            null
        }
    }

    /**
     * Existing installs may have review progress in filesDir/michi_words.json.
     * Stream only its progress fields into SQLite, then remove the old 551 MB file after success.
     */
    private fun migrateLegacyProgressIfNeeded(db: SQLiteDatabase) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(PREF_MIGRATED, false)) return
        if (!legacyJsonFile.isFile) {
            prefs.edit().putBoolean(PREF_MIGRATED, true).apply()
            return
        }

        var processed = 0
        db.beginTransaction()
        try {
            legacyJsonFile.bufferedReader(Charsets.UTF_8).use { input ->
                JsonReader(input).use { reader ->
                    reader.beginObject()
                    while (reader.hasNext()) {
                        if (reader.nextName() == "words") {
                            reader.beginArray()
                            while (reader.hasNext()) {
                                val progress = readLegacyProgress(reader)
                                if (progress != null && progress.values.size() > 0) {
                                    db.update("words", progress.values, "id = ?", arrayOf(progress.id))
                                }
                                processed++
                                if (processed % 5000 == 0) {
                                    db.setTransactionSuccessful()
                                    db.endTransaction()
                                    db.beginTransaction()
                                }
                            }
                            reader.endArray()
                        } else {
                            reader.skipValue()
                        }
                    }
                    reader.endObject()
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }

        // Do not delete the old file until the complete migration has committed.
        prefs.edit().putBoolean(PREF_MIGRATED, true).commit()
        legacyJsonFile.delete()
        android.util.Log.i("WordRepository", "Migrated legacy dictionary progress for $processed entries")
    }

    private data class LegacyProgress(val id: String, val values: ContentValues)

    private fun readLegacyProgress(reader: JsonReader): LegacyProgress? {
        var id: String? = null
        val values = ContentValues()
        reader.beginObject()
        while (reader.hasNext()) {
            when (val key = reader.nextName()) {
                "id" -> id = readNullableString(reader)
                "SRS", "srs", "points" -> {
                    val value = readNullableInt(reader)
                    if (value != null && (key == "SRS" || !values.containsKey("srs"))) {
                        values.put("srs", value.coerceIn(0, MAX_SRS))
                    }
                }
                "raw_review_level" -> {
                    val value = readNullableString(reader)
                    if (value != null) values.put("raw_review_level", value)
                }
                "reading_level" -> {
                    val value = readNullableString(reader)
                    if (value != null) values.put("reading_level", value)
                }
                "review_timeout" -> {
                    if (reader.peek() == JsonToken.NULL) {
                        reader.nextNull()
                        values.putNull("review_timeout")
                    } else {
                        values.put("review_timeout", reader.nextLong())
                    }
                }
                "in_review" -> {
                    if (reader.peek() == JsonToken.BOOLEAN) values.put("in_review", if (reader.nextBoolean()) 1 else 0)
                    else reader.skipValue()
                }
                "review_count" -> {
                    val value = readNullableInt(reader)
                    if (value != null) values.put("review_count", value.coerceAtLeast(0))
                }
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        return id?.takeIf { it.isNotBlank() }?.let { LegacyProgress(it, values) }
    }

    private fun readNullableString(reader: JsonReader): String? {
        if (reader.peek() == JsonToken.NULL) {
            reader.nextNull()
            return null
        }
        return if (reader.peek() == JsonToken.STRING || reader.peek() == JsonToken.NUMBER) {
            reader.nextString()
        } else {
            reader.skipValue()
            null
        }
    }

    private fun readNullableInt(reader: JsonReader): Int? {
        if (reader.peek() == JsonToken.NULL) {
            reader.nextNull()
            return null
        }
        return try {
            reader.nextString().toIntOrNull()
        } catch (_: IllegalStateException) {
            reader.skipValue()
            null
        }
    }

    private fun dbOrNull(): SQLiteDatabase? = database

    private fun queryVisibleWords(db: SQLiteDatabase, attachMeanings: Boolean = true): List<MichiWord> {
        val columns = WORD_COLUMNS.split(", ").toTypedArray()
        val relevance = relevanceWhere()
        val rows = ArrayList<Pair<Long, MichiWord>>()
        fun collect(table: String, where: String) {
            db.query(table, columns, where, null, null, null, null).use { cursor ->
                val sortIndex = cursor.getColumnIndexOrThrow("sort_order")
                val cache = HashMap<String, Int>()
                while (cursor.moveToNext()) rows.add(cursor.getLong(sortIndex) to cursor.toMichiWord(cache))
            }
        }
        if (visibleIndexReady) {
            // The JLPT words are read straight from a small covering index (one contiguous
            // read) instead of ~8000 random lookups in the 400 MB table; the few extra
            // entries the user added to review come from the regular indexes.
            collect("words INDEXED BY $VISIBLE_INDEX", "level IN $JLPT_LEVELS AND $relevance")
            collect(
                "words",
                "(level IS NULL OR level NOT IN $JLPT_LEVELS) AND " +
                    "(in_review = 1 OR srs > 1 OR (srs > 0 AND kind IN ('grammar','name'))) AND $relevance"
            )
        } else {
            collect("words", "($VISIBLE_WHERE) AND $relevance")
        }
        rows.sortBy { it.first }
        val words = rows.map { it.second }
        return if (attachMeanings) attachReadingMeanings(db, words) else words.map(::withFallbackReadingMeanings)
    }

    /** Single reading/meaning pair built from the word row itself (no extra queries). */
    private fun withFallbackReadingMeanings(word: MichiWord): MichiWord = word.copy(
        readingMeanings = if (!word.reading.isNullOrBlank()) {
            listOf(
                WordReadingMeaning(
                    word.reading,
                    word.meaningEn.orEmpty().split(Regex("""\s*[;；]\s*"""))
                        .map(String::trim).filter(String::isNotBlank)
                )
            )
        } else emptyList()
    )

    @Volatile private var visibleIndexReady = false

    /** Small partial covering index holding every column the word list needs. */
    private fun ensureVisibleIndex(db: SQLiteDatabase) {
        visibleIndexReady = try {
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS $VISIBLE_INDEX ON words(" +
                    "level, sort_order, id, text, reading, kind, meaning_en, relevance, " +
                    "raw_review_level, reading_level, srs, review_timeout, in_review, review_count) " +
                    "WHERE level IN $JLPT_LEVELS"
            )
            true
        } catch (error: Throwable) {
            android.util.Log.w("WordRepository", "Could not create the visible-words index", error)
            false
        }
    }

    /**
     * Load all reading-specific meanings in batched queries. This keeps the visible-word
     * and search paths from issuing one SQL query per dictionary entry.
     */
    private fun hasReadingMeaningTables(db: SQLiteDatabase): Boolean =
        db.rawQuery(
            "SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name IN ('word_readings', 'word_meanings')",
            null
        ).use { cursor -> cursor.moveToFirst() && cursor.getInt(0) == 2 }

    private fun attachReadingMeanings(
        db: SQLiteDatabase,
        words: List<MichiWord>
    ): List<MichiWord> {
        if (words.isEmpty()) return words
        val normalizedTables = hasReadingMeaningTables(db)
        if (!normalizedTables) {
            return words.map { word ->
                word.copy(readingMeanings = if (!word.reading.isNullOrBlank()) {
                    listOf(WordReadingMeaning(
                        word.reading,
                        word.meaningEn.orEmpty().split(Regex("""\s*[;；]\s*"""))
                            .map(String::trim).filter(String::isNotBlank)
                    ))
                } else emptyList())
            }
        }
        val byId = HashMap<String, MutableList<WordReadingMeaning>>()
        words.map { it.id }.distinct().chunked(400).forEach { ids ->
            val placeholders = ids.joinToString(",") { "?" }
            val sql = """
                SELECT r.word_id, r.reading, m.meaning
                FROM word_readings AS r
                LEFT JOIN word_meanings AS m
                  ON m.word_id = r.word_id AND m.reading_order = r.sort_order
                WHERE r.word_id IN ($placeholders)
                ORDER BY r.word_id, r.sort_order, m.sort_order
            """.trimIndent()
            db.rawQuery(sql, ids.toTypedArray()).use { cursor ->
                var currentWordId: String? = null
                var currentReading: String? = null
                var currentMeanings = mutableListOf<String>()
                fun flushReading() {
                    val wordId = currentWordId ?: return
                    val reading = currentReading ?: return
                    byId.getOrPut(wordId) { mutableListOf() }
                        .add(WordReadingMeaning(reading, currentMeanings.toList()))
                }
                while (cursor.moveToNext()) {
                    val wordId = cursor.getString(0)
                    val reading = cursor.getString(1)
                    if (wordId != currentWordId || reading != currentReading) {
                        flushReading()
                        currentWordId = wordId
                        currentReading = reading
                        currentMeanings = mutableListOf()
                    }
                    if (!cursor.isNull(2)) {
                        cursor.getString(2)?.takeIf { it.isNotBlank() }?.americanSpelling()?.let(currentMeanings::add)
                    }
                }
                flushReading()
            }
        }
        return words.map { word ->
            word.copy(readingMeanings = byId[word.id].orEmpty().ifEmpty {
                if (!word.reading.isNullOrBlank()) {
                    listOf(
                        WordReadingMeaning(
                            word.reading,
                            word.meaningEn.orEmpty().split(Regex("""\s*[;；]\s*"""))
                                .map(String::trim).filter(String::isNotBlank)
                        )
                    )
                } else emptyList()
            })
        }
    }

    private fun refreshVisibleWordsAsync() {
        missingWordIds.clear()
        ioScope.launch {
            refreshMutex.withLock {
                val db = dbOrNull() ?: return@withLock
                while (true) {
                    val version = wordsVersion.get()
                    val refreshed = queryVisibleWords(db) + loadContextReviewWords().filter { it.inReview }
                    val published = synchronized(publishLock) {
                        // A word changed while the list was being read: read it again.
                        if (wordsVersion.get() != version) false else {
                            synchronized(wordCache) {
                                wordCache.clear()
                                refreshed.forEach { wordCache[it.id] = it }
                            }
                            _words.value = refreshed
                            true
                        }
                    }
                    if (published) break
                }
            }
        }
    }

    /**
     * Put one changed word into the in-memory list. Reloading the whole list (thousands of rows)
     * after each rating made the next cards slow; it is only needed when a word enters the list.
     */
    private fun publishWord(word: MichiWord) {
        val visible = if (word.isContextEntry) word.inReview else
            word.jlptLevel.let { it != null && it != JlptLevel.SP } || word.inReview || word.srs > 1 ||
                (word.srs > 0 && (word.kind == MichiWordKind.GRAMMAR || word.kind == MichiWordKind.NAME))
        synchronized(publishLock) {
            wordsVersion.incrementAndGet()
            missingWordIds.remove(word.id)
            synchronized(wordCache) { wordCache[word.id] = word }
            val current = _words.value
            val index = current.indexOfFirst { it.id == word.id }
            if (index >= 0) {
                _words.value = current.toMutableList().also { if (visible) it[index] = word else it.removeAt(index) }
            } else if (visible) {
                // In the list at once (a word brought back by "undo" must not be missing for a moment), then re-sorted.
                _words.value = current + word
                refreshVisibleWordsAsync()
            }
        }
    }

    /** Fast first-pass search that skips the large SP vocabulary collection. */
    fun searchJlptOnlyWords(query: String, kanaQuery: String, limitPerLevel: Int = 120): List<MichiWord> =
        searchWords(query, kanaQuery, limitPerLevel, listOf("N5", "N4", "N3", "N2", "N1"))

    /** Searches non-JLPT vocabulary/kanji entries only; call off the UI thread. */
    fun searchSpWords(query: String, kanaQuery: String, limitPerLevel: Int = 120): List<MichiWord> {
        val dictionary = searchWords(query, kanaQuery, limitPerLevel, listOf("SP"))
        val raw = query.trim()
        val kana = kanaQuery.trim()
        val katakana = kana.map { if (it.code in 0x3041..0x3096) (it.code + 0x60).toChar() else it }.joinToString("")
        // A word already saved from a sentence shows as it was saved, with its level.
        val saved = loadContextReviewWords().associateBy { it.text }
        val extra = DictionaryExtra.search(listOf(raw, kana, katakana), limitPerLevel)
            .map { saved[it.text] ?: extraEntry(it) }
        val taken = extra.mapTo(HashSet()) { it.text }
        val savedReadings = saved.values.mapTo(HashSet()) { it.reading }
        val others = saved.values.filter { w ->
            w.text !in taken && listOf(raw, kana, katakana).any { q -> q.isNotEmpty() &&
                (w.text.contains(q) || w.reading.orEmpty().contains(q) || w.meaningEn.orEmpty().contains(q, ignoreCase = true)) }
        }
        return (others + dictionary + extra.filterNot { it.id.startsWith(EXTRA_PREFIX) && it.reading in savedReadings && others.any { o -> o.reading == it.reading } })
            .distinctBy { it.id }.take(limitPerLevel)
    }

    private fun searchWords(
        query: String,
        kanaQuery: String,
        limitPerLevel: Int,
        levels: List<String>
    ): List<MichiWord> {
        val db = dbOrNull() ?: return emptyList()
        val raw = query.trim()
        if (raw.isEmpty()) return emptyList()
        val rawPattern = "%${raw.replace("%", "\\%").replace("_", "\\_")}%"
        val kana = kanaQuery.trim()
        val kanaPattern = if (kana.isNotEmpty()) "%${kana.replace("%", "\\%").replace("_", "\\_")}%" else rawPattern
        val katakana = kana.map { ch ->
            if (ch.code in 0x3041..0x3096) (ch.code + 0x60).toChar() else ch
        }.joinToString("")
        val katakanaPattern = if (katakana.isNotEmpty()) "%${katakana.replace("%", "\\%").replace("_", "\\_")}%" else rawPattern
        val normalizedTables = hasReadingMeaningTables(db)
        val searchFields = "(" +
            "text LIKE ? ESCAPE '\\' OR reading LIKE ? ESCAPE '\\' OR meaning_en LIKE ? ESCAPE '\\' OR " +
            "text LIKE ? ESCAPE '\\' OR reading LIKE ? ESCAPE '\\' OR " +
            "text LIKE ? ESCAPE '\\' OR reading LIKE ? ESCAPE '\\'" +
            (if (normalizedTables) {
                " OR EXISTS (SELECT 1 FROM word_readings wr WHERE wr.word_id = words.id AND " +
                    "(wr.reading LIKE ? ESCAPE '\\' OR wr.reading LIKE ? ESCAPE '\\' OR wr.reading LIKE ? ESCAPE '\\')) OR " +
                    "EXISTS (SELECT 1 FROM word_meanings wm WHERE wm.word_id = words.id AND wm.meaning LIKE ? ESCAPE '\\')"
            } else "") +
            ")"
        val result = ArrayList<MichiWord>()
        val safeLimit = limitPerLevel.coerceIn(1, 250)
        for (level in levels) {
            // SP dictionary entries often have no explicit level in the database. They are
            // regular vocab/kanji rows (not story annotations), so include those under SP.
            val levelCondition = if (level == "SP") {
                "(level = ? OR (level IS NULL AND kind IN ('vocab','kanji'))) AND "
            } else {
                "level = ? AND "
            }
            val where = levelCondition + searchFields + " AND " + relevanceWhere()
            val args = if (normalizedTables) {
                arrayOf(
                    level,
                    rawPattern, rawPattern, rawPattern,
                    kanaPattern, kanaPattern,
                    katakanaPattern, katakanaPattern,
                    rawPattern, kanaPattern, katakanaPattern,
                    rawPattern
                )
            } else {
                arrayOf(level, rawPattern, rawPattern, rawPattern,
                    kanaPattern, kanaPattern, katakanaPattern, katakanaPattern)
            }
            db.query(
                "words", WORD_COLUMNS.split(", ").toTypedArray(), where, args,
                null, null, "sort_order", (safeLimit + 1).toString()
            ).use { cursor ->
                var count = 0
                val cache0 = HashMap<String, Int>()
                while (cursor.moveToNext() && count < safeLimit) {
                    result.add(cursor.toMichiWord(cache0))
                    count++
                }
            }
        }
        val enriched = attachReadingMeanings(db, result)
        synchronized(wordCache) { enriched.forEach { wordCache[it.id] = it } }
        return enriched
    }

    @Volatile private var contextWordsCache: List<MichiWord>? = null

    private val contextWordsLock = Any()

    private fun loadContextReviewWords(): List<MichiWord> {
        contextWordsCache?.let { return it }
        // Read and saved one at a time: a list read before a word was saved must not replace the one that has it.
        return synchronized(contextWordsLock) { contextWordsCache ?: readContextReviewWords() }
    }

    private fun readContextReviewWords(): List<MichiWord> {
        // Entries saved by earlier versions may hold the form of the sentence they came from: corrected as they are
        // read, their progress untouched. (Not kept until the dictionary is open, which the correction needs.)
        val parsed = parseContextReviewWords()
        val taken = parsed.mapTo(HashSet()) { it.text }
        // One saved under the other spelling of a word takes the kept one, unless that is saved too.
        val words = parsed.map { word ->
            val kept = DictionaryExtra[word.text]?.keptAs
            inDictionaryForm(if (kept != null && taken.add(kept)) word.copy(text = kept) else word)
        }
        if (dbOrNull() != null) contextWordsCache = words
        return words
    }

    private fun inDictionaryForm(word: MichiWord): MichiWord {
        val (reading, meaning) = dictionaryForm(word.text, word.reading, word.meaningEn)
        if (reading == word.reading && meaning == word.meaningEn) return word
        return word.copy(reading = reading, meaningEn = meaning, readingMeanings = readingGroups(reading, meaning))
    }

    private fun readingGroups(reading: String?, meaning: String?): List<WordReadingMeaning> =
        if (reading.isNullOrBlank()) emptyList()
        else listOf(WordReadingMeaning(reading, meaning.orEmpty().split(Regex("""\s*[;；]\s*""")).filter { it.isNotBlank() }))

    /** The word's own reading and meaning, where those given are the ones of a conjugated form in a sentence. */
    private fun dictionaryForm(text: String, reading: String?, meaning: String?): Pair<String?, String?> {
        DictionaryExtra[text]?.let { own ->
            return if (DictionaryExtra.isInflected(own, reading, meaning)) own.reading to own.meaning else reading to meaning
        }
        val entry = getElementsByText(listOf(text))[text] ?: return reading to meaning
        val known = entry.readingMeanings.map { it.reading } + listOfNotNull(entry.reading)
        return if (reading.isNullOrBlank() || entry.reading == null || known.any { reading in it.split(" / ", "、") })
            reading to meaning else entry.reading to entry.meaningEn
    }

    private val keptRows = java.util.concurrent.ConcurrentHashMap<String, String>()   // other spelling -> dictionary id ("" = none)

    /**
     * The entry that stands for a sentence's word [headword] which has no dictionary entry of its own there: the one
     * already saved under it, or, for another spelling of a word, the version kept. Null when the sentence's own applies.
     */
    fun keptVersion(headword: String?): MichiWord? {
        if (headword.isNullOrBlank()) return null
        val own = DictionaryExtra[headword]
        val kept = own?.keptAs ?: headword
        val saved = loadContextReviewWords()
        (saved.firstOrNull { it.text == kept } ?: saved.firstOrNull { it.text == headword })?.let { return it }
        if (own?.keptAs == null) return null
        val id = keptRows.getOrPut(headword) {
            val rows = queryWords("text = ? AND kind IN ('vocab','kanji')", arrayOf(kept), "sort_order")
            (rows.firstOrNull { it.reading == own.reading } ?: rows.firstOrNull())?.id.orEmpty()
        }
        return if (id.isNotEmpty()) getWordById(id) else DictionaryExtra[kept]?.let(::extraEntry)
    }

    private fun extraEntry(word: DictionaryExtra.Word) = MichiWord(
        id = EXTRA_PREFIX + word.text, text = word.text, reading = word.reading, kind = MichiWordKind.VOCAB,
        jlptLevel = JlptLevel.SP, meaningEn = word.meaning, rawReviewLevel = VocabularyLevel.UNLEARNED,
        readingLevel = VocabularyLevel.UNLEARNED, srs = 0, reviewTimeout = null, inReview = false, reviewCount = 0,
        readingMeanings = readingGroups(word.reading, word.meaning), isContextEntry = true
    )

    private fun parseContextReviewWords(): List<MichiWord> {
        val array = runCatching {
            JSONArray(contextReviewPrefs.getString("entries", "[]") ?: "[]")
        }.getOrDefault(JSONArray())
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val id = item.optString("id").takeIf { it.isNotBlank() } ?: continue
                val text = item.optString("text").takeIf { it.isNotBlank() } ?: continue
                val reading = item.optString("reading").takeIf { it.isNotBlank() && it != "null" }
                val meaning = item.optString("meaning_en").takeIf { it.isNotBlank() && it != "null" }
                val srs = item.optInt("srs", 1).coerceIn(0, MAX_SRS)
                val inReview = item.optBoolean("in_review", true)
                add(
                    MichiWord(
                        id = id,
                        text = text,
                        reading = reading,
                        kind = MichiWordKind.VOCAB,
                        jlptLevel = JlptLevel.SP,
                        meaningEn = meaning,
                        rawReviewLevel = runCatching {
                            VocabularyLevel.valueOf(item.optString("raw_review_level", "BEGINNER"))
                        }.getOrDefault(VocabularyLevel.BEGINNER),
                        readingLevel = runCatching {
                            VocabularyLevel.valueOf(item.optString("reading_level", "UNLEARNED"))
                        }.getOrDefault(VocabularyLevel.UNLEARNED),
                        srs = srs,
                        reviewTimeout = if (item.isNull("review_timeout")) null else item.optLong("review_timeout"),
                        inReview = inReview,
                        reviewCount = item.optInt("review_count", 0).coerceAtLeast(0),
                        readingMeanings = if (reading != null) {
                            listOf(WordReadingMeaning(reading, meaning.orEmpty().split(Regex("""\s*[;；]\s*""")).filter { it.isNotBlank() }))
                        } else emptyList(),
                        isContextEntry = true
                    )
                )
            }
        }
    }

    private fun saveContextReviewWord(word: MichiWord) {
        synchronized(contextWordsLock) { writeContextReviewWord(word) }
        publishWord(word)
        reviewVersion.intValue++
    }

    private fun writeContextReviewWord(word: MichiWord) {
        val current = loadContextReviewWords().associateBy { it.id }.toMutableMap()
        current[word.id] = word
        val array = JSONArray()
        current.values.forEach { item ->
            array.put(JSONObject().apply {
                put("id", item.id)
                put("text", item.text)
                put("reading", item.reading)
                put("meaning_en", item.meaningEn)
                put("raw_review_level", item.rawReviewLevel.name)
                put("reading_level", item.readingLevel.name)
                put("srs", item.srs)
                if (item.reviewTimeout == null) put("review_timeout", JSONObject.NULL) else put("review_timeout", item.reviewTimeout)
                put("in_review", item.inReview)
                put("review_count", item.reviewCount)
            })
        }
        contextReviewPrefs.edit().putString("entries", array.toString()).apply()
        contextWordsCache = null
    }

    /** Add a contextual story entry to the same SRS queue used by regular words. */
    fun addContextEntryToReview(id: String?, text: String?, reading: String?, meaningEn: String?): Boolean {
        val sourceId = id?.takeIf { it.isNotBlank() } ?: return false
        val headword = text?.takeIf { it.isNotBlank() } ?: return false
        val (ownReading, ownMeaning) = dictionaryForm(headword, reading, meaningEn)
        val ctxId = if (sourceId.startsWith("sw_")) sourceId else "sw_$sourceId"
        val existing = loadContextReviewWords().firstOrNull { it.id == ctxId }
        if (existing != null) {
            if (existing.inReview) return true
            val reactivated = existing.copy(
                rawReviewLevel = vocabularyLevelForSrs(existing.srs.coerceAtLeast(1)),
                srs = existing.srs.coerceAtLeast(1),
                inReview = true,
                reviewTimeout = immediatelyDue()
            )
            saveContextReviewWord(reactivated)
            return true
        }
        val now = immediatelyDue()   // also when reviews come once an hour or once a day
        saveContextReviewWord(
            MichiWord(
                id = ctxId,
                text = headword,
                reading = ownReading,
                kind = MichiWordKind.VOCAB,
                jlptLevel = JlptLevel.SP,
                meaningEn = ownMeaning,
                rawReviewLevel = VocabularyLevel.BEGINNER,
                readingLevel = VocabularyLevel.UNLEARNED,
                srs = 1,
                reviewTimeout = now,
                inReview = true,
                reviewCount = 0,
                readingMeanings = readingGroups(ownReading, ownMeaning),
                isContextEntry = true
            )
        )
        return true
    }

    fun toggleContextEntryReview(id: String?, text: String?, reading: String?, meaningEn: String?): Boolean? {
        val sourceId = id?.takeIf { it.isNotBlank() } ?: return null
        val ctxId = if (sourceId.startsWith("sw_")) sourceId else "sw_$sourceId"
        val existing = loadContextReviewWords().firstOrNull { it.id == ctxId }
        if (existing != null) {
            val nowInReview = !existing.inReview
            val updated = if (nowInReview) {
                existing.copy(
                    rawReviewLevel = vocabularyLevelForSrs(existing.srs.coerceAtLeast(1)),
                    srs = existing.srs.coerceAtLeast(1),
                    inReview = true,
                    reviewTimeout = existing.reviewTimeout ?: immediatelyDue()
                )
            } else {
                existing.copy(inReview = false)
            }
            saveContextReviewWord(updated)
            refreshReviewClock()
            return nowInReview
        }
        val added = addContextEntryToReview(sourceId, text, reading, meaningEn)
        return if (added) true else null
    }

    /** True when the entry is in review, whether it is a dictionary entry or one saved from a sentence. */
    fun isEntryInReview(entryId: String?, proposalId: String? = null, headword: String? = null): Boolean =
        keptVersion(headword.takeIf { entryId.isNullOrBlank() || getWordById(entryId) == null })
            ?.let { it.inReview || it.rawReviewLevel == VocabularyLevel.GHOSTED } == true ||
        (!entryId.isNullOrBlank() && (getWordById(entryId)?.let { it.inReview || it.rawReviewLevel == VocabularyLevel.GHOSTED } == true ||
            isContextEntryInReview(entryId))) ||
            (!proposalId.isNullOrBlank() && isContextEntryInReview(proposalId))

    /** Levels that get the green/blue highlight; non-JLPT words ("SP") only when the setting allows them. */
    fun highlightLevels(): Set<String> {
        val onlyJlpt = reviewSettingsPrefs.getBoolean("highlight_jlpt_only", false)
        return if (onlyJlpt) setOf("N5", "N4", "N3", "N2", "N1") else setOf("N5", "N4", "N3", "N2", "N1", "SP")
    }

    fun isContextEntryInReview(id: String?): Boolean {
        if (id.isNullOrBlank()) return false
        val ctxId = if (id.startsWith("sw_")) id else "sw_$id"
        return loadContextReviewWords().any { it.id == ctxId && it.inReview }
    }

    /** JLPT entries by their exact text (a kanji entry before a vocabulary one, the easiest level first), all read at once. */
    fun getElementsByText(texts: Collection<String>): Map<String, MichiWord> {
        val db = dbOrNull() ?: return emptyMap()
        val found = LinkedHashMap<String, MichiWord>()
        texts.distinct().chunked(400).forEach { part ->
            db.query(
                "words", WORD_COLUMNS.split(", ").toTypedArray(),
                "text IN (${part.joinToString(",") { "?" }}) AND kind IN ('kanji','vocab') AND level IN ('N5','N4','N3','N2','N1')",
                part.toTypedArray(), null, null, "(kind = 'kanji') DESC, level DESC"
            ).use { cursor -> while (cursor.moveToNext()) cursor.toMichiWord().let { found.putIfAbsent(it.text, it) } }
        }
        return attachReadingMeanings(db, found.values.toList()).associateBy { it.text }
    }

    fun getWordById(wordId: String): MichiWord? {
        synchronized(wordCache) { wordCache[wordId]?.let { return it } }
        if (wordId in missingWordIds) return null
        loadContextReviewWords().firstOrNull { it.id == wordId }?.let { return it }
        if (wordId.startsWith(EXTRA_PREFIX)) return DictionaryExtra[wordId.removePrefix(EXTRA_PREFIX)]?.let(::extraEntry)
        val db = dbOrNull() ?: return null
        val rawWord = db.query(
            "words", WORD_COLUMNS.split(", ").toTypedArray(), "id = ? AND ${relevanceWhere()}", arrayOf(wordId),
            null, null, null, "1"
        ).use { cursor -> if (cursor.moveToFirst()) cursor.toMichiWord() else null }
        val word = rawWord?.let { attachReadingMeanings(db, listOf(it)).first() }
        if (word != null) synchronized(wordCache) { wordCache[wordId] = word }
        else missingWordIds.add(wordId)
        return word
    }

    /** [columns] memoizes column lookups; pass one map per cursor when reading many rows. */
    private fun Cursor.toMichiWord(columns: HashMap<String, Int> = HashMap()): MichiWord {
        fun col(name: String): Int = columns.getOrPut(name) { getColumnIndexOrThrow(name) }
        fun nullableString(column: String): String? {
            val index = col(column)
            return if (isNull(index)) null else getString(index)
        }
        fun nullableLong(column: String): Long? {
            val index = col(column)
            return if (isNull(index)) null else getLong(index)
        }

        val srs = getInt(getColumnIndexOrThrow("srs")).coerceIn(0, MAX_SRS)
        val rawLevel = nullableString("raw_review_level") ?: "UNLEARNED"
        val rawKind = getString(getColumnIndexOrThrow("kind"))
        val rawJlptLevel = nullableString("level")
        return MichiWord(
            id = getString(col("id")),
            text = getString(col("text")),
            reading = nullableString("reading"),
            kind = when (rawKind) {
                "vocab" -> MichiWordKind.VOCAB
                "kanji" -> MichiWordKind.KANJI
                "grammar" -> MichiWordKind.GRAMMAR
                "name" -> MichiWordKind.NAME
                else -> MichiWordKind.VOCAB
            },
            jlptLevel = when (rawJlptLevel?.uppercase()) {
                "N5" -> JlptLevel.N5
                "N4" -> JlptLevel.N4
                "N3" -> JlptLevel.N3
                "N2" -> JlptLevel.N2
                "N1" -> JlptLevel.N1
                "SP", "VOCABULARY" -> JlptLevel.SP
                else -> if (rawKind == "vocab" || rawKind == "kanji") JlptLevel.SP else null
            },
            meaningEn = nullableString("meaning_en")?.americanSpelling(),
            rawReviewLevel = parseVocabularyLevel(rawLevel),
            readingLevel = parseVocabularyLevel(nullableString("reading_level") ?: "UNLEARNED"),
            srs = srs,
            reviewTimeout = nullableLong("review_timeout"),
            inReview = getInt(col("in_review")) != 0,
            reviewCount = getInt(col("review_count"))
        )
    }

    private fun parseVocabularyLevel(value: String): VocabularyLevel = when (value) {
        "UNLEARNED" -> VocabularyLevel.UNLEARNED
        "BEGINNER" -> VocabularyLevel.BEGINNER
        "ADVANCED", "ADEPT", "SEASONED" -> VocabularyLevel.ADVANCED
        "EXPERT" -> VocabularyLevel.EXPERT
        "MASTER" -> VocabularyLevel.MASTER
        "GHOSTED" -> VocabularyLevel.GHOSTED
        else -> VocabularyLevel.UNLEARNED
    }

    private fun vocabularyLevelForSrs(srs: Int): VocabularyLevel = when (srs) {
        in 1..5 -> VocabularyLevel.BEGINNER
        in 6..8 -> VocabularyLevel.ADVANCED
        in 9..11 -> VocabularyLevel.EXPERT
        12 -> VocabularyLevel.MASTER
        else -> VocabularyLevel.UNLEARNED
    }

    private fun loadReviewDurations(): Map<Int, Long> {
        val json = context.assets.open(REVIEW_LEVELS_ASSET_FILE).bufferedReader().use { it.readText() }
        val levels = JSONObject(json).getJSONArray("levels")
        val durations = mutableMapOf<Int, Long>()
        for (i in 0 until levels.length()) {
            val item = levels.getJSONObject(i)
            val srs = item.getInt("srs")
            val minutes = item.getLong("duration_minutes")
            require(srs in MIN_SRS..MAX_SRS) { "Invalid SRS level: $srs" }
            durations[srs] = minutes
        }
        for (srs in MIN_SRS..MAX_SRS) require(srs in durations) { "Missing review timing for SRS: $srs" }
        return durations
    }

    private fun calculateReviewTimeout(srs: Int, baseTime: Long = getReviewClockNow()): Long? {
        if (srs == 0) return null
        if (srs == MAX_SRS) return -1L
        val duration = reviewDurationsMinutes[srs] ?: error("No review timing configured for SRS: $srs")
        if (duration < 0L) return -1L
        // Spread reviews: each interval is randomly stretched or shortened by up to the
        // configured percentage, so words learned together do not stay clumped forever.
        val fuzz = getReviewFuzzPercent() / 100.0
        val factor = if (fuzz > 0.0) 1.0 + kotlin.random.Random.nextDouble(-fuzz, fuzz) else 1.0
        return baseTime + (TimeUnit.MINUTES.toMillis(duration) * factor).toLong()
    }

    /** Random spread applied to every new review interval, in percent (0 = exact intervals). */
    fun getReviewFuzzPercent(): Int =
        reviewSettingsPrefs.getInt(PREF_REVIEW_FUZZ_PERCENT, 10).coerceIn(0, MAX_REVIEW_FUZZ_PERCENT)

    fun setReviewFuzzPercent(percent: Int) {
        reviewSettingsPrefs.edit().putInt(PREF_REVIEW_FUZZ_PERCENT, percent.coerceIn(0, MAX_REVIEW_FUZZ_PERCENT)).apply()
    }

    /** How often newly due reviews are released: instantly, once per hour, or once per day. */
    fun getReviewRelease(): ReviewRelease =
        ReviewRelease.entries.firstOrNull { it.name == reviewSettingsPrefs.getString(PREF_REVIEW_RELEASE, null) }
            ?: ReviewRelease.INSTANT

    fun setReviewRelease(release: ReviewRelease) {
        reviewSettingsPrefs.edit().putString(PREF_REVIEW_RELEASE, release.name).apply()
        refreshReviewClock()
    }

    /**
     * The latest timeout that counts as due at logical time [at]. Instant release uses [at]
     * itself; hourly and daily release round down to the start of the current hour or day,
     * so reviews arrive in batches instead of one by one.
     */
    private fun releaseCutoff(at: Long, release: ReviewRelease = getReviewRelease()): Long {
        if (release == ReviewRelease.INSTANT) return at
        // The review clock is behind the one on the wall by the time spent at the review limit: midnight is the wall's.
        val behind = reviewClockPrefs.getLong(PREF_REVIEW_CLOCK_OFFSET_MS, 0L)
        return ReviewClock.batchStart(at + behind, release) - behind
    }

    /** Timeout for entries that must be reviewable right away, whatever the release mode. */
    private fun immediatelyDue(reviewNow: Long = getReviewClockNow()): Long = releaseCutoff(reviewNow)

    /** Delay for a level; a level below 1 (a word just reset to 0) counts as level 1 instead of crashing. */
    fun getReviewDelayMinutes(srs: Int): Long =
        reviewDurationsMinutes[srs.coerceIn(1, MAX_SRS)] ?: error("No review timing configured for SRS: $srs")

    /** Short wait of a level, for the level picker. */
    fun delayText(srs: Int): String {
        val m = TimeUnit.MILLISECONDS.toMinutes(getReviewDelayMillis(srs) ?: return "")
        return when {
            m < 0 -> ""
            m < 60 -> "$m min"
            m < 1440 -> "${m / 60} h"
            else -> "${m / 1440} d"
        }
    }

    fun getReviewDelayMillis(srs: Int): Long? {
        if (srs == MAX_SRS) return null
        return reviewDurationsMinutes[srs]?.let { TimeUnit.MINUTES.toMillis(it) }
    }

    private fun categorySql(category: LearnCategory): String = when (category) {
        LearnCategory.VOCAB -> "kind IN ('vocab','kanji')"
        LearnCategory.NAME -> "kind = 'name'"
    }

    /** Returns how many were added: fewer than [amount] when no more are left. */
    fun addNewWords(category: LearnCategory, amount: Int): Int {
        if (amount <= 0) return 0
        val db = dbOrNull() ?: return 0
        // Bulk Learn should only draw from the curated JLPT vocabulary pool. SP entries are
        // intentionally added from story dictionary cards, one encountered word at a time.
        val categoryWhere = categorySql(category) +
            (if (category == LearnCategory.VOCAB) " AND level IN ('N5','N4','N3','N2','N1')" else "") +
            " AND ${relevanceWhere()}"
        val selected = ArrayList<String>()
        db.query(
            // Only words at level 0. Those taken out of the reviews with a level, and ghosted ones, stay out: the user chose so.
            "words", arrayOf("id"), "$categoryWhere AND in_review = 0 AND srs = 0 AND raw_review_level != 'GHOSTED'",
            null, null, null,
            // Easiest level first: the sort order alone interleaves the levels (N4 words sit among N5 ones),
            // which used to hand out N4 words while N5 ones were still left.
            "CASE level WHEN 'N5' THEN 1 WHEN 'N4' THEN 2 WHEN 'N3' THEN 3 WHEN 'N2' THEN 4 ELSE 5 END, sort_order",
            amount.toString()
        ).use { c -> while (c.moveToNext()) selected.add(c.getString(0)) }
        if (selected.isEmpty()) return 0
        val now = immediatelyDue()
        db.beginTransaction()
        try {
            val values = ContentValues().apply {
                put("raw_review_level", "BEGINNER")
                put("srs", 1)
                put("in_review", 1)
                put("review_timeout", now)
                put("review_count", 0)
            }
            selected.forEach { id -> db.update("words", values, "id = ?", arrayOf(id)) }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        refreshReviewClock()
        refreshVisibleWordsAsync()
        return selected.size
    }

    /** For the writing practice limited to studied words. Call off the UI thread. */
    fun studiedWords(): StudiedWords {
        val sets = List(6) { HashSet<String>() }
        fun note(text: String, reading: String?, inReview: Boolean, ghosted: Boolean) {
            sets[0].add(text)
            reading?.let { sets[1].add(it) }
            if (inReview) { sets[2].add(text); reading?.let { sets[3].add(it) } }
            else if (ghosted) { sets[4].add(text); reading?.let { sets[5].add(it) } }
        }
        dbOrNull()?.query("words", arrayOf("text", "reading", "in_review", "raw_review_level"),
            "kind IN ('vocab','kanji')", null, null, null, null)?.use { c ->
            while (c.moveToNext()) note(c.getString(0), if (c.isNull(1)) null else c.getString(1),
                c.getInt(2) != 0, c.getString(3) == VocabularyLevel.GHOSTED.name)
        }
        loadContextReviewWords().forEach { note(it.text, it.reading, it.inReview, it.rawReviewLevel == VocabularyLevel.GHOSTED) }
        return StudiedWords(sets[0], sets[1], sets[2], sets[3], sets[4], sets[5])
    }

    /** Toggle review-list membership and return the persisted target state, or null if unavailable. */
    fun toggleReview(wordId: String): Boolean? {
        val word = getWordById(wordId) ?: return null
        val reviewNow = immediatelyDue()
        val updated = when {
            // Unselecting a card never reviewed forgets it (SRS 0). Once answered, even with Again, it keeps its level.
            word.inReview && word.srs <= 1 && word.reviewCount == 0 && !Stats.isLearned(word.id) -> word.copy(
                rawReviewLevel = vocabularyLevelForSrs(0), srs = 0, inReview = false,
                reviewTimeout = null, reviewCount = 0
            )
            // Removal must work for mastered entries too.
            word.inReview -> word.copy(inReview = false)
            // Adding a ghosted word brings it back: left ghosted, it would never come up.
            word.rawReviewLevel == VocabularyLevel.GHOSTED && word.srs > 0 -> word.copy(
                rawReviewLevel = vocabularyLevelForSrs(word.srs), inReview = word.srs < MAX_SRS,
                reviewTimeout = if (word.srs < MAX_SRS) reviewNow else null
            )
            word.srs == 0 -> word.copy(
                rawReviewLevel = VocabularyLevel.BEGINNER,
                srs = 1,
                inReview = true,
                reviewTimeout = reviewNow,
                reviewCount = 0
            )
            else -> word.copy(inReview = true, reviewTimeout = word.reviewTimeout ?: reviewNow)
        }
        saveWordState(updated)
        return updated.inReview
    }

    fun applyReviewAction(
        wordId: String,
        rating: ReviewRating,
        regressSrs: Boolean = true,
        originalSrs: Int? = null,
        afterAgain: Boolean = false
    ): MichiWord? {
        val word = getWordById(wordId) ?: return null
        val reviewNow = getReviewClockNow()
        val updated = when (rating) {
            ReviewRating.AGAIN -> {
                runCatching { KanjiLookalikeRepository.noteReviewMiss(context, word.text) }
                val next = if (regressSrs) ((originalSrs ?: word.srs) - AGAIN_PENALTY).coerceAtLeast(MIN_SRS)
                           else word.srs.coerceIn(MIN_SRS, MAX_SRS - 1)
                // Keep a failed card due even with hourly/daily release.
                word.copy(rawReviewLevel = vocabularyLevelForSrs(next), srs = next,
                    reviewTimeout = immediatelyDue(reviewNow), inReview = true)
            }
            // After an Again in the same session the card is rated relative to its level
            // before the session: Hard keeps the full penalty, Good recovers one level, Easy
            // recovers both.
            ReviewRating.HARD -> {
                val next = if (afterAgain) ((originalSrs ?: word.srs) - AGAIN_PENALTY).coerceAtLeast(MIN_SRS) else word.srs
                word.copy(rawReviewLevel = vocabularyLevelForSrs(next), srs = next,
                    reviewTimeout = if (next == MAX_SRS) -1L else calculateReviewTimeout(next, reviewNow),
                    inReview = true, reviewCount = word.reviewCount + 1)
            }
            ReviewRating.GOOD -> {
                val next = if (afterAgain) ((originalSrs ?: word.srs) - AGAIN_PENALTY + 1).coerceAtLeast(MIN_SRS)
                           else (word.srs + 1).coerceAtMost(MAX_SRS)
                word.copy(rawReviewLevel = vocabularyLevelForSrs(next), srs = next,
                    reviewTimeout = if (next == MAX_SRS) -1L else calculateReviewTimeout(next, reviewNow), inReview = true,
                    reviewCount = word.reviewCount + 1)
            }
            ReviewRating.EASY -> {
                val next = if (afterAgain) (originalSrs ?: word.srs).coerceIn(MIN_SRS, MAX_SRS)
                           else (word.srs + 2).coerceAtMost(MAX_SRS)
                word.copy(rawReviewLevel = vocabularyLevelForSrs(next), srs = next,
                    reviewTimeout = if (next == MAX_SRS) -1L else calculateReviewTimeout(next, reviewNow), inReview = true,
                    reviewCount = word.reviewCount + 1)
            }
        }
        saveWordState(updated)
        lastCounted = Stats.reviewed(word.id)
        return updated
    }

    private var lastCounted: Stats.Answer? = null

    /** Everything an answer changes besides the word itself: the statistics, the lists of failed words, the widget's order, the look-alike lists. */
    class AnswerUndo internal constructor(internal val texts: List<Triple<String, String, String?>>, internal val numbers: List<Triple<String, String, Int?>>) {
        internal var counted: Stats.Answer? = null
    }

    /** Taken just before an answer; [answerGiven] completes it just after. */
    fun beforeAnswer(word: MichiWord): AnswerUndo {
        fun prefs(name: String) = context.getSharedPreferences(name, Context.MODE_PRIVATE)
        return AnswerUndo(
            listOf("michi_cram_priority" to "ordered_ids", "michi_cram_priority" to "failed_ids", "michi_review_session" to "last_failed_ids_ordered",
                "michi_widget" to "queue_failed", "michi_widget" to "queue_shown").map { (file, key) -> Triple(file, key, prefs(file).getString(key, null)) },
            KanjiLookalikeRepository.stateKeys(word.text).map { key ->
                prefs(KanjiLookalikeRepository.PREFS).let { Triple(KanjiLookalikeRepository.PREFS, key, if (it.contains(key)) it.getInt(key, 0) else null) } }
        )
    }

    fun answerGiven(undo: AnswerUndo) { undo.counted = lastCounted; lastCounted = null }

    fun takeBackAnswer(undo: AnswerUndo) {
        fun edit(name: String, change: android.content.SharedPreferences.Editor.() -> Unit) =
            context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().apply(change).apply()
        undo.texts.forEach { (file, key, value) -> edit(file) { if (value == null) remove(key) else putString(key, value) } }
        undo.numbers.forEach { (file, key, value) -> edit(file) { if (value == null) remove(key) else putInt(key, value) } }
        setLastReviewFailedIds(getLastReviewFailedIds())   // the older copy of that list follows
        undo.counted?.let(Stats::takeBack)
    }

    fun setSrs(wordId: String, srs: Int) {
        val clamped = srs.coerceIn(0, MAX_SRS)
        val word = getWordById(wordId) ?: return
        // From nothing to SRS 1 by hand: into the reviews right away, like adding the word.
        val startsNow = word.srs == 0 && clamped == 1
        saveWordState(word.copy(
            rawReviewLevel = vocabularyLevelForSrs(clamped),
            srs = clamped,
            reviewTimeout = if (startsNow) immediatelyDue() else calculateReviewTimeout(clamped),
            inReview = clamped > 0
        ))
        if (startsNow) refreshReviewClock()   // the review count shows it at once
    }

    /** Toggle ghost status while preserving the numeric SRS level. */
    fun toggleGhosted(wordId: String): Boolean? {
        val word = getWordById(wordId) ?: return null
        val ghosted = word.rawReviewLevel != VocabularyLevel.GHOSTED
        val updated = if (ghosted) {
            word.copy(rawReviewLevel = VocabularyLevel.GHOSTED, inReview = false, reviewTimeout = null)
        } else {
            word.copy(
                rawReviewLevel = vocabularyLevelForSrs(word.srs),
                inReview = word.srs > 0 && word.srs < MAX_SRS,
                reviewTimeout = if (word.srs > 0 && word.srs < MAX_SRS) immediatelyDue() else null
            )
        }
        saveWordState(updated)
        return ghosted
    }

    fun markAsMastered(wordId: String) = setSrs(wordId, MAX_SRS)

    fun removeUnreviewedFromReview(wordIds: Set<String>) {
        if (wordIds.isEmpty()) return
        val db = dbOrNull() ?: return
        db.beginTransaction()
        try {
            wordIds.forEach { id ->
                val word = getWordById(id) ?: return@forEach
                // One answered only with Again has been reviewed: it keeps its place, as in the word lists.
                if (word.inReview && word.reviewCount == 0 && word.srs == 1 && !Stats.isLearned(word.id)) {
                    if (word.isContextEntry || word.id.startsWith("sw_")) {
                        saveContextReviewWord(word.copy(
                            rawReviewLevel = VocabularyLevel.UNLEARNED,
                            readingLevel = VocabularyLevel.UNLEARNED,
                            srs = 0, reviewTimeout = null, inReview = false, reviewCount = 0
                        ))
                        return@forEach
                    }
                    val values = ContentValues().apply {
                        put("raw_review_level", "UNLEARNED")
                        put("reading_level", "UNLEARNED")
                        put("srs", 0)
                        putNull("review_timeout")
                        put("in_review", 0)
                        put("review_count", 0)
                    }
                    db.update("words", values, "id = ?", arrayOf(id))
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        refreshReviewClock()
        refreshVisibleWordsAsync()
    }

    /** Grows whenever a word enters or leaves the reviews, or changes level: screens that colour words by it read it to redraw. */
    val reviewVersion = androidx.compose.runtime.mutableIntStateOf(0)

    /** When each word was mastered or ghosted (since 1.4), to look back over the oldest first. */
    private val archiveDates by lazy { context.getSharedPreferences("michi_archive_dates", Context.MODE_PRIVATE) }

    private fun noteArchived(word: MichiWord) {
        val state = when { word.rawReviewLevel == VocabularyLevel.GHOSTED -> "g"; word.srs == MAX_SRS -> "m"; else -> null }
        val old = archiveDates.getString(word.id, null)
        if (state == null) { if (old != null) archiveDates.edit().remove(word.id).apply() }
        else if (old?.startsWith(state) != true) archiveDates.edit().putString(word.id, state + System.currentTimeMillis()).apply()
    }

    /** When [wordId] was mastered or ghosted; 0 when it was before this was noted. */
    fun archivedAt(wordId: String): Long = archiveDates.getString(wordId, null)?.drop(1)?.toLongOrNull() ?: 0L

    /** Puts a word back exactly as it was (undoing a change made to it). */
    fun restoreWordState(word: MichiWord) = saveWordState(word)

    private fun saveWordState(word: MichiWord) {
        try { storeWordState(word) } finally { reviewVersion.intValue++ }
    }

    private fun storeWordState(word: MichiWord) {
        if (word.isContextEntry || word.id.startsWith("sw_")) {
            saveContextReviewWord(word.copy(isContextEntry = true))
            refreshReviewClock()
            return
        }
        val db = dbOrNull() ?: return
        val values = ContentValues().apply {
            put("raw_review_level", word.rawReviewLevel.name)
            put("reading_level", word.readingLevel.name)
            put("srs", word.srs)
            if (word.reviewTimeout == null) putNull("review_timeout") else put("review_timeout", word.reviewTimeout)
            put("in_review", if (word.inReview) 1 else 0)
            put("review_count", word.reviewCount)
        }
        db.update("words", values, "id = ?", arrayOf(word.id))
        noteArchived(word)
        publishWord(word)
        refreshReviewClock()
    }

    /**
     * Returns the logical review time. When the due queue reaches its configured cap,
     * this clock stops at the exact timeout of the entry that filled the queue.
     * While the queue is below the cap, elapsed wall time advances the logical clock.
     *
     * The frozen logical timestamp and accumulated offset are persisted, so the pause
     * survives process death and device restarts.
     */
    fun getReviewClockNow(wallNow: Long = System.currentTimeMillis()): Long =
        synchronized(reviewClockLock) {
            val limit = reviewSettingsPrefs.getInt("review_limit", 50).coerceAtLeast(1)
            val frozenAt = reviewClockPrefs.getLong(PREF_REVIEW_CLOCK_FROZEN_AT, -1L)
            val offset = reviewClockPrefs.getLong(PREF_REVIEW_CLOCK_OFFSET_MS, 0L)
            val db = dbOrNull() ?: return@synchronized if (frozenAt >= 0L) frozenAt else wallNow - offset
            val release = getReviewRelease()
            fun cut(at: Long): Long = releaseCutoff(at, release)

            fun contextDueTimeouts(at: Long): List<Long> =
                loadContextReviewWords().filter { word ->
                    word.inReview && word.rawReviewLevel != VocabularyLevel.GHOSTED &&
                        word.srs in 1 until MAX_SRS &&
                        word.reviewTimeout?.let { it >= 0L && it <= cut(at) } == true
                }.mapNotNull { it.reviewTimeout }

            fun dueCount(at: Long): Int {
                val regularCount = db.rawQuery(
                    "SELECT COUNT(*) FROM words WHERE in_review = 1 AND raw_review_level != 'GHOSTED' AND srs > 0 AND srs < ? " +
                        "AND review_timeout IS NOT NULL AND review_timeout >= 0 AND review_timeout <= ? AND ${relevanceWhere()}",
                    arrayOf(MAX_SRS.toString(), cut(at).toString())
                ).use { cursor -> if (cursor.moveToFirst()) cursor.getInt(0) else 0 }
                return regularCount + contextDueTimeouts(at).size
            }

            fun boundary(at: Long): Long? {
                val regularTimeouts = mutableListOf<Long>()
                db.rawQuery(
                    "SELECT review_timeout FROM words WHERE in_review = 1 AND raw_review_level != 'GHOSTED' AND srs > 0 AND srs < ? " +
                        "AND review_timeout IS NOT NULL AND review_timeout >= 0 AND review_timeout <= ? AND ${relevanceWhere()} " +
                        "ORDER BY review_timeout, sort_order, id LIMIT ?",
                    arrayOf(MAX_SRS.toString(), cut(at).toString(), limit.toString())
                ).use { cursor -> while (cursor.moveToNext()) regularTimeouts += cursor.getLong(0) }
                return (regularTimeouts + contextDueTimeouts(at)).sorted().getOrNull(limit - 1)
            }

            if (frozenAt >= 0L) {
                val count = dueCount(frozenAt)
                if (count < limit) {
                    // Resume from the frozen logical instant; do not repay paused time.
                    reviewClockPrefs.edit()
                        .putLong(PREF_REVIEW_CLOCK_OFFSET_MS, (wallNow - frozenAt).coerceAtLeast(0L))
                        .remove(PREF_REVIEW_CLOCK_FROZEN_AT)
                        .apply()
                    return@synchronized frozenAt
                }
                // With batched release the clock simply stops where the cap was reached.
                val adjustedBoundary = if (release == ReviewRelease.INSTANT) boundary(frozenAt) ?: frozenAt else frozenAt
                if (adjustedBoundary < frozenAt) {
                    reviewClockPrefs.edit().putLong(PREF_REVIEW_CLOCK_FROZEN_AT, adjustedBoundary).apply()
                    return@synchronized adjustedBoundary
                }
                return@synchronized frozenAt
            }

            val logicalNow = wallNow - offset
            val count = dueCount(logicalNow)
            if (count >= limit) {
                val freezeAt = if (release == ReviewRelease.INSTANT) boundary(logicalNow) ?: logicalNow else logicalNow
                reviewClockPrefs.edit().putLong(PREF_REVIEW_CLOCK_FROZEN_AT, freezeAt).apply()
                return@synchronized freezeAt
            }
            logicalNow
        }

    /** Re-evaluate the cap after a review-state mutation or a settings change. */
    fun refreshReviewClock() {
        getReviewClockNow()
    }

    fun getDueWords(now: Long = System.currentTimeMillis()): List<MichiWord> {
        val db = dbOrNull() ?: return emptyList()
        val logicalNow = releaseCutoff(getReviewClockNow(now))
        val limit = reviewSettingsPrefs.getInt("review_limit", 50).coerceAtLeast(1)
        val result = ArrayList<MichiWord>()
        db.query("words", WORD_COLUMNS.split(", ").toTypedArray(),
            "in_review = 1 AND raw_review_level != 'GHOSTED' AND srs > 0 AND srs < ? AND review_timeout IS NOT NULL AND review_timeout >= 0 AND review_timeout <= ? AND ${relevanceWhere()}",
            arrayOf(MAX_SRS.toString(), logicalNow.toString()), null, null, "review_timeout, sort_order, id"
        ).use { c -> val cache = HashMap<String, Int>(); while (c.moveToNext()) result.add(c.toMichiWord(cache)) }
        result += loadContextReviewWords().filter { word ->
            word.inReview && word.srs in 1 until MAX_SRS &&
                word.rawReviewLevel != VocabularyLevel.GHOSTED &&
                word.reviewTimeout?.let { it >= 0L && it <= logicalNow } == true
        }
        return attachReadingMeanings(db, result.filterNot { it.isContextEntry })
            .plus(result.filter { it.isContextEntry })
            .sortedWith(compareBy<MichiWord> { it.reviewTimeout ?: Long.MAX_VALUE }.thenBy { it.id })
            .take(limit)
    }

    private val cramPriorityPrefs by lazy {
        context.getSharedPreferences("michi_cram_priority", Context.MODE_PRIVATE)
    }

    private fun readIdList(prefs: android.content.SharedPreferences, key: String): List<String> =
        runCatching {
            val array = org.json.JSONArray(prefs.getString(key, "[]") ?: "[]")
            List(array.length()) { index -> array.optString(index) }
                .filter { it.isNotBlank() }
                .distinct()
        }.getOrDefault(emptyList())

    private fun writeIdList(prefs: android.content.SharedPreferences, key: String, ids: List<String>) {
        prefs.edit().putString(key, org.json.JSONArray(ids.distinct()).toString()).apply()
    }

    /** Clear only the failed set for the new regular-review session. */
    fun beginReviewSession() {
        val prefs = context.getSharedPreferences("michi_review_session", Context.MODE_PRIVATE)
        prefs.edit()
            .remove("last_failed_ids")
            .putString("last_failed_ids_ordered", "[]")
            .apply()
    }

    /** Move an Again-rated word to the head of the persistent cram priority list. */
    fun recordCramAgain(wordId: String) {
        com.example.michi.widget.WidgetQueue.again(context, wordId)
        val priority = readIdList(cramPriorityPrefs, "ordered_ids").toMutableList()
        priority.remove(wordId)
        priority.add(0, wordId)
        writeIdList(cramPriorityPrefs, "ordered_ids", priority)

        val failedEver = readIdList(cramPriorityPrefs, "failed_ids").toMutableList()
        failedEver.remove(wordId)
        failedEver.add(0, wordId)
        writeIdList(cramPriorityPrefs, "failed_ids", failedEver)

        val failedPrefs = context.getSharedPreferences("michi_review_session", Context.MODE_PRIVATE)
        val failed = readIdList(failedPrefs, "last_failed_ids_ordered").toMutableList()
        failed.remove(wordId)
        failed.add(0, wordId)
        setLastReviewFailedIds(failed)
    }

    fun setLastReviewFailedIds(ids: List<String>) {
        // Keep the legacy set in sync for compatibility with older app versions.
        context.getSharedPreferences("michi_review_session", Context.MODE_PRIVATE).edit()
            .putString("last_failed_ids_ordered", org.json.JSONArray(ids).toString())
            .putStringSet("last_failed_ids", ids.toSet())
            .apply()
    }

    /** "Move to end" in cram: the word leaves "all failed last review" until it is failed again. */
    fun removeFromLastReviewFailed(wordId: String) = setLastReviewFailedIds(getLastReviewFailedIds() - wordId)

    /** A missed card that is a look-alike kanji goes to the Struggling list. */
    fun noteLookalikeMiss(wordId: String) {
        com.example.michi.widget.WidgetQueue.again(context, wordId)
        val word = getWordById(wordId) ?: return
        runCatching { KanjiLookalikeRepository.noteReviewMiss(context, word.text) }
    }

    /** Deprioritize a word by moving it to the tail of the persistent cram list. */
    fun moveCramWordToEnd(wordId: String) {
        // Materialize the current cram candidates so this entry is placed after
        // every other eligible entry, not merely after the previously failed subset.
        val candidates = queryWords(
            "in_review = 1 AND srs != ?", arrayOf(MAX_SRS.toString()),
            "srs, review_timeout DESC"
        )
        val candidateIds = candidates.mapTo(LinkedHashSet()) { it.id }
        val priority = readIdList(cramPriorityPrefs, "ordered_ids")
            .filter { it in candidateIds }
            .toMutableList()
        candidates.forEach { candidate ->
            if (candidate.id !in priority && candidate.id != wordId) {
                priority.add(candidate.id)
            }
        }
        priority.remove(wordId)
        priority.add(wordId)
        writeIdList(cramPriorityPrefs, "ordered_ids", priority)
    }

    /** All currently eligible failed entries, ordered by persistent cram priority. */
    fun getAllCramPriorityFailedIds(): List<String> {
        val candidates = queryWords(
            "in_review = 1 AND srs > 0 AND srs < ? AND raw_review_level != 'GHOSTED'",
            arrayOf(MAX_SRS.toString()), "srs, review_timeout DESC"
        ) + storyWords { it.inReview }
        val byId = candidates.associateBy { it.id }
        val failedIds = readIdList(cramPriorityPrefs, "failed_ids").toMutableSet()
        // Migrate the previous version's most recent review failures on first use.
        failedIds.addAll(getLastReviewFailedIds())
        writeIdList(cramPriorityPrefs, "failed_ids", readIdList(cramPriorityPrefs, "ordered_ids").filter { it in failedIds })
        val orderedFailedIds = readIdList(cramPriorityPrefs, "ordered_ids")
            .filter { it in failedIds }
        return orderedFailedIds.mapNotNull { byId[it]?.id }
    }

    fun getCramPriorityOrderSnapshot(): List<String> =
        readIdList(cramPriorityPrefs, "ordered_ids")

    fun restoreCramPriorityOrder(ids: List<String>) {
        writeIdList(cramPriorityPrefs, "ordered_ids", ids)
    }

    /** Ordered IDs failed in the most recently started regular-review session. */
    fun getLastReviewFailedIds(): List<String> {
        val prefs = context.getSharedPreferences("michi_review_session", Context.MODE_PRIVATE)
        if (prefs.contains("last_failed_ids_ordered")) {
            return readIdList(prefs, "last_failed_ids_ordered")
        }
        return prefs.getStringSet("last_failed_ids", emptySet())?.toList().orEmpty()
    }

    /** Sort candidates by explicit cram priority; unlisted entries retain repository order. */
    fun orderByCramPriority(candidates: List<MichiWord>): List<MichiWord> {
        if (candidates.size < 2) return candidates
        val byId = candidates.associateBy { it.id }
        val orderedPriority = readIdList(cramPriorityPrefs, "ordered_ids")
            .mapNotNull(byId::get)
        val prioritySet = orderedPriority.mapTo(HashSet()) { it.id }
        return orderedPriority + candidates.filter { it.id !in prioritySet }
    }

    fun getRecentlyAddedCramCandidates(
        now: Long = System.currentTimeMillis(),
        windowMinutes: Long = 60L
    ): List<MichiWord> = orderByCramPriority(queryWords(
        "srs != 0 AND srs != ? AND raw_review_level != 'GHOSTED'",
        arrayOf(MAX_SRS.toString()), "srs, review_timeout DESC"
    ) + storyWords { true })

    /** The words saved from stories that a cram can use: they live beside the dictionary, so the queries on it do not find them. */
    private fun storyWords(accept: (MichiWord) -> Boolean): List<MichiWord> = loadContextReviewWords()
        .filter { it.srs in 1 until MAX_SRS && it.rawReviewLevel != VocabularyLevel.GHOSTED && accept(it) }.sortedBy { it.srs }

    fun getCustomCramCandidates(): List<MichiWord> = orderByCramPriority(queryWords(
        "in_review = 1 AND srs != 0 AND srs != ?", arrayOf(MAX_SRS.toString()),
        "srs, review_timeout DESC"
    ) + storyWords { it.inReview })

    /** Kana words where は is a particle read "wa": their spelling and sound differ, so kana reading skips them. */
    private val PARTICLE_READING_WORDS = listOf(
        "もしくは", "あるいは", "または", "ひいては", "こんにちは", "こんばんは", "では", "それでは"
    )

    /**
     * Random everyday words written only in hiragana or only in katakana, for kana reading
     * practice. [levels] limits the pool to the chosen JLPT levels.
     */
    fun getKanaOnlyWords(katakana: Boolean, count: Int, levels: Collection<JlptLevel>): List<KanaWord> {
        if (count <= 0) return emptyList()
        val db = dbOrNull() ?: return emptyList()
        val levelNames = levels.filter { it != JlptLevel.SP }.ifEmpty { listOf(JlptLevel.N5) }.map { it.name }
        val pattern = if (katakana) "*[^ァ-ヺー]*" else "*[^ぁ-ゖー]*"
        val placeholders = levelNames.joinToString(",") { "?" }
        val result = ArrayList<KanaWord>()
        db.rawQuery(
            "SELECT id, text, meaning_en FROM words WHERE kind = 'vocab' AND level IN ($placeholders) " +
                "AND length(text) >= 2 AND text NOT GLOB ? " +
                "AND text NOT IN (${PARTICLE_READING_WORDS.joinToString(",") { "?" }}) ORDER BY RANDOM() LIMIT ?",
            (levelNames + pattern + PARTICLE_READING_WORDS + count.toString()).toTypedArray()
        ).use { c -> while (c.moveToNext()) result += KanaWord(c.getString(0), c.getString(1), c.getString(2).orEmpty()) }
        return result
    }

    private fun queryWords(where: String, args: Array<String>, orderBy: String): List<MichiWord> {
        val db = dbOrNull() ?: return emptyList()
        val result = ArrayList<MichiWord>()
        db.query("words", WORD_COLUMNS.split(", ").toTypedArray(), "($where) AND ${relevanceWhere()}", args, null, null, orderBy)
            .use { c -> val cache = HashMap<String, Int>(); while (c.moveToNext()) result.add(c.toMichiWord(cache)) }
        return attachReadingMeanings(db, result)
    }


    /** Export only user learning state, not the bundled dictionary itself. */
    fun exportProgress(): org.json.JSONArray {
        val db = dbOrNull() ?: return org.json.JSONArray()
        val array = org.json.JSONArray()
        db.query(
            "words", arrayOf("id", "raw_review_level", "reading_level", "srs", "review_timeout", "in_review", "review_count"),
            "srs > 0 OR in_review = 1 OR raw_review_level != 'UNLEARNED' OR reading_level != 'UNLEARNED' OR review_count > 0",
            null, null, null, "sort_order"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                array.put(org.json.JSONObject().apply {
                    put("id", cursor.getString(0))
                    put("raw_review_level", cursor.getString(1))
                    put("reading_level", cursor.getString(2))
                    put("srs", cursor.getInt(3))
                    if (cursor.isNull(4)) put("review_timeout", org.json.JSONObject.NULL) else put("review_timeout", cursor.getLong(4))
                    put("in_review", cursor.getInt(5) != 0)
                    put("review_count", cursor.getInt(6))
                })
            }
        }
        return array
    }

    /** Restore progress by stable dictionary IDs; unknown IDs are safely ignored. */
    fun importProgress(progress: org.json.JSONArray, replaceExisting: Boolean = false) {
        val db = dbOrNull() ?: return
        db.beginTransaction()
        try {
            if (replaceExisting) {
                val reset = ContentValues().apply {
                    put("raw_review_level", "UNLEARNED")
                    put("reading_level", "UNLEARNED")
                    put("srs", 0)
                    putNull("review_timeout")
                    put("in_review", 0)
                    put("review_count", 0)
                }
                db.update("words", reset, null, null)
            }
            for (i in 0 until progress.length()) {
                val item = progress.optJSONObject(i) ?: continue
                val id = item.optString("id").takeIf { it.isNotBlank() } ?: continue
                val values = ContentValues().apply {
                    put("raw_review_level", item.optString("raw_review_level", "UNLEARNED"))
                    put("reading_level", item.optString("reading_level", "UNLEARNED"))
                    put("srs", item.optInt("srs", 0).coerceIn(0, MAX_SRS))
                    if (item.isNull("review_timeout")) putNull("review_timeout") else put("review_timeout", item.optLong("review_timeout"))
                    put("in_review", if (item.optBoolean("in_review", false)) 1 else 0)
                    put("review_count", item.optInt("review_count", 0).coerceAtLeast(0))
                }
                db.update("words", values, "id = ?", arrayOf(id))
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        synchronized(wordCache) { wordCache.clear() }
        refreshReviewClock()
        refreshVisibleWordsAsync()
    }

    /** Reset every dictionary row's user state without deleting the bundled dictionary. */
    fun clearAllProgress() {
        val db = dbOrNull() ?: return
        contextReviewPrefs.edit().remove("entries").apply()
        contextWordsCache = null
        val values = ContentValues().apply {
            put("raw_review_level", "UNLEARNED")
            put("reading_level", "UNLEARNED")
            put("srs", 0)
            putNull("review_timeout")
            put("in_review", 0)
            put("review_count", 0)
        }
        db.update("words", values, null, null)
        synchronized(wordCache) { wordCache.clear() }
        reviewClockPrefs.edit()
            .putLong(PREF_REVIEW_CLOCK_OFFSET_MS, 0L)
            .remove(PREF_REVIEW_CLOCK_FROZEN_AT)
            .apply()
        refreshVisibleWordsAsync()
    }

}

/** A sentence with its translation, used by the writing practice. */
/** One word offered as a clue while writing a sentence. */
data class VocabClue(val word: String, val reading: String, val meaning: String)

private val GRAMMAR_VERBS = setOf("する", "いる", "ある", "なる", "です", "だ")
private val CLUE_EXCLUDED_POS = listOf("助", "接尾", "接頭", "接続", "連体", "記号", "補助")

data class PracticeSentence(
    val elementId: String, val ja: String, val en: String, val target: String,
    // Only for the sentences written for this exercise (WritingSentenceBank).
    val element: String = "", val accept: List<String> = emptyList(), val vocab: List<VocabClue> = emptyList(),
    // Those of [accept] that word it differently (not just another spelling or politeness level): the ones listed to the user.
    val also: List<String> = emptyList()
)

/** The dictionary uses British "practise"; the app writes "practice". Cheap check first, as this runs on every row. */
internal fun String.americanSpelling(): String =
    if (!contains("ractis", ignoreCase = true)) this else
        replace("practises", "practices").replace("practised", "practiced").replace("practising", "practicing").replace("practise", "practice")
            .replace("Practises", "Practices").replace("Practised", "Practiced").replace("Practising", "Practicing").replace("Practise", "Practice")
