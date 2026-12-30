// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi

import com.example.michi.ui.screens.grammar.alignRubies
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FuriganaAlignTest {
    @Test
    fun readingsGoOverTheKanji() {
        val rubies = alignRubies("今日はめっちゃ暑いね。", "きょうはめっちゃあついね。")!!
        assertEquals(listOf("きょう", "あつ"), rubies.map { it.reading })
        assertEquals(listOf(0, 7), rubies.map { it.start })
    }

    @Test
    fun expressionReadingsFit() {
        val text = File("src/main/assets/expression_lessons.json").readText()
        val pairs = Regex("\"(?:jp|ja)\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"\\s*,\\s*\"reading\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
            .findAll(text).map { it.groupValues[1].replace("\\n", "\n") to it.groupValues[2].replace("\\n", "\n") }.toList()
        val misses = pairs.filter { alignRubies(it.first, it.second) == null }
        println("furigana: ${misses.size} of ${pairs.size} fall back to the analyser")
        misses.take(15).forEach { println("${it.first} | ${it.second}") }
        assertTrue(pairs.size > 500 && misses.size < pairs.size / 50)
    }
}
