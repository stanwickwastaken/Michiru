// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.data.repository

import android.content.Context

/** One element of a look-alike group: a kanji alone (火) or a word made of one kanji and its kana ending (待つ). [id]: its dictionary entry, or "kanji:X". */
data class LookalikeKanji(val id: String, val text: String, val reading: String, val meaning: String, val level: String?,
    /** The one to learn of a group the user built or changed. */
    val own: Boolean = false)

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
    val allItems: List<Pair<LookalikeKanji, List<LookalikeKanji>>>
        get() = itemsCache ?: synchronized(this) { itemsCache ?: withOwnGroups(builtIn).also { itemsCache = it } }

    @Volatile private var itemsCache: List<Pair<LookalikeKanji, List<LookalikeKanji>>>? = null

    private val builtIn: List<Pair<LookalikeKanji, List<LookalikeKanji>>> by lazy {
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

    /**
     * What looks like [text], the user's own groups included: for the element itself, else for each of its kanji. Each group is
     * named by the element or kanji it is about. Hits the database: call off the main thread.
     */
    fun similarTo(text: String): List<Pair<LookalikeKanji, List<LookalikeKanji>>> {
        val groups = allItems.associateBy { it.first.text }
        // A kanji is listed alone or with its kana ending (待つ).
        val byKanji = allItems.groupBy { item -> item.first.text.filter { it in '一'..'鿿' } }
        val found = groups[text]?.let(::listOf)
            ?: text.filter { it in '一'..'鿿' }.toSet().mapNotNull { c -> groups[c.toString()] ?: byKanji[c.toString()]?.firstOrNull() }
        return found.mapNotNull { (one, group) -> group.filter { it.text != one.text }.takeIf { it.isNotEmpty() }?.let { one to it } }
    }

    // ---- Groups the user built ----
    private fun ownGroups(): List<List<LookalikeKanji>> = runCatching {
        val all = org.json.JSONArray(prefs.getString(OWN_GROUPS, "[]"))
        List(all.length()) { g ->
            val group = all.getJSONArray(g)
            List(group.length()) { i ->
                group.getJSONObject(i).let { LookalikeKanji(it.getString("id"), it.getString("t"), it.optString("r"), it.optString("m"), null, own = true) }
            }
        }
    }.getOrDefault(emptyList())

    private fun writeOwnGroups(groups: List<List<LookalikeKanji>>) {
        val all = org.json.JSONArray(groups.map { group ->
            org.json.JSONArray(group.map { org.json.JSONObject().put("id", it.id).put("t", it.text).put("r", it.reading).put("m", it.meaning) })
        })
        prefs.edit().putString(OWN_GROUPS, all.toString()).apply()
        itemsCache = null
    }

    /**
     * The built-in data with the user's groups. A kanji has one group: the user's takes the place of the built-in one,
     * and the first kanji chosen is the one to learn.
     */
    private fun withOwnGroups(base: List<Pair<LookalikeKanji, List<LookalikeKanji>>>): List<Pair<LookalikeKanji, List<LookalikeKanji>>> {
        val groups = ownGroups().filter { it.size >= 2 }
        if (groups.isEmpty()) return base
        val items = LinkedHashMap<String, Pair<LookalikeKanji, List<LookalikeKanji>>>()
        base.forEach { items[it.first.text] = it }
        groups.forEach { group ->
            val self = (items[group.first().text]?.first ?: group.first()).copy(own = true)
            items[self.text] = self to (listOf(self) + group.drop(1))
        }
        return items.values.toList()
    }

    /** The group [text] has now, itself first: the user's, or else the built-in one. Null when it has none. */
    fun groupOf(text: String): List<LookalikeKanji>? = allItems.firstOrNull { it.first.text == text }?.second

    private fun builtInGroup(text: String) = builtIn.firstOrNull { it.first.text == text }?.second

    /** Whether the user's group for [text] stands in place of a built-in one. */
    fun changesBuiltIn(text: String) = builtInGroup(text) != null

    /** Keeps [elements] as the group of the first one, which goes to Struggling. */
    fun saveOwnGroup(elements: List<LookalikeKanji>) {
        val group = elements.distinctBy { it.text }
        if (group.size < 2) return
        val reference = group.first().text
        // Left as the built-in one is: nothing of the user's to keep.
        if (builtInGroup(reference)?.map { it.text }?.toSet() == group.map { it.text }.toSet()) { resetGroup(reference); return }
        writeOwnGroups(ownGroups().filterNot { it.firstOrNull()?.text == reference } + listOf(group.map { it.copy(own = true) }))
        prefs.edit().putInt("list_$reference", Box.STRUGGLING.ordinal).apply()
    }

    /** Takes away the user's group for [text]: the built-in one is back, or, without one, the kanji leaves the lists. */
    fun resetGroup(text: String) {
        writeOwnGroups(ownGroups().filterNot { it.firstOrNull()?.text == text })
        if (builtInGroup(text) == null) prefs.edit().remove("list_$text").remove("ok_$text").remove("miss_$text").apply()
    }

    /**
     * Kanji (alone, or with their kana ending) read [kana], or meaning [english], to build a group with: those of the
     * look-alike data and of the dictionary, exact answers first. Call off the UI thread.
     */
    fun find(english: String, kana: String): List<LookalikeKanji> {
        fun hira(s: String) = s.map { if (it.code in 0x30A1..0x30F6) (it.code - 0x60).toChar() else it }.joinToString("")
        val raw = english.trim().lowercase()
        val reading = hira(kana.trim())
        if (raw.isEmpty()) return emptyList()
        fun isKanji(c: Char) = Character.UnicodeScript.of(c.code) == Character.UnicodeScript.HAN
        fun oneKanji(text: String) = text.length in 1..4 && isKanji(text[0]) && text.drop(1).all { it in 'ぁ'..'ヿ' }
        // Whole words of a meaning: "stone" finds "stone" and "stones", not "milestone".
        val word = if (raw.length >= 2 && raw.all { it in 'a'..'z' || it == ' ' || it == '-' }) Regex("\\b" + Regex.escape(raw)) else null
        fun means(meaning: String) = word?.containsMatchIn(meaning.lowercase()) == true
        fun reads(text: String) = reading.isNotEmpty() && reading.all { it in 'ぁ'..'ヿ' } && hira(text).startsWith(reading)
        val data = builtIn.map { it.first }.filter { reads(it.reading) || means(it.meaning) }
        val words = (wordRepository.searchJlptOnlyWords(raw, reading, 120) + wordRepository.searchSpWords(raw, reading, 60))
            .filter { oneKanji(it.text) }
            .mapNotNull { w ->
                val group = w.readingMeanings.firstOrNull { reads(it.reading.substringBefore('.')) }
                    ?: w.readingMeanings.firstOrNull { g -> g.meanings.any(::means) }
                val shown = group?.reading ?: w.reading.orEmpty()
                val meaning = group?.meanings?.take(3)?.joinToString("; ")?.takeIf { it.isNotBlank() } ?: w.meaningEn.orEmpty()
                if (!reads(shown) && !means(meaning)) null else LookalikeKanji(w.id, w.text, shown, meaning, w.jlptLevel?.name)
            }
        fun exact(k: LookalikeKanji) = hira(k.reading) == reading || k.meaning.lowercase().split(';', ',').any { it.trim().removePrefix("to ") == raw }
        return (data + words).distinctBy { it.text }.sortedBy { if (exact(it)) 0 else 1 }.take(60)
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
        private const val OWN_GROUPS = "own_groups"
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

        /** What [noteReviewMiss] changes for [text]. */
        fun stateKeys(text: String) = listOf("list_$text", "miss_$text")

        /** Called when a review answer is "again": a look-alike element that was missed goes to Struggling. */
        fun noteReviewMiss(context: Context, text: String) {
            if (text !in similar(context)) return
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            prefs.edit().putInt("list_$text", Box.STRUGGLING.ordinal)
                .putInt("miss_$text", prefs.getInt("miss_$text", 0) + 1).apply()
        }
    }
}
