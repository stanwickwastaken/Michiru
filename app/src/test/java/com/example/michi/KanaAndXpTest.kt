// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi

import com.example.michi.data.kana.KanaData
import com.example.michi.data.kana.KanaText
import com.example.michi.data.repository.XpRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KanaAndXpTest {
    @Test fun romajiConversion() {
        assertEquals("こんにちは", KanaText.romajiToHiragana("konnichiha"))
        assertEquals("こんな", KanaText.romajiToHiragana("konna"))
        assertEquals("がっこう", KanaText.romajiToHiragana("gakkou"))
        assertEquals("きって", KanaText.romajiToHiragana("kitte"))
        assertEquals("まっちゃ", KanaText.romajiToHiragana("matcha"))
        assertEquals("しんぶん", KanaText.romajiToHiragana("shinbun"))
        assertEquals("きんようび", KanaText.romajiToHiragana("kin'youbi"))
        assertEquals("じゅぎょう", KanaText.romajiToHiragana("jugyou"))
    }

    @Test fun lenientMatching() {
        assertTrue(KanaText.matches("kare-", "カレー"))
        assertTrue(KanaText.matches("karee", "カレー"))
        assertTrue(KanaText.matches("pa-ti-", "パーティー"))
        assertTrue(KanaText.matches("paatii", "パーティー"))
        assertTrue(KanaText.matches("erebe-ta-", "エレベーター"))
        assertTrue(KanaText.matches("anata", "あなた"))
        assertTrue(KanaText.matches("sukoshi", "すこし"))
        assertTrue(KanaText.matches("sukosi", "すこし"))
        assertTrue(KanaText.matches("Kamera", "カメラ"))
        assertTrue(KanaText.matches("chotto", "ちょっと"))
        assertTrue(KanaText.matches("tsuzuku", "つづく"))
        assertTrue(KanaText.matches("fairu", "ファイル"))
        assertTrue(KanaText.matches("terebi", "テレビ"))
        assertFalse(KanaText.matches("kamara", "カメラ"))
        assertFalse(KanaText.matches("", "カメラ"))
    }

    @Test fun romajiDisplay() {
        assertEquals("karē", KanaText.toRomaji("カレー"))
        assertEquals("gakkou", KanaText.toRomaji("がっこう"))
        assertEquals("matcha", KanaText.toRomaji("まっちゃ"))
        assertEquals("kin'youbi", KanaText.toRomaji("きんようび"))
        assertEquals("shashin", KanaText.toRomaji("しゃしん"))
    }

    @Test fun kanaTables() {
        assertEquals(46, KanaData.hiraganaRows.filter { it.variant.name == "MONOGRAPH" }.sumOf { it.kana.size })
        assertEquals(25, KanaData.hiraganaRows.filter { it.variant.name == "DIACRITIC" }.sumOf { it.kana.size })
        assertEquals(33, KanaData.hiraganaRows.filter { it.variant.name == "DIGRAPH" }.sumOf { it.kana.size })
        assertEquals("シ", KanaData.katakanaRows.flatMap { it.kana }.first { it.answer == "shi" }.text)
        assertEquals(KanaData.all.size, KanaData.all.map { it.id }.toSet().size)
    }

    @Test fun xpCurve() {
        assertEquals(100, XpRules.xpForLevel(1))
        assertTrue(XpRules.xpForLevel(10) > XpRules.xpForLevel(2))
        val (level, inLevel, next) = XpRules.levelFromTotal(XpRules.xpForLevel(1) + XpRules.xpForLevel(2) + 7)
        assertEquals(3, level); assertEquals(7, inLevel); assertEquals(XpRules.xpForLevel(3), next)
        println((1..25).joinToString { "L$it=${XpRules.xpForLevel(it)}" })
    }
}
