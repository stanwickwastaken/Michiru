// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.components

import androidx.compose.ui.graphics.Color
import com.example.michi.ui.theme.AppColors

fun categoryColor(category: String): Color {
    return when (category) {
        "unlearned" -> AppColors.Unlearned
        "beginner" -> AppColors.Beginner
        "advanced" -> AppColors.Advanced
        "expert" -> AppColors.Seasoned
        "master" -> AppColors.Master
        "mastered" -> AppColors.Mastered
        else -> AppColors.Unlearned
    }
}
