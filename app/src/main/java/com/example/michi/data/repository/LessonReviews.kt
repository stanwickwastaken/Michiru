// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.data.repository

import android.content.Context
import com.example.michi.data.model.ReviewRating
import com.example.michi.data.model.ReviewRelease
import org.json.JSONObject

/**
 * The review list of the grammar lessons and that of the expressions: the same levels, delays (assets/review_levels.json) and
 * settings as vocabulary, each in its own preferences [file] ("srs_…" and "due_…"), so they are part of the full backup.
 */
open class LessonReviews(protected val context: Context, file: String, private val type: String, private val limitKey: String) {
    protected val prefs: android.content.SharedPreferences = context.getSharedPreferences(file, Context.MODE_PRIVATE)
    private val settings = context.getSharedPreferences("michi_review_settings", Context.MODE_PRIVATE)
    private val maxSrs = WordRepository.MAX_SRS

    private val delaysMinutes: Map<Int, Long> by lazy {
        runCatching {
            val array = JSONObject(context.assets.open("review_levels.json").bufferedReader().use { it.readText() }).getJSONArray("levels")
            (0 until array.length()).associate { array.getJSONObject(it).getInt("srs") to array.getJSONObject(it).getLong("duration_minutes") }
        }.getOrDefault(emptyMap())
    }

    /** 0 = not in the review list, 1..11 = learning, 12 = mastered (never comes back). */
    fun srs(id: String): Int = prefs.getInt("srs_$id", 0)
    fun isMastered(id: String): Boolean = srs(id) >= maxSrs
    fun inList(id: String): Boolean = srs(id) in 1 until maxSrs
    private fun due(id: String): Long = prefs.getLong("due_$id", 0L)

    private fun schedule(id: String, level: Int, now: Long = System.currentTimeMillis()) {
        val edit = prefs.edit().putInt("srs_$id", level)
        if (level in 1 until maxSrs) {
            val minutes = delaysMinutes[level] ?: 240L
            val spread = settings.getInt("review_fuzz_percent", 10).coerceIn(0, WordRepository.MAX_REVIEW_FUZZ_PERCENT) / 100.0
            val fuzz = if (spread > 0) 1.0 + kotlin.random.Random.nextDouble(-spread, spread) else 1.0
            edit.putLong("due_$id", now + (minutes * 60_000L * fuzz).toLong())
        } else edit.remove("due_$id")
        edit.apply()
    }

    /** Level and due time, to take back an answer. */
    fun schedulingOf(id: String): Pair<Int, Long> = srs(id) to due(id)
    fun restoreScheduling(id: String, level: Int, dueAt: Long) {
        val edit = prefs.edit()
        if (level == 0) edit.remove("srs_$id") else edit.putInt("srs_$id", level)
        if (level == 0 || dueAt == 0L) edit.remove("due_$id") else edit.putLong("due_$id", dueAt)
        edit.apply()
    }

    /** Added to the review list: due at once. */
    fun addToList(id: String) { if (srs(id) == 0) schedule(id, 1, 0L) }
    fun removeFromList(id: String) { prefs.edit().remove("srs_$id").remove("due_$id").apply() }
    fun markMastered(id: String) = schedule(id, maxSrs)

    /** Manual choice of the level (long press in the list): 0 takes it off the list, the maximum is mastered. */
    fun setSrs(id: String, level: Int) {
        val l = level.coerceIn(0, maxSrs)
        // From nothing to SRS 1 by hand: into the reviews right away, like "Add to review".
        if (l == 0) removeFromList(id) else if (l == 1 && srs(id) == 0) schedule(id, 1, 0L) else schedule(id, l)
    }

    /**
     * Same rules as vocabulary: Again costs two levels and comes back at once, Hard keeps the level, Good +1, Easy +2.
     * [penalise]: false for another "Again" on the same one in a session, which costs nothing more.
     */
    fun rate(id: String, rating: ReviewRating, penalise: Boolean = true): Stats.Answer {
        val current = srs(id).coerceAtLeast(1)
        val next = when (rating) {
            ReviewRating.AGAIN -> if (penalise) (current - 2).coerceAtLeast(1) else current
            ReviewRating.HARD -> current
            ReviewRating.GOOD -> (current + 1).coerceAtMost(maxSrs)
            ReviewRating.EASY -> (current + 2).coerceAtMost(maxSrs)
        }
        val counted = Stats.reviewed("$type:$id")
        if (rating == ReviewRating.AGAIN) prefs.edit().putInt("srs_$id", next).putLong("due_$id", 0L).apply()
        else schedule(id, next)
        return counted
    }

    /** How long until it comes back at [level]; "Mastered" at the last one. */
    fun delayText(level: Int): String {
        if (level >= maxSrs) return "Mastered"
        val m = delaysMinutes[level.coerceAtLeast(1)] ?: return ""
        return when { m < 60 -> "$m min"; m < 1440 -> "${m / 60} h"; else -> "${m / 1440} d" }
    }

    /** Those of [ids] in the review list that are due now, the longest overdue first, at most as many as the settings allow. */
    protected fun dueAmong(ids: List<String>, now: Long): List<String> {
        val release = ReviewRelease.entries.firstOrNull { it.name == settings.getString("review_release", null) } ?: ReviewRelease.INSTANT
        val cut = ReviewClock.batchStart(now, release)
        return ids.filter { inList(it) && due(it) <= cut }.sortedBy { due(it) }.take(settings.getInt(limitKey, 50).coerceAtLeast(1))
    }
}

/** When reviews are released, by the clock on the wall. */
internal object ReviewClock {
    /** The start of the hour or of the day [wall] is in, or [wall] itself when reviews come one by one. */
    fun batchStart(wall: Long, release: ReviewRelease, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): Long {
        if (release == ReviewRelease.INSTANT) return wall
        val at = java.time.Instant.ofEpochMilli(wall).atZone(zone)
        val start = if (release == ReviewRelease.HOURLY) at.truncatedTo(java.time.temporal.ChronoUnit.HOURS) else at.toLocalDate().atStartOfDay(zone)
        return start.toInstant().toEpochMilli()
    }
}
