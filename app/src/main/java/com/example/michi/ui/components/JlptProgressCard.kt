// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import com.example.michi.translate.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.michi.data.repository.JlptProgress
import com.example.michi.ui.theme.AppColors

@Composable
fun JlptProgressCard(progress: Map<String, JlptProgress>, styleOverride: String? = null) {
    val style = styleOverride ?: com.example.michi.ui.theme.ThemeState.progressStyle
    val orderedLevels = listOf("N5", "N4", "N3", "N2", "N1")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
    ) {
        orderedLevels.forEach { level ->
            val jlptProgress = progress[level]

            if (jlptProgress != null) {
                JlptProgressRow(label = level, progress = jlptProgress, style = style)
                Spacer(modifier = Modifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun JlptProgressRow(label: String, progress: JlptProgress, style: String) {
    if (label == "SP") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "SP",
                modifier = Modifier.width(24.dp),
                fontSize = 12.sp
            )
            Spacer(modifier = Modifier.width(4.dp))
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(14.dp)
                    .background(AppColors.Accent, RoundedCornerShape(3.dp))
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = "${progress.total} in review",
                modifier = Modifier.width(70.dp),
                fontSize = 11.sp
            )
        }
        return
    }

    val segments = listOf(
        "master" to progress.master,
        "expert" to progress.expert,
        "advanced" to progress.advanced,
        "beginner" to progress.beginner,
        "unlearned" to progress.unlearned
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            modifier = Modifier.width(24.dp),
            fontSize = 12.sp
        )

        Spacer(modifier = Modifier.width(4.dp))

        val visibleSegments = segments.filter { it.second > 0 }
        val totalCount = visibleSegments.sumOf { it.second }

        ProgressBar(visibleSegments, totalCount, style, Modifier.weight(1f))

        Spacer(modifier = Modifier.width(10.dp))

        Text(
            text = "${progress.viewed}/${progress.total}",
            modifier = Modifier.width(70.dp),
            fontSize = 12.sp
        )
    }
}

/** The ways a progress bar can be drawn: id and name. */
val ProgressBarStyles = listOf("soft" to "Soft edges", "sharp" to "Sharp", "blend" to "Blended", "wash" to "Smooth wash", "pills" to "Pills")

/** One bar made of the segments (category to count), in the chosen [style]. */
@Composable
fun ProgressBar(segments: List<Pair<String, Int>>, total: Int, style: String, modifier: Modifier = Modifier) {
    when (style) {
        "pills" -> Row(modifier.height(12.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            segments.forEach { (category, count) ->
                Box(Modifier.weight(count.toFloat().coerceAtLeast(0.01f)).fillMaxHeight().clip(RoundedCornerShape(6.dp)).background(categoryColor(category)))
            }
        }
        "sharp" -> Box(modifier.height(16.dp).clip(RoundedCornerShape(8.dp)).background(AppColors.Unlearned)) {
            Row(Modifier.fillMaxSize()) {
                segments.forEachIndexed { index, (category, count) ->
                    Box(Modifier.weight(count.toFloat().coerceAtLeast(0.01f)).fillMaxHeight().background(categoryColor(category)))
                    if (index < segments.lastIndex) Spacer(Modifier.width(1.dp))
                }
            }
        }
        else -> {
            // Colours melt into each other: every segment keeps its colour in the middle of its share and fades into
            // its neighbour near the boundary, over at most this part of the bar on each side.
            val blend = when (style) { "soft" -> 0.012f; "wash" -> 0.14f; else -> 0.05f }
            Box(Modifier.then(modifier).height(16.dp).clip(RoundedCornerShape(8.dp)).background(AppColors.Unlearned).drawBehind {
                if (segments.isEmpty() || total <= 0) return@drawBehind
                val stops = ArrayList<Pair<Float, Color>>()
                var start = 0f
                segments.forEach { (category, count) ->
                    val share = count.toFloat() / total
                    val end = start + share
                    val edge = minOf(blend, share / 2f)
                    val color = categoryColor(category)
                    stops += (if (start == 0f) 0f else start + edge) to color
                    stops += (if (end >= 0.9999f) 1f else end - edge) to color
                    start = end
                }
                drawRect(Brush.horizontalGradient(*stops.map { it.first.coerceIn(0f, 1f) to it.second }.toTypedArray(), startX = 0f, endX = size.width))
            })
        }
    }
}
