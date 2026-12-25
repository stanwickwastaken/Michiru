package com.example.michi.data.repository

import android.content.Context

/** One element of a look-alike group: a kanji alone (火) or a word made of one kanji and its kana ending (待つ). [id]: its dictionary entry, or "kanji:X". */
data class LookalikeKanji(val id: String, val text: String, val reading: String, val meaning: String, val level: String?)

/**
 * Kanji that look alike, and which saved list each one is in. A kanji written with a kana ending is shown with it and only
 * compared with words of the same ending (待つ / 持つ): with another ending they are told apart when reading.
 * The whole dataset is always available; a kanji additionally sits in at most one saved list:
 * ENCOUNTERED (it has been reviewed at least once, like "learned" in the statistics), STRUGGLING (missed in practice or in a review) or
 * KNOWN (answered correctly in practice). Saved in SharedPreferences "michi_kanji_lookalike":
 * "list_<element>" = 0 encountered / 1 struggling / 2 known (-1 or absent = not in any list), plus the counters
 * "ok_<kanji>" and "miss_<kanji>". The legacy "box_<kanji>" keys are read once as a fallback.
 */
class KanjiLookalikeRepository(private val context: Context, private val wordRepository: WordRepository) {
    enum class Box(val label: String) { ENCOUNTERED("Encountered"), STRUGGLING("Struggling"), KNOWN("Known") }

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /**
     * Every element of the dataset with the ones it looks like (itself included), the closest first.
     * Hits the database: call off the main thread.
     */
    val allItems: List<Pair<LookalikeKanji, List<LookalikeKanji>>> by lazy {
        val similar = similar(context)
        val details = details(context)
        val words = wordRepository.getElementsByText(similar.keys)
        val elements = similar.keys.mapNotNull { text ->
            details[text]?.let { return@mapNotNull LookalikeKanji("kanji:$text", text, it.first, it.second, null) }
            val word = words[text] ?: return@mapNotNull null
            val first = word.readingMeanings.firstOrNull()
            val meaning = first?.meanings?.take(3)?.joinToString("; ")?.takeIf { it.isNotBlank() } ?: word.meaningEn
            LookalikeKanji(word.id, text, (first?.reading ?: word.reading).orEmpty(), meaning.orEmpty(), word.jlptLevel?.name)
        }.associateBy { it.text }
        elements.values.mapNotNull { e ->
            val group = listOf(e) + similar.getValue(e.text).mapNotNull(elements::get)
            if (group.size >= 2) e to group else null
        }
    }

    fun box(char: String): Box? = when (prefs.getInt("list_$char", legacy(char))) {
        0 -> Box.ENCOUNTERED
        1 -> Box.STRUGGLING
        2 -> Box.KNOWN
        else -> null
    }

    /** Results saved by older versions: "box_<kanji>", and "list_<kanji>" for what is now shown as a word (待 for 待つ). */
    private fun legacy(text: String): Int {
        when (prefs.getInt("box_$text", -1)) { 0 -> return 1; 1, 2 -> return 2 }
        if (text.length < 2 || text.take(1) in similar(context)) return -1
        return prefs.getInt("list_${text.take(1)}", -1).takeIf { it == Box.STRUGGLING.ordinal || it == Box.KNOWN.ordinal } ?: -1
    }

    fun move(char: String, box: Box?) {
        // -1 = taken out of the lists by hand (older versions): the review sync does not put it back.
        prefs.edit().putInt("list_$char", box?.ordinal ?: -1).apply()
    }

    /** Record a practice answer: correct goes straight to known, a miss to struggling. */
    fun record(char: String, correct: Boolean) {
        prefs.edit()
            .putInt("list_$char", if (correct) Box.KNOWN.ordinal else Box.STRUGGLING.ordinal)
            .putInt("ok_$char", prefs.getInt("ok_$char", 0) + if (correct) 1 else 0)
            .putInt("miss_$char", prefs.getInt("miss_$char", 0) + if (correct) 0 else 1)
            .apply()
    }

