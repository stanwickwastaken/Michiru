// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.michi.ui.theme.AppColors

/**
 * The app-wide background, drawn once behind every screen: a soft paper gradient (cool at the
 * top, warm at the bottom) with a faint seigaiha (青海波, "blue ocean waves") pattern rising from
 * the bottom edge and fading out. Static and low-contrast so it never competes with content.
 */
@Composable
fun MichiBackdrop(modifier: Modifier = Modifier, menu: Boolean = false, styleOverride: String? = null) {
    androidx.compose.foundation.layout.Box(modifier.fillMaxSize()) {
    Canvas(Modifier.fillMaxSize()) {
        val top = AppColors.BackdropTop
        val bottom = AppColors.BackdropBottom
        drawRect(Brush.verticalGradient(0f to top, 0.62f to bottom, 1f to bottom))

        // Faint sun in the top-right corner.
        drawCircle(
            brush = Brush.radialGradient(
                listOf(AppColors.BackdropSun.copy(alpha = 0.16f), Color.Transparent),
                center = Offset(size.width * 0.92f, size.height * 0.16f),
                radius = size.width * 0.42f
            ),
            radius = size.width * 0.42f,
            center = Offset(size.width * 0.92f, size.height * 0.16f)
        )

        // Seigaiha: rows of overlapping scales, drawn top row first so lower rows overlap
        // the ones above, as in the traditional pattern.
        val style = styleOverride ?: com.example.michi.ui.theme.ThemeState.menuBackdrop   // the chosen background applies to every screen
        if (style != "waves") { drawMenuStyle(style, AppColors.BackdropWave, top, bottom, com.example.michi.ui.theme.ThemeState.isDark); return@Canvas }
        val radius = 26.dp.toPx()
        val rowStep = radius / 2f
        // The waves now rise all the way to the top of the screen, fading out gently.
        val bandHeight = size.height
        val bandTop = 0f
        val rows = (bandHeight / rowStep).toInt() + 2
        val stroke = Stroke(width = 1.dp.toPx())
        for (row in 0 until rows) {
            val centerY = bandTop + row * rowStep + radius
            // 0 at the top of the band, 1 at the bottom of the screen.
            val depth = ((centerY - bandTop) / bandHeight).coerceIn(0f, 1f)
            // Same strength from the bottom to the top (a gentle swell, no fade-out).
            val lineAlpha = 0.07f + 0.02f * depth
            // The page colour at this height (the gradient above), so scales hide what is behind without patches.
            val cover = androidx.compose.ui.graphics.lerp(top, bottom, (centerY / (size.height * 0.62f)).coerceIn(0f, 1f))
                val shift = if (row % 2 == 0) 0f else radius
            var x = -radius + shift
            while (x <= size.width + radius) {
                val center = Offset(x, centerY)
                // Cover what is behind with the background colour, then draw the rings.
                drawArc(
                    color = cover,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = true,
                    topLeft = Offset(center.x - radius, center.y - radius),
                    size = Size(radius * 2, radius * 2)
                )
                if (lineAlpha > 0.004f) {
                    for (ring in 1..4) {
                        val r = radius * ring / 4f
                        drawArc(
                            color = AppColors.BackdropWave.copy(alpha = lineAlpha),
                            startAngle = 180f,
                            sweepAngle = 180f,
                            useCenter = false,
                            topLeft = Offset(center.x - r, center.y - r),
                            size = Size(r * 2, r * 2),
                            style = stroke
                        )
                    }
                }
                x += radius * 2
            }
        }

    }
    }
}
