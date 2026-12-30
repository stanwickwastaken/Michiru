// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.example.michi.data.model.MichiWord
import com.example.michi.data.model.VocabularyLevel
import com.example.michi.data.repository.WordRepository
import com.example.michi.ui.theme.AppColors

/**
 * Fill of the box that shows a dictionary element (Vocab lists, search results): exactly the colour of
 * its level in the main menu's progress bars (beginner / advanced / expert / master), plain when the
 * element is not being learnt and grey-violet when ghosted.
 */
fun wordBoxColor(word: MichiWord): Color = when {
    word.rawReviewLevel == VocabularyLevel.GHOSTED -> AppColors.Ghosted
    word.srs <= 0 -> AppColors.CardBackground
    word.srs <= 5 -> categoryColor("beginner")
    word.srs <= 8 -> categoryColor("advanced")
    word.srs < WordRepository.MAX_SRS -> categoryColor("expert")
    else -> categoryColor("master")
}

/** Readable text colours (main, secondary) on top of [fill]. */
fun wordBoxTextColors(fill: Color): Pair<Color, Color> {
    val main = if (fill.luminance() > 0.45f) AppColors.TextPrimary else Color.White
    return main to main.copy(alpha = 0.78f)
}

/** The "show only one reading" setting (read when the box is composed; changes apply on return from Settings). */
@androidx.compose.runtime.Composable
fun singleReadingSetting(): Boolean {
    val context = androidx.compose.ui.platform.LocalContext.current
    return androidx.compose.runtime.remember {
        context.getSharedPreferences("michi_review_settings", android.content.Context.MODE_PRIVATE)
            .getBoolean("show_single_reading", false)
    }
}