    /**
     * Put every look-alike kanji that has been reviewed, and is in no saved list yet, into Encountered.
     * The first time (and after restoring an older backup), those put there before being reviewed are taken out.
     * Does database work: call off the main thread.
     */
    fun syncEncountered() {
        val words = wordRepository.words.value
        if (words.isEmpty()) return
        val onlyInWords = details(context).keys
        // An element is learned with its own dictionary entry; a kanji without one, with any word it is written in.
        val learned = HashSet<String>()
        words.forEach { word ->
            if (!Stats.isLearned(word.id)) return@forEach
            learned += word.text
            if (word.text.length > 1) word.text.forEach { c -> c.toString().let { if (it in onlyInWords) learned += it } }
        }
        val edit = prefs.edit()
        var changed = false
        val cleanUp = !prefs.contains(REVIEWED_ONLY)
        similar(context).keys.forEach { c ->
            if (!prefs.contains("list_$c") && legacy(c) < 0) {
                if (c in learned) { edit.putInt("list_$c", Box.ENCOUNTERED.ordinal); changed = true }
            } else if (cleanUp && c !in learned && prefs.getInt("list_$c", -1) == Box.ENCOUNTERED.ordinal) {
                edit.remove("list_$c"); changed = true
            }
        }
        if (cleanUp) { edit.putBoolean(REVIEWED_ONLY, true); changed = true }
        if (changed) edit.apply()
    }

    /** True once [preload] has run: the lists can be shown at once. */
    @Volatile var loaded = false
        private set

    /** The database work of the page, done ahead (at app start, in the background). */
    fun preload() { syncEncountered(); allItems; loaded = true }

    /** Items of a list (null = the whole dataset). */
    fun itemsIn(box: Box?): List<Pair<LookalikeKanji, List<LookalikeKanji>>> =
        if (box == null) allItems else allItems.filter { box(it.first.text) == box }

    fun counts(): Map<Box?, Int> {
        val items = allItems
        return (listOf<Box?>(null) + Box.values()).associateWith { b -> if (b == null) items.size else items.count { box(it.first.text) == b } }
    }

    companion object {
        const val PREFS = "michi_kanji_lookalike"
        private const val REVIEWED_ONLY = "encountered_reviewed_only"
        @Volatile private var similarCache: Map<String, List<String>>? = null
        @Volatile private var detailsCache: Map<String, Pair<String, String>>? = null

        private fun json(context: Context, file: String) =
            org.json.JSONObject(context.assets.open(file).bufferedReader().use { it.readText() })

        /** Each element with those it looks like (made by tools/kanji/build_lookalikes.py). */
        private fun similar(context: Context): Map<String, List<String>> = similarCache ?: runCatching {
            val json = json(context, "kanji_lookalikes.json")
            json.keys().asSequence().associateWith { k -> json.getJSONArray(k).let { a -> List(a.length()) { a.getString(it) } } }
        }.getOrDefault(emptyMap()).also { similarCache = it }

        /** Reading and meaning of the kanji that are no dictionary entry by themselves. */
        private fun details(context: Context): Map<String, Pair<String, String>> = detailsCache ?: runCatching {
            val json = json(context, "kanji_lookalike_details.json")
            json.keys().asSequence().associateWith { k -> json.getJSONArray(k).let { it.getString(0) to it.getString(1) } }
        }.getOrDefault(emptyMap()).also { detailsCache = it }

        /** Called when a review answer is "again": a look-alike element that was missed goes to Struggling. */
        fun noteReviewMiss(context: Context, text: String) {
            if (text !in similar(context)) return
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            prefs.edit().putInt("list_$text", Box.STRUGGLING.ordinal)
                .putInt("miss_$text", prefs.getInt("miss_$text", 0) + 1).apply()
        }
    }
}
