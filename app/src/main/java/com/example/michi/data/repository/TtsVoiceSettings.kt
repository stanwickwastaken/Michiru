// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.data.repository

import android.content.Context
import android.icu.text.Transliterator
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.max
import kotlin.math.min

/** Applies the selected TTS style and the user's persistent speech-speed multiplier. */
fun configureMichiTts(context: Context, tts: TextToSpeech) {
    val prefs = context.getSharedPreferences("michi_tts", Context.MODE_PRIVATE)
    val style = prefs.getString("style", "default") ?: "default"
    val speedMultiplier = (prefs.getFloat("speech_speed", 1.0f)).coerceIn(0.25f, 2.0f)

    var neutralFactor = 1f
    runCatching {
        if (style == "french") {
            configureFrench(tts)
        } else {
            runCatching { tts.setLanguage(Locale.JAPAN) }
            // A specific installed Japanese voice, chosen in Settings (setLanguage picks the
            // engine's default voice, so this must come after it).
            // No voice chosen yet: Voice 1 (a real female voice), not the engine's own male default.
            (prefs.getString(PREF_VOICE_NAME, null)?.takeIf { it.isNotBlank() }
                ?: japaneseVoiceOptions(tts).firstOrNull()?.name)?.let { name ->
                runCatching {
                    val (voice, factor) = resolveMichiVoice(tts, name)
                    neutralFactor = factor
                    voice?.let { tts.voice = it }
                }
            }
            when (style) {
                "cute" -> {
                    tts.setPitch(1.35f * neutralFactor)
                    tts.setSpeechRate(1.05f)
                }
                "old" -> {
                    tts.setPitch(0.78f * neutralFactor)
                    tts.setSpeechRate(0.80f)
                }
                // Lo-fi is processed as actual low-sample-rate, low-bit-depth audio below.
                "lofi" -> {
                    tts.setPitch(1.0f * neutralFactor)
                    tts.setSpeechRate(1.0f)
                }
                else -> {
                    tts.setPitch(1.0f * neutralFactor)
                    tts.setSpeechRate(1.0f)
                }
            }
        }
        // Multiply the style's base rate instead of replacing it, so Cute/Old remain distinct.
        val styleBaseRate = when (style) {
            "cute" -> 1.05f
            "old" -> 0.80f
            else -> 1.0f
        }
        tts.setSpeechRate((styleBaseRate * speedMultiplier).coerceIn(0.25f, 2.0f))
    }
}

const val PREF_VOICE_NAME = "voice_name"

/** A Japanese voice the phone's TTS engine offers. */
data class MichiVoiceOption(
    val name: String,
    val label: String,
    val detail: String,
    val installed: Boolean
)

private fun android.speech.tts.Voice.isUsable(): Boolean =
    !features.orEmpty().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)

/**
 * Every offline Japanese voice, in a stable order shown as Voice 1, 2, 3...: Google's female voices
 * (jab, htm) come first so Voice 1 is a real female voice, then the male ones (jac, jad), then any other.
 */
fun japaneseVoiceOptions(tts: TextToSpeech?): List<MichiVoiceOption> {
    if (tts == null) return emptyList()
    val voices = runCatching {
        tts.voices.orEmpty().filter {
            it.locale.language == "ja" && !it.name.endsWith("-language") && !it.isNetworkConnectionRequired && it.isUsable()
        }
    }.getOrDefault(emptyList())
    fun family(name: String) = name.removeSuffix("-local").removeSuffix("-network")
    fun rank(f: String) = when { f.endsWith("-jab") -> 0; f.endsWith("-htm") -> 1; f.endsWith("-jac") -> 2; f.endsWith("-jad") -> 3; else -> 4 }
    val families = voices.map { family(it.name) }.distinct().sortedWith(compareBy({ rank(it) }, { it }))
    return families.mapNotNull { f ->
        val voice = voices.firstOrNull { family(it.name) == f } ?: return@mapNotNull null
        MichiVoiceOption(name = voice.name, label = f, detail = "", installed = true)
    }
}

