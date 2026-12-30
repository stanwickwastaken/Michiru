// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.screens.grammar

import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import com.example.michi.translate.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.michi.data.repository.ExpressionLesson
import com.example.michi.data.repository.ExpressionRepository
import com.example.michi.data.repository.configureMichiTts
import com.example.michi.data.repository.safeSpeakMichiTts
import com.example.michi.ui.components.MichiCard
import com.example.michi.ui.components.SubScreenHeader
import com.example.michi.ui.theme.AppColors

/**
 * Expressions grouped by situation; a group opens and closes with a tap. Like the grammar lessons: each expression is
 * coloured by its review level, which a long press changes.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun ExpressionListScreen(repository: ExpressionRepository, onOpen: (String) -> Unit) {
    var open by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(-1) }
    var srsVersion by remember { mutableIntStateOf(0) }   // bumped when a level changes
    var srsTarget by remember { mutableStateOf<ExpressionLesson?>(null) }
    srsTarget?.let { target ->
        com.example.michi.ui.components.SrsPickerDialog(target.jp, repository.srs(target.id), repository::delayText,
            onPick = { repository.setSrs(target.id, it); srsVersion++; srsTarget = null },
            onDismiss = { srsTarget = null })
    }
    val categories = remember { repository.categories }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Text(
                "${repository.lessons.size} expressions · ${repository.lessons.count { repository.isStudied(it.id) }} studied".also { srsVersion },
                color = AppColors.TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
            )
        }
        categories.forEachIndexed { index, (name, lessons) ->
            item(key = "cat_$index") {
                Column(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth().defaultMinSize(minHeight = 60.dp).clickable { open = if (open == index) -1 else index },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(name, fontSize = 18.sp, color = AppColors.TextPrimary)
                            Text("${lessons.count { repository.isStudied(it.id) }} studied / ${lessons.size}".also { srsVersion }, fontSize = 13.sp, color = AppColors.TextSecondary)
                        }
                        Icon(
                            if (open == index) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            contentDescription = null, tint = AppColors.TextPrimary
                        )
                    }
                    Spacer(Modifier.fillMaxWidth().height(1.dp).background(AppColors.TextPrimary))
                }
            }
            if (open == index) {
                item(key = "cat_items_$index") {
                    com.example.michi.ui.components.TwoColumnMasonry(items = lessons) { lesson ->
                        // The same cell as a grammar lesson: the colour of its review level, the text in matching colours.
                        val fill = com.example.michi.ui.components.srsLevelColor(remember(lesson.id, srsVersion) { repository.srs(lesson.id) })
                        val (main, secondary) = com.example.michi.ui.components.wordBoxTextColors(fill)
                        val shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
                        Column(
                            Modifier.fillMaxWidth().defaultMinSize(minHeight = 68.dp)
                                .clip(shape).background(fill, shape)
                                .border(1.dp, AppColors.CardBorder, shape)
                                .combinedClickable(onClick = { onOpen(lesson.id) }, onLongClick = { srsTarget = lesson })
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(lesson.jp, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = main)
                            Text(lesson.meaning, fontSize = 12.sp, color = secondary, lineHeight = 16.sp)
                        }
                    }
                }
            }
        }
    }
}

/** One expression: how it is written and read, what it means, when to use it, and examples you can hear. */
@Composable
fun ExpressionLessonScreen(repository: ExpressionRepository, lessonId: String, onBack: () -> Unit) {
    val lesson = remember(lessonId) { repository.byId(lessonId) }
    if (lesson == null) {
        Column(Modifier.fillMaxSize()) {
            SubScreenHeader("Expressions", onBack)
            Text("Lesson not found.", Modifier.padding(24.dp), color = AppColors.TextSecondary)
        }
        return
    }
    val context = LocalContext.current
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    DisposableEffect(Unit) {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) engine?.let { runCatching { configureMichiTts(context, it) }; tts = it }
        }
        onDispose { com.example.michi.data.repository.stopMichiTts(engine); engine?.shutdown(); tts = null }
    }
    // Dialogue lines carry "A:" / "B:" labels that must not be read aloud.
    fun speak(text: String) {
        val clean = text.lines().joinToString("　") { it.replace(Regex("^\\s*[ABＡＢ][:：]\\s*"), "") }
        safeSpeakMichiTts(tts, clean, "expression-${clean.hashCode()}", context)
    }
    androidx.compose.runtime.LaunchedEffect(lessonId) { repository.markRead(lessonId) }

    val prefs = remember { context.getSharedPreferences("michi_grammar", android.content.Context.MODE_PRIVATE) }
    var furigana by remember { mutableStateOf(prefs.getBoolean("expression_furigana", false)) }

    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        SubScreenHeader("Expression", onBack) {
            FuriganaButton(furigana) { furigana = !furigana; prefs.edit().putBoolean("expression_furigana", furigana).apply() }
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MichiCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        LessonText(lesson.jp, furigana, 28f, fontWeight = FontWeight.Bold, reading = lesson.reading)
                    }
                    IconButton(onClick = { speak(lesson.jp) }) {
                        Icon(Icons.AutoMirrored.Filled.VolumeUp, com.example.michi.translate.UiText.of("Play"), tint = AppColors.Accent)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(lesson.meaning, fontSize = 18.sp, color = AppColors.TextPrimary)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip(lesson.level)
                    Chip(lesson.register)
                    Chip(lesson.category)
                }
                // Its own review list (with SRS levels), separate from the grammar lessons'.
                var srs by remember(lessonId) { mutableStateOf(repository.srs(lessonId)) }
                val inList = srs in 1 until com.example.michi.data.repository.GrammarRepository.MAX_SRS
                val mastered = srs >= com.example.michi.data.repository.GrammarRepository.MAX_SRS
                Spacer(Modifier.height(12.dp))
                PillButton(
                    label = when { mastered -> "Study again"; inList -> "In review"; else -> "Add to review" },
                    icon = if (inList) Icons.Default.Check else Icons.Default.Add,
                    onClick = {
                        when {
                            mastered -> { repository.removeFromList(lessonId); repository.addToList(lessonId) }
                            inList -> repository.removeFromList(lessonId)
                            else -> repository.addToList(lessonId)
                        }
                        srs = repository.srs(lessonId)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    fill = if (inList) AppColors.LearnCram else AppColors.ButtonBackground,
                    accent = if (inList) AppColors.LearnAccent else AppColors.Accent
                )
            }
            Section("When to use it", lesson.usage)
            if (lesson.notes.isNotBlank()) Section("Good to know", lesson.notes)
            Text("EXAMPLES", color = AppColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp,
                modifier = Modifier.padding(start = 4.dp))
            lesson.examples.forEach { ex ->
                MichiCard(Modifier.fillMaxWidth(), padding = 14.dp) {
                    AnalysedSentence(ex.ja, ex.en, ex.part, furigana, targetIsWord = true, speak = ::speak, plain = {
                    Row(verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f)) {
                            LessonText(ex.ja, furigana, 18f, reading = ex.reading)
                            androidx.compose.foundation.layout.Box(Modifier.padding(top = 4.dp)) { MarkedEnglish(ex.ja, ex.part, ex.en, 14f) { ex.marks } }
                        }
                        IconButton(onClick = { speak(ex.ja) }) {
                            Icon(Icons.AutoMirrored.Filled.VolumeUp, com.example.michi.translate.UiText.of("Play example"), tint = AppColors.Accent)
                        }
                    }
                    }) { androidx.compose.foundation.layout.Box(Modifier.padding(start = 44.dp)) { MarkedEnglish(ex.ja, ex.part, ex.en, 14f) { ex.marks } } }
                }
            }
            com.example.michi.ui.tutorial.SentencePage(lessonId)
            com.example.michi.ui.components.BoxRoom()
        }
    }
}

@Composable
private fun Section(title: String, body: String) {
    MichiCard(Modifier.fillMaxWidth()) {
        Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AppColors.TextPrimary)
        Text(body, fontSize = 15.sp, color = AppColors.TextSecondary, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun Chip(text: String) {
    Text(
        text, fontSize = 12.sp, color = AppColors.TextPrimary,
        modifier = Modifier.background(AppColors.ButtonBackground, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 3.dp)
    )
}
