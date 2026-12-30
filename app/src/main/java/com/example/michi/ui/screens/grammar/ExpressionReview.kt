// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.screens.grammar

import android.speech.tts.TextToSpeech
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.michi.data.model.ReviewRating
import com.example.michi.data.repository.ExpressionRepository
import com.example.michi.data.repository.configureMichiTts
import com.example.michi.data.repository.safeSpeakMichiTts
import com.example.michi.translate.Button
import com.example.michi.translate.Text
import com.example.michi.ui.components.MichiCard
import com.example.michi.ui.components.SubScreenHeader
import com.example.michi.ui.theme.AppColors

/**
 * A review ("due", with SRS ratings) or cram ("cram") session over expressions. The card shows the expression; the
 * answer gives its reading, meaning, when to use it and one example.
 */
@Composable
fun ExpressionReviewScreen(mode: String, ids: List<String>, onBack: () -> Unit, onOpenExpression: (String) -> Unit) {
    val context = LocalContext.current
    val repository = remember { ExpressionRepository(context.applicationContext) }
    val total = remember(ids) { ids.size }
    var queue by rememberSaveable(ids) { mutableStateOf(ArrayList(ids)) }
    var shown by rememberSaveable(ids) { mutableStateOf(false) }
    var step by rememberSaveable(ids) { mutableIntStateOf(0) }
    // Draws the example sentence of the question on screen; it stays the same when going back to it.
    var pick by rememberSaveable(ids) { mutableIntStateOf(kotlin.random.Random.nextInt(1_000_000)) }
    var version by remember { mutableIntStateOf(0) }
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    // Same furigana choice as the expression lessons.
    val prefs = remember { context.getSharedPreferences("michi_grammar", android.content.Context.MODE_PRIVATE) }
    var furigana by remember { mutableStateOf(prefs.getBoolean("expression_furigana", false)) }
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
        safeSpeakMichiTts(tts, clean, "expression-review-${clean.hashCode()}", context)
    }
    val lesson = queue.firstOrNull()?.let { repository.byId(it) }
    val due = mode == "due"
    var history by rememberSaveable(ids) { mutableStateOf(ArrayList<ReviewStep>()) }
    // Those already answered "Again" in this session.
    var missed by rememberSaveable(ids) { mutableStateOf(ArrayList<String>()) }
    fun record(id: String, firstAgain: Boolean = false) {
        val (level, dueAt) = repository.schedulingOf(id)
        history = history.plusStep(ReviewStep(id, level, dueAt, queue, firstAgain, pick))
    }
    fun undo() {
        // From the answer: back to its own question first, then to the one before.
        if (shown) { shown = false; step++; return }
        val last = history.lastOrNull() ?: return
        repository.restoreScheduling(last.id, last.srs, last.due)
        last.counted?.let(com.example.michi.data.repository.Stats::takeBack)
        history = ArrayList(history.dropLast(1))
        if (last.firstAgain) missed = ArrayList(missed - last.id)
        queue = last.queue; pick = last.pick; shown = false; step++
    }

    androidx.activity.compose.BackHandler(enabled = lesson != null && (history.isNotEmpty() || shown)) { undo() }
    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        SubScreenHeader(if (due) "Expression review" else "Expression cram", onBack) {
            if (history.isNotEmpty() || (shown && lesson != null)) UndoAnswerButton(::undo)
            if (lesson != null) Text("${(total - queue.size + 1).coerceAtMost(total)}/$total", Modifier.padding(end = 16.dp),
                fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = AppColors.TextPrimary)
            FuriganaButton(furigana) { furigana = !furigana; prefs.edit().putBoolean("expression_furigana", furigana).apply() }
        }
        if (lesson == null) {
            Column(Modifier.weight(1f).fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (total == 0) "No expressions to study." else "All done — $total expression${if (total == 1) "" else "s"} studied.",
                    fontSize = 20.sp, color = AppColors.TextSecondary, textAlign = TextAlign.Center)
            }
            return@Column
        }
        fun requeueAgain() {
            val rest = ArrayList(queue.drop(1))
            rest.add(kotlin.math.ceil(rest.size * 0.7).toInt().coerceIn(0, rest.size), lesson.id)   // back after 70% of the rest
            queue = rest; pick = kotlin.random.Random.nextInt(1_000_000); shown = false; step++
        }
        fun next() { queue = ArrayList(queue.drop(1)); pick = kotlin.random.Random.nextInt(1_000_000); shown = false; step++ }

        key(step) {
            val example = remember { lesson.examples.let { if (it.isEmpty()) null else it[pick % it.size] } }
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Spacer(Modifier.height(8.dp))
                Spacer(Modifier.height(12.dp))
                androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    LessonText(lesson.jp, furigana, 40f, fontWeight = FontWeight.Bold, reading = lesson.reading, translate = false)
                }
                if (shown) {
                    MichiCard(Modifier.fillMaxWidth()) {
                        if (lesson.reading.isNotBlank() && lesson.reading != lesson.jp)
                            Text(lesson.reading, fontSize = 18.sp, color = AppColors.TextSecondary)
                        Text(lesson.meaning, fontSize = 24.sp, color = AppColors.GrammarAccent, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 4.dp))
                        if (lesson.usage.isNotBlank()) Text(lesson.usage, fontSize = 17.sp, color = AppColors.TextSecondary, modifier = Modifier.padding(top = 8.dp))
                    }
                    if (example != null) MichiCard(Modifier.fillMaxWidth(), padding = 14.dp) {
                        AnalysedSentence(example.ja, example.en, example.part, furigana, targetIsWord = true, speak = ::speak, plain = {
                        Row(verticalAlignment = Alignment.Top) {
                            Column(Modifier.weight(1f)) {
                                LessonText(example.ja, furigana, 18f, reading = example.reading, translate = false)
                                androidx.compose.foundation.layout.Box(Modifier.padding(top = 4.dp)) { MarkedEnglish(example.ja, example.part, example.en, 14f) { example.marks } }
                            }
                            androidx.compose.material3.IconButton(onClick = { speak(example.ja) }) {
                                Icon(Icons.AutoMirrored.Filled.VolumeUp, com.example.michi.translate.UiText.of("Play example"), tint = AppColors.Accent)
                            }
                        }
                        }) { androidx.compose.foundation.layout.Box(Modifier.padding(start = 44.dp)) { MarkedEnglish(example.ja, example.part, example.en, 16f) { example.marks } } }
                    }
                }
                if (shown && example != null) {
                    com.example.michi.ui.tutorial.SentencePage(lesson.id)
                    com.example.michi.ui.components.BoxRoom()
                }
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val btn = Modifier.height(56.dp)
                if (!shown) {
                    Button(onClick = { shown = true; if (com.example.michi.data.repository.readsAnswersAloud(context)) speak(lesson.jp) }, modifier = btn.fillMaxWidth(), shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AppColors.Header, contentColor = Color.White)) {
                        Text("Show answer", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    }
                    return@Column
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReviewAction("Hear again", Icons.AutoMirrored.Filled.VolumeUp, Modifier.weight(1f)) { speak(lesson.jp) }
                    ReviewAction("Full lesson", Icons.AutoMirrored.Filled.MenuBook, Modifier.weight(1f)) { onOpenExpression(lesson.id) }
                    if (due) {
                        ReviewAction("Mastered", Icons.Default.DoneAll, Modifier.weight(1f)) { record(lesson.id); repository.markMastered(lesson.id); next() }
                    } else {
                        val inList = remember(version, lesson.id) { repository.inList(lesson.id) }
                        ReviewAction(if (inList) "In review list" else "Add to review", if (inList) Icons.Default.Check else Icons.Default.Add, Modifier.weight(1f)) {
                            if (inList) repository.removeFromList(lesson.id) else repository.addToList(lesson.id); version++
                        }
                    }
                }
                if (due) {
                    val s = repository.srs(lesson.id).coerceAtLeast(1)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            Triple("Again", Color(0xFFB74645), "Now"), Triple("Hard", Color(0xFF8A6510), repository.delayText(s)),
                            Triple("Good", Color(0xFF2E774C), repository.delayText(s + 1)),
                            Triple("Easy", Color(0xFF396EC2), repository.delayText(s + 2))
                        ).forEachIndexed { i, (label, color, hint) ->
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Button(onClick = {
                                    val rating = ReviewRating.values()[i]
                                    val first = rating == ReviewRating.AGAIN && lesson.id !in missed
                                    record(lesson.id, first)
                                    history = history.withAnswer(repository.rate(lesson.id, rating, penalise = first))
                                    if (first) missed = ArrayList(missed + lesson.id)
                                    if (rating == ReviewRating.AGAIN) requeueAgain() else next()
                                }, modifier = btn.fillMaxWidth(), shape = RoundedCornerShape(10.dp),
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White)) {
                                    Text(label, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                }
                                Text(hint, fontSize = 11.sp, color = AppColors.TextSecondary)
                            }
                        }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { record(lesson.id); requeueAgain() }, modifier = btn.weight(1f), shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB74645), contentColor = Color.White)) { Text("Again", fontWeight = FontWeight.Bold) }
                        Button(onClick = { record(lesson.id); next() }, modifier = btn.weight(1f), shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E774C), contentColor = Color.White)) { Text("Got it", fontWeight = FontWeight.Bold) }
                        Button(onClick = { record(lesson.id); repository.markMastered(lesson.id); next() }, modifier = btn.weight(1f), shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC98A12), contentColor = Color.White)) { Text("Mastered", fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
    }
}

/** A compact icon-over-label button of the answer view. */
@Composable
private fun ReviewAction(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier.height(56.dp).clip(shape).background(AppColors.ButtonBackground, shape)
            .border(1.dp, AppColors.CardBorder, shape).clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, null, tint = AppColors.Accent, modifier = Modifier.size(20.dp))
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = AppColors.TextPrimary, maxLines = 1)
    }
}
