// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.data.repository

import android.content.Context
import android.content.SharedPreferences
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Study statistics, hour by hour: time with the app on screen, elements learned and review answers.
 * An element (word, grammar point, expression) is learned at its first review answer, not when it is added, and only
 * once ever: taking it out and adding it again does not count it a second time.
 *
 * Kept in the "michi_stats" preferences, so they are part of the full backup. One entry per hour with activity:
 * key "h2026122314" (local time), value "milliseconds,learned,reviews". The elements already counted as learned are
 * the keys of "michi_stats_learned".
 */
object Stats {
    class Hour(val millis: Long, val learned: Int, val reviews: Int)

    private lateinit var prefs: SharedPreferences
    private lateinit var learned: SharedPreferences
    private lateinit var appContext: Context
    private val keyFormat = DateTimeFormatter.ofPattern("yyyyMMddHH")
    private var sessionStart = 0L          // wall clock (ms) when the app came on screen, 0 when it is not

    /** Bumped on every change, so an open statistics screen redraws. */
    @Volatile var version = 0L
        private set

    fun init(context: Context) {
        appContext = context.applicationContext
        prefs = appContext.getSharedPreferences("michi_stats", Context.MODE_PRIVATE)
        learned = appContext.getSharedPreferences("michi_stats_learned", Context.MODE_PRIVATE)
    }

    private fun key(t: LocalDateTime) = "h" + t.format(keyFormat)

    @Synchronized
    private fun add(at: LocalDateTime, millis: Long = 0, learned: Int = 0, reviews: Int = 0) {
        if (!::prefs.isInitialized) return
        val k = key(at)
        val old = parse(prefs.getString(k, null))
        prefs.edit().putString(k, "${old.millis + millis},${(old.learned + learned).coerceAtLeast(0)},${(old.reviews + reviews).coerceAtLeast(0)}").apply()
        if (storedMillis >= 0) storedMillis += millis
        version++
    }

    private fun parse(value: String?): Hour {
        val p = value?.split(',') ?: return Hour(0, 0, 0)
        return Hour(p.getOrNull(0)?.toLongOrNull() ?: 0, p.getOrNull(1)?.toIntOrNull() ?: 0, p.getOrNull(2)?.toIntOrNull() ?: 0)
    }

    /** A review answer for element [id]; its first one makes it learned. */
    @Synchronized
    fun reviewed(id: String): Answer {
        val now = LocalDateTime.now()
        if (!::prefs.isInitialized) return Answer(id, now, false)
        val first = !learned.contains(id)
        if (first) learned.edit().putBoolean(id, true).apply()
        add(now, learned = if (first) 1 else 0, reviews = 1)
        return Answer(id, now, first)
    }

    /** A counted answer: which element, when, and whether it was its first one. */
    class Answer(val id: String, val at: LocalDateTime, val first: Boolean) : java.io.Serializable

    /** The answer was undone: it was never given. */
    @Synchronized
    fun takeBack(answer: Answer) {
        if (!::prefs.isInitialized) return
        if (answer.first) learned.edit().remove(answer.id).apply()
        add(answer.at, learned = if (answer.first) -1 else 0, reviews = -1)
    }

    /** Whether element [id] counts as learned: it has been reviewed at least once. */
    fun isLearned(id: String) = ::prefs.isInitialized && learned.contains(id)

    // ---- Statistics recorded before elements were counted at their first review ----
    private const val CONVERTED = "#first_reviews"
    fun countsFirstReviews() = !::prefs.isInitialized || learned.contains(CONVERTED)

