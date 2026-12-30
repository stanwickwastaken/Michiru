// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.data.repository

import android.content.Context
import org.json.JSONObject

/**
 * Words met in the stories and example sentences that the dictionary lacks, each in its dictionary form
 * (assets/dictionary_extra.json: "word": [reading, meaning, 1 if it can be searched, other spelling]). The others (names,
 * conjugated forms, phrases) are only there to correct an entry saved from a sentence. Where the same word is also
 * written another way, the one of the two that is kept is named ([Word.keptAs]) and stands for this one everywhere.
 */
object DictionaryExtra {
    class Word(val text: String, val reading: String, val meaning: String, val searchable: Boolean, val keptAs: String? = null)

    private var appContext: Context? = null

    fun init(context: Context) { appContext = context.applicationContext }

    private val words: Map<String, Word> by lazy {
        runCatching {
            val root = JSONObject(appContext!!.assets.open("dictionary_extra.json").bufferedReader().use { it.readText() })
            LinkedHashMap<String, Word>(root.length() * 2).apply {
                root.keys().forEach { key ->
                    val a = root.getJSONArray(key)
                    put(key, Word(key, a.getString(0), a.getString(1), a.getInt(2) == 1, a.optString(3).takeIf { it.isNotEmpty() }))
                }
            }
        }.getOrDefault(emptyMap())
    }

    fun preload() { words.size }

    operator fun get(text: String): Word? = words[text]

    /**
     * Whether an entry carries the reading or meaning of one sentence instead of the word's own
     * (あいさつする read あいさつしました, "greeted").
     */
    fun isInflected(word: Word, reading: String?, meaning: String?): Boolean =
        (!reading.isNullOrBlank() && reading != word.reading) ||
            (word.meaning.startsWith("to ") && meaning?.startsWith("to ") != true)

    /** Searchable words whose text, reading or meaning contains one of [queries]. */
    fun search(queries: List<String>, limit: Int): List<Word> {
        val wanted = queries.filter { it.isNotBlank() }.distinct()
        if (wanted.isEmpty()) return emptyList()
        fun rank(w: Word) = when {
            wanted.any { w.text == it || w.reading == it } -> 0
            wanted.any { w.text.startsWith(it) || w.reading.startsWith(it) } -> 1
            else -> 2
        }
        return words.values.filter { w ->
            w.searchable && wanted.any { w.text.contains(it) || w.reading.contains(it) || w.meaning.contains(it, ignoreCase = true) }
        }.sortedBy(::rank).take(limit)
    }
}
