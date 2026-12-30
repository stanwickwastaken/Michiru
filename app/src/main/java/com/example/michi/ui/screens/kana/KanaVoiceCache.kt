// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.screens.kana

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.example.michi.data.repository.configureMichiTts
import com.example.michi.data.repository.michiTextToSpeak
import com.example.michi.data.repository.michiVoiceStyle
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap

/**
 * The voice of every kana, rendered ahead of time and kept in memory, so a card is pronounced the instant it is answered:
 * no engine start-up, and the silence the engine puts before the sound is cut off. Nothing is kept on disk.
 * A second speech engine does the rendering so it never competes with the one used for live speech.
 */
internal class KanaVoiceCache(private val context: Context) {
    private class Clip(val pcm: ShortArray, val rate: Int)

    private val clips = ConcurrentHashMap<String, Clip>()
    private val waiting = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()
    private var engine: TextToSpeech? = null
    @Volatile private var ready = false
    @Volatile private var playing: AudioTrack? = null

    /** Only the plain voices can be rendered ahead: the lo-fi voice processes the sound while it plays. */
    private val usable get() = michiVoiceStyle(context) != "lofi"

    fun start() {
        var created: TextToSpeech? = null
        created = TextToSpeech(context) { status ->
            val tts = created ?: return@TextToSpeech
            if (status == TextToSpeech.SUCCESS) {
                runCatching { configureMichiTts(context, tts) }
                tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) = Unit
                    override fun onDone(utteranceId: String?) { waiting.remove(utteranceId)?.complete(true) }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) { waiting.remove(utteranceId)?.complete(false) }
                })
                ready = true
            }
        }
        engine = created
    }

    /** Waits for the engine to start (some take seconds); false when it does not. */
    suspend fun awaitReady(): Boolean = withTimeoutOrNull(15_000) { while (!ready) kotlinx.coroutines.delay(100); true } ?: false

    /** Renders one kana (if it is not ready yet). Call off the main thread. */
    suspend fun render(id: String, text: String) {
        if (!usable || clips.containsKey(id)) return
        val tts = engine?.takeIf { ready } ?: return
        val file = File.createTempFile("haya-", ".wav", context.cacheDir)
        try {
            val done = CompletableDeferred<Boolean>()
            waiting[id] = done
            val spoken = michiTextToSpeak(context, tts, text)
            if (tts.synthesizeToFile(spoken, Bundle(), file, id) != TextToSpeech.SUCCESS) { waiting.remove(id); return }
            if (withTimeoutOrNull(4000) { done.await() } != true) { waiting.remove(id); return }
            parseWav(file.readBytes())?.let { clips[id] = it }
        } finally {
            file.delete()
        }
    }

    /** Plays the rendered voice at once; false when this kana is not ready (the caller then speaks it the usual way). */
    fun play(id: String): Boolean {
        val clip = clips[id] ?: return false
        return runCatching {
            playing?.let { runCatching { it.stop(); it.release() } }
            val track = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(clip.rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(clip.pcm.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(clip.pcm, 0, clip.pcm.size)
            playing = track
            track.play()
            true
        }.getOrDefault(false)
    }

    fun shutdown() {
        ready = false
        playing?.let { runCatching { it.stop(); it.release() } }
        playing = null
        engine?.let { runCatching { it.stop(); it.shutdown() } }
        engine = null
        clips.clear()
    }

    /** 16-bit PCM from the engine's WAV, mixed to mono, with the leading silence removed. */
    private fun parseWav(bytes: ByteArray): Clip? {
        if (bytes.size < 44) return null
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val channels = buf.getShort(22).toInt().coerceAtLeast(1)
        val rate = buf.getInt(24)
        var pos = 12
        var dataStart = -1
        var dataLen = 0
        while (pos + 8 <= bytes.size) {
            val size = buf.getInt(pos + 4)
            if (bytes[pos] == 'd'.code.toByte() && bytes[pos + 1] == 'a'.code.toByte() && bytes[pos + 2] == 't'.code.toByte() && bytes[pos + 3] == 'a'.code.toByte()) {
                dataStart = pos + 8
                dataLen = if (size <= 0 || dataStart + size > bytes.size) bytes.size - dataStart else size
                break
            }
            pos += 8 + size.coerceAtLeast(0)
        }
        if (dataStart < 0 || dataLen < 2) return null
        val frames = dataLen / 2 / channels
        val mono = ShortArray(frames) { f ->
            var sum = 0
            for (c in 0 until channels) sum += buf.getShort(dataStart + (f * channels + c) * 2)
            (sum / channels).toShort()
        }
        // The first sound: the first sample clearly above the noise floor, less a few milliseconds so the attack is not clipped.
        val threshold = 500
        var first = mono.indexOfFirst { kotlin.math.abs(it.toInt()) > threshold }
        if (first < 0) return null
        first = (first - rate / 200).coerceAtLeast(0)
        return Clip(mono.copyOfRange(first, mono.size), rate)
    }
}
