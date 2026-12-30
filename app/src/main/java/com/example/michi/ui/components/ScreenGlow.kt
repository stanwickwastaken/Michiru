// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.launch

/** Flashes the page: colour, strength (0 to 1), duration in ms. Does nothing outside a [ScreenGlow]. */
val LocalScreenGlow = staticCompositionLocalOf<(Color, Float, Int) -> Unit> { { _, _, _ -> } }

/**
 * The soft flash of a right, wrong or nearly right answer, the same everywhere: from the edges of the whole page up to the
 * app's top bar, the page's own title row included; the centre stays clear. Wrap the page in it, flash with [LocalScreenGlow].
 */
@Composable
fun ScreenGlow(content: @Composable () -> Unit) {
    val glow = remember { Animatable(0f) }
    var color by remember { mutableStateOf(Color.Transparent) }
    val scope = rememberCoroutineScope()
    val flash: (Color, Float, Int) -> Unit = remember {
        { c, strength, ms -> color = c; scope.launch { glow.snapTo(strength); glow.animateTo(0f, tween(ms)) } }
    }
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalScreenGlow provides flash) { content() }
        // Read while drawing only: the page is not composed again at each step of the fade.
        Box(Modifier.fillMaxSize().drawBehind {
            if (glow.value > 0.001f) drawRect(Brush.radialGradient(0.35f to Color.Transparent, 1f to color.copy(alpha = glow.value),
                center = center, radius = size.maxDimension * 0.6f))
        })
    }
}
