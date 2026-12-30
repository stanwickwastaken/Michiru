// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.screens.grammar

import android.speech.tts.TextToSpeech
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.example.michi.translate.Button
import androidx.compose.material3.ButtonDefaults
import com.example.michi.translate.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.michi.data.model.JlptLevel
import com.example.michi.data.model.ReviewRating
import com.example.michi.data.repository.GrammarRepository
import com.example.michi.data.repository.configureMichiTts
import com.example.michi.data.repository.safeSpeakMichiTts
import com.example.michi.ui.components.LevelChips
import com.example.michi.ui.components.MichiCard
import com.example.michi.ui.components.NumberField
import com.example.michi.ui.components.SegmentedTabs
import com.example.michi.ui.components.SubScreenHeader
import com.example.michi.ui.theme.AppColors

/**
 * Hub of the Review tab: two review lists (grammar lessons and expressions, each with its own SRS levels) and a cram
 * of random grammar lessons or expressions.
 * Modes passed on: "due" / "cram" for grammar, "exp-due" / "exp-cram" for expressions.
 */
@Composable
fun GrammarReviewHub(repository: GrammarRepository, onStart: (mode: String, ids: List<String>) -> Unit) {
    val context = LocalContext.current
    val expressions = remember { com.example.michi.data.repository.ExpressionRepository(context.applicationContext) }
    val prefs = remember { context.getSharedPreferences("michi_grammar", android.content.Context.MODE_PRIVATE) }
    var picked by remember { mutableStateOf(prefs.getString("cram_levels", null)?.split(",")?.filter { it.isNotBlank() } ?: listOf("N5")) }
    var countText by remember { mutableStateOf(prefs.getInt("cram_count", 10).toString()) }
    var fromList by remember { mutableStateOf(prefs.getBoolean("cram_from_reviews", true)) }
    var cramExpressions by remember { mutableStateOf(prefs.getBoolean("cram_expressions", false)) }
    val due = remember { repository.dueIds() }
    val expressionsDue = remember { expressions.dueIds() }
    val levels = JlptLevel.values().filter { it.name in picked }.toSet()
    val available = remember(levels, fromList, cramExpressions) {
        if (cramExpressions) expressions.cramPool(fromList).size else repository.cramPool(levels, fromList).size
    }
    val count = minOf(countText.toIntOrNull() ?: 0, available)
    val what = if (cramExpressions) "expression" else "lesson"
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // The two review lists come first. With something due, the button is bright and raised; otherwise it stays quiet.
        DueButton("Grammar", due.size, repository.listSize()) { onStart("due", due) }
        DueButton("Expressions", expressionsDue.size, expressions.listSize()) { onStart("exp-due", expressionsDue) }
        MichiCard(Modifier.fillMaxWidth()) {
            Text("Cram", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = AppColors.TextPrimary)
            Text(if (cramExpressions) "Random expressions. Mastered ones never come back."
                else "Random lessons from the levels you pick. Mastered lessons never come back.", fontSize = 14.sp,
                color = AppColors.TextSecondary, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
            SegmentedTabs(listOf("Grammar", "Expressions"), if (cramExpressions) 1 else 0, {
                cramExpressions = it == 1
                prefs.edit().putBoolean("cram_expressions", cramExpressions).apply()
            }, soft = true)
            Spacer(Modifier.height(10.dp))
            SegmentedTabs(listOf("My review list", if (cramExpressions) "Any expression" else "Any lesson"), if (fromList) 0 else 1, {
                fromList = it == 0
                prefs.edit().putBoolean("cram_from_reviews", fromList).apply()
            }, soft = true)
            // Expressions have no JLPT levels: no level chips for them.
            if (!cramExpressions) {
                Spacer(Modifier.height(10.dp))
                LevelChips(picked, { picked = it; prefs.edit().putString("cram_levels", it.joinToString(",")).apply() }, Modifier.fillMaxWidth(), soft = true)
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 10.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(if (cramExpressions) "Expressions to review" else "Lessons to review", color = AppColors.TextPrimary, fontSize = 15.sp)
                    Text("$available available", color = AppColors.TextSecondary, fontSize = 12.sp)
                }
                NumberField(countText, { value ->
                    countText = value
                    value.toIntOrNull()?.takeIf { it > 0 }?.let { prefs.edit().putInt("cram_count", it).apply() }
                })
            }
            Button(
                onClick = {
                    if (cramExpressions) onStart("exp-cram", expressions.cramPick(count, fromList))
                    else onStart("cram", repository.cramPick(levels, count, fromList))
                },
                enabled = count > 0,
                modifier = Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Header, contentColor = Color.White)
            ) { Text(if (count == 0) "Nothing to cram"
                    // Whole sentences, so that each can be translated.
                    else if (what == "lesson") "Cram $count lesson${if (count == 1) "" else "s"}"
                    else "Cram $count expression${if (count == 1) "" else "s"}", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
        }
        Spacer(Modifier.height(16.dp))
    }
}

