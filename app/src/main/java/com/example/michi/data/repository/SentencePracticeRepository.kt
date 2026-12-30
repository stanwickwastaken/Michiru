// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.data.repository

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Sentences the user chose to practice again, with how the last attempts went. Those added from a sentence analysis
 * are in their own set ([inAdded]); any sentence can also be in "My list" ([mine]), one of the added ones in both.
 */
data class SavedSentence(
    val ja: String, val en: String, val target: String, val seen: Int, val good: Int, val lastGood: Boolean?,
    val inAdded: Boolean = false, val mine: Boolean = true, val vocab: List<VocabClue> = emptyList(),
    /** Written by the user, so it can be edited. */
    val written: Boolean = false
)

class SentencePracticeRepository(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("michi_sentence_practice", Context.MODE_PRIVATE)

    // "last", written before 1.5, always said that the try had failed: it is not read any more.
    private fun all(): List<SavedSentence> {
        val array = runCatching { JSONArray(prefs.getString("saved", "[]")) }.getOrDefault(JSONArray())
        return List(array.length()) { i ->
            val o = array.getJSONObject(i)
            val vocab = o.optJSONArray("vocab") ?: JSONArray()
            SavedSentence(o.getString("ja"), o.optString("en"), o.optString("target"), o.optInt("seen"), o.optInt("good"),
                if (o.has("lastTry")) o.optBoolean("lastTry") else null, o.optBoolean("added") || o.optBoolean("analysis"),
                o.optBoolean("mine", !o.optBoolean("added")),
                // Saved before this was noted: the user's own have no element and came from nowhere else.
                written = o.optBoolean("written", o.optString("target").isEmpty() && !o.optBoolean("added") && !o.optBoolean("analysis")),
                vocab = List(vocab.length()) { v -> vocab.getJSONObject(v).let { VocabClue(it.optString("w"), it.optString("r"), it.optString("m")) } })
        }
    }

    /** "My list". */
    fun saved(): List<SavedSentence> = all().filter { it.mine }

    /** Those added from sentence analyses. */
    fun added(): List<SavedSentence> = all().filter { it.inAdded }

    private fun write(list: List<SavedSentence>) {
        val array = JSONArray()
        list.forEach {
            array.put(JSONObject().put("ja", it.ja).put("en", it.en).put("target", it.target).put("seen", it.seen).put("good", it.good)
                .also { o ->
                    it.lastGood?.let { v -> o.put("lastTry", v) }
                    if (it.inAdded) o.put("added", true)
                    o.put("mine", it.mine)
                    o.put("written", it.written)
                    if (it.vocab.isNotEmpty()) o.put("vocab", JSONArray(it.vocab.map { v -> JSONObject().put("w", v.word).put("r", v.reading).put("m", v.meaning) }))
                })
        }
        prefs.edit().putString("saved", array.toString()).apply()
    }

    /** In "My list". */
    fun isSaved(ja: String) = saved().any { it.ja == ja }

    private fun update(ja: String, change: (SavedSentence) -> SavedSentence) =
        // One that is in neither set any more is forgotten.
        write(all().mapNotNull { if (it.ja != ja) it else change(it).takeIf { c -> c.mine || c.inAdded } })

    fun addToMyList(ja: String) = update(ja) { it.copy(mine = true) }

    fun removeFromMyList(ja: String) = update(ja) { it.copy(mine = false) }

    fun removeFromAdded(ja: String) = update(ja) { it.copy(inAdded = false) }

    /** Keeps a sentence in "My list", or takes it out of it. */
    fun toggle(sentence: PracticeSentence): Boolean {
        val old = find(sentence.ja)
        return when {
            old == null -> { write(all() + SavedSentence(sentence.ja, sentence.en, sentence.target, 0, 0, null)); true }
            old.mine -> { removeFromMyList(old.ja); false }
            else -> { addToMyList(old.ja); true }
        }
    }

    /** In either set. */
    fun has(ja: String) = all().any { it.ja == ja }

    /** From a sentence analysis, into the set of added sentences. */
    fun add(ja: String, en: String, vocab: List<VocabClue>) {
        if (!has(ja)) write(all() + SavedSentence(ja, en, "", 0, 0, null, inAdded = true, mine = false, vocab = vocab))
    }

    /** A sentence the user wrote; [replacing] is the Japanese of the one being edited. */
    fun put(ja: String, en: String, replacing: String? = null) {
        val list = all()
        val old = list.firstOrNull { it.ja == (replacing ?: ja) }
        // The score stays while the Japanese is unchanged.
        val entry = if (old != null && old.ja == ja) old.copy(en = en, mine = true) else SavedSentence(ja, en, "", 0, 0, null, written = true)
        val rest = list.filterNot { it.ja == ja || it.ja == replacing }
        val at = list.indexOfFirst { it.ja == old?.ja }.takeIf { it >= 0 }?.coerceAtMost(rest.size) ?: rest.size
        write(rest.toMutableList().apply { add(at, entry) })
    }

    fun delete(ja: String) = write(all().filterNot { it.ja == ja })

    fun find(ja: String): SavedSentence? = all().firstOrNull { it.ja == ja }

    /** Remembers how an attempt went for a saved sentence. */
    fun record(ja: String, good: Boolean) =
        update(ja) { it.copy(seen = it.seen + 1, good = it.good + if (good) 1 else 0, lastGood = good) }

    /** Takes a recorded attempt back: the score as it was before it. */
    fun restoreScore(before: SavedSentence) = update(before.ja) { it.copy(seen = before.seen, good = before.good, lastGood = before.lastGood) }
}
