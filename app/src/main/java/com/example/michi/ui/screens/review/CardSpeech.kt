// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.screens.review

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.example.michi.data.model.MichiWord
import com.example.michi.data.repository.configureMichiTts
import com.example.michi.data.repository.firstPronunciation
import com.example.michi.data.repository.safeSpeakMichiTts
import com.example.michi.data.repository.setMichiTtsListener
import com.example.michi.data.repository.stopMichiTts
import kotlinx.coroutines.delay

/** The voice of a review or cram card: its word and its examples, once or in a loop. */
internal class CardSpeech(private val context: Context) {
    internal var engine by mutableStateOf<TextToSpeech?>(null)
    /** What is being spoken. */
    var activeId by mutableStateOf<String?>(null)
        internal set
    internal var completedId by mutableStateOf<String?>(null)
    internal var loop by mutableStateOf<Pair<String, String>?>(null)
    val loopingId: String? get() = loop?.second

    fun say(text: String, id: String): Boolean = safeSpeakMichiTts(engine, text, id, context)

    fun stop() {
        loop = null
        activeId = null
        stopMichiTts(engine)
    }

    /** Starts [text], or stops it when it is what is being spoken. */
    fun toggle(text: String, id: String, repeat: Boolean) {
        val speaking = loop?.second == id || (!repeat && activeId == id)
        stop()
        if (speaking) return
        if (repeat) loop = text to id
        else { activeId = id; if (!say(text, id)) activeId = null }
    }
}

/**
 * The [CardSpeech] of the card of [word]. Speech stops with the card and when the app leaves the screen; the word is read
 * aloud when its answer shows (Settings → Reviews → "Read the word aloud").
 */
@Composable
internal fun rememberCardSpeech(word: MichiWord?, answerShown: Boolean): CardSpeech {
    val context = LocalContext.current
    val speech = remember(context) { CardSpeech(context) }

    DisposableEffect(context) {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context) { status ->
            val tts = engine
            if (status == TextToSpeech.SUCCESS && tts != null) {
                configureMichiTts(context, tts)
                setMichiTtsListener(tts, object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) { if (utteranceId != null) speech.activeId = utteranceId }
                    override fun onDone(utteranceId: String?) {
                        if (utteranceId == null) return
                        speech.completedId = utteranceId
                        if (speech.activeId == utteranceId && speech.loopingId != utteranceId) speech.activeId = null
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) { onDone(utteranceId) }
                })
                // Only once it is connected: before that nothing can be spoken, and the first word stayed silent.
                speech.engine = tts
            }
        }
        onDispose {
            stopMichiTts(engine)
            engine?.shutdown()
            speech.engine = null
        }
    }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, speech) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event -> if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) speech.stop() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    DisposableEffect(word?.id, speech) { onDispose { speech.stop() } }

    LaunchedEffect(speech.loop) {
        val request = speech.loop ?: return@LaunchedEffect
        val pause = context.getSharedPreferences("michi_tts", Context.MODE_PRIVATE).getInt("repeat_delay_ms", 0).coerceAtLeast(0).toLong()
        while (true) {
            speech.completedId = null
            speech.activeId = request.second
            if (!speech.say(request.first, request.second)) { speech.loop = null; speech.activeId = null; break }
            while (speech.completedId != request.second) delay(50L)
            delay(pause)
        }
    }
    LaunchedEffect(answerShown, word?.id, speech.engine) {
        if (word == null || !answerShown || speech.engine == null) return@LaunchedEffect
        if (!context.getSharedPreferences("michi_review_settings", Context.MODE_PRIVATE).getBoolean("speak_answer", true)) return@LaunchedEffect
        speech.say(word.reading?.takeIf { it.isNotBlank() }?.let(::firstPronunciation) ?: word.text, "answer-${word.id}")
    }
    return speech
}
