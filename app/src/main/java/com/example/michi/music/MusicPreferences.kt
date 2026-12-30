// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.music

import android.content.Context
import android.net.Uri
import java.util.Calendar
import org.json.JSONObject
import org.json.JSONArray

enum class MusicPlaybackMode(val key: String, val label: String) {
    DAY_NIGHT("day_night", "Automatic day / night"),
    DAY("day", "Day only"),
    NIGHT("night", "Night only"),
    CUSTOM("custom", "My music")
}

data class TrackLoopSettings(
    val startMs: Long = 0L,
    val endMs: Long = Long.MAX_VALUE,
    val crossfadeMs: Long = 0L,
    val previewContextSeconds: Int = 1,
    /** 0..3 (0-300%); above 100% the audio is amplified digitally (with a soft limiter). */
    val trackVolume: Float = 1f,
    /** Playback pitch and speed, set separately (1.0 = unchanged). */
    val pitch: Float = 1f,
    val speed: Float = 1f,
    /** 0..1 amount of reverb. */
    val reverb: Float = 0f
)

data class MusicScheduleSlot(
    val startMinute: Int,
    val endMinute: Int,
    val uri: String
)

class MusicPreferences(context: Context) {
    private val app = context.applicationContext
    private val prefs = context.applicationContext.getSharedPreferences("michi_music", Context.MODE_PRIVATE)

    init { if (prefs.contains("test_rubber_band")) prefs.edit().remove("test_rubber_band").apply() }   // an engine switch of a test version

    fun mode(): MusicPlaybackMode =
        MusicPlaybackMode.values().firstOrNull { it.key == prefs.getString(KEY_MODE, MusicPlaybackMode.DAY_NIGHT.key) }
            ?: MusicPlaybackMode.CUSTOM.takeIf { prefs.getString(KEY_MODE, "") == "scheduled" }
            ?: MusicPlaybackMode.DAY_NIGHT

    fun setMode(value: MusicPlaybackMode) { prefs.edit().putString(KEY_MODE, value.key).apply() }

    fun focusMode(): String = prefs.getString(KEY_FOCUS, FOCUS_MIX) ?: FOCUS_MIX
    fun setFocusMode(value: String) { prefs.edit().putString(KEY_FOCUS, value).apply() }

    /** Keep music alive in the background with a foreground service (which needs a notification). On by default. */
    fun keepAlive(): Boolean = prefs.getBoolean("keep_alive_service", true)
    fun setKeepAlive(value: Boolean) { prefs.edit().putBoolean("keep_alive_service", value).apply() }

    fun volume(): Float = prefs.getFloat(KEY_VOLUME, DEFAULT_OVERALL_VOLUME).coerceIn(0f, MAX_OVERALL_VOLUME)
    fun setVolume(value: Float) { prefs.edit().putFloat(KEY_VOLUME, value.coerceIn(0f, MAX_OVERALL_VOLUME)).apply() }

    /** When off, pitch and speed are limited to 0.01–3× and track volume to 300%. */
    fun longRanges(): Boolean = prefs.getBoolean(KEY_LONG_RANGES, false)
    fun setLongRanges(value: Boolean) { prefs.edit().putBoolean(KEY_LONG_RANGES, value).apply() }

    fun selectedUri(): Uri? = prefs.getString(KEY_SELECTED_URI, null)?.let { runCatching { Uri.parse(it) }.getOrNull() }
    fun setSelectedUri(uri: Uri?) { prefs.edit().putString(KEY_SELECTED_URI, uri?.toString()).apply() }

    fun scheduleEnabled(): Boolean = prefs.getBoolean(
        KEY_SCHEDULE_ENABLED,
        prefs.getString(KEY_MODE, "") == "scheduled"
    )
    fun setScheduleEnabled(enabled: Boolean) { prefs.edit().putBoolean(KEY_SCHEDULE_ENABLED, enabled).apply() }

    fun recordRecentSelection(uri: Uri) {
        val key = uri.toString()
        val recent = recentSelections().filterNot { it == key }.toMutableList()
        recent.add(0, key)
        prefs.edit().putString(KEY_RECENT_SELECTIONS, recent.take(100).joinToString("\n")).apply()
    }

    fun removeRecentSelection(uri: Uri) {
        val key = uri.toString()
        prefs.edit().putString(KEY_RECENT_SELECTIONS, recentSelections().filterNot { it == key }.joinToString("\n")).apply()
    }

