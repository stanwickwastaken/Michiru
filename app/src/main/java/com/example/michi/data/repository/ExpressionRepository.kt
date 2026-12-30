// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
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
class ExpressionRepository(context: Context) : LessonReviews(context, "michi_expressions", "expression", "expression_review_limit") {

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

    /** In the review list or mastered: counted as studied, like grammar lessons. */
    fun isStudied(id: String): Boolean = srs(id) > 0

    /** Expressions of the review list that are due now, the longest overdue first. */
    fun dueIds(now: Long = System.currentTimeMillis()): List<String> = dueAmong(lessons.map { it.id }, now)
    fun listSize(): Int = lessons.count { inList(it.id) }

    /** Expressions a cram can draw from: never mastered ones, optionally only the review list. */
    fun cramPool(reviewListOnly: Boolean): List<String> =
        lessons.filter { !isMastered(it.id) && (!reviewListOnly || inList(it.id)) }.map { it.id }
    fun cramPick(count: Int, reviewListOnly: Boolean): List<String> = cramPool(reviewListOnly).shuffled().take(count)
}
