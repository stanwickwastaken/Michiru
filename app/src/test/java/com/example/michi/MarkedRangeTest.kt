// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi

import com.example.michi.ui.screens.grammar.markedRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The red part of a translation is found where it was marked. */
class MarkedRangeTest {
    private fun at(text: String, spec: String) = markedRange(text, spec)?.let { it.first to text.substring(it) }

    @Test fun wholeWordsFirst() {
        assertEquals(4 to "a", at("cat a cat", "a"))
        assertEquals(12 to "est", at("Le reste s'y est", "est").let { it!!.first - 1 to it.second })
    }

    @Test fun theSecondOne() = assertEquals(20 to "Hello", at("A: Hello. B: Oh, hi. Hello!", "Hello#2").let { it!!.first - 1 to it.second })

    @Test fun languagesWithoutSpaces() {
        assertEquals(1 to "是", at("我是学生。", "是"))
        assertEquals(5 to "是", at("这不是书，是笔。", "是#2"))
    }

    @Test fun absent() = assertNull(markedRange("我是学生。", "他"))
}
