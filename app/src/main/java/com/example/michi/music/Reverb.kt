// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.music

import kotlin.math.abs
import kotlin.math.tanh

/** Soft limiter used when the volume is above 100%: untouched below 0.8, then a smooth curve toward 1.0. */
internal fun softClip(x: Float): Float {
    val a = abs(x)
    if (a < 0.8f) return x
    val y = 0.8f + 0.2f * tanh((a - 0.8f) / 0.2f)
    return if (x < 0f) -y else y
}

/**
 * A stereo Freeverb (eight comb filters and four all-pass filters per side). [amount] 0..1 sets how much of
 * the reverb is mixed in; at 0 the sound passes through untouched.
 */
internal class Reverb(sampleRate: Int) {
    @Volatile var amount = 0f
    private val scale = sampleRate / 44100f
    private val combTunings = intArrayOf(1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617)
    private val allpassTunings = intArrayOf(556, 441, 341, 225)
    private val spread = 23
    private val combL = Array(8) { Comb((combTunings[it] * scale).toInt()) }
    private val combR = Array(8) { Comb(((combTunings[it] + spread) * scale).toInt()) }
    private val apL = Array(4) { AllPass((allpassTunings[it] * scale).toInt()) }
    private val apR = Array(4) { AllPass(((allpassTunings[it] + spread) * scale).toInt()) }
    private val feedback = 0.86f
    private val damp = 0.35f

    /** Processes interleaved stereo floats in place (values around -1..1). */
    fun process(buf: FloatArray, frames: Int) {
        val a = amount
        if (a < 0.001f) return
        val wet = 0.75f * a
        val dry = 1f - 0.45f * a
        for (i in 0 until frames) {
            val l = buf[2 * i]; val r = buf[2 * i + 1]
            val input = (l + r) * 0.015f
            var outL = 0f; var outR = 0f
            for (c in combL) outL += c.process(input, feedback, damp)
            for (c in combR) outR += c.process(input, feedback, damp)
            for (p in apL) outL = p.process(outL)
            for (p in apR) outR = p.process(outR)
            buf[2 * i] = l * dry + outL * wet * 3f
            buf[2 * i + 1] = r * dry + outR * wet * 3f
        }
    }

    private class Comb(size: Int) {
        private val buffer = FloatArray(maxOf(size, 1)); private var index = 0; private var store = 0f
        fun process(input: Float, feedback: Float, damp: Float): Float {
            val out = buffer[index]
            store = out * (1f - damp) + store * damp
            buffer[index] = input + store * feedback
            if (++index >= buffer.size) index = 0
            return out
        }
    }

    private class AllPass(size: Int) {
        private val buffer = FloatArray(maxOf(size, 1)); private var index = 0
        fun process(input: Float): Float {
            val bufOut = buffer[index]
            val out = -input + bufOut
            buffer[index] = input + bufOut * 0.5f
            if (++index >= buffer.size) index = 0
            return out
        }
    }
}