/** One review list's button: bright red and raised when something is due (it stands out), plain when not; always the same size. */
@Composable
private fun DueButton(title: String, due: Int, inList: Int, onClick: () -> Unit) {
    val active = due > 0
    Button(
        onClick = onClick, enabled = active,
        modifier = Modifier.fillMaxWidth().height(60.dp), shape = RoundedCornerShape(18.dp),   // the same size, due or not
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 8.dp, disabledElevation = 0.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = AppColors.TileSolid(0), contentColor = Color.White,
            disabledContainerColor = AppColors.ButtonBackground, disabledContentColor = AppColors.TextSecondary
        ),
        border = if (active) null else androidx.compose.foundation.BorderStroke(1.dp, AppColors.CardBorder)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (active) "$title: review $due due" else "$title: nothing due", fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text("$inList in your review list", fontSize = 12.sp)
        }
    }
}

/** A review or cram session over a list of grammar lessons. */
@Composable
fun GrammarReviewScreen(
    repository: GrammarRepository,
    mode: String,
    ids: List<String>,
    onBack: () -> Unit,
    onOpenLesson: (String) -> Unit,
    onOpenExpression: (String) -> Unit = {}
) {
    if (mode.startsWith("exp-")) {
        ExpressionReviewScreen(mode.removePrefix("exp-"), ids, onBack, onOpenExpression)
        return
    }
    com.example.michi.ui.components.ScreenGlow { GrammarReviewSession(repository, mode, ids, onBack, onOpenLesson) }
}