/** The real voice behind a stored voice name and the pitch factor to apply ("neutral:1/2" are pitch blends of real voices). */
fun resolveMichiVoice(tts: TextToSpeech, name: String): Pair<android.speech.tts.Voice?, Float> {
    return tts.voices.orEmpty().firstOrNull { it.name == name && it.isUsable() } to 1f
}

/** "Female 1", "Male 2", "Neutral 1"… for a stored voice name (blank = the engine's default voice). */
fun describeMichiVoice(tts: TextToSpeech?, name: String): String {
    if (tts == null) return ""
    fun fam(n: String) = n.removeSuffix("-local").removeSuffix("-network")
    val target = name.ifBlank {
        runCatching { tts.setLanguage(Locale.JAPAN); tts.voice?.name }.getOrNull()
    } ?: return ""
    val set = dialogueVoiceSet(tts)
    return (set.male + set.female).firstOrNull { fam(it.name) == fam(target) }?.label ?: ""
}

/** Offline Japanese voices grouped for dialogue: Google's own labelling puts jac and jad on male voices, jab and htm on female ones. */
class DialogueVoiceSet(val male: List<MichiVoiceOption>, val female: List<MichiVoiceOption>)

fun dialogueVoiceSet(tts: TextToSpeech?): DialogueVoiceSet {
    if (tts == null) return DialogueVoiceSet(emptyList(), emptyList())
    val voices = runCatching {
        tts.voices.orEmpty().filter {
            it.locale.language == "ja" && !it.name.endsWith("-language") && !it.isNetworkConnectionRequired && it.isUsable()
        }
    }.getOrDefault(emptyList())
    fun family(name: String) = name.removeSuffix("-local").removeSuffix("-network")
    val byFamily = voices.groupBy { family(it.name) }.toSortedMap()
    fun option(label: String, family: String) =
        MichiVoiceOption(name = byFamily.getValue(family).first().name, label = label, detail = "", installed = true)
    val males = byFamily.keys.filter { it.endsWith("-jac") || it.endsWith("-jad") }
    val females = byFamily.keys.filter { it.endsWith("-jab") || it.endsWith("-htm") }
    return if (males.isNotEmpty() && females.isNotEmpty()) {
        DialogueVoiceSet(
            males.take(2).mapIndexed { i, f -> option("Male ${i + 1}", f) },
            females.take(2).mapIndexed { i, f -> option("Female ${i + 1}", f) }
        )
    } else {
        // Other engines do not say which voice is which: offer the first voices, pitch is shifted instead.
        val all = byFamily.keys.toList()
        DialogueVoiceSet(
            all.take(2).mapIndexed { i, f -> option("Male ${i + 1}", f) },
            all.drop(2).take(2).ifEmpty { all.take(2) }.mapIndexed { i, f -> option("Female ${i + 1}", f) }
        )
    }
}

private fun configureFrench(tts: TextToSpeech) {
    val frenchVoices = runCatching {
        tts.voices.orEmpty().filter {
            it.locale.language == "fr" && !it.features.orEmpty().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
        }
    }.getOrDefault(emptyList())

    val selected = frenchVoices.firstOrNull()
    val locale = selected?.locale ?: Locale.FRANCE
    val languageResult = runCatching { tts.setLanguage(locale) }.getOrDefault(TextToSpeech.ERROR)
    if (languageResult == TextToSpeech.ERROR || languageResult == TextToSpeech.LANG_MISSING_DATA || languageResult == TextToSpeech.LANG_NOT_SUPPORTED) {
        runCatching { tts.setLanguage(Locale.FRENCH) }
    }
    runCatching { tts.setPitch(1.0f) }
}

private val appListeners = java.util.WeakHashMap<TextToSpeech, UtteranceProgressListener>()

internal fun michiAppListener(tts: TextToSpeech): UtteranceProgressListener? =
    synchronized(appListeners) { appListeners[tts] }

/**
 * Registers a screen's progress listener. Everything goes through one router so Lo-Fi playback
 * (which the engine knows nothing about) still reports start/done to the screen, and loops keep going.
 */
