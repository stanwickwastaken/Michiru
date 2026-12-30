// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.translate

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import com.google.mlkit.common.model.DownloadConditions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlin.coroutines.resume

/**
 * Machine translation of meanings into the user's chosen language, on the device (ML Kit). English stays the
 * source of truth: interface meanings are translated from English only (Japanese is a source only for imported book text); results are cached on disk so each text is translated once.
 */
object TranslationService {
    private const val PREFS = "michi_language"
    private lateinit var appContext: Context
    private var cache: CacheDb? = null
    private val translators = HashMap<String, Translator>()
    private val memory = object : LinkedHashMap<String, String>(512, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?) = size > 4000
    }

    /** Texts this service produced, so they are never translated a second time. */
    private val outputs = HashSet<String>()
    fun isOutput(text: String): Boolean = synchronized(outputs) { text in outputs } || text in verbatimTexts
    /** Names that are never translated (grammar patterns such as "Noun + です"). Returns [text] itself. */
    private val verbatimTexts = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    fun verbatim(text: String): String { verbatimTexts.add(text); return text }
    fun markOutput(out: String): String = remember(out)
    private fun remember(out: String): String { synchronized(outputs) { if (outputs.size > 20000) outputs.clear(); outputs.add(out) }; return out }

    /** Observable so every screen re-reads its texts when the language changes. */
    var targetCode: String by mutableStateOf("en")
        private set
    /** State of the chosen language's packs, shown in Settings: null for English or while nothing is known yet. */
    enum class PackState { Downloading, Ready, Failed }
    var packState: PackState? by mutableStateOf(null)
        private set
    /** While downloading: which pack (1-based) of [packTotal]. */
    var packStep: Int by mutableStateOf(0)
        private set
    var packTotal: Int by mutableStateOf(0)
        private set
    /** Download progress of the packs, 0..1, or null while its size is not known yet. */
    var packProgress: Float? by mutableStateOf(null)
        private set

    /**
     * The last language other than English that was chosen. Its packs and cached translations are kept while English is
     * shown, so coming back to it is instant; choosing another language replaces it.
     */
    private var kept: String = "en"

    fun init(context: Context) {
        appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        targetCode = prefs.getString("target", "en") ?: "en"
        kept = prefs.getString("kept", null) ?: targetCode
        cache = CacheDb(appContext)
        UiText.init(appContext)
        LessonText.init(appContext)
        MeaningText.init(appContext)
        // Drop old entries that came back unchanged (they are retried with the full-stop trick).
        Thread { runCatching { cache?.writableDatabase?.execSQL("DELETE FROM t WHERE substr(k, instr(k, '|') + 1) = v AND instr(v, ' ') > 0") } }.start()
        pruneUnused()
        // Older versions kept a second, identical copy of every finished translation.
        Thread { runCatching { cache?.writableDatabase?.execSQL(
            "DELETE FROM t WHERE k LIKE 'fin>%' AND v = (SELECT v FROM t AS raw WHERE raw.k = 'en>' || substr(t.k, 5))") } }.start()
    }

    /**
     * Frees what the chosen language does not need, in the background: the language packs of other languages (they download again
     * if that language is chosen again) and the cached translations into other languages or beyond the newest 200,000.
     * The last language other than English ([kept]) is never freed, even while English is shown.
     */
    private fun pruneUnused() {
        val keep = setOf("en", "ja", targetCode, kept)
        Thread {
            // Close the translators first: a model still open cannot be deleted.
            synchronized(translators) {
                translators.keys.filter { key -> key.split('>').any { it !in keep } }.forEach { key -> runCatching { translators.remove(key)?.close() } }
            }
            runCatching {
                val manager = com.google.mlkit.common.model.RemoteModelManager.getInstance()
                val models = com.google.android.gms.tasks.Tasks.await(manager.getDownloadedModels(com.google.mlkit.nl.translate.TranslateRemoteModel::class.java))
                android.util.Log.i("TranslationService", "Downloaded language packs: ${models.map { it.language }}")
                models.filter { it.language !in keep }.forEach { com.google.android.gms.tasks.Tasks.await(manager.deleteDownloadedModel(it)) }
            }
            // What ML Kit leaves behind for languages it no longer lists (the translation models themselves).
            runCatching {
                val root = java.io.File(appContext.noBackupFilesDir, "com.google.mlkit.translate.models")
                root.listFiles()?.filter { dir -> dir.isDirectory && dir.name != "temp" && dir.name.split('_').any { it !in keep } }
                    ?.forEach { it.deleteRecursively() }
            }
            runCatching { cache?.prune(keep) }
        }.start()
    }

    val isTranslating: Boolean get() = targetCode != "en"

    fun setTarget(code: String) {
        targetCode = code
        if (code != "en") kept = code
        appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("target", code).putString("kept", kept).apply()
        synchronized(memory) { memory.clear() }
        UiText.preload()
        LessonText.preload()
        MeaningText.preload()
        pruneUnused()
        startPrefetch()
    }

    /** Cached translation if there is one (no work, safe in composition). */
    fun cached(text: String, from: String = "en"): String? {
        if ((!isTranslating && from != "ja") || text.isBlank()) return null   // Japanese book text is translated even into English
        val key = "$from>$targetCode|$text"
        synchronized(memory) { memory[key]?.let { return remember(it) } }
        val stored = cache?.get(key)
        if (stored != null) { synchronized(memory) { memory[key] = stored }; remember(stored) }
        return stored
    }

    /** Translate English [text] into the chosen language; falls back to the original on any failure. */
    suspend fun translate(text: String, from: String = "en", background: Boolean = false): String {
        if ((!isTranslating && from != "ja") || text.isBlank() || from == targetCode) return text
        cached(text, from)?.let { return it }
        if (!background) {
            foreground.incrementAndGet()
            try { return translateNow(text, from) } finally { lastForeground = System.currentTimeMillis(); foreground.decrementAndGet() }
        }
        return translateNow(text, from)
    }

    private suspend fun translateNow(text: String, from: String): String {
        val key = "$from>$targetCode|$text"
        val code = targetCode
        return withContext(Dispatchers.IO) {
            var attempt = 0
            var result: String? = null
            while (result == null && attempt < 3) {
              result = runCatching {
                val translator = translatorFor(from, targetCode)
                awaitTask { translator.downloadModelIfNeeded(DownloadConditions.Builder().build()) }
                var out = awaitTask { translator.translate(text) }
                // The model sometimes hands a short phrase back unchanged; a full stop makes it treat it as a sentence.
                if (out.equals(text, ignoreCase = true) && text.trim().contains(' ') && !text.trimEnd().endsWith(".")) {
                    val retry = awaitTask { translator.translate(text.trimEnd() + ".") }.trimEnd().removeSuffix(".").trimEnd()
                    if (retry.isNotBlank()) out = retry
                }
                if (code == targetCode) {
                    cache?.put(key, out)
                    synchronized(memory) { memory[key] = out }
                }
                remember(out)
              }.getOrNull()
              if (result == null) { attempt++; kotlinx.coroutines.delay(400L * attempt) }
            }
            result ?: text
        }
    }

    // ---- Priority: what the screen asks for goes first; the background pass waits while it is busy. ----
    private val foreground = java.util.concurrent.atomic.AtomicInteger()
    @Volatile private var lastForeground = 0L

    private suspend fun waitForQuietScreen() {
        while (foreground.get() > 0 || System.currentTimeMillis() - lastForeground < 600) kotlinx.coroutines.delay(150)
    }

    fun store(text: String, from: String, value: String) {
        val key = "$from>$targetCode|$text"
        cache?.put(key, value)
        synchronized(memory) { memory[key] = value }
    }

    // ---- Texts the interface showed, kept whatever the language, so a new language can translate them ahead. ----
    private val seenInMemory = java.util.Collections.newSetFromMap(java.util.concurrent.ConcurrentHashMap<String, Boolean>())
    private val digits = Regex("\\d")
    // One background thread writes them, one after the other (a page shows many texts at once).
    private val seenWriter = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "seen-texts").apply { isDaemon = true; priority = Thread.MIN_PRIORITY } }
    fun noteSeen(text: String) {
        // Texts with numbers are mostly counters ("3 / 20 opened"): new ones all the time, not worth keeping.
        if (text.length > 4000 || digits.containsMatchIn(text) || !seenInMemory.add(text)) return
        seenWriter.execute { runCatching { cache?.addSeen(text) } }
    }

    // ---- Background pass: everything the app is likely to show, translated ahead into the chosen language. ----
    private val sources = ArrayList<Pair<String, suspend () -> List<String>>>()
    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)
    private var prefetchJob: kotlinx.coroutines.Job? = null
    /** Shown in Settings while the background pass runs: done / total of the current list. */
    var prefetchProgress: Pair<Int, Int>? by mutableStateOf(null)
        private set

    /** Adds a list of English texts to translate ahead, in the order the sources are added (earlier = sooner). */
    fun addPrefetchSource(name: String, texts: suspend () -> List<String>) { synchronized(sources) { sources += name to texts } }

    /**
     * (Re)starts the background pass for the chosen language, once its language packs are on the phone (downloaded
     * first if needed; on failure Settings offers to try again). Texts already in the cache are skipped, so after
     * the app was closed or paused it simply carries on where it was.
     */
    fun startPrefetch() {
        prefetchJob?.cancel()
        prefetchProgress = null
        if (!isTranslating) { packState = null; return }
        val code = targetCode
        prefetchJob = scope.launch {
            if (!prepare(code) || targetCode != code) return@launch
            prefetchProgress = 0 to 0   // shown at once; the total comes when the lists are gathered
            val lists = ArrayList<Pair<String, suspend () -> List<String>>>()
            lists += "seen" to { cache?.allSeen().orEmpty() }
            synchronized(sources) { lists += sources }
            val all = LinkedHashSet<String>()
            val meanings = HashSet<String>()   // never replaced by an interface label, see translatedMeaning
            for ((name, texts) in lists) runCatching { texts().let { all += it; if (name == "words") meanings += it } }.onFailure { android.util.Log.w("TranslationService", "Source $name failed", it) }
            val todo = all.filter { it.isNotBlank() && finished(it, it !in meanings) == null }
            android.util.Log.i("TranslationService", "Background pass into $code: ${todo.size} of ${all.size} to translate")
            // Counted over everything, so after a pause (English shown, app closed) it carries on from where it was.
            var done = all.size - todo.size
            for (text in todo) {
                if (targetCode != code) return@launch
                prefetchProgress = done to all.size
                waitForQuietScreen()
                if (finished(text, text !in meanings) == null) runCatching { translateMixed(text, background = true, interfaceText = text !in meanings) }
                done++
            }
            prefetchProgress = null
            android.util.Log.i("TranslationService", "Background pass into $code finished")
        }
    }

    /**
     * Downloads the language packs [code] needs (English and Japanese into it; Japanese is only for imported books),
     * keeping [packState] up to date. True when they are all on the phone.
     */
    private suspend fun prepare(code: String): Boolean = withContext(Dispatchers.IO) {
        val manager = com.google.mlkit.common.model.RemoteModelManager.getInstance()
        val needed = listOf(code, "ja").distinct().mapNotNull { TranslateLanguage.fromLanguageTag(it) }
            .filter { it != TranslateLanguage.ENGLISH }
            .map { com.google.mlkit.nl.translate.TranslateRemoteModel.Builder(it).build() }
        val missing = needed.filter { model -> runCatching { !awaitTask { manager.isModelDownloaded(model) } }.getOrDefault(true) }
        if (missing.isEmpty()) { if (code == targetCode) packState = PackState.Ready; return@withContext true }
        packTotal = missing.size
        packProgress = null
        val ok = runCatching {
            for ((i, model) in missing.withIndex()) {
                if (code != targetCode) return@withContext false
                packStep = i + 1
                packState = PackState.Downloading
                val watcher = scope.launch { watchDownload(i, missing.size) }
                try { awaitTask { manager.download(model, DownloadConditions.Builder().build()) } } finally { watcher.cancel() }
            }
            true
        }.getOrDefault(false)
        packProgress = null
        if (code == targetCode) packState = if (ok) PackState.Ready else PackState.Failed
        ok
    }

    /**
     * ML Kit gives no progress, but it downloads through the system DownloadManager: its byte counts for this app's
     * running downloads give the progress of pack [index] of [count], shown as one bar over all of them.
     */
    private suspend fun watchDownload(index: Int, count: Int) {
        val dm = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as? android.app.DownloadManager ?: return
        val query = android.app.DownloadManager.Query().setFilterByStatus(
            android.app.DownloadManager.STATUS_RUNNING or android.app.DownloadManager.STATUS_PENDING or android.app.DownloadManager.STATUS_PAUSED)
        while (true) {
            runCatching {
                dm.query(query)?.use { c ->
                    var done = 0L; var total = 0L
                    val doneCol = c.getColumnIndex(android.app.DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                    val totalCol = c.getColumnIndex(android.app.DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                    while (c.moveToNext()) {
                        val t = c.getLong(totalCol)
                        if (t > 0) { total += t; done += c.getLong(doneCol) }
                    }
                    if (total > 0) packProgress = ((index + done.toFloat() / total) / count).coerceIn(0f, 1f)
                }
            }
            kotlinx.coroutines.delay(250)
        }
    }

    private fun translatorFor(from: String, to: String): Translator = synchronized(translators) {
        translators.getOrPut("$from>$to") {
            Translation.getClient(
                TranslatorOptions.Builder()
                    .setSourceLanguage(TranslateLanguage.fromLanguageTag(from) ?: TranslateLanguage.ENGLISH)
                    .setTargetLanguage(TranslateLanguage.fromLanguageTag(to) ?: TranslateLanguage.ENGLISH)
                    .build()
            )
        }
    }

    private suspend fun <T> awaitTask(block: () -> com.google.android.gms.tasks.Task<T>): T =
        suspendCancellableCoroutine { cont ->
            block().addOnSuccessListener { cont.resume(it) }.addOnFailureListener { cont.resumeWith(Result.failure(it)) }
        }

    private class CacheDb(context: Context) : SQLiteOpenHelper(context, "translations.db", null, 2) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL("CREATE TABLE t (k TEXT PRIMARY KEY, v TEXT NOT NULL)")
            onUpgrade(db, 1, 2)
        }
        override fun onUpgrade(db: SQLiteDatabase, o: Int, n: Int) {
            if (o < 2) db.execSQL("CREATE TABLE IF NOT EXISTS seen (k TEXT PRIMARY KEY)")
        }
        fun addSeen(text: String) {
            writableDatabase.insertWithOnConflict("seen", null, ContentValues().apply { put("k", text) }, SQLiteDatabase.CONFLICT_IGNORE)
        }
        fun allSeen(): List<String> = readableDatabase.rawQuery("SELECT k FROM seen ORDER BY rowid", null).use {
            val out = ArrayList<String>(it.count); while (it.moveToNext()) out += it.getString(0); out
        }
        fun get(key: String): String? = readableDatabase.rawQuery("SELECT v FROM t WHERE k = ?", arrayOf(key)).use {
            if (it.moveToFirst()) it.getString(0) else null
        }
        fun prune(keep: Set<String>) {
            val marks = keep.joinToString(",") { "?" }
            writableDatabase.execSQL("DELETE FROM t WHERE substr(k, instr(k, '>') + 1, instr(k, '|') - instr(k, '>') - 1) NOT IN ($marks)", keep.toTypedArray<Any>())
            writableDatabase.execSQL("DELETE FROM t WHERE rowid < (SELECT max(rowid) FROM t) - 200000")
        }
        fun put(key: String, value: String) {
            writableDatabase.insertWithOnConflict("t", null, ContentValues().apply { put("k", key); put("v", value) }, SQLiteDatabase.CONFLICT_REPLACE)
        }
    }
}
