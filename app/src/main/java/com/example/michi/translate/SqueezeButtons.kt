// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.translate

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.layout
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape

/** True inside buttons, chips and the profile card: places where space is tight and a longer translation must shrink to fit. */
/** 0 = never shrink; 1 = shrink only when the text would overflow its space; 2 = also keep the English width (wrap-content buttons). */
val LocalSqueeze = compositionLocalOf { 0 }

@Composable
fun Squeezing(content: @Composable () -> Unit) = CompositionLocalProvider(LocalSqueeze provides 1, content = content)

/** Tight (parent-fixed) width -> mode 1 (only if overflowing); wrap-content -> mode 2 (keep the English width). */
@Composable
private fun rememberFill(): Pair<Modifier, Int> {
    var fills by remember { mutableStateOf(false) }
    val tracker = Modifier.layout { measurable, c ->
        val f = c.minWidth > 0 && c.minWidth == c.maxWidth
        if (f != fills) fills = f
        val p = measurable.measure(c)
        layout(p.width, p.height) { p.place(0, 0) }
    }
    return tracker to (if (fills) 1 else 2)
}

@Composable
fun Button(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    shape: Shape = ButtonDefaults.shape, colors: ButtonColors = ButtonDefaults.buttonColors(),
    elevation: ButtonElevation? = ButtonDefaults.buttonElevation(), border: BorderStroke? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding, interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit
) {
    val (tracker, mode) = rememberFill()
    androidx.compose.material3.Button(onClick, modifier.then(tracker), enabled, shape, colors, elevation, border, contentPadding, interactionSource) {
        CompositionLocalProvider(LocalSqueeze provides mode) { content() }
    }
}

@Composable
fun OutlinedButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    shape: Shape = ButtonDefaults.outlinedShape, colors: ButtonColors = ButtonDefaults.outlinedButtonColors(),
    elevation: ButtonElevation? = null, border: BorderStroke? = ButtonDefaults.outlinedButtonBorder(enabled),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding, interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit
) {
    val (tracker, mode) = rememberFill()
    androidx.compose.material3.OutlinedButton(onClick, modifier.then(tracker), enabled, shape, colors, elevation, border, contentPadding, interactionSource) {
        CompositionLocalProvider(LocalSqueeze provides mode) { content() }
    }
}

@Composable
fun TextButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    shape: Shape = ButtonDefaults.textShape, colors: ButtonColors = ButtonDefaults.textButtonColors(),
    elevation: ButtonElevation? = null, border: BorderStroke? = null,
    contentPadding: PaddingValues = ButtonDefaults.TextButtonContentPadding, interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit
) {
    val (tracker, mode) = rememberFill()
    androidx.compose.material3.TextButton(onClick, modifier.then(tracker), enabled, shape, colors, elevation, border, contentPadding, interactionSource) {
        CompositionLocalProvider(LocalSqueeze provides mode) { content() }
    }
}

@Composable
fun FilterChip(
    selected: Boolean, onClick: () -> Unit, label: @Composable () -> Unit, modifier: Modifier = Modifier,
    enabled: Boolean = true, leadingIcon: (@Composable () -> Unit)? = null, trailingIcon: (@Composable () -> Unit)? = null,
    shape: Shape = FilterChipDefaults.shape, colors: SelectableChipColors = FilterChipDefaults.filterChipColors(),
    elevation: SelectableChipElevation? = FilterChipDefaults.filterChipElevation(),
    border: BorderStroke? = FilterChipDefaults.filterChipBorder(enabled, selected),
    interactionSource: MutableInteractionSource? = null
) {
    val (tracker, mode) = rememberFill()
    androidx.compose.material3.FilterChip(selected, onClick, { CompositionLocalProvider(LocalSqueeze provides mode) { label() } },
    modifier.then(tracker), enabled, leadingIcon, trailingIcon, shape, colors, elevation, border, interactionSource)
}
