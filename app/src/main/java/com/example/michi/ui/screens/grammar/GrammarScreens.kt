// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.screens.grammar

import com.example.michi.ui.tutorial.tutorialTarget
import android.speech.tts.TextToSpeech
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.material3.Icon
import com.example.michi.translate.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import com.example.michi.ui.components.TwoColumnMasonry
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.michi.data.model.JlptLevel
import com.example.michi.data.repository.GrammarPoint
import com.example.michi.data.repository.GrammarRepository
import com.example.michi.data.repository.ProfileRepository
import com.example.michi.data.repository.configureMichiTts
import com.example.michi.data.repository.safeSpeakMichiTts
import com.example.michi.ui.components.SegmentedTabs
import com.example.michi.ui.components.SrsPickerDialog
import com.example.michi.ui.components.SubScreenHeader
import com.example.michi.ui.theme.AppColors

private val Green = Color(0xFF2E9E5B)
private val TargetTint = Color(0xFF2F8A83)

private const val GRAMMAR_SESSION_SIZE = 10

private val levels = listOf(JlptLevel.N5, JlptLevel.N4, JlptLevel.N3, JlptLevel.N2, JlptLevel.N1)

/** The Grammar menu: grammar points by level, or lessons on common expressions (ways to talk). */
@Composable
fun GrammarMenuScreen(
    grammarRepository: GrammarRepository,
    expressionRepository: com.example.michi.data.repository.ExpressionRepository,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
    onOpenExpression: (String) -> Unit,
    onStartReview: (mode: String, ids: List<String>) -> Unit,
    wordRepository: com.example.michi.data.repository.WordRepository,
    sentencePractice: com.example.michi.data.repository.SentencePracticeRepository
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("michi_grammar", android.content.Context.MODE_PRIVATE) }
    var tab by remember { mutableIntStateOf(prefs.getInt("menu_tab_order2", 0).coerceIn(0, 2)) }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            SegmentedTabs(listOf("Grammar", "Expressions", "Review"), tab, { tab = it; prefs.edit().putInt("menu_tab_order2", it).apply() })
        }
        if (tab == 0) GrammarListScreen(grammarRepository, onBack, onOpen)
        else if (tab == 1) {
            SubScreenHeader("Expressions", onBack)
            com.example.michi.ui.screens.grammar.ExpressionListScreen(expressionRepository, onOpenExpression)
        } else {
            SubScreenHeader("Review", onBack)
            GrammarReviewHub(grammarRepository, onStartReview)
        }
    }
}