fun setMichiTtsListener(tts: TextToSpeech, listener: UtteranceProgressListener) {
    synchronized(appListeners) { appListeners[tts] = listener }
    installMichiRouter(tts)
}

private val routed = java.util.Collections.newSetFromMap(java.util.WeakHashMap<TextToSpeech, Boolean>())

internal fun installMichiRouter(tts: TextToSpeech) {
    val already = synchronized(routed) { !routed.add(tts) }
    if (already) return
    tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) {
            if (LowResolutionTts.owns(utteranceId)) return
            michiAppListener(tts)?.onStart(utteranceId)
        }
        override fun onDone(utteranceId: String?) {
            if (utteranceId != null && LowResolutionTts.owns(utteranceId)) LowResolutionTts.synthesized(tts, utteranceId)
            else michiAppListener(tts)?.onDone(utteranceId)
        }
        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) {
            if (utteranceId != null && LowResolutionTts.owns(utteranceId)) LowResolutionTts.failed(tts, utteranceId)
            else michiAppListener(tts)?.onError(utteranceId)
        }
        override fun onStop(utteranceId: String?, interrupted: Boolean) {
            if (!LowResolutionTts.owns(utteranceId)) michiAppListener(tts)?.onStop(utteranceId, interrupted)
        }
    })
}

/** How a sentence should sound: the speaker's gender (male / female / unknown) and mood (happy, sad, excited…). */
class SpeechColor(val gender: String?, val tone: String?, val speaker: String? = null, val book: String? = null)

/**
 * Settings-driven variations on top of the chosen voice: a different voice and pitch for male, female and
 * unknown speakers in dialogue, and expressive pitch/speed from the mood and the ？／！ marks.
 */
private fun applySpeechExpression(context: Context, tts: TextToSpeech, text: String, color: SpeechColor?): VoiceMask {
    val plain = VoiceMask()
    val prefs = context.getSharedPreferences("michi_tts", Context.MODE_PRIVATE)
    val style = prefs.getString("style", "default") ?: "default"
    if (style == "french") return plain
    val dialogueVoices = prefs.getBoolean("dialogue_voices", false)
    val expressive = prefs.getBoolean("expressive", true)
    val characterEffects = prefs.getBoolean("character_effects", false)
    if (!dialogueVoices && !expressive && !characterEffects) return plain
    var mask = plain
    var pitch = when (style) { "cute" -> 1.35f; "old" -> 0.78f; else -> 1.0f }
    var rate = when (style) { "cute" -> 1.05f; "old" -> 0.80f; else -> 1.0f } *
        prefs.getFloat("speech_speed", 1.0f).coerceIn(0.25f, 2.0f)
    val speaks = color?.gender != null || !color?.speaker.isNullOrBlank()
    val rank = if (speaks) VoiceCast.rank(context, color?.book, color?.speaker, color?.gender) else 0
    var ownVoices = false
    if (dialogueVoices && color?.gender != null) {
        val role = VoiceCast.role(color.gender)
        val set = dialogueVoiceSet(tts)
        val narrator = runCatching { tts.voice?.name }.getOrNull()
        val names = when (role) { "male" -> set.male; "female" -> set.female; else -> set.female + set.male }.map { it.name }
        val lead = prefs.getString("voice_$role", null)?.takeIf { it.isNotBlank() } ?: defaultDialogueVoice(role, names, narrator)
        val name = VoiceCast.voiceFor(rank, lead, names)
        val applied = name?.let { runCatching { resolveMichiVoice(tts, it).first?.also { voice -> tts.voice = voice } }.getOrNull() }
        ownVoices = applied != null && role != "unknown"
        // With a real male/female voice no pitch trick is needed; otherwise shift the pitch a little.
        if (applied == null) pitch *= when (role) { "male" -> 0.84f; "female" -> 1.14f; else -> 1.0f }
        if (!characterEffects) pitch *= VoiceCast.plainPitch(if (names.size > 1) rank else rank + 1)
    }
    if (characterEffects && !color?.speaker.isNullOrBlank() && !color?.book.isNullOrBlank()) {
        mask = VoiceCast.mask(rank, color?.speaker, color?.gender, ownVoices)
        pitch *= mask.pitch
    }
    if (expressive) {
        when (color?.tone?.lowercase()) {
            "happy", "excited" -> { pitch *= 1.07f; rate *= 1.08f }
            "sad" -> { pitch *= 0.93f; rate *= 0.90f }
        }
        val last = text.trimEnd('」', '』', '\n', ' ', '"').lastOrNull()
        when (last) {
            '？', '?' -> pitch *= 1.06f
            '！', '!' -> { pitch *= 1.04f; rate *= 1.05f }
        }
    }
    runCatching {
        // The player speeds the sound up (or slows it down) by the speaker's size, which moves the pitch and the pace with it.
        tts.setPitch((pitch / mask.size).coerceIn(0.5f, 2.0f))
        tts.setSpeechRate((rate / mask.size).coerceIn(0.25f, 2.0f))
    }
    return mask
}

