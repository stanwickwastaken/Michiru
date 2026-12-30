// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.components

import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import com.example.michi.translate.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.michi.ui.theme.AppColors

@Composable
fun XpBar(
    level: Int,
    currentXp: Int,
    xpForNextLevel: Int,
    totalXp: Int,
    textColor: Color = AppColors.TextPrimary,
    secondaryTextColor: Color = AppColors.TextSecondary,
    progressColor: Color = AppColors.Accent,
    progressBackgroundColor: Color = AppColors.ProgressBackground
) {
    val progress = if (xpForNextLevel > 0) {
        (currentXp.toFloat() / xpForNextLevel.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val rank = com.example.michi.data.repository.XpRules.rankFor(level)
            Text(
                text = "Lvl $level  ${rank.japanese}",
                maxLines = 1,
                fontSize = 16.sp,
                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                color = textColor
            )

            Text(
                text = "$totalXp XP",
                fontSize = 12.sp,
                maxLines = 1,
                color = secondaryTextColor
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        // The filled part is a plain rectangle cut to the bar's rounded outline: round at the start, straight where
        // it stops, and round at the end only once it reaches the end.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(progressBackgroundColor)
                .drawBehind {
                    if (progress <= 0f) return@drawBehind
                    drawRect(progressColor, size = androidx.compose.ui.geometry.Size(size.width * progress.coerceIn(0f, 1f), size.height))
                }
        )

        Spacer(modifier = Modifier.height(4.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = "$currentXp / $xpForNextLevel XP",
                fontSize = 12.sp,
                color = secondaryTextColor
            )
            val next = com.example.michi.data.repository.XpRules.nextRank(level)
            if (next != null) {
                Text(
                    text = "→ ${next.japanese} Lvl ${next.minLevel}",
                    fontSize = 12.sp,
                    maxLines = 1,
                    color = secondaryTextColor
                )
            }
        }
    }
}
