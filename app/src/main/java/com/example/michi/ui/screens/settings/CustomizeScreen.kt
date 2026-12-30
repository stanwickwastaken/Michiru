// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.example.michi.ui.components.SecondaryButton
import com.example.michi.ui.theme.JapaneseFont
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.michi.translate.Text
import com.example.michi.ui.components.AppTopBar
import com.example.michi.ui.components.DashboardActionButton
import com.example.michi.ui.theme.AppColors

/**
 * Customize: a live preview of the main menu (pinned at the top) with the mode, background, theme and
 * button-colour choices below it. Every change applies to the whole app at once.
 */
@Composable
fun CustomizeScreen(onHomeClick: () -> Unit, onSearchClick: () -> Unit, onBackClick: () -> Unit) {
    val specs = listOf(
        Triple("Review", "4 due", "復") to 0, Triple("Vocab", "New words", "学") to 2, Triple("Grammar", "Lessons", "文") to 3,
        Triple("Read", "Stories", "読") to 4, Triple("Write", "Sentences", "書") to 6, Triple("Kana", "Practice", "あ") to 5,
        Triple("Cram", "Quick study", "暗") to 1
    )
    val fills = listOf(AppColors.ReviewDue, AppColors.Cram, AppColors.LearnCram, AppColors.Grammar, AppColors.Read, AppColors.Kana, AppColors.ReviewDue)
    val accents = listOf(AppColors.ReviewAccent, AppColors.CramAccent, AppColors.LearnAccent, AppColors.GrammarAccent, AppColors.ReadAccent, AppColors.KanaAccent, AppColors.ReviewAccent)
    Column(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
        AppTopBar(onHomeClick = onHomeClick, onSettingsClick = com.example.michi.navigation.LocalTopBarActions.current?.settings ?: onBackClick, onSearchClick = onSearchClick)
        Column(
            modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Customize", color = AppColors.TextPrimary, style = MaterialTheme.typography.titleLarge, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
            // The card is see-through, so the chosen background stays visible while you change things.
            SettingsSection("Look", cardAlpha = 0.6f) { AppearanceSettings() }
            // A framed, tinted stage with a tag: it reads as "a sample", the contents inside are drawn exactly as in the real menu.
            Column(
                Modifier.fillMaxWidth()
                    .background(AppColors.Accent.copy(alpha = 0.10f), RoundedCornerShape(18.dp))
                    .border(2.dp, AppColors.Accent.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "PREVIEW", color = androidx.compose.ui.graphics.Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp,
                    modifier = Modifier.background(AppColors.Accent, RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 3.dp)
                )
            // The main menu as it will look: the same layout (Review wide, then two by two).
            // The progress bars of the menu, as they will look, right above its buttons.
            com.example.michi.ui.components.JlptProgressCard(
                progress = mapOf(
                    "N5" to com.example.michi.data.repository.JlptProgress(total = 100, beginner = 22, advanced = 18, expert = 14, master = 30),
                    "N4" to com.example.michi.data.repository.JlptProgress(total = 100, beginner = 30, advanced = 14, expert = 6, master = 4),
                    "N3" to com.example.michi.data.repository.JlptProgress(total = 100, beginner = 9, advanced = 3, expert = 1, master = 1)
                )
            )
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val rows = listOf(specs.take(1)) + specs.drop(1).chunked(2)
                var index = 0
                rows.forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { (text, colourIndex) ->
                            val i = index++
                            DashboardActionButton(
                                modifier = Modifier.weight(1f),
                                title = text.first, actionText = text.second, onClick = {},
                                backgroundColor = fills[i], accentColor = accents[i], glyph = text.third,
                                solidColor = AppColors.TileSolid(colourIndex), tileIndex = i, minHeight = 60.dp
                            )
                        }
                    }
                }
            }
            }
            SettingsSection("Japanese font", cardAlpha = 0.6f) { JapaneseFontSettings() }
        }
    }
}

/** The font used for kana and kanji: the default one, a bundled one, or a .ttf / .otf of the user's own. */
@Composable
private fun JapaneseFontSettings() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    if (!JapaneseFont.supported) {
        Text("Your own fonts need Android 10 or newer.", color = AppColors.TextSecondary, fontSize = 13.sp)
        return
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            message = "Importing…"
            message = withContext(Dispatchers.IO) { JapaneseFont.import(context, uri) }
        }
    }
    Text("Used for kana and kanji only.", color = AppColors.TextSecondary, fontSize = 13.sp)
    val choices = listOf("" to "Default") + JapaneseFont.bundled.map { it.id to it.label } +
        JapaneseFont.installed.map { it to it.substringBeforeLast('.') }
    // A drop-down table: the chosen font on top (with a sample), the whole list opens under it.
    var expanded by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    val current = choices.firstOrNull { it.first == JapaneseFont.selected } ?: choices.first()
    Column(Modifier.fillMaxWidth().border(1.dp, AppColors.CardBorder, shape)) {
        Row(
            Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(start = 12.dp, end = 12.dp).heightIn(min = 56.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                Text(current.second, color = AppColors.TextPrimary, fontSize = 14.sp, maxLines = 1, fontWeight = FontWeight.Bold)
                androidx.compose.material3.Text("日本語のかな カナ 漢字", color = AppColors.TextPrimary, fontSize = 18.sp, maxLines = 1,
                    fontFamily = JapaneseFont.familyFor(current.first) ?: FontFamily.Default)
            }
            Text(if (expanded) "▴" else "▾", color = AppColors.TextSecondary, fontSize = 18.sp)
        }
        if (expanded) choices.forEach { (name, label) ->
            val chosen = JapaneseFont.selected == name
            Box(Modifier.fillMaxWidth().height(1.dp).background(AppColors.CardBorder))
            Row(
                Modifier.fillMaxWidth()
                    .background(if (chosen) AppColors.Accent.copy(alpha = 0.12f) else androidx.compose.ui.graphics.Color.Transparent)
                    .clickable { JapaneseFont.select(name); expanded = false }
                    .padding(start = 12.dp, end = 4.dp)
                    .heightIn(min = 56.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                    Text(label, color = AppColors.TextPrimary,
                        fontSize = 14.sp, maxLines = 1, fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal)
                    androidx.compose.material3.Text("日本語のかな カナ 漢字", color = AppColors.TextPrimary, fontSize = 18.sp, maxLines = 1,
                        fontFamily = JapaneseFont.familyFor(name) ?: FontFamily.Default)
                }
                if (name in JapaneseFont.installed) TextButton(onClick = { JapaneseFont.remove(context, name) }) { Text("Remove") }
            }
        }
    }
    SecondaryButton("Add a font (.ttf, .otf)", { message = null; picker.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth())
    message?.let { Text(it, color = AppColors.TextSecondary, fontSize = 13.sp) }
}