@Composable
private fun GrammarReviewSession(
    repository: GrammarRepository,
    mode: String,
    ids: List<String>,
    onBack: () -> Unit,
    onOpenLesson: (String) -> Unit
) {
    val total = remember(ids) { ids.size }
    var queue by rememberSaveable(ids) { mutableStateOf(ArrayList(ids)) }
    var shown by rememberSaveable(ids) { mutableStateOf(false) }   // answered: the lesson and the ratings are visible
    var step by rememberSaveable(ids) { mutableIntStateOf(0) }     // one per question, so each starts clean
    // The keyboard does not open by itself; once the user has opened it, the next questions do.
    var typing by rememberSaveable(ids) { mutableStateOf(false) }
    // Draws the example sentence of the question on screen; it stays the same when going back to it.
    var pick by rememberSaveable(ids) { mutableIntStateOf(kotlin.random.Random.nextInt(1_000_000)) }
    var version by remember { mutableIntStateOf(0) }   // refreshes the list/mastered state of the card
    val context = LocalContext.current
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    DisposableEffect(Unit) {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) engine?.let { runCatching { configureMichiTts(context, it) }; tts = it }
        }
        onDispose { com.example.michi.data.repository.stopMichiTts(engine); engine?.shutdown(); tts = null }
    }
    val point = queue.firstOrNull()?.let { repository.byId(it) }
    var history by rememberSaveable(ids) { mutableStateOf(ArrayList<ReviewStep>()) }
    // Those already answered "Again" in this session.
    var missed by rememberSaveable(ids) { mutableStateOf(ArrayList<String>()) }
    fun record(id: String, firstAgain: Boolean = false) {
        val (level, due) = repository.schedulingOf(id)
        history = history.plusStep(ReviewStep(id, level, due, queue, firstAgain, pick))
    }
    fun undo() {
        // From the answer: back to its own question first, then to the one before.
        if (shown && point?.examples?.isNotEmpty() == true) { shown = false; step++; return }
        val last = history.lastOrNull() ?: return
        repository.restoreScheduling(last.id, last.srs, last.due)
        last.counted?.let(com.example.michi.data.repository.Stats::takeBack)
        history = ArrayList(history.dropLast(1))
        if (last.firstAgain) missed = ArrayList(missed - last.id)
        queue = last.queue; pick = last.pick; shown = false; step++
    }
    // Same furigana choice as the grammar lessons.
    val prefs = remember { context.getSharedPreferences("michi_grammar", android.content.Context.MODE_PRIVATE) }
    var furigana by remember { mutableStateOf(prefs.getBoolean("lesson_furigana", false)) }
    fun speak(text: String) = safeSpeakMichiTts(tts, text, "grammar-review-${text.hashCode()}", context)
    androidx.activity.compose.BackHandler(enabled = point != null && (history.isNotEmpty() || (shown && point.examples.isNotEmpty()))) { undo() }
    Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
        SubScreenHeader(if (mode == "due") "Grammar review" else "Grammar cram", onBack) {
            if (history.isNotEmpty() || (shown && point != null && point.examples.isNotEmpty())) UndoAnswerButton(::undo)
            if (point != null) Text("${(total - queue.size + 1).coerceAtMost(total)}/$total", Modifier.padding(end = 16.dp),
                fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = AppColors.TextPrimary)
            FuriganaButton(furigana) { furigana = !furigana; prefs.edit().putBoolean("lesson_furigana", furigana).apply() }
        }
        if (point == null) {
            Column(Modifier.weight(1f).fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (total == 0) "No lessons to study." else "All done — $total lesson${if (total == 1) "" else "s"} studied.",
                    fontSize = 20.sp, color = AppColors.TextSecondary)
            }
            return@Column
        }
        fun requeueAgain() {
            val rest = ArrayList(queue.drop(1))
            val at = kotlin.math.ceil(rest.size * 0.7).toInt().coerceIn(0, rest.size)   // back after 70% of the rest
            rest.add(at, point.id)
            queue = rest; pick = kotlin.random.Random.nextInt(1_000_000); shown = false; step++
        }
        fun next() { queue = ArrayList(queue.drop(1)); pick = kotlin.random.Random.nextInt(1_000_000); shown = false; step++ }
        key(step) {
            // Another sentence of the lesson each time it comes up.
            val exampleIndex = rememberSaveable { if (point.examples.isEmpty()) -1 else pick % point.examples.size }
            val example = point.examples.getOrNull(exampleIndex)
            val lesson: @Composable ColumnScope.() -> Unit = {
                MichiCard(Modifier.fillMaxWidth()) {
                    Text(point.level.name, fontSize = 12.sp, color = AppColors.TextSecondary)
                    Text(point.meaning, fontSize = 18.sp, color = AppColors.GrammarAccent, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 4.dp))
                    LessonText(point.summary, furigana, 16f, modifier = Modifier.padding(top = 8.dp))
                    // The room under the summary is used by the explanation itself.
                    point.explanation.split("\n\n").filter { it.isNotBlank() }.forEach {
                        LessonText(it.trim(), furigana, 15f, AppColors.TextSecondary, Modifier.padding(top = 10.dp))
                    }
                    point.notes.forEach {
                        LessonText("•  " + com.example.michi.translate.translated(it), furigana, 14f, AppColors.TextSecondary, Modifier.padding(top = 6.dp), translate = false)
                    }
                }
            }
            // The pattern holds the answer: it shows once answered (or when there is no sentence to complete).
            if (shown || example == null) SolvedPattern(point, furigana)
            if (example != null) {
                GrammarCloze(
                    repository = repository,
                    example = example,
                    speak = ::speak,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    onSolved = { shown = true },
                    furigana = furigana,
                    autoFocus = typing,
                    onTyping = { typing = true },
                    optionSeed = pick
                ) { }
            } else {
                // A lesson without sentences: just recall it.
                LaunchedEffect(Unit) { shown = true }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) { lesson() }
            }
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (shown) {
                val btn = Modifier.height(56.dp)
                // What can be done with the lesson, just above the ratings.
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (example != null) AnswerAction("Hear again", Icons.AutoMirrored.Filled.VolumeUp, Modifier.weight(1f)) { speak(example.ja) }
                    AnswerAction("Full lesson", Icons.AutoMirrored.Filled.MenuBook, Modifier.weight(1f)) { onOpenLesson(point.id) }
                    if (mode == "due") {
                        AnswerAction("Mastered", Icons.Default.DoneAll, Modifier.weight(1f)) { record(point.id); repository.markMastered(point.id); next() }
                    } else {
                        val inList = remember(version, point.id) { repository.inList(point.id) }
                        AnswerAction(if (inList) "In review list" else "Add to review",
                            if (inList) Icons.Default.Check else Icons.Default.Add, Modifier.weight(1f)) {
                            if (inList) repository.removeFromList(point.id) else repository.addToList(point.id); version++
                        }
                    }
                }
                if (mode == "due") {
                    val s = repository.srs(point.id).coerceAtLeast(1)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            Triple("Again", Color(0xFFB74645), "Now"), Triple("Hard", Color(0xFF8A6510), repository.delayText(s)),
                            Triple("Good", Color(0xFF2E774C), repository.delayText(s + 1)), Triple("Easy", Color(0xFF396EC2), repository.delayText(s + 2))
                        ).forEachIndexed { i, (label, color, hint) ->
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Button(onClick = {
                                    val rating = ReviewRating.values()[i]
                                    val first = rating == ReviewRating.AGAIN && point.id !in missed
                                    record(point.id, first)
                                    history = history.withAnswer(repository.rate(point.id, rating, penalise = first))
                                    if (first) missed = ArrayList(missed + point.id)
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
                        Button(onClick = { record(point.id); requeueAgain() }, modifier = btn.weight(1f), shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB74645), contentColor = Color.White)) { Text("Again", fontWeight = FontWeight.Bold) }
                        Button(onClick = { record(point.id); next() }, modifier = btn.weight(1f), shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E774C), contentColor = Color.White)) { Text("Got it", fontWeight = FontWeight.Bold) }
                        Button(onClick = { record(point.id); repository.markMastered(point.id); next() }, modifier = btn.weight(1f), shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC98A12), contentColor = Color.White)) { Text("Mastered", fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
        }
    }
}

/** The lesson an answered sentence belongs to: its pattern on a soft band, the meaning under it. */
@Composable
private fun SolvedPattern(point: com.example.michi.data.repository.GrammarPoint, furigana: Boolean) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clip(shape)
            .background(AppColors.GrammarAccent.copy(alpha = 0.10f)).padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        LessonText(point.shownPattern, furigana, 17f, color = AppColors.GrammarAccent, fontWeight = FontWeight.SemiBold,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center, translate = false)
        Text(point.meaning, fontSize = 13.sp, color = AppColors.TextSecondary, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.padding(top = 2.dp))
    }
}

/** A compact icon-over-label button of the answer view. */
@Composable
private fun AnswerAction(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier, onClick: () -> Unit) {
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
