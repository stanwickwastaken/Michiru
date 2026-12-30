// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi

import com.example.michi.data.repository.VoiceCast
import com.example.michi.data.repository.defaultDialogueVoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Characters of the same book are told apart by ear. */
class VoiceCastTest {
    private val voices = listOf("htm", "jab")

    @Test fun twoCharactersOfOneGenderHaveDifferentRealVoices() {
        assertEquals("jab", VoiceCast.voiceFor(0, "jab", voices))
        assertEquals("htm", VoiceCast.voiceFor(1, "jab", voices))
        assertEquals("jab", VoiceCast.voiceFor(2, "jab", voices))
        assertEquals("only", VoiceCast.voiceFor(1, null, listOf("only")))
    }

    @Test fun thoseSharingAVoiceDifferClearlyInPitch() {
        for (gender in listOf("male", "female", "unknown")) for (own in listOf(true, false)) for (rank in 0..3) {
            val a = VoiceCast.mask(rank, "Ken", gender, own); val b = VoiceCast.mask(rank + 2, "Yuta", gender, own)
            assertTrue("$gender $rank", a.effect != b.effect || maxOf(a.pitch, b.pitch) / minOf(a.pitch, b.pitch) > 1.12f)
        }
        for (rank in 0..2) assertNotEquals(VoiceCast.plainPitch(rank), VoiceCast.plainPitch(rank + 2))
    }

    @Test fun childrenAreHigherAndTheOldLower() {
        assertTrue(VoiceCast.mask(0, "Small child", "unknown", true).pitch > 1.3f)
        assertTrue(VoiceCast.mask(0, "Hiroki's Grandpa", "male", true).pitch < 0.85f)
        assertEquals(VoiceCast.mask(0, "Ken", "male", true), VoiceCast.mask(0, "Sonoda", "male", true))
    }

    @Test fun theNarratorKeepsAVoiceOfTheirOwn() {
        assertEquals("jab", defaultDialogueVoice("female", voices, "htm"))
        assertEquals("htm", defaultDialogueVoice("female", listOf("htm"), "htm"))
        assertEquals("htm", defaultDialogueVoice("unknown", voices, "htm"))
    }
}
