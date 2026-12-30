// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi

import com.example.michi.data.japanese.AnswerCheck
import com.example.michi.data.repository.SpokenForm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpokenFormTest {
    @Test fun saidAsWritten() {
        assertEquals("きません", SpokenForm.of("来ません", "きません", "動詞-非自立可能"))
        assertEquals("すいて", SpokenForm.of("空いて", "すいて", "動詞-一般"))
        assertEquals("できました", SpokenForm.of("できました", "できました", "動詞-一般"))
        assertEquals("カメラ", SpokenForm.of("カメラ", "かめら", "名詞-普通名詞"))
        assertEquals("わ", SpokenForm.of("は", "は", "助詞-係助詞"))
        assertEquals("来ません", SpokenForm.of("来ません", null, null))
    }

    @Test fun dictionaryReadingIsPutInTheWrittenForm() {
        assertEquals("ひらいて", SpokenForm.readingAsWritten("開いて", "ひらく", "開く"))
        assertEquals("めをさました", SpokenForm.readingAsWritten("目を覚ました", "めをさます", "目を覚ます"))
        assertEquals("みなれて", SpokenForm.readingAsWritten("見慣れて", "みなれる", "見慣れる"))
        assertEquals("すいて", SpokenForm.readingAsWritten("空いて", "すいて", "空く"))
        assertEquals("がっこう", SpokenForm.readingAsWritten("学校", "がっこう", "学校"))
        assertEquals(null, SpokenForm.readingAsWritten("やって来ました", "やってくる", "やって来る"))
        assertEquals(null, SpokenForm.readingAsWritten("来た", "き", "来る"))
    }

    @Test fun readingOfTheSentenceComesFirst() {
        assertEquals(1, SpokenForm.readingIndex(listOf("あく", "すく"), "すいて", 0))
        assertEquals(0, SpokenForm.readingIndex(listOf("あく", "すく"), "あいて", 0))
        assertEquals(1, SpokenForm.readingIndex(listOf("あく", "ひらく"), "ひらきました", 0))
        assertEquals(1, SpokenForm.readingIndex(listOf("くる", "きたる"), "しらない", 1))   // nothing fits: the data's choice
        assertEquals(0, SpokenForm.readingIndex(listOf("いい", "よい"), "いい", 0))
        assertEquals(0, SpokenForm.readingIndex(emptyList(), "すいて", 3))
    }

    @Test fun otherAnswersMatchInKanaAndRomaji() {
        assertTrue(AnswerCheck.matches("nakyaikemasen", "なきゃいけません", listOf("なきゃいけません")))
        assertTrue(AnswerCheck.matches("いかなければならない", "行かなければならない", listOf("いかなければならない")))
        assertFalse(AnswerCheck.matches("いかない", "行かなければならない", listOf("いかなければならない")))
    }
}
