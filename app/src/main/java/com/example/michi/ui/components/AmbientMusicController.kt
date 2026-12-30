// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.components

import android.content.Context
import android.media.AudioManager
import com.example.michi.music.StretchPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import com.example.michi.music.MusicPreferences
import kotlin.math.cos
import kotlin.math.sin

/**
 * Two-player loop engine. A second player is started at the configured loop-in point
 * while the outgoing player approaches loop-out; equal-power gains crossfade them.
 */
internal object AmbientMusicController {
    private const val DEFAULT_CROSSFADE_MS = 2_500L
    private const val TICK_MS = 40L

    private val handler = Handler(Looper.getMainLooper())
    private var players: Array<StretchPlayer>? = null
    private var activeIndex = 0
    private var isCrossfading = false
    private var fadeStartedAt = 0L
    private var fadeDuration = DEFAULT_CROSSFADE_MS
    private var loopStartMs = 0L
    private var loopEndMs = Long.MAX_VALUE
    private var customUri: Uri? = null
    private var scheduledMode = false
    private var appContext: Context? = null
    private var focusManager: AudioManager? = null
    private var focusHeld = false
    private var resumeAfterFocus = false
    private var ducked = false
    private var focusMode = MusicPreferences.FOCUS_MIX
    private var outputVolume = 0.65f
    private var trackVolume = 1f      // 0..3
    private var trackPitch = 1f
    private var trackSpeed = 1f
    private var trackReverb = 0f

    /** Share of the player's own volume (it cannot exceed 100%); the rest of a >100% setting comes from the enhancer. */
    // Silent while a preview plays: two pieces of music at once are neither.
    private fun scale() = if (isPreviewing || isLoopPreviewing) 0f else outputVolume * trackVolume * builtinGain * switchGain
    private fun applyScale() { if (!isCrossfading) players?.let { pair -> runCatching { pair[activeIndex].setVolume(scale(), scale()) } } }

    // The change between the day and the night sound: the one playing fades out, the other fades in.
    private const val SWITCH_FADE_MS = 4_000f
    private var switchGain = 1f
    private var switchOutAt = 0L
    private var switchInAt = 0L
    private var startSilent = false
    private var lastPeriodCheck = 0L

    /** True when "Day / night" now asks for another sound than the one playing. */
    private fun periodChanged(context: Context): Boolean {
        val prefs = MusicPreferences(context)
        if (scheduledMode || prefs.mode() != com.example.michi.music.MusicPlaybackMode.DAY_NIGHT) return false
        val next = prefs.resolveSelection().first
        return next != customUri || (next == null && prefs.resolveBuiltinAsset() != builtinAsset)
    }

    /** The built-in day track is mastered about 23 dB louder than the night one (-13.8 vs -37.2 LUFS): it plays as loud as the night. */
    private const val DAY_TRACK_GAIN = 0.0676f
    /** Both are quiet recordings (about -37 LUFS once levelled): played 8 dB louder, still far from clipping. */
    private const val BUILTIN_BOOST = 2.5f
    private var builtinGain = 1f
    private var builtinAsset: String? = null   // the built-in sound playing now

