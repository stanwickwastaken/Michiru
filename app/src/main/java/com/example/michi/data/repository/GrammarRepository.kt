package com.example.michi.data.repository

import android.content.Context
import com.example.michi.data.model.JlptLevel
import org.json.JSONArray
import org.json.JSONObject

data class GrammarExample(val ja: String, val en: String, val target: String, val distractors: List<String>)

/**
 * Another valid answer for the blank of an example (assets/grammar_answers.json). [kind]: OK = counted right (a contraction or
 * variant of the same form); P / K / F = right but polite / casual / formal instead of what is expected; N = another
 * construction, [hint] being a piece of the expected one.
 */
class OtherAnswer(val kind: String, val text: String, val reading: String, val hint: String)

/** The register expected in an example ("polite", "casual", "formal") and its other valid answers. */
class AnswerGuide(val register: String, val others: List<OtherAnswer>)

/** The very simple example shown with the lesson summary; the bold parts mark the grammar. */
data class TypicalExample(val ja: String, val en: String, val boldJa: String, val boldEn: String)

/** A sentence showing an exception to the rule (an irregular verb, a form that differs...). */
data class ParticularCase(val ja: String, val en: String, val note: String)

data class GrammarPoint(
    val id: String,
    val grammarId: String,
    val level: JlptLevel,
    val pattern: String,
    val reading: String,
    val meaning: String,
    val summary: String,
    val formation: String,
    val explanation: String,
    val notes: List<String>,
    val examples: List<GrammarExample>,
    val typicalExample: TypicalExample? = null,
    val particularCases: List<ParticularCase> = emptyList()
) {
    /** [pattern] as shown: with its English words ("Noun", "Verb stem") in the chosen language where bundled. */
    val shownPattern: String get() = com.example.michi.translate.TranslationService.verbatim(
        com.example.michi.translate.LessonText.lookup(pattern) ?: pattern)
}

/**
 * Grammar lessons bundled in assets/grammar_lessons.json (one lesson and five practice
 * sentences per JLPT grammar point). Practice results are kept in the "michi_grammar"
 * preferences, so they are part of the full backup.
 */
class GrammarRepository(private val context: Context) {
    companion object { const val MAX_SRS = 12 }
    private val prefs = context.getSharedPreferences("michi_grammar", Context.MODE_PRIVATE)

    val points: List<GrammarPoint> by lazy { load() }

    fun byLevel(level: JlptLevel): List<GrammarPoint> = points.filter { it.level == level }
    fun byId(id: String): GrammarPoint? = points.firstOrNull { it.id == id }

    /** Best practice score (0–5) for a point, or -1 if never practiced. */
    fun bestScore(id: String): Int = prefs.getInt("best_$id", -1)
    fun isRead(id: String): Boolean = prefs.getBoolean("read_$id", false)

    fun markRead(id: String) {
        if (!isRead(id)) prefs.edit().putBoolean("read_$id", true).apply()
    }

    fun recordScore(id: String, score: Int) {
        if (score > bestScore(id)) prefs.edit().putInt("best_$id", score).apply()
        markRead(id)
    }

    // ---- Review list: the same SRS levels and delays as vocabulary (assets/review_levels.json) ----
    private val delaysMinutes: Map<Int, Long> by lazy {
        runCatching {
            val array = JSONObject(context.assets.open("review_levels.json").bufferedReader().use { it.readText() }).getJSONArray("levels")
            (0 until array.length()).associate { array.getJSONObject(it).getInt("srs") to array.getJSONObject(it).getLong("duration_minutes") }
        }.getOrDefault(emptyMap())
    }

    /** 0 = not in the review list, 1..11 = learning, 12 = mastered (never comes back). */
    fun srs(id: String): Int = prefs.getInt("srs_$id", 0)
    fun isMastered(id: String): Boolean = srs(id) >= MAX_SRS
    fun inList(id: String): Boolean = srs(id) in 1 until MAX_SRS
    private fun due(id: String): Long = prefs.getLong("due_$id", 0L)

