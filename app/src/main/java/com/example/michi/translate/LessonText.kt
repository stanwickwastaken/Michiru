// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.translate

import android.content.Context
import org.json.JSONObject

/**
 * Bundled translations of the grammar and expression lessons (assets/lesson_text/<code>.json, made with
 * tools/lesson_i18n). Keys are a 64-bit FNV-1a hash of the trimmed English text, so the file holds only the
 * translations. For a language with a file, a lesson text found here is shown as it is, without the machine
 * translator; other languages and other texts are not affected.
 */
object LessonText {
    private lateinit var appContext: Context
    @Volatile private var languages: Set<String> = emptySet()
    @Volatile private var table: Pair<String, Map<Long, String>>? = null
    private val lock = Any()

    fun init(context: Context) {
        appContext = context.applicationContext
        languages = runCatching { appContext.assets.list("lesson_text").orEmpty().filter { it.endsWith(".json") }.map { it.removeSuffix(".json") }.toSet() }
            .getOrDefault(emptySet())
        preload()
    }

    /** Loads the chosen language's file in the background. */
    fun preload() {
        if (!::appContext.isInitialized || TranslationService.targetCode !in languages) return
        Thread { runCatching { tableFor(TranslationService.targetCode) } }.start()
    }

    /** The bundled translation of lesson [text] in the chosen language, or null. */
    fun lookup(text: String): String? {
        val code = TranslationService.targetCode
        if (code !in languages || !::appContext.isInitialized || text.length < 2) return null
        val t = tableFor(code) ?: return null
        return t[fnv1a64(text.trim())]
    }

    @Volatile private var marks: Pair<String, JSONObject>? = null

    /**
     * What stands, in the bundled translation of a lesson sentence, for the studied part [target] of [ja]
     * (assets/lesson_marks/<code>.json, made with tools/lesson_marks). Empty where nothing does, or for another language.
     */
    fun marksOf(ja: String, target: String): List<String> {
        val code = TranslationService.targetCode
        if (code !in languages || !::appContext.isInitialized) return emptyList()
        val table = marks?.takeIf { it.first == code }?.second ?: synchronized(lock) {
            marks?.takeIf { it.first == code }?.second ?: runCatching {
                JSONObject(appContext.assets.open("lesson_marks/$code.json").bufferedReader().use { it.readText() })
            }.getOrDefault(JSONObject()).also { marks = code to it }
        }
        return table.optString(java.lang.Long.toHexString(fnv1a64("$ja|$target")).padStart(16, '0')).split('|').filter { it.isNotEmpty() }
    }

    private fun tableFor(code: String): Map<Long, String>? {
        table?.let { if (it.first == code) return it.second }
        synchronized(lock) {
            table?.let { if (it.first == code) return it.second }
            val loaded = runCatching {
                val obj = JSONObject(appContext.assets.open("lesson_text/$code.json").bufferedReader().use { it.readText() })
                val map = HashMap<Long, String>(obj.length() * 2)
                for (key in obj.keys()) map[java.lang.Long.parseUnsignedLong(key, 16)] = obj.getString(key)
                map as Map<Long, String>
            }.onFailure { android.util.Log.w("LessonText", "No lesson translation for $code", it) }.getOrNull() ?: return null
            table = code to loaded
            return loaded
        }
    }

    /** 64-bit FNV-1a over the UTF-8 bytes (same as tools/lesson_i18n/extract.py). */
    private fun fnv1a64(s: String): Long {
        var h = -0x340d631b7bdddcdbL   // 0xcbf29ce484222325
        for (b in s.toByteArray(Charsets.UTF_8)) {
            h = h xor (b.toLong() and 0xff)
            h *= 0x100000001b3L
        }
        return h
    }
}
