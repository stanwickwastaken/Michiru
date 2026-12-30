// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.music

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Independent speed and pitch for music, in two stages (the classic SoundTouch design):
 *  1. WSOLA time-stretching: short overlapping segments of the source are cross-faded, each one chosen at the
 *     offset that matches the previous one best, so waveforms line up and there is no phasing or "robot" buzz.
 *  2. A cubic resampler that raises or lowers the pitch (and takes back the speed change it caused).
 * Speed and pitch can be changed at any moment: the pitch ratio glides toward its target instead of jumping.
 * Source audio is interleaved 16-bit stereo.
 */
internal class Stretcher(private val audio: DecodedAudio, private val cancelled: () -> Boolean) : TimeStretcher {
    private val sampleRate = audio.sampleRate
    private val totalFrames: Int get() = audio.frames
    @Volatile override var pitch = 1f
    @Volatile override var speed = 1f

    /** Nominal read position in the source, in frames. */
    override var position = 0.0
        private set
    override var finished = false
        private set

    private val overlap = max(64, sampleRate * 20 / 1000)
    private val seekFrames = sampleRate * 40 / 1000
    private var mid = FloatArray(overlap * 2)
    private var queue = FloatArray(16384 * 2)
    private var queueLen = 0            // frames
    private var queuePos = 0.0          // fractional read position in the queue, frames
    private var ratio = 1.0
    private var seg = FloatArray(0)
    private var mono = FloatArray(0)

    override fun seek(frame: Int) {
        position = frame.coerceIn(0, totalFrames).toDouble()
        audio.awaitRange(position.toInt(), position.toInt() + overlap, cancelled)
        for (i in 0 until overlap) {
            val f = position.toInt() + i
            mid[2 * i] = sample(f, 0); mid[2 * i + 1] = sample(f, 1)
        }
        queueLen = 0; queuePos = 0.0
        ratio = pitch.toDouble()
        finished = totalFrames == 0
    }

    private fun sample(frame: Int, channel: Int): Float =
        if (frame < 0 || frame >= totalFrames) 0f else audio.sample(frame, channel) / 32768f

    /** Fills [out] with up to [frames] stereo frames; returns how many were written (fewer only at the very end). */
    override fun render(out: ShortArray, frames: Int): Int {
        var n = 0
        while (n < frames) {
            val targetPitch = pitch.toDouble()
            ratio += (targetPitch - ratio) * 0.0006
            if (abs(targetPitch - ratio) < 1e-5) ratio = targetPitch
            // Windowed-sinc resampling: when the pitch goes up the cutoff drops with it, so nothing aliases.
            val i = queuePos.toInt()
            val cutoff = if (ratio > 1.0) 1.0 / ratio else 1.0
            val half = (SINC_HALF / cutoff).toInt() + 1
            if (queueLen - i < half + 2 && position < totalFrames + overlap) { stretchBlock(); continue }
            if (queueLen - i < 3) { finished = true; break }
            val frac = queuePos - i
            var accL = 0.0; var accR = 0.0; var norm = 0.0
            for (k in -half + 1..half) {
                val idx = i + k
                if (idx < 0 || idx >= queueLen) continue
                val x = (k - frac) * cutoff
                if (abs(x) >= SINC_HALF) continue
                val w = kernel(abs(x))
                accL += w * queue[2 * idx]; accR += w * queue[2 * idx + 1]; norm += w
            }
            if (norm > 1e-9) { accL /= norm; accR /= norm }
            out[2 * n] = (accL * 32767.0).coerceIn(-32768.0, 32767.0).toInt().toShort()
            out[2 * n + 1] = (accR * 32767.0).coerceIn(-32768.0, 32767.0).toInt().toShort()
            queuePos += ratio
            n++
            if (queuePos > 12000.0) compact()
        }
        return n
    }

    private fun compact() {
        val drop = queuePos.toInt() - 80   // keep the history the resampling filter still reads
        if (drop <= 0) return
        System.arraycopy(queue, drop * 2, queue, 0, (queueLen - drop) * 2)
        queueLen -= drop
        queuePos -= drop
    }