    private fun schedule(id: String, srs: Int, now: Long = System.currentTimeMillis()) {
        val edit = prefs.edit().putInt("srs_$id", srs)
        if (srs in 1 until MAX_SRS) {
            val minutes = delaysMinutes[srs] ?: 240L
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

    fun addToList(id: String) { if (srs(id) == 0) { schedule(id, 1, 0L) } }
    fun removeFromList(id: String) {
        prefs.edit().remove("srs_$id").remove("due_$id").apply() }
    fun markMastered(id: String) = schedule(id, MAX_SRS)
    /** Manual choice of the level (long press on a lesson): 0 takes it off the list, [MAX_SRS] is mastered. */
    fun setSrs(id: String, srs: Int) {
        val level = srs.coerceIn(0, MAX_SRS)
        // From nothing to SRS 1 by hand: into the reviews right away, like "Add to review".
        if (level == 0) removeFromList(id) else if (level == 1 && srs(id) == 0) schedule(id, 1, 0L) else schedule(id, level)
    }

    /** Same rules as vocabulary: Again costs two levels, Hard keeps the level, Good +1, Easy +2. */
    /** [penalise]: false for another "Again" on the same one in a session, which costs nothing more. */
    fun rate(id: String, rating: com.example.michi.data.model.ReviewRating, penalise: Boolean = true) {
        val current = srs(id).coerceAtLeast(1)
        val next = when (rating) {
            com.example.michi.data.model.ReviewRating.AGAIN -> if (penalise) (current - 2).coerceAtLeast(1) else current
            com.example.michi.data.model.ReviewRating.HARD -> current
            com.example.michi.data.model.ReviewRating.GOOD -> (current + 1).coerceAtMost(MAX_SRS)
            com.example.michi.data.model.ReviewRating.EASY -> (current + 2).coerceAtMost(MAX_SRS)
        }
        Stats.reviewed("grammar:$id")
        if (rating == com.example.michi.data.model.ReviewRating.AGAIN) {
            prefs.edit().putInt("srs_$id", next).putLong("due_$id", 0L).apply()   // due again right away
        } else schedule(id, next)
    }

    fun delayText(srs: Int): String {
        val m = delaysMinutes[srs.coerceIn(1, MAX_SRS - 1)] ?: return ""
        return when {
            m < 60 -> "$m min"
            m < 1440 -> "${m / 60} h"
            else -> "${m / 1440} d"
        }
    }

    /** Lessons of the review list that are due now, the longest overdue first. */
    fun dueIds(now: Long = System.currentTimeMillis()): List<String> =
        points.map { it.id }.filter { inList(it) && due(it) <= now }.sortedBy { due(it) }.take(reviewLimit())

    /** Settings → Reviews: at most this many grammar reviews at once (the oldest due first). */
    private fun reviewLimit(): Int = context.getSharedPreferences("michi_review_settings", Context.MODE_PRIVATE)
        .getInt("grammar_review_limit", 50).coerceAtLeast(1)
    fun listSize(): Int = points.count { inList(it.id) }

    /** Lessons a cram can draw from: never mastered ones, of some levels, optionally only the review list. */
    fun cramPool(levels: Set<JlptLevel>, reviewListOnly: Boolean): List<String> =
        points.filter { it.level in levels && !isMastered(it.id) && (!reviewListOnly || inList(it.id)) }.map { it.id }

    fun cramPick(levels: Set<JlptLevel>, count: Int, reviewListOnly: Boolean): List<String> =
        cramPool(levels, reviewListOnly).shuffled().take(count)

    // Checked kana readings of the answers written with kanji (assets/grammar_target_readings.json).
    private val targetReadings: Map<String, List<String>> by lazy {
        runCatching {
            val o = JSONObject(context.assets.open("grammar_target_readings.json").bufferedReader().use { it.readText() })
            o.keys().asSequence().associateWith { key ->
                val array = o.getJSONArray(key)
                List(array.length()) { array.getString(it) }
            }
        }.getOrDefault(emptyMap())
    }

    /** How the missing part of [example] can be read in kana. Call off the UI thread. */
    /**
     * The dictionary form of the verb or adjective to conjugate in [example]'s blank, "見る（みる）", or null when the blank
     * has none or it is the thing the lesson teaches (assets/grammar_verb_hints.json).
     */
    fun verbHint(example: GrammarExample): String? = verbHints["${example.ja}|${example.target}"]

    private val verbHints: Map<String, String> by lazy {
        runCatching {
            val o = JSONObject(context.assets.open("grammar_verb_hints.json").bufferedReader().use { it.readText() })
            o.keys().asSequence().associateWith(o::getString)
        }.getOrDefault(emptyMap())
    }

    /** What is known of [example]'s blank besides its answer, or null. */
    fun answerGuide(example: GrammarExample): AnswerGuide? = answerGuides["${example.ja}|${example.target}"]

    private val answerGuides: Map<String, AnswerGuide> by lazy {
        runCatching {
            val o = JSONObject(context.assets.open("grammar_answers.json").bufferedReader().use { it.readText() })
            o.keys().asSequence().associateWith { key ->
                // [register, kind, text, reading, hint, kind, text, reading, hint...]
                val a = o.getJSONArray(key)
                AnswerGuide(a.getString(0), (1 until a.length() step 4).map { OtherAnswer(a.getString(it), a.getString(it + 1), a.getString(it + 2), a.getString(it + 3)) })
            }
        }.getOrDefault(emptyMap())
    }

    fun answerReadings(example: GrammarExample): List<String> {
        targetReadings["${example.ja}|${example.target}"]?.let { return it }
        if (example.target.none { it in '一'..'鿿' }) return listOf(example.target)
        // A sentence added after the readings were checked: ask the analyzer.
        val start = example.ja.indexOf(example.target)
        return listOfNotNull(JapaneseReadingAnalyzer.readingForRange(example.ja, start, start + example.target.length)
            ?: JapaneseReadingAnalyzer.reading(example.target))
    }

    private fun load(): List<GrammarPoint> {
        val text = runCatching {
            context.assets.open("grammar_lessons.json").bufferedReader().use { it.readText() }
        }.getOrNull() ?: return emptyList()
        val array = JSONArray(text)
        return (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            val lesson = o.optJSONObject("lesson") ?: return@mapNotNull null
            val examples = o.optJSONArray("examples") ?: JSONArray()
            GrammarPoint(
                id = o.getString("id"),
                grammarId = o.optString("grammar_id"),
                level = runCatching { JlptLevel.valueOf(o.optString("level")) }.getOrDefault(JlptLevel.N5),
                pattern = com.example.michi.translate.TranslationService.verbatim(o.optString("text")),
                reading = o.optString("reading"),
                meaning = o.optString("meaning_en"),
                summary = lesson.optString("summary"),
                formation = lesson.optString("formation"),
                explanation = lesson.optString("explanation"),
                notes = lesson.optJSONArray("notes")?.let { n -> (0 until n.length()).map { n.optString(it) } }.orEmpty(),
                examples = (0 until examples.length()).mapNotNull { j ->
                    val e = examples.optJSONObject(j) ?: return@mapNotNull null
                    val d = e.optJSONArray("distractors") ?: JSONArray()
                    GrammarExample(
                        ja = e.optString("ja"),
                        en = e.optString("en"),
                        target = e.optString("target"),
                        distractors = (0 until d.length()).map { d.optString(it) }
                    )
                },
                typicalExample = o.optJSONObject("typical_example")?.let { t ->
                    TypicalExample(t.optString("ja"), t.optString("en"), t.optString("bold_ja"), t.optString("bold_en"))
                }?.takeIf { it.ja.isNotBlank() },
                particularCases = o.optJSONArray("particular_cases")?.let { cases ->
                    (0 until cases.length()).mapNotNull { j ->
                        val c = cases.optJSONObject(j) ?: return@mapNotNull null
                        ParticularCase(c.optString("ja"), c.optString("en"), c.optString("note")).takeIf { it.ja.isNotBlank() }
                    }
                }.orEmpty()
            )
        }
    }
}
