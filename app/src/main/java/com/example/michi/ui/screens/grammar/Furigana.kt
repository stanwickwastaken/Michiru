// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.screens.grammar

/** A reading to draw over the characters [start] until [end]. */
internal data class Ruby(val start: Int, val end: Int, val reading: String)

private fun hira(c: Char) = if (c.code in 0x30A1..0x30F6) (c.code - 0x60).toChar() else c
private fun isKana(c: Char) = c.code in 0x3041..0x3096 || c.code in 0x30A1..0x30FA || c == 'ー'

/** Kanji, numbers and letters: what a reading is written over. */
private fun needsReading(c: Char) =
    c in '\u4E00'..'\u9FFF' || c in '\u3400'..'\u4DBF' || c == '々' || c == '〆' || c.isDigit() || c in 'A'..'Z' || c in 'a'..'z' || c in 'Ａ'..'ｚ'

/**
 * Places a given kana [reading] of the whole [text] over its kanji: the kana and punctuation of
 * the text are matched in the reading, what is in between belongs to the kanji. Null when they do not fit.
 */
internal fun alignRubies(text: String, reading: String): List<Ruby>? {
    val runs = ArrayList<IntRange>()
    val pattern = StringBuilder()
    var i = 0
    while (i < text.length) {
        val c = text[i]
        if (needsReading(c)) {
            var end = i + 1
            while (end < text.length && needsReading(text[end])) end++
            runs.add(i until end)
            pattern.append("(.+?)")
            i = end
            continue
        }
        val literal = Regex.escape(hira(c).toString())
        if (isKana(c)) pattern.append(literal) else pattern.append("(?:").append(literal).append(")?")
        i++
    }
    val normal = reading.map(::hira).joinToString("")
    val match = Regex(pattern.toString()).matchEntire(normal) ?: return null
    return runs.mapIndexedNotNull { index, run ->
        val kana = match.groupValues[index + 1]
        // "A:" and other labels are read as written.
        if (kana == text.substring(run.first, run.last + 1)) null else Ruby(run.first, run.last + 1, kana)
    }
}
