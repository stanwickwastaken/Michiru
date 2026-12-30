// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.screens.read

import androidx.compose.ui.Modifier
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.example.michi.ui.theme.AppColors

/**
 * The look of the page behind a story: the paper with a soft colour gradient. Only tints the paper, so the text colours of the app
 * (light or dark) stay readable on all of them.
 */
enum class ReaderTheme(val key: String, val label: String, val swatch: Color, val top: Color, val topAmount: Float, val bottom: Color, val bottomAmount: Float) {
    PLAIN("plain", "Plain", Color(0xFFE9E4D8), Color.Transparent, 0f, Color.Transparent, 0f),
    // Top and bottom are close in strength and brightness, so neither side looks washed out next to the other.
    UNDERWATER("underwater", "Underwater", Color(0xFF2E8BC0), Color(0xFF4FB0E0), 0.20f, Color(0xFF2468B0), 0.26f),
    FOREST("forest", "Forest", Color(0xFF3E8E41), Color(0xFF6DBB6A), 0.20f, Color(0xFF2E7A3A), 0.26f),
    // (The "night" theme was removed: a saved "night" falls back to plain through of().)
    SAKURA("sakura", "Sakura", Color(0xFFF08FB0), Color(0xFFFFB0CC), 0.34f, Color(0xFFF08FB0), 0.40f),
    // A little redder and stronger than the others: embers glowing under the page.
    FIRE("fire", "Fire", Color(0xFFE8652A), Color(0xFFFF7A3C), 0.24f, Color(0xFFD8361E), 0.36f);

    companion object {
        fun of(key: String?): ReaderTheme = values().firstOrNull { it.key == key } ?: PLAIN
        const val PREF = "reader_theme"
    }
}

/** The theme the story reader is drawn in; the title band and the translation buttons follow it. */
val LocalReaderTheme = androidx.compose.runtime.compositionLocalOf { ReaderTheme.PLAIN }

/** Band behind the story title: the paper tinted with the theme's colour (plain: the usual alt paper). */
fun ReaderTheme.titleBand(): Color =
    if (this == ReaderTheme.PLAIN) AppColors.PaperAlt else lerp(AppColors.Paper, swatch, 0.22f)

/**
 * The translation ("文A") button. Plain keeps the small paper square; every other theme gets the same rounded square,
 * a little larger, in soft colours of the theme (a light gradient, a mid-tone border, a dark label), so it blends in.
 */
@androidx.compose.runtime.Composable
fun ReaderTheme.TranslationButton(size: androidx.compose.ui.unit.Dp, fallbackBackground: Color, fallbackText: Color) {
    if (this == ReaderTheme.PLAIN) {
        androidx.compose.foundation.layout.Box(Modifier.size(size).background(fallbackBackground, androidx.compose.foundation.shape.RoundedCornerShape(4.dp)),
            contentAlignment = androidx.compose.ui.Alignment.Center) {
            androidx.compose.material3.Text("文A", fontSize = 9.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = fallbackText)
        }
        return
    }
    // Soft colours taken from the theme, so the button sits in the page: top, bottom, border, label.
    val dark = com.example.michi.ui.theme.ThemeState.isDark
    val (t0, b0, e0, l0) = when (this) {
        ReaderTheme.UNDERWATER -> listOf(Color(0xFFC4EAF3), Color(0xFF8DCFE3), Color(0xFF5AAFCB), Color(0xFF0E4F66))
        ReaderTheme.FIRE -> listOf(Color(0xFFFFE2B4), Color(0xFFFFB27E), Color(0xFFE07A45), Color(0xFF7A2A0A))
        ReaderTheme.FOREST -> listOf(Color(0xFFD9BE96), Color(0xFFB08658), Color(0xFF8A5F36), Color(0xFF3E2410))
        else -> listOf(Color(0xFFFFD6E4), Color(0xFFF5AAC5), Color(0xFFDE7FA3), Color(0xFF7A1E44))   // sakura
    }
    // In dark mode the same hues, darkened into the page, with a light label.
    val paper = AppColors.Paper
    val top = if (dark) lerp(paper, b0, 0.45f) else t0
    val bottom = if (dark) lerp(paper, b0, 0.62f) else b0
    val border = if (dark) lerp(paper, e0, 0.8f) else e0
    val label = if (dark) Color(0xFFF4F1EC) else l0
    val s = size + 4.dp
    androidx.compose.foundation.layout.Box(
        Modifier.size(s).drawBehind {
            val r = androidx.compose.ui.geometry.CornerRadius(this.size.minDimension * 0.28f)
            drawRoundRect(Brush.verticalGradient(listOf(top, bottom)), cornerRadius = r)
            drawRoundRect(border, cornerRadius = r, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
        },
        contentAlignment = androidx.compose.ui.Alignment.Center
    ) {
        androidx.compose.material3.Text("文A", color = label, fontSize = 10.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
    }
}

/** The background of the reader for [theme]: plain paper, or paper with a colour gradient. */
fun Modifier.readerBackground(theme: ReaderTheme): Modifier = this.drawBehind {
    val paper = AppColors.Paper
    if (theme == ReaderTheme.PLAIN) drawRect(paper)
    else drawRect(Brush.verticalGradient(listOf(lerp(paper, theme.top, theme.topAmount), lerp(paper, theme.bottom, theme.bottomAmount))))
}

/** Background of a picked word or an opened translation: the app's light blue on plain paper, a soft tint of the theme elsewhere. */
fun ReaderTheme.selectionColor(): Color {
    val light = when (this) {
        ReaderTheme.UNDERWATER -> Color(0xFFC2F1F7)   // pale aqua
        ReaderTheme.FIRE -> Color(0xFFFFE6A3)         // soft gold
        ReaderTheme.FOREST -> Color(0xFFD8F99E)       // lime: stands out from the page's soft greens
        ReaderTheme.SAKURA -> Color(0xFFFFC7DB)       // soft pink
        else -> return AppColors.Highlight
    }
    return if (com.example.michi.ui.theme.ThemeState.isDark) lerp(AppColors.Paper, light, 0.35f) else light
}

/** The same, on the title box: the forest's box is dark with light text, so there it is a soft white glow instead. */
fun ReaderTheme.titleSelectionColor(): Color = if (titleInk() != null) Color(0x40FFFFFF) else selectionColor()