    /** One WSOLA step: appends (sequence - overlap) frames to the queue. */
    private fun stretchBlock() {
        val spd = speed.toDouble().coerceIn(0.01, 16.0)
        val tempo = (spd / ratio).coerceIn(0.01 / 16, 16.0)
        val seqMs = (125.0 - (tempo - 0.5) * (75.0 / 1.5)).coerceIn(50.0, 125.0)
        val s = max(overlap * 3, (sampleRate * seqMs / 1000.0).toInt())
        val hop = s - overlap
        val centre = position.toInt()
        val lo = max(0, centre - seekFrames / 2)
        val hi = centre + seekFrames / 2
        val len = hi - lo + s
        audio.awaitRange(lo, lo + len, cancelled)   // while the track is still decoding, wait for the part needed
        if (seg.size < len * 2) { seg = FloatArray(len * 2); mono = FloatArray(len) }
        for (i in 0 until len) {
            val l = sample(lo + i, 0); val r = sample(lo + i, 1)
            seg[2 * i] = l; seg[2 * i + 1] = r; mono[i] = (l + r) * 0.5f
        }
        val identity = speed == 1f && pitch == 1f && abs(ratio - 1.0) < 1e-9
        var best = centre - lo
        if (!identity) {
            var bestScore = -Double.MAX_VALUE
            val midMono = FloatArray(overlap) { (mid[2 * it] + mid[2 * it + 1]) * 0.5f }
            var energy = 0.0
            val first = 0
            for (j in 0 until overlap) energy += mono[first + j].toDouble() * mono[first + j]
            for (cand in 0..(hi - lo)) {
                if (cand > 0) {
                    val outV = mono[cand - 1].toDouble(); val inV = mono[cand + overlap - 1].toDouble()
                    energy += inV * inV - outV * outV
                }
                var dot = 0.0
                var j = 0
                while (j < overlap) { dot += midMono[j] * mono[cand + j]; j++ }
                val score = dot / sqrt(max(energy, 1e-6) + 1e-3)
                // A slight preference for staying near the nominal position avoids drifting away from the source.
                val penalty = abs((cand + lo) - centre).toDouble() / seekFrames * 0.02
                val adjusted = score * (1.0 - penalty)
                if (adjusted > bestScore) { bestScore = adjusted; best = cand }
            }
        }
        ensureQueue(queueLen + hop)
        var o = queueLen * 2
        for (j in 0 until overlap) {
            val w = (j + 0.5f) / overlap
            queue[o++] = mid[2 * j] * (1f - w) + seg[2 * (best + j)] * w
            queue[o++] = mid[2 * j + 1] * (1f - w) + seg[2 * (best + j) + 1] * w
        }
        for (j in overlap until s - overlap) {
            queue[o++] = seg[2 * (best + j)]; queue[o++] = seg[2 * (best + j) + 1]
        }
        queueLen += hop
        for (j in 0 until overlap) {
            mid[2 * j] = seg[2 * (best + s - overlap + j)]; mid[2 * j + 1] = seg[2 * (best + s - overlap + j) + 1]
        }
        position += hop * tempo
    }

    private fun ensureQueue(frames: Int) {
        if (queue.size >= frames * 2 + 8) return
        queue = queue.copyOf(max(queue.size * 2, frames * 2 + 8))
    }
}

private const val SINC_HALF = 12.0
private const val KERNEL_STEPS = 256
/** The windowed-sinc filter (Blackman window) sampled once, so resampling needs no trigonometry per sample. */
private val KERNEL = DoubleArray((SINC_HALF * KERNEL_STEPS).toInt() + 2) { n ->
    val x = n.toDouble() / KERNEL_STEPS
    if (x >= SINC_HALF) 0.0 else sinc(x) * (0.42 + 0.5 * cos(PI * x / SINC_HALF) + 0.08 * cos(2 * PI * x / SINC_HALF))
}
private fun kernel(x: Double): Double {
    val f = x * KERNEL_STEPS
    val i = f.toInt()
    val t = f - i
    return KERNEL[i] * (1 - t) + KERNEL[i + 1] * t
}
private fun sinc(x: Double): Double = if (abs(x) < 1e-9) 1.0 else sin(PI * x) / (PI * x)
