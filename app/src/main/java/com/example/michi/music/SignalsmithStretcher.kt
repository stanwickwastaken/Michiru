// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.music

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.min

internal object StretchNative {
    val available: Boolean = runCatching { System.loadLibrary("michi_stretch"); true }.getOrDefault(false)
    @JvmStatic external fun create(rate: Int, channels: Int): Long
    @JvmStatic external fun destroy(handle: Long)
    @JvmStatic external fun startLength(handle: Long, speed: Double): Int
    @JvmStatic external fun start(handle: Long, input: FloatArray, frames: Int, pitch: Double)
    @JvmStatic external fun process(handle: Long, input: FloatArray, inFrames: Int, output: FloatArray, outFrames: Int, pitch: Double)
}

/** What the player needs from a time-stretching engine. */
internal interface TimeStretcher {
    var pitch: Float
    var speed: Float
    val position: Double
    val finished: Boolean
    fun seek(frame: Int)
    fun render(out: ShortArray, frames: Int): Int
    fun release() {}
}

/** Signalsmith Stretch, or the simpler Kotlin engine on a processor its library was not built for. */
internal fun timeStretcher(audio: DecodedAudio, cancelled: () -> Boolean): TimeStretcher =
    if (StretchNative.available) SignalsmithStretcher(audio, cancelled) else Stretcher(audio, cancelled)

/**
 * Speed and pitch with Signalsmith Stretch (MIT licence): a spectral method made for whole music. Speed and pitch are
 * independent and glide to a new value, so moving a slider never clicks.
 */
internal class SignalsmithStretcher(private val audio: DecodedAudio, private val cancelled: () -> Boolean) : TimeStretcher {
    @Volatile override var pitch = 1f
    @Volatile override var speed = 1f
    override var position = 0.0
        private set
    override var finished = false
        private set

    private var handle = StretchNative.create(audio.sampleRate, 2)
    private var input = FloatArray(16384 * 2)
    private val output = FloatArray(BLOCK * 2)
    private var readPos = 0          // next source frame to feed: ahead of what is heard
    private var part = 0.0           // fraction of a source frame carried to the next block
    private var pitchNow = 1.0
    private var speedNow = 1.0

    /** Copies the next [frames] source frames into [input]; silence after the end of the track. */
    private fun load(frames: Int) {
        if (input.size < frames * 2) input = FloatArray(frames * 2)
        val inside = min(frames, audio.frames - readPos).coerceAtLeast(0)
        if (inside > 0) audio.awaitRange(readPos, readPos + inside, cancelled)
        for (i in 0 until frames) {
            input[2 * i] = audio.sample(readPos + i, 0) / 32768f
            input[2 * i + 1] = audio.sample(readPos + i, 1) / 32768f
        }
        readPos += frames
    }

    override fun seek(frame: Int) {
        readPos = frame.coerceIn(0, audio.frames)
        position = readPos.toDouble()
        pitchNow = pitch.toDouble(); speedNow = speed.toDouble(); part = 0.0
        finished = audio.frames == 0
        val n = StretchNative.startLength(handle, speedNow)
        load(n)
        StretchNative.start(handle, input, n, pitchNow)
    }

    override fun render(out: ShortArray, frames: Int): Int {
        var n = 0
        while (n < frames && !cancelled()) {
            val left = audio.frames - position
            if (left <= 0.0) { finished = true; break }
            pitchNow += (pitch - pitchNow) * 0.35; if (abs(pitch - pitchNow) < 1e-4) pitchNow = pitch.toDouble()
            speedNow += (speed - speedNow) * 0.35; if (abs(speed - speedNow) < 1e-4) speedNow = speed.toDouble()
            val m = min(min(BLOCK, frames - n).toDouble(), ceil(left / speedNow)).toInt().coerceAtLeast(1)
            part += m * speedNow
            val take = part.toInt()
            part -= take
            load(take)
            StretchNative.process(handle, input, take, output, m, pitchNow)
            for (i in 0 until m * 2) out[2 * n + i] = (output[i] * 32767f).coerceIn(-32768f, 32767f).toInt().toShort()
            n += m
            position += m * speedNow
        }
        return n
    }

    override fun release() { if (handle != 0L) { StretchNative.destroy(handle); handle = 0L } }

    private companion object { const val BLOCK = 1024 }
}
