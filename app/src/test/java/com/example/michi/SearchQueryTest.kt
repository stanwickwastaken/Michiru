// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi

import com.example.michi.data.kana.KanaText
import com.example.michi.data.model.ReviewRelease
import com.example.michi.data.repository.ReviewClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class SearchQueryTest {
    private fun finds(typed: String, reading: String) {
        val (kana, form) = KanaText.searchQuery(typed)
        assertTrue("$typed looks for $kana, not in $reading", kana in KanaText.toHiragana(reading))
        assertTrue("$typed gives $form", form!! in KanaText.searchForm(reading))
    }

    @Test fun wordsAreFoundByTheirRomaji() {
        finds("minna", "みんな"); finds("konnichi", "こんにちは"); finds("matcha", "まっちゃ"); finds("maccha", "まっちゃ")
        finds("kon'ya", "こんや"); finds("onna", "おんな"); finds("gakkou", "がっこう"); finds("ko-hi-", "コーヒー"); finds("sya", "しゃしん")
        finds("honn", "ほん"); finds("zenbu", "ぜんぶ")
    }

    @Test fun wordsAreFoundWhileTyping() {
        "tabemasu".indices.forEach { finds("tabemasu".take(it + 1), "たべます") }
        finds("konny", "こんにゃく"); finds("gakk", "がっこう"); finds("matc", "まっちゃ")
    }

    @Test fun reviewsAreReleasedByTheWallClock() {
        val zone = ZoneId.of("Asia/Kolkata")   // half an hour off the hours of UTC
        val at = ZonedDateTime.of(2026, 12, 30, 14, 40, 5, 0, zone).toInstant().toEpochMilli()
        fun start(release: ReviewRelease) = java.time.Instant.ofEpochMilli(ReviewClock.batchStart(at, release, zone)).atZone(zone).toLocalTime().toString()
        assertEquals("14:00", start(ReviewRelease.HOURLY)); assertEquals("00:00", start(ReviewRelease.DAILY))
    }

    @Test fun japaneseIsReadableByTheFrenchVoiceOnOldPhones() {
        assertEquals("kyou wa, ii tenki desu.", com.example.michi.data.repository.romajiForFrench("今日は、いい天気です。"))
    }
}
