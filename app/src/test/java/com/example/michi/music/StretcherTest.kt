// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.music

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import org.junit.Assert.assertTrue
import org.junit.Test

class StretcherTest {
    private val rate = 44100
    private fun tone(freq: Double, seconds: Int): java.nio.ShortBuffer {
        val frames = rate * seconds
        val b = ByteBuffer.allocateDirect(frames * 4).order(ByteOrder.nativeOrder()).asShortBuffer()
        for (i in 0 until frames) {
            // a chord-ish signal: fundamental plus two harmonics, so the alignment search has something to lock onto
            val v = 0.4 * sin(2 * PI * freq * i / rate) + 0.2 * sin(2 * PI * 2 * freq * i / rate) + 0.1 * sin(2 * PI * 3 * freq * i / rate)
            val s = (v * 20000).toInt().toShort()
            b.put(2 * i, s); b.put(2 * i + 1, s)
        }
        return b
    }

    private fun done(b: java.nio.ShortBuffer) = DecodedAudio(b, rate * 20, rate).also { it.publish(0, rate * 20); it.finish(true, rate * 20) }

    private fun render(pitch: Float, speed: Float, outFrames: Int): ShortArray {
        val s = Stretcher(done(tone(220.0, 20))) { false }
        s.pitch = pitch; s.speed = speed; s.seek(0)
        val out = ShortArray(outFrames * 2)
        var done = 0
        val chunk = ShortArray(2048)
        while (done < outFrames) {
            val n = s.render(chunk, minOf(1024, outFrames - done))
            System.arraycopy(chunk, 0, out, done * 2, n * 2); done += n
            if (n == 0) break
        }
        return out
    }

    private fun freq(out: ShortArray, from: Int, count: Int): Double {
        var crossings = 0
        for (i in from + 1 until from + count) if (out[2 * (i - 1)] < 0 && out[2 * i] >= 0) crossings++
        return crossings * rate.toDouble() / count
    }

    private fun maxJump(out: ShortArray, from: Int, count: Int): Int {
        var m = 0
        for (i in from + 1 until from + count) m = maxOf(m, abs(out[2 * i] - out[2 * (i - 1)]))
        return m
    }

    @Test fun identityIsExact() {
        val src = tone(220.0, 20); val o = render(1f, 1f, rate)
        for (i in 1000 until 2000) assertTrue(abs(o[2 * i] - src.get(2 * i)) <= 1)
    }

    @Test fun pitchChangesFrequencyNotSpeed() {
        val o = render(1.5f, 1f, rate * 4)
        val f = freq(o, rate, rate * 2)
        assertTrue("freq $f", abs(f - 330.0) < 6)
    }

    @Test fun speedKeepsPitch() {
        val s = Stretcher(done(tone(220.0, 20))) { false }; s.speed = 1.5f; s.seek(0)
        val out = ShortArray(rate * 2 * 5); var done = 0; val chunk = ShortArray(2048)
        while (done < rate * 4) { val n = s.render(chunk, 1024); System.arraycopy(chunk, 0, out, done * 2, n * 2); done += n }
        val f = freq(out, rate, rate * 2)
        assertTrue("freq $f", abs(f - 220.0) < 5)
        // 4 s of output at 1.5x consumed about 6 s of source
        assertTrue("pos ${s.position / rate}", abs(s.position / rate - 6.0) < 0.3)
    }

    @Test fun noClicks() {
        for ((p, sp) in listOf(1.2f to 1f, 0.8f to 1.3f, 1f to 0.7f, 1.4f to 1.4f)) {
            val o = render(p, sp, rate * 4)
            // the source's steepest step is about 2*PI*220/44100*(0.4+0.4+0.3)*20000 = ~690; a click would far exceed it
            val j = maxJump(o, rate, rate * 2)
            assertTrue("pitch $p speed $sp jump $j", j < 3500)
        }
    }
}
