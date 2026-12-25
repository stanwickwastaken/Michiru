package com.example.michi.data.repository

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * The short everyday sentences of "Write sentences" (assets/writing_sentences.json, built by
 * tools/writing_sentences/build.py). Call off the UI thread. Empty when the asset is missing.
 */
object WritingSentenceBank {
    private const val ASSET = "writing_sentences.json"
    private const val PREF_PRACTISED = "write_element_history"   // elements practised, the latest last

    @Volatile
    private var cache: Map<String, List<PracticeSentence>>? = null

    fun levels(context: Context): Map<String, List<PracticeSentence>> = cache ?: synchronized(this) {
        cache ?: load(context).also { cache = it }
    }

    private fun load(context: Context): Map<String, List<PracticeSentence>> = runCatching {
        val root = JSONObject(context.assets.open(ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() })
        root.keys().asSequence().associateWith { level ->
            val items = root.getJSONArray(level)
            List(items.length()) { sentence(items.getJSONObject(it)) }
        }
    }.getOrDefault(emptyMap())

    private fun sentence(o: JSONObject): PracticeSentence {
        val accept = o.optJSONArray("accept") ?: JSONArray()
        val vocab = o.optJSONArray("vocab") ?: JSONArray()
        val element = o.getString("element")
        return PracticeSentence(
            elementId = "", ja = o.getString("ja"), en = o.getString("en"), target = element,
            element = element,
            accept = List(accept.length()) { accept.getString(it) },
            also = o.optJSONArray("also")?.let { a -> List(a.length()) { a.getString(it) } }.orEmpty(),
            vocab = List(vocab.length()) { i ->
                val v = vocab.getJSONObject(i)
                VocabClue(v.optString("w"), v.optString("r").takeIf { it != v.optString("w") }.orEmpty(), v.optString("m"))
            }
        )
    }

    /** The bank's entry for a sentence, so that a saved one keeps its accepted wordings and clues. */
    fun find(context: Context, ja: String): PracticeSentence? =
        levels(context).values.firstNotNullOfOrNull { list -> list.firstOrNull { it.ja == ja } }

    private fun history(context: Context): List<String> {
        val prefs = context.getSharedPreferences("michi_sentence_practice", Context.MODE_PRIVATE)
        val array = runCatching { JSONArray(prefs.getString(PREF_PRACTISED, "[]")) }.getOrDefault(JSONArray())
        return List(array.length()) { array.getString(it) }
    }

    fun practised(context: Context, element: String) {
        if (element.isEmpty()) return
        val next = JSONArray(history(context).filterNot { it == element } + element)
        context.getSharedPreferences("michi_sentence_practice", Context.MODE_PRIVATE)
            .edit().putString(PREF_PRACTISED, next.toString()).apply()
    }

    /**
     * Up to [count] sentences of [levels], each on a different element: elements never practised come first,
     * in random order, then those practised longest ago. The session itself is shuffled.
     */
    fun pick(context: Context, levels: List<String>, count: Int): List<PracticeSentence> {
        val all = levels(context)
        val byElement = levels.flatMap { all[it].orEmpty() }.groupBy { it.element }
        val recency = history(context).withIndex().associate { it.value to it.index }
        return byElement.keys.shuffled()
            .sortedBy { recency[it] ?: -1 }     // stable: the shuffle holds among the never practised
            .take(count)
            .map { byElement.getValue(it).random() }
            .shuffled()
    }
}
