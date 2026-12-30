// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.data.model

import java.time.LocalDate

data class UserProfile(
    val username: String,
    val profileImageUri: String? = null,
    val started: LocalDate = LocalDate.now(),
    val totalDaysStudied: Int = 0,
    val masteredWords: Int = 0,
    val level: Int = 1,
    val currentXp: Int = 0,
    val xpForNextLevel: Int = 100,
    val totalXp: Int = 0,
    val cardBackgroundColor: Long = 0xFFFFFFFFL,
    val cardTextColor: Long = 0xFF2E3338L,
    val cardDarkMode: Boolean = false,
    val lastStudyDate: LocalDate? = null,
    /** Correct answers in a row during the current session (Good/Easy, right kana...). */
    val combo: Int = 0
)
