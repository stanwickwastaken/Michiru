// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.screens.grammar

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.example.michi.data.kana.KanaText

/**
 * Romaji-to-kana typing for a text field. The keyboard's value is handed back untouched unless something really
 * turns into kana: rewriting it on every event interrupts the keyboard (nothing more can be typed). Only the text
 * before the cursor and what follows it are kept apart, so the cursor stays where the user is typing.
 */
internal fun liveKanaInput(previous: TextFieldValue, value: TextFieldValue, noSpaces: Boolean = false): TextFieldValue {
    if (value.text == previous.text) return value
    fun clean(s: String) = if (noSpaces) s.filterNot { it.isWhitespace() } else s
    val cursor = value.selection.end.coerceIn(0, value.text.length)
    val head = clean(KanaText.liveRomaji(value.text.substring(0, cursor)))
    val result = head + clean(value.text.substring(cursor))
    return if (result == value.text) value else TextFieldValue(result, TextRange(head.length))
}