    fun recentSelections(): List<String> =
        prefs.getString(KEY_RECENT_SELECTIONS, "").orEmpty().lineSequence().filter { it.isNotBlank() }.toList()

    fun resolveSelection(): Pair<Uri?, Long> {
        return if (mode() == MusicPlaybackMode.CUSTOM) {
            val uri = selectedUri()
            val loop = uri?.let { loopSettings(it) } ?: TrackLoopSettings()
            uri to loop.crossfadeMs
        } else {
            val uri = usablePeriodUri(isDayNow())
            uri to (uri?.let { loopSettings(it).crossfadeMs } ?: 2_500L)
        }
    }

    /** The user's own music for the day or the night period; null = the built-in sound. */
    fun periodUri(day: Boolean): Uri? = prefs.getString(if (day) KEY_DAY_URI else KEY_NIGHT_URI, null)?.let { Uri.parse(it) }
    fun setPeriodUri(day: Boolean, uri: Uri?) { prefs.edit().putString(if (day) KEY_DAY_URI else KEY_NIGHT_URI, uri?.toString()).apply() }

    /** A file that was deleted, or a setting restored from another phone, falls back to the built-in sound. */
    private fun usablePeriodUri(day: Boolean): Uri? = periodUri(day)?.takeIf { uri ->
        runCatching { app.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } }.getOrNull() == true
    }

    fun isDayNow(): Boolean = when (mode()) {
        MusicPlaybackMode.DAY -> true
        MusicPlaybackMode.NIGHT -> false
        MusicPlaybackMode.DAY_NIGHT -> Calendar.getInstance().get(Calendar.HOUR_OF_DAY) in 6..18
        MusicPlaybackMode.CUSTOM -> true
    }

    fun resolveBuiltinAsset(): String = if (isDayNow()) "ambient_day.mp3" else "ambient_night.mp3"

    fun loopSettings(uri: Uri): TrackLoopSettings {
        val key = "track:${uri}"
        return TrackLoopSettings(
            startMs = prefs.getLong("$key:start", 0L),
            endMs = prefs.getLong("$key:end", Long.MAX_VALUE),
            crossfadeMs = prefs.getLong("$key:fade", 0L),
            previewContextSeconds = prefs.getInt("$key:preview_context", 1).coerceIn(0, 30),
            trackVolume = prefs.getFloat("$key:volume", 1f).coerceIn(0f, MAX_TRACK_VOLUME),
            pitch = prefs.getFloat("$key:pitch", 1f).coerceIn(MIN_RATE, MAX_RATE),
            speed = prefs.getFloat("$key:speed", 1f).coerceIn(MIN_RATE, MAX_RATE),
            reverb = prefs.getFloat("$key:reverb", 0f).coerceIn(0f, 1f)
        )
    }

    fun setLoopSettings(uri: Uri, value: TrackLoopSettings) {
        val key = "track:${uri}"
        prefs.edit()
            .putLong("$key:start", value.startMs.coerceAtLeast(0L))
            .putLong("$key:end", value.endMs.coerceAtLeast(value.startMs + 1L))
            .putLong("$key:fade", value.crossfadeMs.coerceAtLeast(0L))
            .putInt("$key:preview_context", value.previewContextSeconds.coerceIn(0, 30))
            .putFloat("$key:volume", value.trackVolume.coerceIn(0f, MAX_TRACK_VOLUME))
            .putFloat("$key:pitch", value.pitch.coerceIn(MIN_RATE, MAX_RATE))
            .putFloat("$key:speed", value.speed.coerceIn(MIN_RATE, MAX_RATE))
            .putFloat("$key:reverb", value.reverb.coerceIn(0f, 1f))
            .apply()
    }

    fun scheduleSlots(): List<MusicScheduleSlot> {
        val raw = prefs.getString(KEY_SCHEDULE, null) ?: return emptyList()
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val row = array.optJSONObject(i) ?: continue
                val start = row.optInt("start", -1)
                val end = row.optInt("end", -1)
                val uri = row.optString("uri", "")
                if (start in 0..1439 && end in 1..1440 && end > start && uri.isNotBlank()) {
                    add(MusicScheduleSlot(start, end, uri))
                }
            }
        }.sortedBy { it.startMinute }
    }

    fun currentScheduleSlot(now: Calendar = Calendar.getInstance()): MusicScheduleSlot? {
        val minute = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        return scheduleSlots().firstOrNull { minute >= it.startMinute && minute < it.endMinute }
    }

    fun setScheduleSlots(slots: List<MusicScheduleSlot>) {
        val array = JSONArray()
        slots.sortedBy { it.startMinute }.forEach { slot ->
            array.put(JSONObject().put("start", slot.startMinute).put("end", slot.endMinute).put("uri", slot.uri))
        }
        prefs.edit().putString(KEY_SCHEDULE, array.toString()).apply()
    }

    fun restoreBackup(data: JSONObject) {
        val editor = prefs.edit()
            .putString(KEY_MODE, data.optString("mode", MusicPlaybackMode.DAY_NIGHT.key))
            .putString(KEY_FOCUS, data.optString("focusMode", FOCUS_MIX))
        if (data.isNull("selectedUri")) editor.remove(KEY_SELECTED_URI)
        else editor.putString(KEY_SELECTED_URI, data.optString("selectedUri"))
        listOf("dayUri" to KEY_DAY_URI, "nightUri" to KEY_NIGHT_URI).forEach { (name, key) ->
            if (data.isNull(name)) editor.remove(key) else editor.putString(key, data.optString(name))
        }
        val tracks = data.optJSONObject("tracks")
        if (tracks != null) {
            val keys = tracks.keys()
            while (keys.hasNext()) {
                val uriText = keys.next()
                val values = tracks.optJSONObject(uriText) ?: continue
                val key = "track:$uriText"
                editor.putLong("$key:start", values.optLong("startMs", 0L))
                    .putLong("$key:end", values.optLong("endMs", Long.MAX_VALUE))
                    .putLong("$key:fade", values.optLong("crossfadeMs", 0L))
                    .putInt("$key:preview_context", values.optInt("previewContextSeconds", 1))
                    .putFloat("$key:volume", values.optDouble("trackVolume", 1.0).toFloat())
                    .putFloat("$key:pitch", values.optDouble("pitch", 1.0).toFloat())
                    .putFloat("$key:speed", values.optDouble("speed", 1.0).toFloat())
                    .putFloat("$key:reverb", values.optDouble("reverb", 0.0).toFloat())
            }
        }
        val schedule = data.optJSONArray("schedule")
        if (schedule != null) editor.putString(KEY_SCHEDULE, schedule.toString())
        editor.putBoolean(KEY_SCHEDULE_ENABLED, data.optBoolean("scheduleEnabled", false))
        val recent = data.optJSONArray("recentSelections")
        if (recent != null) {
            val values = (0 until recent.length()).mapNotNull { recent.optString(it).takeIf(String::isNotBlank) }
            editor.putString(KEY_RECENT_SELECTIONS, values.joinToString("\n"))
        }
        editor.apply()
    }

    fun reset() {
        prefs.edit().clear().apply()
    }

    companion object {
        /** Track volume goes to 1000% with long ranges on, 300% otherwise. */
        const val MAX_TRACK_VOLUME = 10f
        const val SHORT_MAX_TRACK_VOLUME = 3f
        const val MAX_OVERALL_VOLUME = 3f
        const val DEFAULT_OVERALL_VOLUME = 1f
        /** Caps used while "allow long ranges" is off. */
        const val SHORT_MAX_PITCH = 3f
        const val SHORT_MIN_SPEED = 0.01f
        const val SHORT_MAX_SPEED = 3f
        /** Pitch and speed limits; the device decides what it can really play, anything it refuses is ignored. */
        const val MIN_RATE = 0.01f
        const val MAX_RATE = 10f
        const val FOCUS_MIX = "mix"
        const val FOCUS_EXCLUSIVE = "exclusive"
        private const val KEY_MODE = "playback_mode"
        private const val KEY_FOCUS = "focus_mode"
        private const val KEY_VOLUME = "volume"
        private const val KEY_LONG_RANGES = "long_ranges"
        private const val KEY_SELECTED_URI = "selected_uri"
        private const val KEY_DAY_URI = "day_uri"
        private const val KEY_NIGHT_URI = "night_uri"
        private const val KEY_SCHEDULE = "daily_schedule"
        private const val KEY_SCHEDULE_ENABLED = "daily_schedule_enabled"
        private const val KEY_RECENT_SELECTIONS = "recent_music_selections"
    }
}
