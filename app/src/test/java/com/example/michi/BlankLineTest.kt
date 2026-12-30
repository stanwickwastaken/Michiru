// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import com.example.michi.translate.joinedBlanks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class BlankLineTest {
    @Test fun blankIsOneUnderlinedStretch() {
        val source = AnnotatedString("not as ___ as", listOf(AnnotatedString.Range(SpanStyle(fontWeight = FontWeight.Bold), 0, 3)))
        val shown = joinedBlanks(source)
        assertFalse('_' in shown.text)
        assertEquals(source.text.length, shown.text.length)
        val line = shown.spanStyles.single { it.item.textDecoration == TextDecoration.Underline }
        assertEquals(7 to 10, line.start to line.end)
        assertEquals(1, shown.spanStyles.count { it.item.fontWeight == FontWeight.Bold })
    }

    @Test fun otherTextIsUntouched() = assertEquals("a_b ほど", joinedBlanks(AnnotatedString("a_b ほど")).text)
}
