// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Two columns where every box keeps its own height and the next one goes under whichever column is shorter,
 * in list order (a Pinterest-style layout): boxes are not stretched to match their neighbour.
 */
@Composable
fun <T> TwoColumnMasonry(
    items: List<T>,
    modifier: Modifier = Modifier,
    spacing: Dp = 8.dp,
    cell: @Composable (T) -> Unit
) {
    Layout(content = { items.forEach { cell(it) } }, modifier = modifier) { measurables, constraints ->
        val gap = spacing.roundToPx()
        val columnWidth = ((constraints.maxWidth - gap) / 2).coerceAtLeast(0)
        val placeables = measurables.map { it.measure(Constraints.fixedWidth(columnWidth)) }
        val heights = intArrayOf(0, 0)
        val positions = placeables.map { placeable ->
            val column = if (heights[0] <= heights[1]) 0 else 1
            val y = heights[column]
            heights[column] += placeable.height + gap
            column to y
        }
        val total = (maxOf(heights[0], heights[1]) - gap).coerceAtLeast(0)
        layout(constraints.maxWidth, total) {
            placeables.forEachIndexed { index, placeable ->
                val (column, y) = positions[index]
                placeable.placeRelative(column * (columnWidth + gap), y)
            }
        }
    }
}
