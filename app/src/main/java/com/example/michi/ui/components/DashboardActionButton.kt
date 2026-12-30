// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import com.example.michi.translate.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.michi.ui.theme.AppColors

/** The button styles offered in Customize (id to label). */
val MenuButtonStyles = listOf(
    "badge" to "Neutral",
    "wash" to "Soft",
    "solid" to "Solid",
    "gradient" to "Fade",
    "mono" to "Tint",
    "outline" to "Line"
)

/**
 * Dashboard menu tile. Its look follows the chosen button style (see [MenuButtonStyles]); [solidColor] is the
 * tile's own full-strength colour, [backgroundColor] and [accentColor] its pastel wash and deeper accent.
 */
@Composable
fun DashboardActionButton(
    title: String,
    actionText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    backgroundColor: Color = AppColors.ButtonBackground,
    glyph: String? = null,
    accentColor: Color = AppColors.Header,
    highlightAction: Boolean = false,
    solidColor: Color? = null,
    tileIndex: Int = 0,
    styleOverride: String? = null,
    minHeight: androidx.compose.ui.unit.Dp = 68.dp
) {
    val shape = RoundedCornerShape(16.dp)
    val style = if (solidColor == null) "wash" else (styleOverride ?: com.example.michi.ui.theme.ThemeState.buttonStyle)
    val dark = com.example.michi.ui.theme.ThemeState.isDark
    val card = AppColors.CardBackground
    val solid = solidColor ?: accentColor
    val white = Color.White
    // Fill, border, badge, glyph, title and subtitle colours for each style.
    var brush: Brush? = null
    val fill: Color; val border: Color; val borderWidth: androidx.compose.ui.unit.Dp
    val badge: Color; val glyphColor: Color; val titleColor: Color; val subColor: Color
    when (style) {
        "solid" -> { fill = solid; border = Color.Transparent; borderWidth = 1.dp; badge = white.copy(alpha = 0.18f); glyphColor = white; titleColor = white; subColor = white.copy(alpha = if (highlightAction) 1f else 0.85f) }
        "badge" -> { fill = card; border = AppColors.CardBorder; borderWidth = 1.dp; badge = solid; glyphColor = white; titleColor = AppColors.TextPrimary
            subColor = if (highlightAction) accentColor else if (dark) accentColor else lerp(solid, Color.Black, 0.2f) }
        "gradient" -> { fill = solid; brush = Brush.linearGradient(listOf(lerp(solid, white, 0.08f), lerp(solid, Color.Black, 0.22f)))
            border = Color.Transparent; borderWidth = 1.dp; badge = white.copy(alpha = 0.18f); glyphColor = white; titleColor = white; subColor = white.copy(alpha = if (highlightAction) 1f else 0.85f) }
        "mono" -> { val k = listOf(0.20f, 0.14f, 0.10f, 0.14f, 0.10f, 0.14f, 0.10f).getOrElse(tileIndex) { 0.12f } * (if (dark) 1.6f else 1f)
            fill = lerp(card, AppColors.Accent, k); border = AppColors.Accent.copy(alpha = 0.25f); borderWidth = 1.dp; badge = card.copy(alpha = 0.78f)
            glyphColor = AppColors.Accent; titleColor = AppColors.TextPrimary; subColor = if (highlightAction) AppColors.Accent else AppColors.TextSecondary }
        "outline" -> { fill = lerp(card, solid, if (dark) 0.10f else 0.07f); border = accentColor; borderWidth = 1.5.dp; badge = Color.Transparent
            glyphColor = accentColor; titleColor = if (dark) AppColors.TextPrimary else accentColor; subColor = AppColors.TextSecondary }
        else -> { fill = lerp(card, backgroundColor, 0.62f); border = accentColor.copy(alpha = 0.28f); borderWidth = 1.dp; badge = card.copy(alpha = 0.78f)
            glyphColor = accentColor; titleColor = AppColors.TextPrimary; subColor = if (highlightAction) accentColor else AppColors.TextSecondary }
    }
    Row(
        modifier = modifier
            .heightIn(min = minHeight)
            .clip(shape)
            .then(if (brush != null) Modifier.background(brush, shape) else Modifier.background(fill, shape))
            .border(borderWidth, border, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (glyph != null) {
            Box(
                modifier = Modifier.size(44.dp).background(badge, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(glyph, fontSize = 22.sp, color = glyphColor, fontWeight = FontWeight.Medium)
            }
            Spacer(Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            // Full size whenever it fits (as before); a little smaller instead of "…" on narrow tiles or wide fonts.
            FitText(title, 17f, 13f, titleColor, FontWeight.SemiBold)
            FitText(actionText, 13f, 10f, subColor, if (highlightAction) FontWeight.SemiBold else FontWeight.Normal)
        }
    }
}

/** One line at [max] sp, stepping down towards [min] sp only if it does not fit; translated like every interface text. */
@androidx.compose.runtime.Composable
private fun FitText(text: String, max: Float, min: Float, color: Color, weight: FontWeight) {
    val shown = if (com.example.michi.translate.TranslationService.isTranslating) com.example.michi.translate.translated(text) else text
    androidx.compose.foundation.text.BasicText(
        text = shown,
        style = androidx.compose.material3.LocalTextStyle.current.merge(androidx.compose.ui.text.TextStyle(color = color, fontWeight = weight, fontSize = max.sp)),
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = min.sp, maxFontSize = max.sp, stepSize = 0.5.sp)
    )
}
