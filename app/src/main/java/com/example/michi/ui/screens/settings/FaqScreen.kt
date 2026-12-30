// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.michi.translate.Text
import com.example.michi.ui.components.AppTopBar
import com.example.michi.ui.theme.AppColors

private val FAQ = listOf(
    "Why not have a streak system?" to
        "Because it works against learning. I could add one with an on/off switch, but I think streaks end up making you resent the language. Studying shouldn't be a forced daily chore: if you need that pressure to stay motivated, you won't go far. Love the language and make it a fun activity you come back to now and then, no pressure.",
    "Why are reviews limited to 50?" to
        "You can change this in settings, but I believe letting reviews pile up past a certain point only creates useless stress. Take a break when you need one and come back with a clear mind: the goal is for words to come naturally before moving on to new ones, not to cram too many at once.\n\n" +
        "You shouldn't start with an hour of fun stuff and end up with three hours of the same boring thing. Besides, people usually pile up words when there's nothing else to do, and this app has plenty more to train.",
    "What does ghosting a word do?" to
        "A ghosted word disappears from your reviews, but it doesn't nag you as an unlearned word either. Use it for words you bet you'll never see or use. You can go through your ghosted words later to check you still don't care about them, and through your mastered words to check you really do master them.",
    "How is usage time calculated?" to
        "Only while the app is open on your screen. Time spent with the app in the background doesn't count, even if you're listening to music.",
    "Can I reuse this project?" to REUSE_ANSWER
)

/** The questions people ask about the app, on a page of their own. */
@Composable
fun FaqScreen(onHomeClick: () -> Unit, onSearchClick: () -> Unit, onBackClick: () -> Unit, onLicensesClick: () -> Unit = {}) {
    Column(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
        AppTopBar(onHomeClick = onHomeClick, onSettingsClick = com.example.michi.navigation.LocalTopBarActions.current?.settings ?: onBackClick, onSearchClick = onSearchClick)
        Column(
            modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("FAQ", color = AppColors.TextPrimary, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            FAQ.forEach { (question, answer) ->
                SettingsSection(question) {
                    // License wording stays in English in every language (see LegalText.kt).
                    if (answer in LEGAL_TEXTS) androidx.compose.material3.Text(answer, color = AppColors.TextSecondary, fontSize = 14.sp, lineHeight = 20.sp)
                    else Text(answer, color = AppColors.TextSecondary, fontSize = 14.sp, lineHeight = 20.sp)
                }
            }
            androidx.compose.material3.Button(onClick = onLicensesClick, modifier = Modifier.fillMaxWidth(), colors = softButtonColors(), border = softButtonBorder()) {
                // Stays in English in every language: the reuse answer above refers to it by this name.
                androidx.compose.material3.Text("Licenses and credits")
            }
        }
    }
}
