// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.screens.kana

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import com.example.michi.translate.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.michi.ui.components.MichiCard
import com.example.michi.ui.components.SubScreenHeader
import com.example.michi.ui.theme.AppColors

@Composable
fun KanaHubScreen(
    onBack: () -> Unit,
    onPractice: () -> Unit,
    onHayakana: () -> Unit,
    onReading: () -> Unit,
    onLookalikes: () -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        SubScreenHeader("Kana", onBack)
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            KanaHubItem("あ", AppColors.ReviewDue, "Practice", "Pick characters and learn them with a quiz", onPractice)
            KanaHubItem("ねこ", AppColors.LearnCram, "Reading", "Read real words written in hiragana and katakana", onReading)
            KanaHubItem("早", AppColors.Kana, "Hayakana", "Speed game: type every kana as fast as you can", onHayakana)
        }
    }
}

@Composable
private fun KanaHubItem(glyph: String, tint: Color, title: String, subtitle: String, onClick: () -> Unit) {
    MichiCard(modifier = Modifier.fillMaxWidth(), onClick = onClick, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(52.dp).background(tint, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(glyph, fontSize = if (glyph.length > 1) 18.sp else 26.sp, color = AppColors.TextPrimary)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = AppColors.TextPrimary)
                Text(subtitle, fontSize = 13.sp, color = AppColors.TextSecondary)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = AppColors.TextSecondary)
        }
    }
}
