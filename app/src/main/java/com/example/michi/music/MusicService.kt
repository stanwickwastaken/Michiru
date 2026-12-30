// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.music

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.example.michi.MainActivity
import com.example.michi.R
import com.example.michi.ui.components.AmbientMusicController

/**
 * Keeps the background music alive: while music plays the app runs a foreground service (so Android does not
 * freeze or kill it after a while in the background), holds a CPU wake lock, and shows a notification with
 * controls. In "Pause for other audio" mode it also publishes a media session, so the phone lists it like any
 * other music player (lock screen, quick settings, headset buttons).
 */
internal class MusicService : Service() {
    private var session: MediaSession? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        if (Build.VERSION.SDK_INT < 26) return   // no notification channels before Android 8
        // A silent media notification (no sound, no vibration) that shows the track and its controls.
        val manager = getSystemService(NotificationManager::class.java)
        manager.deleteNotificationChannel("michi_music")   // older channels
        manager.deleteNotificationChannel("michi_music_quiet")
        manager.deleteNotificationChannel("michi_music_silent")
        val channel = NotificationChannel(CHANNEL, com.example.michi.translate.UiText.of("Background music"), NotificationManager.IMPORTANCE_LOW)
        channel.setShowBadge(false)
        channel.setSound(null, null)          // never a sound
        channel.enableVibration(false)
        channel.enableLights(false)
        channel.lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        manager.createNotificationChannel(channel)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val isStart = intent?.action == null     // started by startForegroundService: it must call startForeground at once
        if (isStart && pendingStarts > 0) pendingStarts--
        when (intent?.action) {
            ACTION_PAUSE -> AmbientMusicController.pauseFromOutside()
            ACTION_PLAY -> AmbientMusicController.resumeFromOutside()
            ACTION_STOP -> { AmbientMusicController.stop(); return START_NOT_STICKY }
        }
        refresh(first = true)
        // Music was stopped while this start was still on its way: now that startForeground has been called, shut down.
        if (!wanted && pendingStarts == 0) shutdown()
        return START_NOT_STICKY
    }

    /** Leaves the foreground and ends the service (only ever after startForeground has been called). */
    fun shutdown() {
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        runCatching { stopSelf() }
    }

    /** Rebuilds the notification and session from the player's current state. */
    fun refresh(first: Boolean = false) {
        val playing = AmbientMusicController.isPlaying
        val exclusive = AmbientMusicController.isExclusive
        val title = AmbientMusicController.nowPlayingTitle
        // A failing media session must never keep startForeground from being called (that would crash the app).
        runCatching { updateSession(playing, title) }
        val notification = buildNotification(playing, title)
        if (first || !playing) {
            if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            else startForeground(NOTIFICATION_ID, notification)
        } else getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification)
        if (playing) acquireWake() else releaseWake()
    }

    private fun playbackState(playing: Boolean): PlaybackState =
        PlaybackState.Builder()
            .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_STOP or PlaybackState.ACTION_SEEK_TO)
            .setState(
                if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                AmbientMusicController.currentPositionMs(),
                if (playing) AmbientMusicController.playbackSpeed() else 0f
            )
            .build()

    /** Only the position/state of the session (cheap): called about once a second and after every loop. */
    fun syncPosition() {
        val s = session ?: return
        runCatching { s.setPlaybackState(playbackState(AmbientMusicController.isPlaying)) }
    }

    private fun updateSession(playing: Boolean, title: String) {
        val s = session ?: MediaSession(this, "Michiru").also { created ->
            created.setCallback(object : MediaSession.Callback() {
                override fun onPlay() { AmbientMusicController.resumeFromOutside() }
                override fun onPause() { AmbientMusicController.pauseFromOutside() }
                override fun onStop() { AmbientMusicController.stop() }
                override fun onSeekTo(pos: Long) { AmbientMusicController.seekFromOutside(pos) }
            })
            session = created
        }
        s.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, "Michiru")
                .putLong(MediaMetadata.METADATA_KEY_DURATION, AmbientMusicController.durationMs())
                .build()
        )
        s.setPlaybackState(playbackState(playing))
        s.isActive = true
    }

    private fun action(label: String, icon: Int, action: String): Notification.Action {
        val pending = PendingIntent.getService(this, action.hashCode(), Intent(this, MusicService::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this, icon), label, pending).build()
    }

    private fun buildNotification(playing: Boolean, title: String): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        @Suppress("DEPRECATION")
        val builder = (if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL) else Notification.Builder(this).setPriority(Notification.PRIORITY_LOW))
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(title)
            .setContentText("Michiru")
            .setContentIntent(open)
            .setOngoing(false)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setSound(null)
            .setVibrate(null)
            .setDefaults(0)
        if (playing) builder.addAction(action(com.example.michi.translate.UiText.of("Pause"), android.R.drawable.ic_media_pause, ACTION_PAUSE))
        else builder.addAction(action(com.example.michi.translate.UiText.of("Play"), android.R.drawable.ic_media_play, ACTION_PLAY))
        builder.addAction(action(com.example.michi.translate.UiText.of("Stop"), android.R.drawable.ic_menu_close_clear_cancel, ACTION_STOP))
        session?.let { builder.setStyle(Notification.MediaStyle().setMediaSession(it.sessionToken).setShowActionsInCompactView(0, 1)) }
        return builder.build()
    }

    private fun acquireWake() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "michi:music").apply { setReferenceCounted(false); acquire(12 * 60 * 60 * 1000L) }
    }

    private fun releaseWake() { runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() } }

    override fun onDestroy() {
        releaseWake()
        session?.let { it.isActive = false; it.release() }
        session = null
        if (instance === this) instance = null
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "michi_music_media"
        private const val NOTIFICATION_ID = 4711
        const val ACTION_PLAY = "com.example.michi.music.PLAY"
        const val ACTION_PAUSE = "com.example.michi.music.PAUSE"
        const val ACTION_STOP = "com.example.michi.music.STOP"
        @Volatile var instance: MusicService? = null

        /** Music is supposed to be playing (the service should exist). */
        @Volatile private var wanted = false
        /** startForegroundService calls whose onStartCommand has not run yet. */
        @Volatile private var pendingStarts = 0

        fun start(context: Context) {
            wanted = true
            pendingStarts++
            val ok = runCatching { ContextCompat.startForegroundService(context, Intent(context, MusicService::class.java)) }.isSuccess
            if (!ok) pendingStarts = (pendingStarts - 1).coerceAtLeast(0)
        }

        fun refresh() { instance?.refresh() }

        fun syncPosition() { instance?.syncPosition() }

        /**
         * Never stopService() while a start is pending: Android kills the app when a service asked to run in the
         * foreground is brought down before it called startForeground. A pending start shuts itself down instead.
         */
        fun stop(@Suppress("UNUSED_PARAMETER") context: Context) {
            wanted = false
            val running = instance
            if (running != null && pendingStarts == 0) running.shutdown()
        }
    }
}
