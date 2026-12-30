// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.theme

import androidx.compose.ui.graphics.Color

/** Colours of the active theme (see [AppPalette] and [ThemeState]); read them wherever a colour is needed. */
object AppColors {
    private val p get() = ThemeState.palette

    val Background get() = p.background
    val Header get() = p.header
    /** The app's top bar: the theme colour of light mode, in dark mode too. */
    val TopBar: androidx.compose.ui.graphics.Color get() = ThemeState.theme.primary
    /** The part of a sentence that shows the word or grammar being studied, in the Japanese and in its English alike. */
    val StudiedPart = androidx.compose.ui.graphics.Color(0xFFE57373)
    /** The strip behind the navigation bar: the light-mode page colour, in dark mode too. */
    val NavBarArea: androidx.compose.ui.graphics.Color get() = if (WHITE_NAV_BUTTONS_ONLY) DARK_NAV_BAR else androidx.compose.ui.graphics.Color(0xFFE5E7EB)
    /** A colour used as a button background under white text: deepened in dark mode so the text stays readable. */
    fun solid(color: androidx.compose.ui.graphics.Color): androidx.compose.ui.graphics.Color =
        if (p.dark) androidx.compose.ui.graphics.lerp(color, androidx.compose.ui.graphics.Color.Black, 0.45f) else color
    val Accent get() = p.accent
    val CardBackground get() = p.cardBackground
    val CardBorder get() = p.cardBorder
    val TextPrimary get() = p.textPrimary
    val TextSecondary get() = p.textSecondary
    val ProgressBackground get() = p.progressBackground
    val Beginner get() = p.beginner
    val Advanced get() = p.advanced

    val Seasoned get() = p.seasoned
    val Expert get() = p.expert
    val Master get() = p.master
    val Ghosted get() = p.ghosted
    val Unlearned get() = p.unlearned
    val Mastered get() = p.mastered
    val ButtonBackground get() = p.buttonBackground
    val SelectedFill get() = p.selectedFill

    // Menu tiles: a tinted fill with a deeper accent each.
    val ReviewDue get() = p.tiles[0].first
    val ReviewAccent get() = p.tiles[0].second

    val Cram get() = p.tiles[1].first
    val CramAccent get() = p.tiles[1].second
    val LearnCram get() = p.tiles[2].first      // also "in review" marks
    val LearnAccent get() = p.tiles[2].second
    val Grammar get() = p.tiles[3].first
    val GrammarAccent get() = p.tiles[3].second
    val Read get() = p.tiles[4].first
    val ReadAccent get() = p.tiles[4].second
    val Kana get() = p.tiles[5].first
    val KanaAccent get() = p.tiles[5].second
    /** Solid colour of a menu button: 0 review, 1 cram, 2 vocab, 3 grammar, 4 read, 5 kana, 6 write. */
    fun TileSolid(index: Int) = p.tileSolids[index]

    // App-wide background (see MichiBackdrop).
    val BackdropTop get() = p.backdropTop
    val BackdropBottom get() = p.backdropBottom
    val BackdropWave get() = p.backdropWave
    val BackdropSun get() = p.backdropSun

    // Reading pages.
    val Paper get() = p.paper
    val PaperAlt get() = p.paperAlt
    val Surface2 get() = p.surface2
    val Ink get() = p.ink
    val InkSoft get() = p.inkSoft
    val Hint get() = p.hint
    val Highlight get() = p.highlight
    val HighlightText get() = p.highlightText
    val LinkBlue get() = p.linkBlue
    val InReviewGreen get() = p.inReviewGreen
}
