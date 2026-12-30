// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.data.japanese

import com.example.michi.data.kana.KanaText

/** Comparing a typed Japanese answer (kana, kanji or romaji) with what was expected. */
object AnswerCheck {
    private const val IGNORED = " 　。、，．,.!?！？「」『』…～〜・"

    fun clean(text: String): String = text.filterNot { it.isWhitespace() || it in IGNORED }

    private fun hasRomaji(text: String) = text.any { it in 'a'..'z' || it in 'A'..'Z' }

    /** The typed text in comparison form, any romaji turned into kana. */
    fun typedForm(typed: String): String {
        val cleaned = clean(typed)
        return KanaText.normalize(if (hasRomaji(cleaned)) KanaText.romajiToHiragana(cleaned) else cleaned)
    }

    /** Particles are often typed as they sound: "dewa" for では, "e" for へ. */
    private fun spoken(kana: String): String = when (kana) {
        "は" -> "わ"
        "へ" -> "え"
        else -> kana.replace("では", "でわ").replace("には", "にわ").replace("とは", "とわ")
    }

    /** True when [typed] is [written] itself or one of its kana [readings]. */
    fun matches(typed: String, written: String, readings: List<String>): Boolean {
        if (clean(typed).isEmpty()) return false
        if (clean(typed) == clean(written)) return true
        val form = typedForm(typed)
        return (readings + written).any { expected ->
            val e = clean(expected)
            form == KanaText.normalize(e) || (hasRomaji(typed) && form == KanaText.normalize(spoken(e))) ||
                ('ー' in e && form == KanaText.normalize(e.replace('ー', 'っ')))   // "teppu" for テープ
        }
    }
}
