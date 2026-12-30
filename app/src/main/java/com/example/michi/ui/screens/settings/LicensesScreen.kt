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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.michi.translate.Text
import com.example.michi.ui.components.AppTopBar
import com.example.michi.ui.theme.AppColors

/** Section of assets/licenses/NOTICE.txt: a "# Title" line followed by its paragraphs. */
private data class NoticeSection(val title: String, val body: String)

private fun parseNotice(text: String): List<NoticeSection> {
    val sections = mutableListOf<NoticeSection>()
    var title: String? = null
    val body = StringBuilder()
    fun flush() { title?.let { sections += NoticeSection(it, body.toString().trim()) }; body.clear() }
    text.lineSequence().forEach { line ->
        if (line.startsWith("# ")) { flush(); title = line.removePrefix("# ").trim() } else body.appendLine(line)
    }
    flush()
    return sections
}

/** Joins the hard-wrapped lines of a plain-text license into paragraphs that wrap to the screen. */
private fun reflow(text: String): String =
    text.split(Regex("\\n\\s*\\n")).joinToString("\n\n") { para ->
        para.lines().joinToString(" ") { it.trim() }.trim()
    }

/**
 * The app's license, its additional terms and the credits of everything it ships with.
 * The legal text is read from assets/licenses (the single source of truth, also linked from the repository's NOTICE.md)
 * and is shown untranslated, since only the English wording is binding.
 */
@Composable
fun LicensesScreen(onHomeClick: () -> Unit, onSearchClick: () -> Unit, onBackClick: () -> Unit) {
    val context = LocalContext.current
    val sections = remember {
        runCatching { context.assets.open("licenses/NOTICE.txt").bufferedReader().use { it.readText() } }
            .map(::parseNotice).getOrDefault(emptyList())
    }
    var showGpl by rememberSaveable { mutableStateOf(false) }
    val gplText = remember(showGpl) {
        if (!showGpl) "" else runCatching { context.assets.open("licenses/GPL-3.0.txt").bufferedReader().use { it.readText() } }
            .map(::reflow).getOrDefault("")
    }
    val legal = androidx.compose.ui.text.TextStyle(color = AppColors.TextSecondary, fontSize = 13.sp, lineHeight = 19.sp)
    Column(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
        AppTopBar(onHomeClick = onHomeClick, onSettingsClick = com.example.michi.navigation.LocalTopBarActions.current?.settings ?: onBackClick, onSearchClick = onSearchClick)
        Column(
            modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Licenses", color = AppColors.TextPrimary, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            androidx.compose.material3.Text(LICENSE_SUMMARY, color = AppColors.TextSecondary, fontSize = 14.sp, lineHeight = 20.sp)
            sections.forEach { section ->
                SettingsSection(section.title, translateTitle = false) {
                    androidx.compose.material3.Text(section.body, style = legal)
                }
            }
            // Full texts of the licenses of bundled components; the first line of each file is its title.
            listOf("licenses/Signalsmith-LICENSE.txt", "licenses/Apache-2.0.txt", "licenses/Kuromoji-NOTICE.txt").forEach { file ->
                val part = remember(file) {
                    runCatching { context.assets.open(file).bufferedReader().use { it.readText() } }.map(::parseNotice).getOrDefault(emptyList()).firstOrNull()
                } ?: return@forEach
                var open by rememberSaveable(file) { mutableStateOf(false) }
                SettingsSection(part.title, translateTitle = false) {
                    androidx.compose.material3.Button(
                        onClick = { open = !open }, modifier = Modifier.fillMaxWidth(),
                        colors = softButtonColors(), border = softButtonBorder()
                    ) { Text(if (open) "Hide the full license" else "Read the full license") }
                    if (open) androidx.compose.material3.Text(remember(part) { reflow(part.body) }, style = legal.copy(fontSize = 12.sp, lineHeight = 17.sp))
                }
            }
            SettingsSection("GNU General Public License v3", translateTitle = false) {
                androidx.compose.material3.Button(
                    onClick = { showGpl = !showGpl }, modifier = Modifier.fillMaxWidth(),
                    colors = softButtonColors(), border = softButtonBorder()
                ) { Text(if (showGpl) "Hide the full license" else "Read the full license") }
                if (showGpl) androidx.compose.material3.Text(gplText, style = legal.copy(fontSize = 12.sp, lineHeight = 17.sp))
            }
        }
    }
}
