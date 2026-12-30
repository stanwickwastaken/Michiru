// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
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
class GrammarRepository(context: Context) : LessonReviews(context, "michi_grammar", "grammar", "grammar_review_limit") {
    companion object {
        const val MAX_SRS = WordRepository.MAX_SRS
        /** Lessons that taught the same thing as another one, and the one that remains. */
        private val merged = mapOf(
            "entry_00825" to "entry_00777", "entry_00839" to "entry_00796", "entry_03926" to "entry_03925",
            "entry_06274" to "entry_06193", "entry_11043" to "entry_10981", "entry_10979" to "entry_10982",
            "entry_10954" to "entry_10953", "entry_11018" to "entry_11000", "entry_06202" to "entry_10987"
        )
    }

    init {
        // What was done on a merged lesson counts for the one that remains: the better of the two is kept.
        for ((old, kept) in merged) {
            if (listOf("srs_", "due_", "best_", "read_").none { prefs.contains(it + old) }) continue
            val (level, dueAt) = schedulingOf(old)
            if (level > srs(kept)) restoreScheduling(kept, level, dueAt)
            if (bestScore(old) >= 0) recordScore(kept, bestScore(old))
            if (isRead(old)) markRead(kept)
            prefs.edit().remove("srs_$old").remove("due_$old").remove("best_$old").remove("read_$old").apply()
        }
    }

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

    /** Lessons of the review list that are due now, the longest overdue first. */
    fun dueIds(now: Long = System.currentTimeMillis()): List<String> = dueAmong(points.map { it.id }, now)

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
