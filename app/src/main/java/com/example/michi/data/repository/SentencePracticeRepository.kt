package com.example.michi.data.repository

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Sentences the user chose to practice again, with how the last attempts went. */
data class SavedSentence(val ja: String, val en: String, val target: String, val seen: Int, val good: Int, val lastGood: Boolean?)

class SentencePracticeRepository(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("michi_sentence_practice", Context.MODE_PRIVATE)

    fun saved(): List<SavedSentence> {
        val array = runCatching { JSONArray(prefs.getString("saved", "[]")) }.getOrDefault(JSONArray())
        return List(array.length()) { i ->
            val o = array.getJSONObject(i)
            SavedSentence(o.getString("ja"), o.optString("en"), o.optString("target"), o.optInt("seen"), o.optInt("good"),
                if (o.has("last")) o.optBoolean("last") else null)
        }
    }

    private fun write(list: List<SavedSentence>) {
        val array = JSONArray()
        list.forEach {
            array.put(JSONObject().put("ja", it.ja).put("en", it.en).put("target", it.target).put("seen", it.seen).put("good", it.good)
                .also { o -> it.lastGood?.let { v -> o.put("last", v) } })
        }
        prefs.edit().putString("saved", array.toString()).apply()
    }

    fun isSaved(ja: String) = saved().any { it.ja == ja }

    fun toggle(sentence: PracticeSentence): Boolean {
        val list = saved()
        return if (list.any { it.ja == sentence.ja }) { write(list.filterNot { it.ja == sentence.ja }); false }
        else { write(list + SavedSentence(sentence.ja, sentence.en, sentence.target, 0, 0, null)); true }
    }

    /** A sentence the user wrote; [replacing] is the Japanese of the one being edited. */
    fun put(ja: String, en: String, replacing: String? = null) {
        val list = saved()
        val old = list.firstOrNull { it.ja == (replacing ?: ja) }
        // The score stays while the Japanese is unchanged.
        val entry = if (old != null && old.ja == ja) old.copy(en = en) else SavedSentence(ja, en, "", 0, 0, null)
        val rest = list.filterNot { it.ja == ja || it.ja == replacing }
        val at = list.indexOfFirst { it.ja == old?.ja }.takeIf { it >= 0 }?.coerceAtMost(rest.size) ?: rest.size
        write(rest.toMutableList().apply { add(at, entry) })
    }

    fun remove(ja: String) = write(saved().filterNot { it.ja == ja })

    /** Remembers how an attempt went for a saved sentence. */
    fun record(ja: String, good: Boolean) {
        write(saved().map { if (it.ja == ja) it.copy(seen = it.seen + 1, good = it.good + if (good) 1 else 0, lastGood = good) else it })
    }
}
