package com.example.michi.data.repository

import android.content.Context
import org.json.JSONArray

data class ExpressionExample(val ja: String, val reading: String, val en: String, /** The expression as it stands in the sentence; empty when it only shows a reply to it. */ val part: String = "",
    /** What stands for the expression in [en]. */ val marks: List<String> = emptyList())

data class ExpressionLesson(
    val id: String,
    val category: String,
    val level: String,
    val jp: String,
    val reading: String,
    val meaning: String,
    val register: String,
    val usage: String,
    val notes: String,
    val examples: List<ExpressionExample>
)

/**
 * Lessons on common expressions (ways to talk), bundled in assets/expression_lessons.json.
 * Which ones were opened is kept in the "michi_expressions" preferences (part of the full backup).
 */
class ExpressionRepository(private val context: Context) {
    private val prefs = context.getSharedPreferences("michi_expressions", Context.MODE_PRIVATE)

    /** Parsed once per process (at app start, in the background) and shared by every instance. */
    val lessons: List<ExpressionLesson> get() = cached ?: synchronized(ExpressionRepository) {
        cached ?: load().also { cached = it }
    }

    private fun load(): List<ExpressionLesson> =
        runCatching {
            val text = context.assets.open("expression_lessons.json").bufferedReader().use { it.readText() }
            val array = JSONArray(text)
            List(array.length()) { i ->
                val o = array.getJSONObject(i)
                val ex = o.optJSONArray("examples") ?: JSONArray()
                ExpressionLesson(
                    id = o.getString("id"), category = o.getString("category"), level = o.optString("level"),
                    jp = o.getString("jp"), reading = o.optString("reading"), meaning = o.optString("meaning"),
                    register = o.optString("register"), usage = o.optString("usage"), notes = o.optString("notes"),
                    examples = List(ex.length()) { j ->
                        val e = ex.getJSONObject(j)
                        ExpressionExample(e.optString("ja"), e.optString("reading"), e.optString("en"), e.optString("part"),
                            e.optString("mark").split('|').filter { it.isNotEmpty() })
                    }
                )
            }
        }.getOrDefault(emptyList())

    private companion object {
        @Volatile var cached: List<ExpressionLesson>? = null
    }

    /** Categories in file order, each with its lessons. */
    val categories: List<Pair<String, List<ExpressionLesson>>> by lazy {
        lessons.groupBy { it.category }.toList()
    }

    fun byId(id: String): ExpressionLesson? = lessons.firstOrNull { it.id == id }
    fun isRead(id: String): Boolean = prefs.getBoolean("read_$id", false)

    fun markRead(id: String) { if (!isRead(id)) prefs.edit().putBoolean("read_$id", true).apply() }

    // ---- Review list with SRS levels: its own list, the same timings and rules as grammar lessons ----
    private val maxSrs = GrammarRepository.MAX_SRS
    private val delaysMinutes: Map<Int, Long> by lazy {
        runCatching {
            val array = org.json.JSONObject(context.assets.open("review_levels.json").bufferedReader().use { it.readText() }).getJSONArray("levels")
            (0 until array.length()).associate { array.getJSONObject(it).getInt("srs") to array.getJSONObject(it).getLong("duration_minutes") }
        }.getOrDefault(emptyMap())
    }

    fun srs(id: String): Int = prefs.getInt("srs_$id", 0)
    fun isMastered(id: String): Boolean = srs(id) >= maxSrs
    fun inList(id: String): Boolean = srs(id) in 1 until maxSrs
    private fun due(id: String): Long = prefs.getLong("due_$id", 0L)

    private fun schedule(id: String, level: Int, now: Long = System.currentTimeMillis()) {
        val edit = prefs.edit().putInt("srs_$id", level)
        if (level in 1 until maxSrs) {
            val minutes = delaysMinutes[level] ?: 240L
            val fuzz = 1.0 + kotlin.random.Random.nextDouble(-0.1, 0.1)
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

    /** Added to the review list: due at once, like a new grammar lesson. */
    fun addToList(id: String) { if (srs(id) == 0) schedule(id, 1, 0L) }
    fun removeFromList(id: String) {
        prefs.edit().remove("srs_$id").remove("due_$id").apply()
    }
    fun markMastered(id: String) = schedule(id, maxSrs)
    /** Manual choice of the level (long press in the list): 0 takes it off the list, the maximum is mastered. */
    fun setSrs(id: String, level: Int) {
        val l = level.coerceIn(0, maxSrs)
        // From nothing to SRS 1 by hand: into the reviews right away, like "Add to review".
        if (l == 0) removeFromList(id) else if (l == 1 && srs(id) == 0) schedule(id, 1, 0L) else schedule(id, l)
    }
    /** In the review list or mastered: counted as studied, like grammar lessons. */
    fun isStudied(id: String): Boolean = srs(id) > 0

    /** Same rules as grammar: Again costs two levels and comes back at once, Hard keeps the level, Good +1, Easy +2. */
    /** [penalise]: false for another "Again" on the same one in a session, which costs nothing more. */
    fun rate(id: String, rating: com.example.michi.data.model.ReviewRating, penalise: Boolean = true) {
        val current = srs(id).coerceAtLeast(1)
        val next = when (rating) {
            com.example.michi.data.model.ReviewRating.AGAIN -> if (penalise) (current - 2).coerceAtLeast(1) else current
            com.example.michi.data.model.ReviewRating.HARD -> current
            com.example.michi.data.model.ReviewRating.GOOD -> (current + 1).coerceAtMost(maxSrs)
            com.example.michi.data.model.ReviewRating.EASY -> (current + 2).coerceAtMost(maxSrs)
        }
        Stats.reviewed("expression:$id")
        if (rating == com.example.michi.data.model.ReviewRating.AGAIN) {
            prefs.edit().putInt("srs_$id", next).putLong("due_$id", 0L).apply()
        } else schedule(id, next)
    }

    fun delayText(level: Int): String {
        val m = delaysMinutes[level.coerceIn(1, maxSrs - 1)] ?: return ""
        return when { m < 60 -> "$m min"; m < 1440 -> "${m / 60} h"; else -> "${m / 1440} d" }
    }

    /** Expressions of the review list that are due now, the longest overdue first. */
    fun dueIds(now: Long = System.currentTimeMillis()): List<String> =
        lessons.map { it.id }.filter { inList(it) && due(it) <= now }.sortedBy { due(it) }
            .take(context.getSharedPreferences("michi_review_settings", Context.MODE_PRIVATE).getInt("expression_review_limit", 50).coerceAtLeast(1))
    fun listSize(): Int = lessons.count { inList(it.id) }

    /** Expressions a cram can draw from: never mastered ones, optionally only the review list. */
    fun cramPool(reviewListOnly: Boolean): List<String> =
        lessons.filter { !isMastered(it.id) && (!reviewListOnly || inList(it.id)) }.map { it.id }
    fun cramPick(count: Int, reviewListOnly: Boolean): List<String> = cramPool(reviewListOnly).shuffled().take(count)
}
