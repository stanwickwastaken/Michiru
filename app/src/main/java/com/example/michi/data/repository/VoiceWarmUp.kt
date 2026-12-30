// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.data.repository

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.io.File

/**
 * Keeps the phone's speech engine loaded while the app is on screen. Starting it and loading the Japanese voice is
 * slow the first time; once done, every screen that speaks connects to it at once. Called from the main thread.
 */
object VoiceWarmUp {
    private var engine: TextToSpeech? = null

    fun start(context: Context) {
        if (engine != null) return
        val app = context.applicationContext
        var created: TextToSpeech? = null
        created = TextToSpeech(app) { status ->
            val tts = created
            if (status == TextToSpeech.SUCCESS && tts != null) Thread { runCatching { loadVoice(app, tts) } }.start()
        }
        engine = created
    }

    fun stop() {
        engine?.let { runCatching { it.stop(); it.shutdown() } }
        engine = null
    }

    /** The voice itself is only loaded by a first sound: one is made into a file that is thrown away, so nothing is heard. */
    private fun loadVoice(context: Context, tts: TextToSpeech) {
        configureMichiTts(context, tts)
        val file = File(context.cacheDir, "voice-warm-up.wav")
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) { file.delete() }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) { file.delete() }
        })
        tts.synthesizeToFile(michiTextToSpeak(context, tts, "あ"), Bundle(), file, "warm-up")
    }
}
