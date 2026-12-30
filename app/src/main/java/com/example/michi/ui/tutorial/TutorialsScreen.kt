// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.tutorial

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.michi.translate.Text
import com.example.michi.ui.components.AppTopBar
import com.example.michi.ui.screens.settings.SettingsSection
import com.example.michi.ui.theme.AppColors

/** The three guidance choices, as a row of buttons (also used on the settings page). */
@Composable
fun GuideModePicker() {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(GuideMode.ALL to "All of it", GuideMode.HIDDEN to "Only hidden", GuideMode.NONE to "None").forEach { (mode, label) ->
            val on = Tutorials.mode == mode
            Box(
                Modifier.weight(1f).background(if (on) AppColors.Accent else AppColors.ButtonBackground, RoundedCornerShape(10.dp))
                    .clickable { Tutorials.setGuideMode(mode) }.padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(label, fontSize = 13.sp, color = if (on) Color.White else AppColors.TextPrimary,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
            }
        }
    }
}

/**
 * Every tutorial, grouped by menu: seen or not, shown again on request (the app goes to its place) or marked unseen
 * so it comes back by itself the next time its place is opened.
 */
@Composable
fun TutorialsScreen(onHomeClick: () -> Unit, onSearchClick: () -> Unit, onBackClick: () -> Unit, onView: (String) -> Unit) {
    Tutorials.version   // redraw when a seen mark changes
    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        AppTopBar(onHomeClick = onHomeClick, onSettingsClick = com.example.michi.navigation.LocalTopBarActions.current?.settings ?: onBackClick, onSearchClick = onSearchClick)
        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Tutorials", color = AppColors.TextPrimary, style = androidx.compose.material3.MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            SettingsSection("Guidance in new places") {
                GuideModePicker()
                Text("\"Only hidden\" shows only what can't be guessed, like holding or double-tapping.", color = AppColors.TextSecondary, fontSize = 12.sp)
                androidx.compose.material3.TextButton(onClick = { Tutorials.resetAll() }) { Text("Mark all as not seen") }
            }
            val groups = Tutorials.all.groupBy { it.menu }
            groups.forEach { (menu, tutorials) ->
                SettingsSection(menu) {
                    tutorials.forEach { t -> Entry(t.title, Tutorials.isSeen(t.id), onView = { onView(t.id) }, onReset = { Tutorials.reset(t.id) }) }
                }
            }
        }
    }
}

@Composable
private fun Entry(title: String, seen: Boolean, onView: () -> Unit, onReset: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = AppColors.TextPrimary, fontSize = 15.sp)
            Text(if (seen) "✓ Seen" else "Not seen yet", color = if (seen) AppColors.Accent else AppColors.TextSecondary, fontSize = 12.sp)
        }
        androidx.compose.material3.TextButton(onClick = onView) { Text("View") }
        if (seen) androidx.compose.material3.TextButton(onClick = onReset) { Text("Reset") }
    }
}
