// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi

import com.example.michi.data.japanese.AlternateWordings
import com.example.michi.data.japanese.AnswerCheck
import com.example.michi.data.kana.KanaText
import com.example.michi.ui.screens.grammar.kanaGuide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WritingPracticeTest {
    @Test
    fun everyGuideEntryTypesAsSaid() {
        kanaGuide.flatMap { it.examples }.forEach { (romaji, kana) ->
            assertEquals(romaji, kana, KanaText.romajiToHiragana(romaji))
        }
    }

    @Test
    fun typedAnswers() {
        assertTrue(AnswerCheck.matches("nomimasu", "飲みます", listOf("のみます")))
        assertTrue(AnswerCheck.matches("のみます", "飲みます", listOf("のみます")))
        assertTrue(AnswerCheck.matches("飲みます", "飲みます", listOf("のみます")))
        assertTrue(AnswerCheck.matches("desu", "です", listOf("です")))
        assertTrue(AnswerCheck.matches("dewa arimasen", "ではありません", listOf("ではありません")))
        assertTrue(AnswerCheck.matches("to issho ni", "と一緒に", listOf("といっしょに")))
        assertTrue(AnswerCheck.matches("wa", "は", listOf("は")))
        assertFalse(AnswerCheck.matches("masu", "です", listOf("です")))
        assertFalse(AnswerCheck.matches(" 。", "です", listOf("です")))
    }

    private fun texts(sentence: String) = AlternateWordings.of(sentence).associate { it.label to it.text }

    @Test
    fun wordings() {
        assertEquals("友達に会う。", texts("友達に会います。")["Casual"])
        assertEquals("駅で母に会った。", texts("駅で母に会いました。")["Casual"])
        assertEquals("学校へ行かなかった。", texts("学校へ行きませんでした。")["Casual"])
        assertEquals("京都へ行った。", texts("京都へ行きました。")["Casual"])
        assertEquals("本を読まないよ。", texts("本を読みませんよ。")["Casual"])
        assertEquals("私は学生だ。", texts("私は学生です。")["Casual"])
        assertEquals("この本は高い。", texts("この本は高いです。")["Casual"])
        assertEquals("友達に会います。", texts("友達に会う。")["Polite"])
        assertEquals("パンを食べました。", texts("パンを食べた。")["Polite"])
        assertEquals("雨が降ってる。", texts("雨が降っている。")["Spoken"])
        assertEquals("学生です。", texts("私は学生です。")["Without 私は"])
        assertEquals(null, texts("これは何ですか。")["Casual"])
    }

    @Test
    fun acceptedAnswers() {
        fun ok(typed: String, sentence: String) = AlternateWordings.accepts(typed, sentence, AlternateWordings.of(sentence))
        assertTrue(ok("watashi ha gakusei desu", "私は学生です。"))
        assertTrue(ok("がくせいだ", "私は学生です。"))
        assertTrue(ok("tomodachi ni aimasu", "友達に会います。"))
        assertFalse(ok("tomodachi ni aimashita", "友達に会います。"))
    }
}
