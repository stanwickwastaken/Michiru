// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.michi.ui.theme.AppColors

/** Small centred number box; only digits reach [onValueChange]. */
@Composable
fun NumberField(value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier) {
    BasicTextField(
        value = value,
        onValueChange = { onValueChange(it.filter(Char::isDigit).take(5)) },
        modifier = modifier
            .width(72.dp)
            .height(40.dp)
            .background(AppColors.CardBackground, RoundedCornerShape(10.dp))
            .border(1.dp, AppColors.CardBorder, RoundedCornerShape(10.dp)),
        singleLine = true,
        textStyle = TextStyle(fontSize = 17.sp, color = AppColors.TextPrimary, textAlign = TextAlign.Center),
        cursorBrush = SolidColor(AppColors.TextPrimary),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        decorationBox = { inner -> Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) { inner() } }
    )
}

/** N5..N1 chips, several can be on. */
@Composable
fun LevelChips(picked: List<String>, onChange: (List<String>) -> Unit, modifier: Modifier = Modifier, soft: Boolean = false) {
    androidx.compose.foundation.layout.Row(
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
        modifier = modifier
    ) {
        listOf("N5", "N4", "N3", "N2", "N1").forEach { level ->
            val on = level in picked
            com.example.michi.translate.Text(
                level, fontSize = 14.sp,
                color = if (on && !soft) androidx.compose.ui.graphics.Color.White else AppColors.TextPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
                    // soft: the see-through look of the settings buttons (light accent tint and outline) when picked.
                    .background(if (on) (if (soft) AppColors.Accent.copy(alpha = 0.16f) else AppColors.Header) else AppColors.ButtonBackground, RoundedCornerShape(10.dp))
                    .then(if (on && soft) Modifier.border(1.dp, AppColors.Accent.copy(alpha = 0.5f), RoundedCornerShape(10.dp)) else Modifier)
                    .clickable { onChange(if (on) picked - level else picked + level) }
                    .padding(vertical = 10.dp)
            )
        }
    }
}