/** Grammar points of one JLPT level; the chosen level is remembered. */
@Composable
fun GrammarListScreen(grammarRepository: GrammarRepository, onBack: () -> Unit, onOpen: (String) -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("michi_grammar", android.content.Context.MODE_PRIVATE) }
    var levelIndex by remember { mutableIntStateOf(prefs.getInt("last_level", 0).coerceIn(0, levels.lastIndex)) }
    val points = remember(levelIndex) { grammarRepository.byLevel(levels[levelIndex]) }

    Column(Modifier.fillMaxSize()) {
        SubScreenHeader("Grammar", onBack)
        Column(Modifier.padding(horizontal = 16.dp)) {
            SegmentedTabs(levels.map { it.name }, levelIndex, {
                levelIndex = it
                prefs.edit().putInt("last_level", it).apply()
            }, soft = true, outline = AppColors.Accent.copy(alpha = 0.5f))   // the orange of the picked level chips in Review
            Spacer(Modifier.height(8.dp))
            // Same rule as each session's count: practised, or added to the reviews.
            val practiced = points.count { grammarRepository.bestScore(it.id) >= 0 || grammarRepository.srs(it.id) > 0 }
            Text(
                "${points.size} points · $practiced studied",
                color = AppColors.TextSecondary,
                fontSize = 13.sp,
                modifier = Modifier.padding(start = 4.dp, bottom = 6.dp)
            )
        }
        if (points.isEmpty()) {
            Text(
                "No lessons for this level yet.",
                modifier = Modifier.padding(24.dp),
                color = AppColors.TextSecondary
            )
        }
        // Lessons are grouped into sessions of a fixed size; tapping a session opens or closes it.
        val sessions = remember(points) { points.chunked(GRAMMAR_SESSION_SIZE) }
        // Saved with the screen, so it is still open when coming back from a lesson.
        var expandedSession by rememberSaveable(levelIndex) { mutableIntStateOf(if (com.example.michi.ui.tutorial.Tutorials.replayPending("grammar")) 0 else -1) }
        var srsVersion by remember { mutableIntStateOf(0) }
        var srsTarget by remember { mutableStateOf<GrammarPoint?>(null) }
        srsTarget?.let { target ->
            SrsPickerDialog(target.shownPattern, grammarRepository.srs(target.id), grammarRepository::delayText,
                onPick = { grammarRepository.setSrs(target.id, it); srsVersion++; srsTarget = null },
                onDismiss = { srsTarget = null })
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            sessions.forEachIndexed { sessionIndex, sessionPoints ->
                item(key = "grammar_session_$sessionIndex") {
                    GrammarSessionHeader(
                        number = sessionIndex + 1,
                        studied = sessionPoints.count { srsVersion; grammarRepository.bestScore(it.id) >= 0 || grammarRepository.srs(it.id) > 0 },   // practised, or added to the reviews
                        total = sessionPoints.size,
                        expanded = expandedSession == sessionIndex,
                        onClick = { expandedSession = if (expandedSession == sessionIndex) -1 else sessionIndex }
                    )
                }
                if (expandedSession == sessionIndex) {
                    item(key = "grammar_points_$sessionIndex") {
                        com.example.michi.ui.tutorial.TutorialPlace("grammar")
                        TwoColumnMasonry(items = sessionPoints) { point ->
                            val srs = remember(point.id, srsVersion) { grammarRepository.srs(point.id) }
                            androidx.compose.foundation.layout.Box(if (point == sessionPoints.first()) Modifier.tutorialTarget("grammar.lesson") else Modifier) {
                                GrammarCell(point, srs, grammarRepository.bestScore(point.id),
                                    onClick = { onOpen(point.id) }, onLongClick = { srsTarget = point })
                            }
                        }
                    }
                }
            }
        }
    }
}

/** One grammar point: the lesson, its five sentences, then fill-the-blank practice. */
@Composable
fun GrammarLessonScreen(
    grammarRepository: GrammarRepository,
    profileRepository: ProfileRepository,
    pointId: String,
    onBack: () -> Unit
) {
    val point = remember(pointId) { grammarRepository.byId(pointId) }
    if (point == null) {
        Column(Modifier.fillMaxSize()) {
            SubScreenHeader("Grammar", onBack)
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
    fun speak(text: String) { safeSpeakMichiTts(tts, text, "grammar-${text.hashCode()}", context) }

    var practicing by rememberSaveable { mutableStateOf(false) }
    DisposableEffect(pointId) {
        grammarRepository.markRead(pointId)
        onDispose { }
    }
    val scrollState = rememberScrollState()

    if (practicing) {
        BackHandler { practicing = false }
        GrammarPractice(point, grammarRepository, profileRepository, ::speak, onExit = { practicing = false })
        return
    }

    GrammarLessonPage(point, grammarRepository, scrollState, ::speak, onBack = onBack, onPractice = { practicing = true })
}

@Composable
private fun GrammarSessionHeader(number: Int, studied: Int, total: Int, expanded: Boolean, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 60.dp)
                .clickable(onClick = onClick),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("Session $number", fontSize = 19.sp, color = AppColors.TextPrimary)
                Text("$studied studied / $total", fontSize = 13.sp, color = AppColors.TextSecondary)
            }
            Icon(
                imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                contentDescription = if (expanded) com.example.michi.translate.UiText.of("Collapse session") else com.example.michi.translate.UiText.of("Expand session"),
                tint = AppColors.TextPrimary
            )
        }
        Spacer(Modifier.fillMaxWidth().height(1.dp).background(AppColors.TextPrimary))
    }
}
