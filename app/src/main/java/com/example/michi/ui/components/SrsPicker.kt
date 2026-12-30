// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.michi.data.repository.WordRepository
import com.example.michi.translate.Text
import com.example.michi.translate.TextButton
import com.example.michi.ui.theme.AppColors

/** Colour of a review level: the same steps as the vocabulary boxes and the progress bars. */
fun srsLevelColor(srs: Int): Color = when {
    srs <= 0 -> AppColors.CardBackground
    srs <= 5 -> categoryColor("beginner")
    srs <= 8 -> categoryColor("advanced")
    srs < WordRepository.MAX_SRS -> categoryColor("expert")
    else -> categoryColor("master")
}

/** Choose the review level of a word or a grammar lesson. [actions] go next to "Cancel". */
@Composable
fun SrsPickerDialog(
    title: String, current: Int, delayText: (Int) -> String,
    onPick: (Int) -> Unit, onDismiss: () -> Unit,
    actions: @Composable () -> Unit = {}
) {
    val max = WordRepository.MAX_SRS
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontSize = 20.sp) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                (0..max).chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { level ->
                            val fill = srsLevelColor(level)
                            val (main, secondary) = wordBoxTextColors(fill)
                            val shape = RoundedCornerShape(8.dp)
                            Column(
                                Modifier.weight(1f).height(48.dp).clip(shape).background(fill, shape)
                                    .border(if (level == current) 2.5.dp else 1.dp, if (level == current) AppColors.TextPrimary else AppColors.CardBorder, shape)
                                    .clickable { onPick(level) },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    when (level) { 0 -> "Off"; max -> "Mastered"; else -> "SRS $level" },
                                    fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = main, maxLines = 1
                                )
                                if (level in 1 until max) Text(delayText(level), fontSize = 11.sp, color = secondary)
                            }
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        },
        confirmButton = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                actions()
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}
