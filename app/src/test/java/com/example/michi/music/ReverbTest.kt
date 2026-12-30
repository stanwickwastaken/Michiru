// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.music

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReverbTest {
    @Test fun offLeavesSoundUntouched() {
        val r = Reverb(44100); r.amount = 0f
        val buf = FloatArray(2000) { (it % 50) / 100f }; val copy = buf.copyOf()
        r.process(buf, 1000)
        for (i in buf.indices) assertEquals(copy[i], buf[i], 0f)
    }

    @Test fun onAddsATailAfterAnImpulse() {
        val r = Reverb(44100); r.amount = 0.8f
        val buf = FloatArray(2 * 44100); buf[0] = 1f; buf[1] = 1f
        r.process(buf, 44100)
        var tail = 0f
        for (i in 2 * 5000 until 2 * 20000) tail = maxOf(tail, abs(buf[i]))
        assertTrue("tail $tail", tail > 0.001f)
        assertTrue(buf.all { abs(it) < 4f })
    }

    @Test fun softClipStaysBelowOne() {
        assertEquals(0.5f, softClip(0.5f), 0f)
        for (x in listOf(0.9f, 1f, 2f, 9f, -9f)) assertTrue(abs(softClip(x)) < 1.0001f)
    }
}
