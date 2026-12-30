// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.example.michi.ui.theme.AppColors

/** The app's toggle: when off it is clearly visible (solid grey track, strong outline), not a faint ghost. */
@Composable
fun MichiSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val offTrack = lerp(AppColors.CardBackground, AppColors.TextSecondary, 0.30f)
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier.padding(start = 12.dp),   // text beside it never touches the toggle
        enabled = enabled,
        colors = SwitchDefaults.colors(
            uncheckedTrackColor = offTrack,
            uncheckedBorderColor = AppColors.TextSecondary,
            uncheckedThumbColor = AppColors.TextSecondary
        )
    )
}
