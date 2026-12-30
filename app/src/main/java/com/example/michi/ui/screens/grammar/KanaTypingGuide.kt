// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.screens.grammar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.michi.translate.Text
import com.example.michi.translate.TextButton
import com.example.michi.ui.theme.AppColors

/** Romaji to type and the kana it gives. Every pair is checked by WritingPracticeTest. */
internal class GuideSection(val title: String, val examples: List<Pair<String, String>>)

/** Only what cannot be guessed. */
internal val kanaGuide = listOf(
    GuideSection("Small kana", listOf("xa" to "ぁ", "xi" to "ぃ", "xu" to "ぅ", "xe" to "ぇ", "xo" to "ぉ",
        "xtu" to "っ", "xya" to "ゃ", "xyu" to "ゅ", "xyo" to "ょ")),
    GuideSection("っ, ん and ー", listOf("kitte" to "きって", "matcha" to "まっちゃ", "kon'ya" to "こんや",
        "honn" to "ほん", "ra-menn" to "らーめん")),
    GuideSection("Same sound, other kana", listOf("di" to "ぢ", "du" to "づ", "wo" to "を")),
    GuideSection("Foreign sounds", listOf("fa" to "ふぁ", "va" to "ゔぁ", "vu" to "ゔ", "she" to "しぇ", "che" to "ちぇ",
        "je" to "じぇ", "thi" to "てぃ", "dhi" to "でぃ", "twu" to "とぅ", "tsa" to "つぁ", "wi" to "うぃ", "we" to "うぇ"))
)

@Composable
fun KanaTypingGuide(onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = AppColors.CardBackground,
        confirmButton = { TextButton(onClick = onClose) { Text("Close") } },
        title = { Text("How to type kana", color = AppColors.TextPrimary) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                Text("Type each kana as it sounds in romaji; these are the ones you might not guess.",
                    fontSize = 14.sp, color = AppColors.TextSecondary)
                kanaGuide.forEach { section ->
                    Text(section.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AppColors.TextPrimary,
                        modifier = Modifier.padding(top = 14.dp))
                    section.examples.chunked(3).forEach { row ->
                        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { (romaji, kana) ->
                                val shape = RoundedCornerShape(8.dp)
                                Column(Modifier.weight(1f).background(AppColors.ButtonBackground, shape).padding(vertical = 5.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(kana, fontSize = 18.sp, color = AppColors.TextPrimary)
                                    Text(romaji, fontSize = 13.sp, fontFamily = FontFamily.Monospace, color = AppColors.TextSecondary)
                                }
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    )
}
