// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.data.repository

/** The words the user is studying, to tell whether a writing sentence only uses those. */
class StudiedWords(
    private val dictionaryTexts: Set<String>, private val dictionaryReadings: Set<String>,
    private val texts: Set<String>, private val readings: Set<String>,
    private val ghostTexts: Set<String>, private val ghostReadings: Set<String>
) {
    enum class Fit { NO, YES, WITH_GHOST }

    private fun isKana(text: String) = text.all { it in 'ぁ'..'ヿ' }

    /**
     * Whether every vocabulary clue of a sentence is a word in reviews (ghosted ones count). Clues that are no
     * dictionary word (numbers, names...) are not looked at; a sentence with none that is one does not fit.
     */
    fun fit(clues: List<VocabClue>): Fit {
        var words = 0
        var ghost = false
        for (clue in clues) {
            val forms = listOfNotNull(clue.word, clue.word.removeSuffix("する").takeIf { it != clue.word && it.isNotEmpty() })
            val byText = forms.filter { it in dictionaryTexts }
            val byReading = if (byText.isNotEmpty()) emptyList() else
                (forms.filter(::isKana) + listOfNotNull(clue.reading.takeIf { it.isNotBlank() })).filter { it in dictionaryReadings }
            if (byText.isEmpty() && byReading.isEmpty()) continue
            words++
            if (byText.any { it in texts } || byReading.any { it in readings }) continue
            if (byText.any { it in ghostTexts } || byReading.any { it in ghostReadings }) ghost = true
            else return Fit.NO
        }
        return when {
            words == 0 -> Fit.NO
            ghost -> Fit.WITH_GHOST
            else -> Fit.YES
        }
    }
}