/** The voice of a role nobody chose: one that is not the narrator's when there is another. Unknown speakers keep the narrator's. */
fun defaultDialogueVoice(role: String, names: List<String>, narrator: String?): String? =
    if (role == "unknown") narrator?.takeIf { it in names } else names.firstOrNull { it != narrator } ?: names.firstOrNull()

/** The style of the chosen voice: "lofi" and "french" change how text is spoken; everything else speaks plainly. */
fun michiVoiceStyle(context: Context): String? = context.getSharedPreferences("michi_tts", Context.MODE_PRIVATE).getString("style", null)

/** The text as it is handed to the engine (the French voice reads Japanese through a transliteration). */
fun michiTextToSpeak(context: Context, tts: TextToSpeech, text: String): String {
    val french = michiVoiceStyle(context) == "french" || runCatching { tts.voice?.locale?.language == "fr" }.getOrDefault(false)
    return if (french && containsJapanese(text)) transliterateForFrench(text) else text
}

/** [quick]: the engine was already configured by the caller, so it speaks at once (no voice set-up before each word). */
/** [ownPlayback]: the app plays the speech itself (as for the Lo-Fi voice), so that the reading cursor can follow its sound. */
fun safeSpeakMichiTts(tts: TextToSpeech?, text: String, utteranceId: String? = null, context: Context? = null, color: SpeechColor? = null, quick: Boolean = false, ownPlayback: Boolean = false): Boolean {
    if (tts == null || text.isBlank()) return false
    return runCatching {
        var mask = VoiceMask()
        if (context != null && !quick) { configureMichiTts(context, tts); mask = applySpeechExpression(context, tts, text, color) }
        val selectedStyle = context?.getSharedPreferences("michi_tts", Context.MODE_PRIVATE)?.getString("style", null)
        val isFrench = selectedStyle == "french" || runCatching { tts.voice?.locale?.language == "fr" }.getOrDefault(false)
        val speakText = if (isFrench && containsJapanese(text)) transliterateForFrench(text) else text
        if (speakText.isBlank()) return@runCatching false
        val id = utteranceId ?: "michi-tts-${text.hashCode()}"
        if (selectedStyle == "lofi") {
            LowResolutionTts.synthesizeAndPlay(tts, speakText, context, id, mask, true)
        } else if ((mask.effect != null || mask.size != 1f || ownPlayback) && context != null) {
            LowResolutionTts.synthesizeAndPlay(tts, speakText, context, id, mask, false)
        } else {
            LowResolutionTts.cancel(tts)
            tts.speak(speakText, TextToSpeech.QUEUE_FLUSH, null, id) == TextToSpeech.SUCCESS
        }
    }.getOrDefault(false)
}

/** Silences [tts] at once, also when the app plays its speech itself (reading cursor, Lo-Fi, character voices): the engine alone knows nothing of it. */
fun stopMichiTts(tts: TextToSpeech?) {
    if (tts == null) return
    LowResolutionTts.cancel(tts)
    runCatching { tts.stop() }
}

