// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.translate

import android.content.Context
import com.example.michi.data.repository.americanSpelling
import org.json.JSONObject

/**
 * Bundled translations of the N5-N1 words' meanings (assets/meanings), kept by word: the same
 * English meaning can be translated differently for two words ("light" for 光 or 軽い). en.json holds each word's English
 * meanings, <code>.json their translations in the same order. Other words and languages go through the on-device translator.
 */
object MeaningText {
    private class Table(val code: String, val separator: String, val english: Map<String, List<String>>, val translated: Map<String, List<String>>)

    private lateinit var appContext: Context
    @Volatile private var languages: Set<String> = emptySet()
    @Volatile private var table: Table? = null
    private val lock = Any()

    fun init(context: Context) {
        appContext = context.applicationContext
        languages = runCatching { appContext.assets.list("meanings").orEmpty().map { it.removeSuffix(".json") }.toSet() - "en" }.getOrDefault(emptySet())
        preload()
    }

    /** Loads the chosen language's meanings in the background. */
    fun preload() {
        if (!::appContext.isInitialized || TranslationService.targetCode !in languages) return
        Thread { runCatching { current() } }.start()
    }

    /**
     * The bundled translation of [text], one or several of the meanings of the word [id] ("to meet; to see"), in the chosen
     * language; null when any of them has none.
     */
    fun lookup(id: String, text: String): String? {
        val t = current() ?: return null
        val english = t.english[id] ?: return null
        val translated = t.translated[id]?.takeIf { it.size == english.size } ?: return null
        val parts = text.split(';', '；').map { key(it) }.filter { it.isNotEmpty() }
        if (parts.isEmpty()) return null
        return parts.map { part -> translated.getOrNull(english.indexOf(part)) ?: return null }.distinct().joinToString(t.separator)
    }

    /** The first meanings of the word [id] in the chosen language, whatever English wording asks for them. */
    fun first(id: String, count: Int = 2): String? {
        val t = current() ?: return null
        return t.translated[id]?.distinct()?.take(count)?.joinToString(t.separator)
    }

    /** [text] for places drawn outside the app's own Text (the widget). */
    fun of(id: String, text: String): String = lookup(id, text) ?: text

    private fun key(meaning: String) = meaning.trim().americanSpelling().lowercase()

    private fun current(): Table? {
        val code = TranslationService.targetCode
        if (code !in languages) return null
        table?.let { if (it.code == code) return it }
        synchronized(lock) {
            table?.let { if (it.code == code) return it }
            return runCatching {
                Table(code, when (code) { "fr" -> " ; "; "zh" -> "；"; "ar" -> "؛ "; else -> "; " }, read("en", ::key), read(code) { it })
            }.onFailure { android.util.Log.w("MeaningText", "No meanings for $code", it) }.getOrNull()?.also { table = it }
        }
    }

    private fun read(code: String, change: (String) -> String): Map<String, List<String>> {
        val json = JSONObject(appContext.assets.open("meanings/$code.json").bufferedReader().use { it.readText() })
        val map = HashMap<String, List<String>>(json.length() * 2)
        for (id in json.keys()) map[id] = json.getString(id).split('|').map(change)
        return map
    }
}
