// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.data.repository

import kotlin.math.sqrt

/**
 * Where the voice is, for the reading cursor of the stories.
 *
 * The screen registers, before a text is spoken, a [Mapper] that turns "how far through the spoken text" into a character of what is
 * shown. When the speech is played by the app itself (see [LowResolutionTts]) the audio is known, so this object works out two things from
 * it, frame by frame: how loud the voice is, and how far through the text it is - the characters are spread over the time the voice is
 * actually sounding (pauses at punctuation take no characters), kanji counting for about two syllables.
 */
object SpeechCursor {
    /** [surface]: 0 = the story text, 1 = its title. [index] is called with a fraction 0..1 of the spoken text. */
    class Mapper(val surface: Int, val index: (Float) -> Int)

    // The latest ones: the text being spoken and what may still be asked for it.
    private val mappers: MutableMap<String, Mapper> = java.util.Collections.synchronizedMap(object : LinkedHashMap<String, Mapper>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Mapper>?) = size > 32
    })

    fun prepare(utteranceId: String, mapper: Mapper) { mappers[utteranceId] = mapper }

    private class Playback(val mapper: Mapper, val level: FloatArray, val voicedCum: FloatArray, val windowMs: Int, val charCum: FloatArray) {
        @Volatile var startNanos = 0L
    }

    @Volatile private var current: Playback? = null

    /** What the cursor shows now. */
    class Frame(val surface: Int, val index: Int, val level: Float)

    /** The speech [utteranceId] (text [spoken]) is about to play these 16-bit mono samples. */
    fun begin(utteranceId: String, spoken: String, pcm: ByteArray, rate: Int) {
        val mapper = mappers[utteranceId] ?: mappers[utteranceId.substringBefore('#')] ?: run { current = null; return }
        val windowMs = 20
        val window = (rate * windowMs / 1000).coerceAtLeast(1)
        val frames = pcm.size / 2 / window
        if (frames <= 0) { current = null; return }
        val rms = FloatArray(frames)
        for (f in 0 until frames) {
            var sum = 0.0
            for (k in 0 until window) {
                val i = (f * window + k) * 2
                val v = ((pcm[i + 1].toInt() shl 8) or (pcm[i].toInt() and 0xff)).toShort() / 32768.0
                sum += v * v
            }
            rms[f] = sqrt(sum / window).toFloat()
        }
        val sorted = rms.sortedArray()
        val loud = sorted[(sorted.size * 0.95f).toInt().coerceIn(0, sorted.lastIndex)].coerceAtLeast(1e-4f)
        val level = FloatArray(frames) { (rms[it] / loud).coerceIn(0f, 1f) }
        val voiced = FloatArray(frames + 1)
        for (f in 0 until frames) voiced[f + 1] = voiced[f] + if (level[f] > 0.07f) 1f else 0f
        val total = voiced[frames]
        if (total > 0f) for (f in 0..frames) voiced[f] /= total
        val chars = FloatArray(spoken.length + 1)
        for (i in spoken.indices) chars[i + 1] = chars[i] + weight(spoken[i])
        if (chars.last() > 0f) for (i in chars.indices) chars[i] /= chars.last()
        current = Playback(mapper, level, voiced, windowMs, chars)
    }

    /** The audio has just started to sound. */
    fun started() { current?.startNanos = System.nanoTime() + OUTPUT_LATENCY_NANOS }

    fun end() { current = null }

    /** The cursor now, or null when nothing it knows about is being spoken. */
    fun frame(nowNanos: Long): Frame? {
        val p = current ?: return null
        if (p.startNanos == 0L) return null
        val ms = (nowNanos - p.startNanos) / 1_000_000L
        if (ms < 0) return Frame(p.mapper.surface, p.mapper.index(0f), 0f)
        val f = (ms / p.windowMs).toInt()
        if (f >= p.level.size) return null
        val progress = p.voicedCum[f] + (p.voicedCum[(f + 1).coerceAtMost(p.voicedCum.lastIndex)] - p.voicedCum[f]) * ((ms % p.windowMs) / p.windowMs.toFloat())
        // the character whose cumulative weight first reaches the progress
        var lo = 0; var hi = p.charCum.lastIndex
        while (lo < hi) { val mid = (lo + hi) / 2; if (p.charCum[mid] < progress) lo = mid + 1 else hi = mid }
        val fraction = if (p.charCum.size > 1) ((lo - 0.5f) / (p.charCum.size - 1)).coerceIn(0f, 0.999f) else 0f
        return Frame(p.mapper.surface, p.mapper.index(fraction), p.level[f])
    }

    private const val OUTPUT_LATENCY_NANOS = 60_000_000L    // the sound leaves the speaker a little after play(): the cursor's clock starts that much later

    private fun weight(c: Char): Float = when {
        c in "。、，．！？!?…「」『』（）()・ 　\n" -> 0f
        c in "ゃゅょゎぁぃぅぇぉャュョヮァィゥェォ" -> 0f
        c in '\u3400'..'\u9fff' || c in '\uf900'..'\ufaff' -> 2f
        c in '\u3040'..'\u30ff' -> 1f
        c.isDigit() -> 1f
        c.isLetter() -> 0.5f
        else -> 0f
    }
}
