// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.michi.ui.theme.AppColors

/**
 * The thick, clear outline of the boxes one types an answer in (2 dp, 2.5 dp while typing). The field gets
 * [source] as its interaction source and [colors], which hide its own thin border.
 */
class AnswerBox(val source: MutableInteractionSource, private val focused: Boolean) {
    val shape = RoundedCornerShape(10.dp)

    fun Modifier.outline(): Modifier = composed {
        border(if (focused) 2.5.dp else 2.dp, AppColors.Accent.copy(alpha = if (focused) 1f else 0.7f), shape)
    }

    @Composable
    fun colors() = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = Color.Transparent, unfocusedBorderColor = Color.Transparent, disabledBorderColor = Color.Transparent
    )
}

@Composable
fun rememberAnswerBox(): AnswerBox {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    return AnswerBox(source, focused)
}