    /**
     * Run once (again after restoring an older backup): elements used to count as soon as they were added.
     * [reviewed] words stay counted; [unreviewed] ones, and lessons never reviewed, are taken back, the latest hours
     * first since the hour each was added is not known. They count when they are reviewed.
     */
    @Synchronized
    fun startCountingFirstReviews(reviewed: List<String>, unreviewed: Int) {
        val mark = learned.edit().putBoolean(CONVERTED, true)
        reviewed.forEach { mark.putBoolean(it, true) }
        var excess = unreviewed
        listOf("michi_grammar" to "grammar", "michi_expressions" to "expression").forEach { (file, type) ->
            val lessons = appContext.getSharedPreferences(file, Context.MODE_PRIVATE)
            lessons.all.forEach { (key, value) ->
                if (!key.startsWith("srs_") || value !is Int || value <= 0) return@forEach
                val id = key.removePrefix("srs_")
                if (value == 1 && lessons.getLong("due_$id", 0L) == 0L) excess++ else mark.putBoolean("$type:$id", true)
            }
        }
        val edit = prefs.edit()
        for ((key, value) in prefs.all.filterKeys { it.startsWith("h") }.toSortedMap(reverseOrder())) {
            if (excess == 0) break
            val hour = parse(value as? String ?: continue)
            val taken = minOf(excess, hour.learned)
            if (taken <= 0) continue
            edit.putString(key, "${hour.millis},${hour.learned - taken},${hour.reviews}")
            excess -= taken
        }
        edit.commit()
        mark.commit()
        version++
    }

    // ---- Time on screen ----
    fun sessionStarted() { sessionStart = System.currentTimeMillis() }
    fun sessionEnded() { flushSession(); sessionStart = 0L }

    /** Books the time since the session start (split over the hours it spans) and starts counting again. */
    @Synchronized
    fun flushSession() {
        val start = sessionStart
        if (start == 0L) return
        val end = System.currentTimeMillis()
        if (end - start > 12 * 3_600_000L || end <= start) { sessionStart = end; return }   // clock jump: not study time
        val zone = ZoneId.systemDefault()
        var from = LocalDateTime.ofInstant(Instant.ofEpochMilli(start), zone)
        val to = LocalDateTime.ofInstant(Instant.ofEpochMilli(end), zone)
        while (from < to) {
            val hourEnd = from.withMinute(0).withSecond(0).withNano(0).plusHours(1)
            val stop = if (hourEnd < to) hourEnd else to
            val ms = java.time.Duration.between(from, stop).toMillis()
            if (ms > 0) add(from, millis = ms)
            from = stop
        }
        sessionStart = end
    }

    // Sum of the stored time, kept up to date as time is added (read once).
    @Volatile private var storedMillis = -1L

    /**
     * All the time spent in the app: the stored hours plus the visit in progress. This is the "usage time" shown on
     * the profile and in the settings (the older, separate counter is not used any more). Cheap: no writing.
     */
    @Synchronized
    fun totalMillis(): Long {
        if (!::prefs.isInitialized) return 0L
        if (storedMillis < 0) storedMillis = prefs.all.entries.sumOf { (k, v) -> if (k.startsWith("h") && v is String) parse(v).millis else 0L }
        val running = if (sessionStart > 0L) (System.currentTimeMillis() - sessionStart).coerceIn(0L, 12 * 3_600_000L) else 0L
        return storedMillis + running
    }

    /** Every hour with activity, by its start. */
    @Synchronized
    fun all(): Map<LocalDateTime, Hour> {
        if (!::prefs.isInitialized) return emptyMap()
        flushSession()
        return prefs.all.mapNotNull { (k, v) ->
            if (!k.startsWith("h") || v !is String) return@mapNotNull null
            val t = runCatching {
                LocalDateTime.of(k.substring(1, 5).toInt(), k.substring(5, 7).toInt(), k.substring(7, 9).toInt(), k.substring(9, 11).toInt(), 0)
            }.getOrNull() ?: return@mapNotNull null
            t to parse(v)
        }.toMap()
    }

    fun firstDay(): LocalDate? = all().keys.minOrNull()?.toLocalDate()

    /**
     * The day the user started, the one date both the profile card ("Started") and the statistics ("Recorded since")
     * show: the earlier of the profile's creation and the first recorded activity (recording was added later than
     * profiles, and either may be the older one).
     */
    fun startDay(): LocalDate? {
        if (!::prefs.isInitialized) return null
        val profile = appContext.getSharedPreferences("michi_profile", Context.MODE_PRIVATE).getString("started", null)
            ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        return listOfNotNull(profile, firstDay()).minOrNull()
    }
}
