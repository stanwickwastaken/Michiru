// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.data.repository

import com.atilika.kuromoji.ipadic.Tokenizer

/**
 * Context-aware Japanese reading lookup using Kuromoji/IPADIC.
 * Token readings are returned in hiragana for furigana display.
 * This is a dictionary analyzer, not the Android TTS engine's private reading output.
 */
object JapaneseReadingAnalyzer {
    data class TokenReading(
        val start: Int,
        val end: Int,
        val surface: String,
        val reading: String?
    )

    private val tokenizer: Tokenizer by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { Tokenizer() }

    private val tokenCache = object : LinkedHashMap<String, List<TokenReading>>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<TokenReading>>?): Boolean = size > 600
    }

    /** Loads the analyzer's dictionary ahead of its first use (slow once). Call off the UI thread. */
    fun warmUp() { tokenize("準備しておく") }

    fun tokenize(text: String): List<TokenReading> {
        if (text.isEmpty()) return emptyList()
        // A cached sentence does not wait for an analysis running in the background.
        synchronized(tokenCache) { tokenCache[text]?.let { return it } }
        return analyze(text).also { synchronized(tokenCache) { tokenCache[text] = it } }
    }

    @Synchronized
    private fun analyze(text: String): List<TokenReading> {
        val result = mutableListOf<TokenReading>()
        var searchFrom = 0
        for (token in tokenizer.tokenize(text)) {
            val surface = token.surface ?: continue
            if (surface.isEmpty()) continue
            val start = text.indexOf(surface, searchFrom)
            if (start < 0) continue
            val rawReading = token.reading
            val reading = rawReading
                ?.takeIf { it.isNotBlank() && it != "*" }
                ?.let(::katakanaToHiragana)
            result += TokenReading(start, start + surface.length, surface, reading)
            searchFrom = start + surface.length
        }
        return result
    }

    data class Morpheme(
        val surface: String,
        val base: String,
        val pos: String,
        val posDetail: String,
        val conjugationType: String,
        val conjugationForm: String,
        /** Hiragana. */
        val reading: String
    )

    /** The full morphological analysis, for code that rewrites or compares sentences. */
    @Synchronized
    fun morphemes(text: String): List<Morpheme> = tokenizer.tokenize(text).map { token ->
        val surface = token.surface.orEmpty()
        Morpheme(
            surface = surface,
            base = token.baseForm?.takeIf { it != "*" } ?: surface,
            pos = token.partOfSpeechLevel1.orEmpty(),
            posDetail = token.partOfSpeechLevel2.orEmpty(),
            conjugationType = token.conjugationType.orEmpty(),
            conjugationForm = token.conjugationForm.orEmpty(),
            reading = katakanaToHiragana(token.reading?.takeIf { it.isNotBlank() && it != "*" } ?: surface)
        )
    }

    /** Hiragana reading of a short piece of text. */
    fun reading(text: String): String = morphemes(text).joinToString("") { it.reading }

    /** Returns a reading only when analyzer tokens exactly cover the requested text range. */
    fun readingForRange(
        text: String,
        start: Int,
        end: Int,
        tokens: List<TokenReading> = tokenize(text)
    ): String? {
        if (start < 0 || end <= start || end > text.length) return null
        val overlapping = tokens.filter { it.start < end && it.end > start }
        if (overlapping.isEmpty()) return null
        if (overlapping.first().start != start || overlapping.last().end != end) return null
        if (overlapping.zipWithNext().any { (left, right) -> left.end != right.start }) return null
        if (overlapping.joinToString("") { it.surface } != text.substring(start, end)) return null
        if (overlapping.any { it.reading.isNullOrBlank() }) return null
        return overlapping.joinToString("") { it.reading!! }
    }

    private fun katakanaToHiragana(value: String): String = buildString(value.length) {
        value.forEach { character ->
            append(
                if (character.code in 0x30A1..0x30F6) {
                    (character.code - 0x60).toChar()
                } else {
                    character
                }
            )
        }
    }
}
