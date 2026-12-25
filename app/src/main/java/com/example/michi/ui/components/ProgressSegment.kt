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
