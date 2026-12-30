// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.data.repository

import com.example.michi.data.kana.KanaText

/** How a word tapped in a sentence is said, and which of its dictionary readings the sentence uses. */
object SpokenForm {
    private fun hasKanji(text: String) = text.any { it in '一'..'鿿' || it == '々' }

    /**
     * The word as it stands in the sentence (来ません, not 来る), written so that the voice cannot misread it: in kana where
     * it has kanji (空いて is すいて or あいて), as it is otherwise. The particles は and へ are written as they sound.
     */
    fun of(annotation: StoryAnnotation): String = of(annotation.surface, readingAsWritten(annotation) ?: annotation.surface, annotation.pos)

    fun of(surface: String, contextualReading: String?, pos: String?): String = when {
        surface == "は" && pos?.startsWith("助詞") == true -> "わ"
        surface == "へ" && pos?.startsWith("助詞") == true -> "え"
        !hasKanji(surface) -> surface
        else -> contextualReading?.takeIf { it.isNotBlank() && !hasKanji(it) } ?: surface
    }

    /**
     * The word's reading in the sentence. A few analysed words carry that of their dictionary form (開いて: ひらく): it is put
     * into the form that is written (ひらいて). Null when it cannot be told for sure.
     */
    fun readingAsWritten(annotation: StoryAnnotation): String? = readingAsWritten(annotation.surface, annotation.contextualReading, annotation.lemma)

    fun readingAsWritten(surface: String, reading: String?, lemma: String?): String? {
        if (reading.isNullOrBlank()) return null
        val ending = surface.takeLastWhile { it in 'ぁ'..'ゖ' }
        if (ending.isEmpty() || !hasKanji(surface) || reading.endsWith(ending)) return reading
        val base = lemma ?: return null
        val baseEnding = base.takeLastWhile { it in 'ぁ'..'ゖ' }
        // The same kanji in both, and a verb whose kanji keep their sound (not 来る: くる, きた).
        if (base.dropLast(baseEnding.length) != surface.dropLast(ending.length) || baseEnding.isEmpty() ||
            !reading.endsWith(baseEnding) || base.endsWith("来る")) return null
        return reading.dropLast(baseEnding.length) + ending
    }

    /**
     * Position in [readings] (dictionary forms) of the one the sentence uses, by its reading there: すいて is すく, not あく.
     * [preferred] is kept unless another one clearly fits better.
     */
    fun readingIndex(readings: List<String>, contextualReading: String?, preferred: Int): Int {
        val kept = preferred.coerceIn(0, (readings.size - 1).coerceAtLeast(0))
        if (readings.size < 2 || contextualReading.isNullOrBlank()) return kept
        val spoken = KanaText.normalize(contextualReading)
        fun fit(reading: String) = reading.split('、', '/', '／', '・', ' ').maxOf { KanaText.normalize(it.trim()).commonPrefixWith(spoken).length }
        val fits = readings.map(::fit)
        val best = fits.max()
        return if (best > fits[kept]) fits.indexOf(best) else kept
    }
}
