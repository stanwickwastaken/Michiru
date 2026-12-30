// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.data.repository

import com.example.michi.data.model.ReviewRating
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Michiru's XP rules, kept in one place.
 *
 * XP rewards effort: every action earns a base amount, and a combo bonus applies: each
 * correct answer in a row adds +5 % (up to +50 %); a miss resets it.
 * There are deliberately no streaks and no daily bonuses.
 * Levels need a little more XP each time (a power curve, not a flat amount), and every 10 levels
 * unlock a new rank title. The curve is set so that level 100 (the last rank) takes about three years
 * of regular study (around 650 XP a day: the 50 daily reviews with their combo, plus a few new words).
 */
object XpRules {
    private const val MAX_COMBO_STEPS = 10

    fun reviewXp(rating: ReviewRating): Int = when (rating) {
        ReviewRating.AGAIN -> 3   // still effort: you looked at it
        ReviewRating.HARD -> 7
        ReviewRating.GOOD -> 10
        ReviewRating.EASY -> 12
    }

    const val NEW_WORD_XP = 4

    const val KANA_CORRECT_XP = 2
    const val KANA_WORD_CORRECT_XP = 5
    const val GRAMMAR_CORRECT_XP = 8

    fun comboMultiplier(combo: Int): Double = 1.0 + 0.05 * combo.coerceIn(0, MAX_COMBO_STEPS)

    /**
     * XP needed to go from [level] to level + 1: 100, 215, 330 ... 1,225 at level 10, 7,055 at 50, 14,995 at 100.
     * In total about 711,000 XP to reach level 100.
     */
    fun xpForLevel(level: Int): Int {
        val l = level.coerceAtLeast(1)
        return ((100 * l.toDouble().pow(1.088)) / 5.0).roundToInt() * 5
    }

    /** Level, XP inside that level, and XP needed for the next one, from a lifetime total. */
    fun levelFromTotal(totalXp: Int): Triple<Int, Int, Int> {
        var level = 1
        var remaining = totalXp.coerceAtLeast(0)
        while (remaining >= xpForLevel(level)) {
            remaining -= xpForLevel(level)
            level++
        }
        return Triple(level, remaining, xpForLevel(level))
    }

    data class Rank(val minLevel: Int, val japanese: String, val english: String)

    val ranks = listOf(
        Rank(1, "新人", "Newcomer"),
        Rank(10, "見習い", "Apprentice"),
        Rank(20, "学徒", "Student"),
        Rank(30, "読み手", "Reader"),
        Rank(40, "語り手", "Storyteller"),
        Rank(50, "達人", "Expert"),
        Rank(60, "師範", "Instructor"),
        Rank(70, "名人", "Virtuoso"),
        Rank(80, "文豪", "Literary master"),
        Rank(90, "賢者", "Sage"),
        Rank(100, "仙人", "Hermit")
    )

    fun rankFor(level: Int): Rank = ranks.last { level >= it.minLevel }
    fun nextRank(level: Int): Rank? = ranks.firstOrNull { it.minLevel > level }
}