    var isPlaying: Boolean by mutableStateOf(false)
        private set
    var isPreviewing: Boolean by mutableStateOf(false)
        private set
    var isCrossfadePreviewing: Boolean by mutableStateOf(false)
        private set
    var previewProgress: Float by mutableFloatStateOf(0f)
        private set
    /** The loop editor's "Preview": the loop played once from a chosen point to its end. */
    var isLoopPreviewing: Boolean by mutableStateOf(false)
        private set
    var loopPreviewPositionMs: Long by androidx.compose.runtime.mutableLongStateOf(0L)
        private set
    private var loopPreviewRunnable: Runnable? = null
    private var previewRunnable: Runnable? = null
    private var previewPlayers: Pair<StretchPlayer, StretchPlayer>? = null
    private var trackPreviewPlayer: StretchPlayer? = null
    var onOpenSettings: (() -> Unit)? = null
    private var lastToggleAt = 0L
    private var wake: android.os.PowerManager.WakeLock? = null
    /** Without the foreground service (no notification) a plain wake lock keeps the music going with the screen off. */
    private fun holdWake(on: Boolean) = runCatching {
        if (on) {
            if (wake?.isHeld != true) {
                val pm = appContext?.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager ?: return@runCatching
                wake = pm.newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "michi:music-app").apply { setReferenceCounted(false); acquire(12 * 60 * 60 * 1000L) }
            }
        } else if (wake?.isHeld == true) wake?.release()
    }
    /** True while the music menu is on screen: holding or double-tapping the music button then does nothing. */
    @Volatile var menuOpen = false

    private fun log(message: String) { Log.i("MichiMusic", message) }

    /** What the notification and media session show. */
    var nowPlayingTitle: String = "Ambient music"
        private set
    val isExclusive: Boolean get() = focusMode == MusicPreferences.FOCUS_EXCLUSIVE

    /** Pause / resume from the notification, the lock screen or a headset button. */
    /** Position and length of the track (absolute, in the file) for the notification's progress bar. */
    fun currentPositionMs(): Long = runCatching { players?.get(activeIndex)?.currentPosition?.toLong() }.getOrNull() ?: 0L
    fun durationMs(): Long = runCatching { players?.get(activeIndex)?.duration?.toLong() }.getOrNull()?.coerceAtLeast(0L) ?: 0L
    fun playbackSpeed(): Float = trackSpeed
    /** Seeking from the notification moves the playing track (the loop points still apply afterwards). */
    fun seekFromOutside(ms: Long) {
        val pair = players ?: return
        if (isCrossfading) return
        runCatching { pair[activeIndex].seekTo(ms.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()) }
        com.example.michi.music.MusicService.syncPosition()
    }
    private var lastSync = 0L
    /** The media service (and with it the phone's music-player card) runs in "Pause for other audio" mode, or when the user keeps it on. */
    private fun usesService(context: Context) = focusMode == MusicPreferences.FOCUS_EXCLUSIVE || MusicPreferences(context).keepAlive()

    fun pauseFromOutside() { if (isPlaying) { pausePlayers(); com.example.michi.music.MusicService.refresh() } }
    fun resumeFromOutside() { if (!isPlaying && players != null) { resumePlayers(); com.example.michi.music.MusicService.refresh() } }

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        log("focus change $change")
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> stop()
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                if (isPlaying) {
                    resumeAfterFocus = true
                    pausePlayers()
                }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                if (resumeAfterFocus) {
                    resumeAfterFocus = false
                    resumePlayers()
                } else if (ducked) {
                    ducked = false
                    val pair = players
                    if (pair != null) {
                        runCatching { pair[activeIndex].setVolume(scale(), scale()) }
                        if (isCrossfading) runCatching { pair[1 - activeIndex].setVolume(scale() * 0.5f, scale() * 0.5f) }
                    }
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                ducked = true
                players?.forEach { runCatching { it.setVolume(scale() * 0.3f, scale() * 0.3f) } }
            }
        }
    }

    private val fadeRunnable = object : Runnable {
        override fun run() {
            val pair = players ?: return
            if (!isPlaying) return
            if (scheduledMode) {
                val context = appContext
                val slot = context?.let { MusicPreferences(it).currentScheduleSlot() }
                val nextUri = slot?.let { Uri.parse(it.uri) }
                if (nextUri != null && nextUri != customUri) {
                    val prefs = MusicPreferences(context!!)
                    val settings = prefs.loopSettings(nextUri)
                    startScheduled(context, nextUri, settings, focusMode, keep = true)
                    return
                }
            }
            val active = pair[activeIndex]
            val standby = pair[1 - activeIndex]
            if (active.broken) { log("player broken, stopping"); stop()
                appContext?.let { android.widget.Toast.makeText(it, com.example.michi.translate.UiText.of("This music could not be played."), android.widget.Toast.LENGTH_LONG).show() }
                return
            }   // decoding or the audio output failed: do not show "playing" in silence
            val duration = runCatching { active.duration.toLong() }.getOrDefault(0L)
            // While the length is still unknown (0 or a placeholder) there is no loop point to react to yet.
            val known = duration > 2_000L
            val effectiveEnd = (if (known) loopEndMs.coerceAtMost(duration) else loopEndMs).coerceAtLeast(loopStartMs + 1L)
            val crossfade = fadeDuration.coerceAtMost(((effectiveEnd - loopStartMs) / 2L).coerceAtLeast(0L))

            if (!isCrossfading) {
                if (known) fadeDuration = fadeDuration.coerceAtMost(crossfade.coerceAtLeast(1L))
                val position = runCatching { active.currentPosition.toLong() }.getOrDefault(0L)
                // `ended`: the file turned out shorter than its metadata said, so loop now instead of staying silent.
                if (position >= effectiveEnd - crossfade || active.ended) {
                    try {
                        standby.seekTo(loopStartMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
                        standby.setVolume(0f, 0f)
                        standby.start()
                        isCrossfading = true
                        fadeStartedAt = SystemClock.elapsedRealtime()
                    } catch (_: Exception) {
                        stop()
                        return
                    }
                }
            }

            if (isCrossfading) {
                val progress = ((SystemClock.elapsedRealtime() - fadeStartedAt).toFloat() /
                    fadeDuration.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                val outgoing = cos(progress * Math.PI / 2.0).toFloat()
                val incoming = sin(progress * Math.PI / 2.0).toFloat()
                runCatching { active.setVolume(scale() * outgoing, scale() * outgoing) }
                runCatching { standby.setVolume(scale() * incoming, scale() * incoming) }
                if (progress >= 1f) {
                    try {
                        active.pause()
                        active.seekTo(loopStartMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
                        active.setVolume(0f, 0f)
                        standby.setVolume(scale(), scale())
                        activeIndex = 1 - activeIndex
                        isCrossfading = false
                    } catch (_: Exception) {
                        stop()
                        return
                    }
                }
            }
            val nowTick = SystemClock.elapsedRealtime()
            val context = appContext
            if (switchInAt > 0L) {
                switchGain = ((nowTick - switchInAt) / SWITCH_FADE_MS).coerceIn(0f, 1f)
                if (!isCrossfading) runCatching { pair[activeIndex].setVolume(scale(), scale()) }
                if (switchGain >= 1f) switchInAt = 0L
            } else if (switchOutAt > 0L && context != null) {
                switchGain = 1f - ((nowTick - switchOutAt) / SWITCH_FADE_MS).coerceIn(0f, 1f)
                if (!isCrossfading) runCatching { pair[activeIndex].setVolume(scale(), scale()) }
                if (switchGain <= 0f) {
                    startSilent = true
                    val started = startFromPreferences(context, keep = true)
                    startSilent = false
                    if (started) switchInAt = SystemClock.elapsedRealtime()
                    return   // the new start has its own tick
                }
            } else if (context != null && nowTick - lastPeriodCheck > 1_000L) {
                lastPeriodCheck = nowTick
                if (periodChanged(context)) switchOutAt = nowTick
            }
            if (nowTick - lastSync > 1_000L) { lastSync = nowTick; com.example.michi.music.MusicService.syncPosition() }
            handler.postDelayed(this, TICK_MS)
        }
    }

    /** Asks once for permission to show the music notification (Android 13+); the music plays either way. */
    private fun askNotificationPermission(context: Context) {
        if (android.os.Build.VERSION.SDK_INT < 33) return
        val activity = generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }.filterIsInstance<android.app.Activity>().firstOrNull() ?: return
        val prefs = context.getSharedPreferences("michi_music", Context.MODE_PRIVATE)
        if (prefs.getBoolean("asked_notifications", false)) return
        if (activity.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED) return
        prefs.edit().putBoolean("asked_notifications", true).apply()
        activity.requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 4711)
    }

    fun toggle(context: Context): Boolean {
        // Rapid taps used to start and stop the engine back to back (it then flickered and switched itself off).
        val now = SystemClock.elapsedRealtime()
        if (now - lastToggleAt < 450L) return isPlaying
        lastToggleAt = now
        log("toggle: playing=$isPlaying")
        if (isPlaying) {
            stop()
            return false
        }
        askNotificationPermission(context)
        return startFromPreferences(context)
    }

    /** The music source was changed while playing: the new one starts at once (no stop in between for the user). */
    fun switchSource(context: Context) {
        if (!isPlaying) return
        val prefs = MusicPreferences(context)
        val custom = prefs.mode() == com.example.michi.music.MusicPlaybackMode.CUSTOM
        val next = when {
            !custom -> prefs.resolveSelection().first
            prefs.scheduleEnabled() -> prefs.currentScheduleSlot()?.let { Uri.parse(it.uri) } ?: return   // no slot yet
            else -> prefs.selectedUri() ?: return   // "My music" with nothing chosen: what plays goes on
        }
        // Same music under the new setting (e.g. "Day only" during the day): no restart.
        val same = scheduledMode == (custom && prefs.scheduleEnabled()) && next == customUri &&
            (next != null || prefs.resolveBuiltinAsset() == builtinAsset)
        if (same) return
        startFromPreferences(context, keep = true)
    }

    private fun startFromPreferences(context: Context, keep: Boolean = false): Boolean {
        val prefs = MusicPreferences(context)
        if (prefs.mode() == com.example.michi.music.MusicPlaybackMode.CUSTOM && prefs.scheduleEnabled()) {
            val slot = prefs.currentScheduleSlot() ?: return false
            val uri = Uri.parse(slot.uri)
            return startScheduled(context, uri, prefs.loopSettings(uri), prefs.focusMode(), keep)
        }
        if (prefs.mode() == com.example.michi.music.MusicPlaybackMode.CUSTOM && prefs.selectedUri() == null) return false
        val selected = prefs.resolveSelection()
        val uri = selected.first
        val loop = uri?.let { prefs.loopSettings(it) } ?: com.example.michi.music.TrackLoopSettings()
        return start(
            context = context,
            uri = uri,
            crossfadeMs = selected.second,
            focusModeValue = prefs.focusMode(),
            startMs = loop.startMs,
            endMs = loop.endMs,
            trackVolumeValue = loop.trackVolume,
            pitchValue = loop.pitch,
            speedValue = loop.speed,
            reverbValue = loop.reverb,
            keep = keep
        )
    }

    fun updateCrossfade(value: Long) {
        val duration = ((loopEndMs - loopStartMs) / 2L).coerceAtLeast(1L)
        fadeDuration = value.coerceAtLeast(0L).coerceAtMost(duration)
    }

    fun setTrackVolume(uri: Uri, value: Float) {
        if (customUri != uri) return
        trackVolume = value.coerceIn(0f, MusicPreferences.MAX_TRACK_VOLUME)
        setOutputVolume(outputVolume)
    }

    /** Pitch and speed take effect immediately on what is playing (and on the standby player for the next loop). */
    fun setPitchSpeed(uri: Uri, pitch: Float, speed: Float) {
        if (customUri != uri) return
        val newPitch = pitch.coerceIn(MusicPreferences.MIN_RATE, MusicPreferences.MAX_RATE)
        val newSpeed = speed.coerceIn(MusicPreferences.MIN_RATE, MusicPreferences.MAX_RATE)
        if (newPitch == trackPitch && newSpeed == trackSpeed) return   // re-applying identical values only causes glitches
        trackPitch = newPitch
        trackSpeed = newSpeed
        // The stretcher glides to the new values while playing: no restart, no click.
        players?.forEach { it.setPitchSpeed(trackPitch, trackSpeed) }
        previewPlayers?.let { it.first.setPitchSpeed(trackPitch, trackSpeed); it.second.setPitchSpeed(trackPitch, trackSpeed) }
        trackPreviewPlayer?.setPitchSpeed(trackPitch, trackSpeed)
    }

    /** Reverb amount (0..1) for what is playing, effective immediately. */
    fun setReverb(uri: Uri, value: Float) {
        if (customUri != uri) return
        trackReverb = value.coerceIn(0f, 1f)
        players?.forEach { it.setReverb(trackReverb) }
    }

    fun setOutputVolume(value: Float) {
        outputVolume = value.coerceIn(0f, MusicPreferences.MAX_OVERALL_VOLUME)
        val pair = players ?: return
        if (isCrossfading) {
            pair[activeIndex].setVolume(scale() * 0.5f, scale() * 0.5f)
            pair[1 - activeIndex].setVolume(scale() * 0.5f, scale() * 0.5f)
        } else {
            pair[activeIndex].setVolume(scale(), scale())
        }
    }

    fun start(
        context: Context,
        uri: Uri?,
        crossfadeMs: Long,
        focusModeValue: String,
        startMs: Long = 0L,
        endMs: Long = Long.MAX_VALUE,
        trackVolumeValue: Float = 1f,
        pitchValue: Float = 1f,
        speedValue: Float = 1f,
        reverbValue: Float = 0f,
        /** Another track takes over: the service, wake lock and audio focus stay (Android refuses them again in the background). */
        keep: Boolean = false
    ): Boolean {
        endPlayers(keep)
        appContext = context.applicationContext
        scheduledMode = false
        switchOutAt = 0L
        switchInAt = 0L
        switchGain = if (startSilent) 0f else 1f
        var first: StretchPlayer? = null
        var second: StretchPlayer? = null
        return try {
            focusMode = focusModeValue
            outputVolume = MusicPreferences(context).volume()
            trackVolume = trackVolumeValue.coerceIn(0f, MusicPreferences.MAX_TRACK_VOLUME)
            builtinAsset = if (uri == null) MusicPreferences(context).resolveBuiltinAsset() else null
            builtinGain = when (builtinAsset) {
                null -> 1f
                "ambient_day.mp3" -> DAY_TRACK_GAIN * BUILTIN_BOOST
                else -> BUILTIN_BOOST
            }
            trackPitch = pitchValue.coerceIn(MusicPreferences.MIN_RATE, MusicPreferences.MAX_RATE)
            trackSpeed = speedValue.coerceIn(MusicPreferences.MIN_RATE, MusicPreferences.MAX_RATE)
            trackReverb = reverbValue.coerceIn(0f, 1f)
            focusManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            if (focusMode == MusicPreferences.FOCUS_EXCLUSIVE && !focusHeld) {
                val result = focusManager?.requestAudioFocus(
                    focusListener,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN
                ) ?: AudioManager.AUDIOFOCUS_REQUEST_FAILED
                focusHeld = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
                if (!focusHeld) { stop(); return false }
            }

            if (uri != null) runCatching { MusicPreferences(context).recordRecentSelection(uri) }   // feeds "Last used" sorting
            // A trim saved for another file (a backup loaded on a different phone) can start past the end of this
            // track: it is then ignored and the whole track plays.
            var from = startMs.coerceAtLeast(0L)
            var to = endMs
            first = runCatching { createPlayer(context.applicationContext, uri, from) }
                .getOrElse { from = 0L; to = Long.MAX_VALUE; createPlayer(context.applicationContext, uri, 0L) }
            val length = first.duration.toLong()
            if (from > 0L && length > 2_000L && from >= length - 500L) {
                runCatching { first.release() }
                from = 0L; to = Long.MAX_VALUE
                first = createPlayer(context.applicationContext, uri, 0L)
            }
            second = createPlayer(context.applicationContext, uri, from)
            players = arrayOf(first, second)
            activeIndex = 0
            isCrossfading = false
            customUri = uri
            loopStartMs = from
            loopEndMs = to
            fadeDuration = crossfadeMs.coerceAtLeast(0L)
            val duration = first.duration.toLong()
            // A missing or tiny duration in the file's metadata must not shrink the loop to a sliver; the tick below clamps to the real length.
            if (duration > 2_000L) loopEndMs = loopEndMs.coerceAtMost(duration)
            loopEndMs = loopEndMs.coerceAtLeast(loopStartMs + 1L)
            fadeDuration = fadeDuration.coerceAtMost(((loopEndMs - loopStartMs) / 2L).coerceAtLeast(1L))
            first.seekTo(loopStartMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
            first.setVolume(scale(), scale())
            second.setVolume(0f, 0f)
            first.start()
            isPlaying = true
            resumeAfterFocus = false
            nowPlayingTitle = uri?.let { u -> com.example.michi.music.MusicLibraryRepository.tracks.value.firstOrNull { it.uri == u }?.title } ?: "Ambient music"
            if (usesService(context)) {
                if (keep && com.example.michi.music.MusicService.instance != null) com.example.michi.music.MusicService.refresh()
                else com.example.michi.music.MusicService.start(context.applicationContext)
            } else holdWake(true)
            handler.removeCallbacks(fadeRunnable)
            handler.post(fadeRunnable)
            true
        } catch (e: Exception) {
            Log.e("MichiMusic", "start failed", e)
            if (players == null) {
                runCatching { first?.release() }
                runCatching { second?.release() }
            }
            stop()
            false
        }
    }

    private fun startScheduled(context: Context, uri: Uri, settings: com.example.michi.music.TrackLoopSettings, focus: String, keep: Boolean = false): Boolean {
        val started = start(context, uri, settings.crossfadeMs, focus, settings.startMs, settings.endMs, settings.trackVolume, settings.pitch, settings.speed, settings.reverb, keep)
        if (started) scheduledMode = true
        return started
    }

    fun previewCrossfade(context: Context, uri: Uri, startMs: Long, endMs: Long, crossfadeMs: Long, contextSeconds: Int = 1, pitch: Float = 1f, speed: Float = 1f, reverb: Float = 0f) {
        stopPreview()
        stop()
        trackPitch = pitch.coerceIn(MusicPreferences.MIN_RATE, MusicPreferences.MAX_RATE)
        trackSpeed = speed.coerceIn(MusicPreferences.MIN_RATE, MusicPreferences.MAX_RATE)
        trackReverb = reverb.coerceIn(0f, 1f)
        val fadeDurationMs = minOf(crossfadeMs.coerceAtLeast(0L), ((endMs - startMs).coerceAtLeast(0L) / 2L))
        val contextMs = contextSeconds.coerceIn(0, 30) * 1_000L
        val preRollMs = contextMs
        val postRollMs = contextMs
        var outgoing: StretchPlayer? = null
        var incoming: StretchPlayer? = null
        try {
            outgoing = createPlayer(context.applicationContext, uri, startMs)
            incoming = createPlayer(context.applicationContext, uri, startMs)
            previewPlayers = outgoing!! to incoming!!
            val end = minOf(endMs, outgoing.duration.toLong())
            val fadeStart = (end - fadeDurationMs).coerceAtLeast(startMs)
            val outgoingStart = (fadeStart - preRollMs).coerceAtLeast(startMs)
            val actualPreRoll = fadeStart - outgoingStart
            outgoing.seekTo(outgoingStart.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
            incoming.seekTo(startMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
            incoming.setVolume(0f, 0f)
            outgoing.setVolume(1f, 1f)
            outgoing.start()
            val totalDuration = actualPreRoll + fadeDurationMs + postRollMs
            val startedAt = SystemClock.elapsedRealtime()
            isPreviewing = true
            isCrossfadePreviewing = true
            previewProgress = 0f
            var incomingStarted = false
            val preview = object : Runnable {
                override fun run() {
                    val elapsed = (SystemClock.elapsedRealtime() - startedAt).coerceAtLeast(0L)
                    previewProgress = (elapsed.toFloat() / totalDuration.coerceAtLeast(1L)).coerceIn(0f, 1f)
                    if (!incomingStarted && elapsed >= actualPreRoll) {
                        incomingStarted = true
                        runCatching { incoming?.start() }
                    }
                    if (incomingStarted && fadeDurationMs > 0L) {
                        val fadeElapsed = (elapsed - actualPreRoll).coerceAtLeast(0L)
                        val progress = (fadeElapsed.toFloat() / fadeDurationMs).coerceIn(0f, 1f)
                        val outGain = cos(progress * Math.PI / 2.0).toFloat()
                        val inGain = sin(progress * Math.PI / 2.0).toFloat()
                        runCatching { outgoing?.setVolume(outGain, outGain) }
                        runCatching { incoming?.setVolume(inGain, inGain) }
                    } else if (incomingStarted) {
                        runCatching { outgoing?.setVolume(0f, 0f) }
                        runCatching { incoming?.setVolume(1f, 1f) }
                    }
                    if (elapsed < totalDuration) {
                        handler.postDelayed(this, TICK_MS)
                    } else {
                        runCatching { outgoing?.stop() }; runCatching { outgoing?.release() }
                        runCatching { incoming?.stop() }; runCatching { incoming?.release() }
                        isPreviewing = false
                        isCrossfadePreviewing = false
                        previewProgress = 1f
                        previewRunnable = null
                        previewPlayers = null
                    }
                }
            }
            previewRunnable = preview
            handler.post(preview)
        } catch (_: Exception) {
            runCatching { outgoing?.release() }
            runCatching { incoming?.release() }
            previewPlayers = null
            isPreviewing = false
            isCrossfadePreviewing = false
            previewProgress = 0f
        }
    }

    /** Plays the track from [fromMs] to [endMs] (the loop's end) with the editor's volume, pitch, speed and reverb, then stops. */
    fun previewLoop(context: Context, uri: Uri, fromMs: Long, endMs: Long, volume: Float, pitch: Float, speed: Float, reverb: Float) {
        stopPreview()
        stop()
        trackPitch = pitch.coerceIn(MusicPreferences.MIN_RATE, MusicPreferences.MAX_RATE)
        trackSpeed = speed.coerceIn(MusicPreferences.MIN_RATE, MusicPreferences.MAX_RATE)
        trackReverb = reverb.coerceIn(0f, 1f)
        try {
            val player = createPlayer(context.applicationContext, uri, fromMs)
            trackPreviewPlayer = player
            player.setVolume(outputVolume * volume, outputVolume * volume)
            player.seekTo(fromMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
            player.setOnCompletionListener { stopPreview() }
            player.start()
            isPreviewing = true
            isLoopPreviewing = true
            applyScale()
            loopPreviewPositionMs = fromMs
            val tick = object : Runnable {
                override fun run() {
                    val position = runCatching { player.currentPosition.toLong() }.getOrDefault(endMs)
                    loopPreviewPositionMs = position
                    if (position >= endMs) stopPreview() else handler.postDelayed(this, TICK_MS)
                }
            }
            loopPreviewRunnable = tick
            handler.postDelayed(tick, TICK_MS)
        } catch (_: Exception) {
            stopPreview()
        }
    }

    fun previewTrack(context: Context, uri: Uri) {
        stopPreview()
        MusicPreferences(context).loopSettings(uri).let { trackPitch = it.pitch; trackSpeed = it.speed; trackReverb = it.reverb }
        try {
            val player = createPlayer(context.applicationContext, uri)
            trackPreviewPlayer = player
            player.setVolume(0.75f, 0.75f)
            player.setOnCompletionListener { stopPreview() }
            player.start()
            isPreviewing = true
            previewProgress = 0f
            applyScale()
        } catch (_: Exception) {
            stopPreview()
        }
    }

    fun stopPreview() {
        loopPreviewRunnable?.let { handler.removeCallbacks(it) }
        loopPreviewRunnable = null
        isLoopPreviewing = false
        previewRunnable?.let { handler.removeCallbacks(it) }
        previewRunnable = null
        previewPlayers?.let { pair ->
            runCatching { if (pair.first.isPlaying) pair.first.stop() }
            runCatching { pair.first.release() }
            runCatching { if (pair.second.isPlaying) pair.second.stop() }
            runCatching { pair.second.release() }
        }
        previewPlayers = null
        trackPreviewPlayer?.let { player ->
            runCatching { if (player.isPlaying) player.stop() }
            runCatching { player.release() }
        }
        trackPreviewPlayer = null
        isPreviewing = false
        isCrossfadePreviewing = false
        previewProgress = 0f
        applyScale()
    }

    /** "Mix with other apps" / "Pause for other audio" changed: applied to the music playing now, without stopping it. */
    fun applyFocusMode(context: Context, value: String) {
        focusMode = value
        if (!isPlaying || players == null) return
        if (value == MusicPreferences.FOCUS_EXCLUSIVE && !focusHeld) {
            val fm = focusManager ?: (context.getSystemService(Context.AUDIO_SERVICE) as AudioManager).also { focusManager = it }
            @Suppress("DEPRECATION")
            focusHeld = fm.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        } else if (value != MusicPreferences.FOCUS_EXCLUSIVE && focusHeld) {
            @Suppress("DEPRECATION")
            runCatching { focusManager?.abandonAudioFocus(focusListener) }
            focusHeld = false
        }
        applyBackgroundMode(context)
    }

    /** "Keep playing forever" changed (or the focus mode): the notification service starts or stops, the music goes on. */
    fun applyBackgroundMode(context: Context) {
        if (!isPlaying || players == null) return
        if (usesService(context)) { com.example.michi.music.MusicService.start(context.applicationContext); holdWake(false) }
        else { com.example.michi.music.MusicService.stop(context.applicationContext); holdWake(true) }
    }

    fun stop() = endPlayers(keep = false)

    private fun endPlayers(keep: Boolean) {
        log("stop (was playing=$isPlaying) from ${Throwable().stackTrace.getOrNull(1)?.let { "${it.className.substringAfterLast('.')}.${it.methodName}" }}")
        isPlaying = false
        scheduledMode = false
        resumeAfterFocus = false
        ducked = false
        handler.removeCallbacks(fadeRunnable)
        stopPreview()
        if (!keep) {
            appContext?.let { com.example.michi.music.MusicService.stop(it) }
            holdWake(false)
        }
        players?.forEach { player ->
            runCatching { if (player.isPlaying) player.stop() }
            runCatching { player.release() }
        }
        players = null
        activeIndex = 0
        isCrossfading = false
        if (keep) return
        if (focusHeld) {
            runCatching { focusManager?.abandonAudioFocus(focusListener) }
        }
        focusHeld = false
        focusManager = null
    }

    private fun pausePlayers() {
        log("pause")
        handler.removeCallbacks(fadeRunnable)
        stopPreview()
        players?.forEach { runCatching { if (it.isPlaying) it.pause() } }
        isPlaying = false
        holdWake(false)
        com.example.michi.music.MusicService.refresh()
    }

    private fun resumePlayers() {
        log("resume")
        val pair = players ?: return
        runCatching { pair[activeIndex].start() }
        if (isCrossfading) runCatching { pair[1 - activeIndex].start() }
        isPlaying = true
        if (appContext?.let { usesService(it) } != true) holdWake(true)
        handler.post(fadeRunnable)
        com.example.michi.music.MusicService.refresh()
    }

    private fun createPlayer(context: Context, uri: Uri?, startHintMs: Long = 0L): StretchPlayer {
        val asset = if (uri == null) MusicPreferences(context).resolveBuiltinAsset() else null
        return StretchPlayer(context, uri, asset, startHintMs).also { it.setPitchSpeed(trackPitch, trackSpeed); it.setReverb(trackReverb) }
    }
}