/** Downsamples to 11.025 kHz, quantizes to roughly 5-bit resolution, and adds mild saturation. */
private object LowResolutionTts {
    private const val OUTPUT_RATE = 11025
    private val generation = AtomicInteger(0)
    @Volatile private var activeTrack: AudioTrack? = null
    @Volatile private var owner: java.lang.ref.WeakReference<TextToSpeech>? = null   // whose speech is prepared or played

    private class Pending(val output: File, val ticket: Int, val text: String, val originalId: String, val mask: VoiceMask, val lofi: Boolean)
    private class Processed(val pcm: ByteArray, val rate: Int)
    private val pending = java.util.concurrent.ConcurrentHashMap<String, Pending>()

    fun owns(synthId: String?): Boolean = synthId != null && pending.containsKey(synthId)

    fun synthesizeAndPlay(tts: TextToSpeech, text: String, context: Context?, id: String, mask: VoiceMask, lofi: Boolean): Boolean {
        val appContext = context?.applicationContext ?: return tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, id) == TextToSpeech.SUCCESS
        val ticket = generation.incrementAndGet()
        stopPlayback()
        owner = java.lang.ref.WeakReference(tts)
        val output = File(appContext.cacheDir, "michi_lofi_$ticket.wav")
        val synthId = "${id}_lofi_$ticket"
        return try {
            installMichiRouter(tts)   // keeps the screen's own listener informed (start / done)
            // Those stopped while still being prepared never report back.
            pending.entries.removeAll { (_, job) -> (job.ticket < ticket).also { if (it) job.output.delete() } }
            pending[synthId] = Pending(output, ticket, text, id, mask, lofi)
            tts.stop()
            val result = tts.synthesizeToFile(text, Bundle(), output, synthId)
            if (result != TextToSpeech.SUCCESS) {
                pending.remove(synthId)
                output.delete()
                tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, id) == TextToSpeech.SUCCESS
            } else true
        } catch (_: Exception) {
            pending.remove(synthId)
            output.delete()
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, id) == TextToSpeech.SUCCESS
        }
    }

    /** Stops what is prepared or played for [tts]; another screen's speech goes on. */
    fun cancel(tts: TextToSpeech) {
        if (owner?.get() !== tts) return
        generation.incrementAndGet()
        stopPlayback()
    }

    /** The engine finished writing the WAV: degrade it, play it, and tell the screen when it is over. */
    fun synthesized(tts: TextToSpeech, synthId: String) {
        val job = pending.remove(synthId) ?: return
        if (job.ticket != generation.get()) { job.output.delete(); return }
        Thread {
            val app = michiAppListener(tts)
            try {
                val processed = processWav(job.output.readBytes(), job.mask, job.lofi)
                if (processed == null || processed.pcm.isEmpty() || job.ticket != generation.get()) {
                    if (processed == null && job.ticket == generation.get()) tts.speak(job.text, TextToSpeech.QUEUE_FLUSH, null, job.originalId)
                    return@Thread
                }
                SpeechCursor.begin(job.originalId, job.text, processed.pcm, processed.rate)
                app?.onStart(job.originalId)
                val finished = play(processed.pcm, processed.rate, job.ticket)
                if (job.ticket == generation.get()) SpeechCursor.end()
                if (finished && job.ticket == generation.get()) app?.onDone(job.originalId)
            } catch (_: Exception) {
                // If the engine emitted an unsupported WAV format, fall back to ordinary TTS.
                if (job.ticket == generation.get()) tts.speak(job.text, TextToSpeech.QUEUE_FLUSH, null, job.originalId)
            } finally {
                job.output.delete()
            }
        }.start()
    }

    fun failed(tts: TextToSpeech, synthId: String) {
        val job = pending.remove(synthId) ?: return
        job.output.delete()
        if (job.ticket == generation.get()) tts.speak(job.text, TextToSpeech.QUEUE_FLUSH, null, job.originalId)
    }

    private fun processWav(bytes: ByteArray, mask: VoiceMask, lofi: Boolean): Processed? {
        if (bytes.size < 44 || String(bytes, 0, 4, Charsets.US_ASCII) != "RIFF" || String(bytes, 8, 4, Charsets.US_ASCII) != "WAVE") return null
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var offset = 12
        var format = -1
        var channels = 0
        var sampleRate = 0
        var bits = 0
        var dataOffset = -1
        var dataSize = 0
        while (offset + 8 <= bytes.size) {
            val chunk = String(bytes, offset, 4, Charsets.US_ASCII)
            val size = buffer.getInt(offset + 4).coerceAtLeast(0)
            val body = offset + 8
            if (body + size > bytes.size) break
            when (chunk) {
                "fmt " -> if (size >= 16) {
                    format = buffer.getShort(body).toInt() and 0xffff
                    channels = buffer.getShort(body + 2).toInt() and 0xffff
                    sampleRate = buffer.getInt(body + 4)
                    bits = buffer.getShort(body + 14).toInt() and 0xffff
                }
                "data" -> { dataOffset = body; dataSize = size; break }
            }
            offset = body + size + (size and 1)
        }
        if (format != 1 || channels !in 1..2 || sampleRate <= 0 || bits != 16 || dataOffset < 0) return null
        val frameCount = dataSize / (2 * channels)
        if (frameCount <= 0) return null
        val source = ShortArray(frameCount)
        for (frame in 0 until frameCount) {
            var sum = 0
            for (channel in 0 until channels) sum += buffer.getShort(dataOffset + (frame * channels + channel) * 2).toInt()
            source[frame] = (sum / channels).toShort()
        }
        val effect = mask.effect
        val outRate = if (lofi) OUTPUT_RATE else sampleRate
        val outputFrames = max(1, (frameCount.toLong() * outRate / sampleRate).toInt())
        val result = ByteBuffer.allocate(outputFrames * 2).order(ByteOrder.LITTLE_ENDIAN)
        // About 5 bits of amplitude detail, with a small soft-saturation curve to keep it pleasant.
        val levels = 24f
        // Character effects (state for the little filters).
        fun coeff(cut: Double) = (1.0 - kotlin.math.exp(-2.0 * Math.PI * cut / outRate)).toFloat()
        val lowA = coeff(if (effect == "muffled") 1300.0 else 3200.0)
        val highA = coeff(320.0)
        var low = 0f
        var high = 0f
        for (i in 0 until outputFrames) {
            val sourcePosition = i.toDouble() * sampleRate / outRate
            val left = min(frameCount - 1, sourcePosition.toInt())
            val right = min(frameCount - 1, left + 1)
            val fraction = (sourcePosition - left).toFloat()
            var sample = source[left] + (source[right] - source[left]) * fraction
            sample /= 32768f
            if (lofi) {
                sample = (sample * 1.18f) / (1f + kotlin.math.abs(sample) * 0.18f)
                sample = (sample * levels).toInt() / levels
            }
            when (effect) {
                "muffled" -> { low += lowA * (sample - low); sample = low * 1.3f }
                "wobble" -> sample *= (0.72f + 0.28f * kotlin.math.sin(2.0 * Math.PI * 6.0 * i / outRate).toFloat())
                // An old voice trembles a little.
                "aged" -> sample *= (0.86f + 0.14f * kotlin.math.sin(2.0 * Math.PI * 5.2 * i / outRate).toFloat())
                "radio" -> {
                    high += highA * (sample - high)
                    val band = sample - high
                    low += lowA * (band - low)
                    sample = (low * 1.8f) / (1f + kotlin.math.abs(low * 1.8f) * 0.8f)
                }
            }
            result.putShort((sample.coerceIn(-1f, 1f) * 32767f).toInt().toShort())
        }
        return Processed(result.array(), (outRate * mask.size).toInt())
    }

    /** Plays the audio; true when it ran to its end (false if it was replaced or failed). */
    private fun play(pcm: ByteArray, rate: Int, ticket: Int): Boolean {
        if (ticket != generation.get()) return false
        val minBuffer = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBuffer <= 0) return false
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
            .setBufferSizeInBytes(max(minBuffer, pcm.size))
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        synchronized(this) {
            if (ticket != generation.get()) { track.release(); return false }
            activeTrack?.release()
            activeTrack = track
        }
        try {
            track.write(pcm, 0, pcm.size)
            if (ticket != generation.get()) return false
            track.play()
            SpeechCursor.started()
            val durationMs = pcm.size * 1000L / (rate * 2L)
            Thread.sleep(durationMs + 100L)
            return true
        } catch (_: Exception) {
            return false
        } finally {
            synchronized(this) {
                if (activeTrack === track) activeTrack = null
            }
            runCatching { track.stop() }
            track.release()
        }
    }

    private fun stopPlayback() {
        SpeechCursor.end()
        synchronized(this) {
            runCatching { activeTrack?.pause() }
            runCatching { activeTrack?.flush() }
            runCatching { activeTrack?.release() }
            activeTrack = null
        }
    }
}

