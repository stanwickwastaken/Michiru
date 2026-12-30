// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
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

    /** The sentences of [levels] that only use words the user studies, with how each fits. */
    fun studied(context: Context, levels: List<String>, words: StudiedWords): List<Pair<PracticeSentence, StudiedWords.Fit>> =
        levels.flatMap { levels(context)[it].orEmpty() }.map { it to words.fit(it.vocab) }.filter { it.second != StudiedWords.Fit.NO }

    /**
     * Up to [count] sentences of [levels], each on a different element: elements never practised come first,
     * in random order, then those practised longest ago. The session itself is shuffled.
     * With [only] (see [studied]), from those sentences alone: the ones with ghosted words only once the others
     * run out, and several on one element when there are not enough elements.
     */
    fun pick(context: Context, levels: List<String>, count: Int, only: List<Pair<PracticeSentence, StudiedWords.Fit>>? = null): List<PracticeSentence> {
        val recency = history(context).withIndex().associate { it.value to it.index }
        fun order(sentences: List<PracticeSentence>): List<PracticeSentence> {
            val byElement = sentences.groupBy { it.element }.mapValues { it.value.shuffled() }
            val elements = byElement.keys.shuffled().sortedBy { recency[it] ?: -1 }   // stable: the shuffle holds among the never practised
            val rounds = byElement.values.maxOfOrNull { it.size } ?: 0
            return (0 until rounds).flatMap { round -> elements.mapNotNull { byElement.getValue(it).getOrNull(round) } }
        }
        val picked = if (only == null) {
            order(levels.flatMap { levels(context)[it].orEmpty() }).distinctBy { it.element }
        } else {
            order(only.filter { it.second == StudiedWords.Fit.YES }.map { it.first }) +
                order(only.filter { it.second == StudiedWords.Fit.WITH_GHOST }.map { it.first })
        }
        return picked.take(count).shuffled()
    }
}
