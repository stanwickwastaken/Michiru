// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.screens.grammar

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import com.example.michi.ui.theme.AppColors

/** What one answer of a grammar or expression session changed: the lesson's level and due time, and the queue before it. */
internal data class ReviewStep(val id: String, val srs: Int, val due: Long, val queue: ArrayList<String>, val firstAgain: Boolean = false, val pick: Int = 0,
    /** The answer as the statistics counted it. */
    val counted: com.example.michi.data.repository.Stats.Answer? = null) : java.io.Serializable

/**
 * Adds a step, keeping only the latest ones in long sessions: each holds the whole queue, and Android closes the app
 * when a screen saves too much for when it is put in the background.
 */
internal fun List<ReviewStep>.plusStep(step: ReviewStep): ArrayList<ReviewStep> =
    ArrayList((this + step).takeLast((4_000 / step.queue.size.coerceAtLeast(1)).coerceIn(5, 50)))

/** Takes back the last answer, as in the vocabulary reviews. */
@Composable
internal fun UndoAnswerButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) { Icon(Icons.Default.Undo, contentDescription = com.example.michi.translate.UiText.of("Undo"), tint = AppColors.TextPrimary) }
}

/** The step just added, once its answer is counted. */
internal fun List<ReviewStep>.withAnswer(answer: com.example.michi.data.repository.Stats.Answer): ArrayList<ReviewStep> =
    ArrayList(dropLast(1) + last().copy(counted = answer))