private fun containsJapanese(text: String): Boolean = text.any {
    it in '\u3040'..'\u30ff' || it in '\u3400'..'\u9fff' || it in '\uf900'..'\ufaff'
}

private fun transliterateForFrench(text: String): String {
    // Android has its own converter for apps only from version 10 on.
    if (android.os.Build.VERSION.SDK_INT < 29) return romajiForFrench(text)
    val transliterated = runCatching {
        Transliterator.getInstance("Japanese-Latin; Latin-ASCII").transliterate(text)
    }.getOrElse {
        runCatching { Transliterator.getInstance("Any-Latin; Latin-ASCII").transliterate(text) }.getOrDefault("")
    }
    val cleaned = transliterated
        .replace(Regex("[\\u3040-\\u30ff\\u3400-\\u9fff\\uf900-\\ufaff]"), " ")
        .replace(Regex("[\\p{Cc}\\p{Cf}]"), " ")
        .replace(Regex("[^\\p{IsLatin}\\p{N}\\s.,!?;:'\\\"()\\-]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
    if (cleaned.isNotBlank()) return cleaned
    return runCatching {
        Transliterator.getInstance("Any-Latin; Latin-ASCII").transliterate(text)
            .replace(Regex("[^A-Za-z0-9\\s.,!?;:'\\\"()\\-]"), " ")
            .replace(Regex("\\s+"), " ").trim()
    }.getOrDefault("")
}

/** Japanese in plain Latin letters, from its reading: "今日は、いい。" gives "kyou wa, ii." */
internal fun romajiForFrench(text: String): String {
    val punctuation = mapOf('。' to '.', '、' to ',', '！' to '!', '？' to '?', '…' to '.')
    return JapaneseReadingAnalyzer.morphemes(text).joinToString(" ") { m ->
        val kana = if (m.pos == "助詞") when (m.surface) { "は" -> "わ"; "へ" -> "え"; "を" -> "お"; else -> m.reading } else m.reading
        java.text.Normalizer.normalize(com.example.michi.data.kana.KanaText.toRomaji(kana), java.text.Normalizer.Form.NFD)
            .map { punctuation[it] ?: it }.filter { it.code < 128 }.joinToString("").replace("'", "")
    }.replace(Regex("\\s+([.,!?])"), "$1").replace(Regex("\\s+"), " ").trim()
}

/** The first of a word's pronunciations, when it lists several ("ほ / ぽ", "こう、ただす"): the one read aloud in reviews. */
fun firstPronunciation(reading: String): String = reading.split('/', '／', '、', ',', '・').first().trim().ifBlank { reading }

/** Settings, under Text-to-speech: grammar sentences, expressions and written sentences are read when their answer shows. */
fun readsAnswersAloud(context: Context): Boolean =
    context.getSharedPreferences("michi_review_settings", Context.MODE_PRIVATE).getBoolean("speak_grammar", true)
