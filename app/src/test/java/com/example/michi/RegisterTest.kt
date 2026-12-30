// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi

import com.example.michi.data.japanese.AlternateWordings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** "Write sentences" takes any register for the same sentence, and nothing else. */
class RegisterTest {
    private fun same(typed: String, sentence: String) = AlternateWordings.accepts(typed, sentence, emptyList())
    private fun yes(typed: String, sentence: String) = assertTrue("$typed for $sentence", same(typed, sentence))
    private fun no(typed: String, sentence: String) = assertFalse("$typed for $sentence", same(typed, sentence))

    @Test fun nounEndings() {
        for (typed in listOf("いい天気だ", "いい天気だね", "いい天気ですね。", "いい天気だよ", "いい天気")) yes(typed, "いい天気ですね。")
        yes("学生だ", "私は学生です。"); yes("私は学生ですよ", "私は学生だ。")
        yes("昨日は雨だった", "昨日は雨でした。")
        yes("kinou wa ame datta", "昨日は雨でした。")
        yes("わたしはがくせいだ", "私は学生です。")
    }

    @Test fun verbs() {
        yes("明日行く", "明日行きます。"); yes("明日行きます", "明日行く。")
        yes("もう食べた", "もう食べました。"); yes("今日は行かない", "今日は行きません。")
        yes("昨日は寝なかった", "昨日は寝ませんでした。")
        yes("一緒に食べよう", "一緒に食べましょう。")
        yes("ここに名前を書いて", "ここに名前を書いてください。")
        yes("雨だから、家にいる", "雨ですから、家にいます。")
        yes("もうたべたよ", "もう食べました。")
    }

    @Test fun adjectivesAndQuestions() {
        yes("この本はおもしろい", "この本はおもしろいです。"); yes("この本はおもしろいですね", "この本はおもしろい。")
        yes("明日行く？", "明日行きますか。"); yes("明日行きますか", "明日行く？")
        no("明日行きます", "明日行きますか。"); no("明日行きますか", "明日行きます。")
    }

    @Test fun otherSentencesStayWrong() {
        no("明日行った", "明日行きます。"); no("明日行かない", "明日行きます。")
        no("今日行きます", "明日行きます。"); no("私は先生です", "私は学生です。")
        no("いい天気だった", "いい天気ですね。")
    }

    @Test fun theOtherRegisterIsShown() {
        assertEquals("私は学生だ。", AlternateWordings.otherRegister("私は学生です。")?.text)
        assertEquals("明日行きます。", AlternateWordings.otherRegister("明日行く。")?.text)
        assertEquals("明日行く？", AlternateWordings.otherRegister("明日行きますか。")?.text)
        assertEquals("Polite", AlternateWordings.otherRegister("もう食べた。")?.label)
        assertEquals(null, AlternateWordings.otherRegister("はい。"))
    }
}
