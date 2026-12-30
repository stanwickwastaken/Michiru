// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.tutorial

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.michi.translate.Text
import com.example.michi.ui.theme.AppColors
import kotlinx.coroutines.delay

/** Drawn above the whole app: the tutorial spotlight and the first-launch welcome. */
@Composable
fun TutorialOverlay() {
    var origin by remember { mutableStateOf(Offset.Zero) }   // where this full-screen layer sits in the window
    Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInWindow() }) {
        Tutorials.active?.let { (tips, i) -> Spotlight(tips[i], i, tips.size, origin, onNext = Tutorials::next, onSkip = Tutorials::skip) }
        when (Tutorials.welcomeStep) {
            1 -> WelcomeDialog()
            2 -> Spotlight(
                Tip("home.kana", "Kana practice teaches the two Japanese alphabets. With a little practice every day, you can know them in 2 to 3 weeks.", hidden = false, title = "Start here!"),
                0, 1, origin, onNext = Tutorials::kanaPointerDone, onSkip = Tutorials::kanaPointerDone, showSkip = false
            )
            3 -> GuidanceDialog()
        }
        // After an update: once the welcome is answered and no tutorial is showing.
        if (WhatsNew.pending.isNotEmpty() && Tutorials.welcomeDone && Tutorials.welcomeStep == 0 && Tutorials.active == null) WhatsNewDialog()
        // Looked for once the welcome is answered, and not over a tutorial.
        if (Tutorials.welcomeDone && Tutorials.welcomeStep == 0 && Tutorials.active == null && WhatsNew.pending.isEmpty()) com.example.michi.update.UpdateFeature.Popup()
        if (com.example.michi.data.repository.CrashReport.pending && Tutorials.active == null && Tutorials.welcomeStep == 0) CrashCard()
        else if (SentenceTip.pending && Tutorials.active == null && Tutorials.welcomeStep == 0) SentenceTipDialog()
        else if (ReviewLimitTip.pending && Tutorials.active == null && Tutorials.welcomeStep == 0) ReviewLimitTipDialog()
        HoldHint.entries.forEach { HoldBubble(it, origin) }
    }
}

/** The tutorial spotlight alone, for a full-screen dialog: it covers [TutorialOverlay], which stays under it. */
@Composable
fun TutorialTips() {
    var origin by remember { mutableStateOf(Offset.Zero) }
    Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInWindow() }) {
        Tutorials.active?.let { (tips, i) -> Spotlight(tips[i], i, tips.size, origin, onNext = Tutorials::next, onSkip = Tutorials::skip) }
    }
}

/** Darkens everything but the tip's target, explains it; a tap anywhere goes on, "Skip" ends the tutorial. */
@Composable
private fun Spotlight(tip: Tip, index: Int, count: Int, origin: Offset, onNext: () -> Unit, onSkip: () -> Unit, showSkip: Boolean = true) {
    // Back ends the tutorial; it must not change the page under it.
    androidx.activity.compose.BackHandler(onBack = onSkip)
    // The target may still be appearing: wait for it a moment, then show the tip without a spotlight.
    var waited by remember(tip) { mutableStateOf(false) }
    LaunchedEffect(tip) { delay(1200); waited = true }
    val found = tip.target?.let { Tutorials.targets[it] }?.translate(-origin.x, -origin.y)
    if (tip.target != null && found == null && !waited) {
        Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } })   // keeps taps from the page meanwhile
        return
    }
    val density = LocalDensity.current
    val pad = with(density) { 6.dp.toPx() }
    // The first tip ignores taps for half a second: a tap made just as the tutorial opens does not skip it.
    val shownAt = remember(tip) { android.os.SystemClock.uptimeMillis() }
    BoxWithConstraints(Modifier.fillMaxSize().pointerInput(tip) {
        detectTapGestures { if (index > 0 || android.os.SystemClock.uptimeMillis() - shownAt >= 500L) onNext() }
    }) {
        val screen = Rect(0f, 0f, constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        // Only the part on screen is lit; a target entirely out of sight gets the tip in the middle instead.
        val hole = found?.takeIf { it.overlaps(screen) }?.intersect(screen)?.takeIf { it.height > 4f }
            ?.let { Rect(it.left - pad, it.top - pad, it.right + pad, it.bottom + pad) }
        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            drawRect(Color.Black.copy(alpha = 0.68f))
            if (hole != null) drawRoundRect(Color.Transparent, hole.topLeft, hole.size, CornerRadius(12.dp.toPx()), blendMode = BlendMode.Clear)
        }
        if (hole != null) {
            Canvas(Modifier.fillMaxSize()) {
                drawRoundRect(Color.White.copy(alpha = 0.85f), hole.topLeft, hole.size, CornerRadius(12.dp.toPx()),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
            }
        }
        // The explanation goes on the side of the target with more room.
        val heightPx = constraints.maxHeight.toFloat()
        val below = hole == null || hole.center.y < heightPx / 2f
        // Never taller than the room on that side: a very long text (large letters) scrolls instead of being cut.
        val room = with(density) { (when { hole == null -> heightPx * 0.8f; below -> heightPx - hole.bottom; else -> hole.top }).toDp() - 40.dp }
        val bubble = Modifier.padding(horizontal = 20.dp).widthIn(max = 420.dp).heightIn(max = room.coerceAtLeast(120.dp))
            .background(AppColors.CardBackground, RoundedCornerShape(16.dp))
            .border(1.dp, AppColors.Accent.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
            .verticalScroll(androidx.compose.foundation.rememberScrollState())
            .padding(16.dp)
        val placement = when {
            hole == null -> Modifier.align(Alignment.Center)
            below -> Modifier.align(Alignment.TopCenter).offset { IntOffset(0, (hole.bottom + 14.dp.toPx()).toInt()) }
            else -> Modifier.align(Alignment.BottomCenter).offset { IntOffset(0, -(heightPx - hole.top + 14.dp.toPx()).toInt()) }
        }
        Column(placement.then(bubble), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            tip.title?.let { Text(it, color = AppColors.TextPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold) }
            Text(tip.text, color = AppColors.TextPrimary, fontSize = 15.sp, lineHeight = 21.sp)
            tip.examples.forEach { (japanese, meaning) ->
                androidx.compose.foundation.layout.Row(
                    Modifier.fillMaxWidth().background(AppColors.ButtonBackground, RoundedCornerShape(10.dp)).padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    androidx.compose.material3.Text(japanese, Modifier.weight(1f), color = AppColors.TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                    Text(meaning, Modifier.weight(1f), color = AppColors.TextSecondary, fontSize = 16.sp)
                }
            }
            Text(if (count > 1) "${index + 1} / $count · Tap to continue" else "Tap to continue", color = AppColors.TextSecondary, fontSize = 12.sp)
        }
        if (showSkip) {
            Text("Skip", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(20.dp)
                    .background(Color.White.copy(alpha = 0.16f), RoundedCornerShape(20.dp))
                    .clickable(onClick = onSkip).padding(horizontal = 18.dp, vertical = 9.dp))
        }
    }
}

@Composable
private fun DialogCard(content: @Composable () -> Unit) {
    Dialog(onDismissRequest = {}, properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)) {
        Column(
            Modifier.fillMaxWidth().background(AppColors.CardBackground, RoundedCornerShape(20.dp)).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) { content() }
    }
}

@Composable
private fun Choice(title: String, detail: String? = null, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(AppColors.ButtonBackground, RoundedCornerShape(12.dp))
            .border(1.dp, AppColors.Accent.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 11.dp)
    ) {
        Text(title, color = AppColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        if (detail != null) Text(detail, color = AppColors.TextSecondary, fontSize = 13.sp)
    }
}

@Composable
private fun WelcomeDialog() = DialogCard {
    Text("Welcome to Michiru!", color = AppColors.TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
    Text("Learn Japanese at your own pace: words, grammar, kana, and real stories to read.", color = AppColors.TextSecondary, fontSize = 14.sp)
    Text("Can you already read hiragana and katakana, the Japanese alphabets?", color = AppColors.TextPrimary, fontSize = 15.sp)
    Choice("Not yet", "I'm starting from the very beginning.") { Tutorials.answerKnowsKana(false) }
    Choice("Yes, I can read them") { Tutorials.answerKnowsKana(true) }
}

@Composable
private fun GuidanceDialog() = DialogCard {
    Text("A little guidance?", color = AppColors.TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    Text("When you open a part of the app for the first time, a few short tips can show you how it works.", color = AppColors.TextSecondary, fontSize = 14.sp)
    Choice("All of it", "Short tips in each new place.") { Tutorials.chooseGuidance(GuideMode.ALL) }
    Choice("Only hidden functionalities", "Only what can't be guessed, like holding or double-tapping.") { Tutorials.chooseGuidance(GuideMode.HIDDEN) }
    Choice("None") { Tutorials.chooseGuidance(GuideMode.NONE) }
    // Set apart from the choices: a line, then the gear of the settings button beside the note (no box, it is not a button).
    androidx.compose.material3.HorizontalDivider(Modifier.padding(top = 4.dp), color = AppColors.CardBorder)
    androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        androidx.compose.material3.Icon(
            androidx.compose.material.icons.Icons.Default.Settings, contentDescription = null, tint = AppColors.Accent,
            modifier = Modifier.size(22.dp)
        )
        Text("You can change this at any time in Settings, and see every tip again there.", color = AppColors.TextSecondary,
            fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.weight(1f))
    }
}

/**
 * A bubble under a button, its little tail pointing at it, telling what holding the button does. Shown the [atUse]th time
 * the button is used and never again (kept outside the tutorial resets: only a reinstall shows it again). It goes after
 * [millis] or when tapped; taps elsewhere reach the page.
 */
enum class HoldHint(internal val key: String, internal val target: String, internal val text: String, internal val millis: Long, private val atUse: Int) {
    MUSIC("music_hold_hint", "topbar.music", "Hold the note to choose your own music", 3_000, atUse = 2),   // the first time, Android's notification request would cover it
    STORY_VOICE("story_voice_hold_hint", "reader.tts", "Hold this button, then tap two places in the story to hear only the part between them", 6_000, atUse = 1);

    /** The button was used. */
    fun buttonUsed(context: android.content.Context) {
        val prefs = context.getSharedPreferences("app_once", android.content.Context.MODE_PRIVATE)
        if (prefs.getBoolean(key, false)) return
        val uses = prefs.getInt("${key}_uses", 0) + 1
        prefs.edit().putInt("${key}_uses", uses).apply()
        if (uses >= atUse && markSeen(context)) visible = this
    }

    /** Nothing to teach any more (the button was held, or what it opens was found another way); true when it had not been seen yet. */
    fun markSeen(context: android.content.Context): Boolean {
        val prefs = context.getSharedPreferences("app_once", android.content.Context.MODE_PRIVATE)
        if (prefs.getBoolean(key, false)) return false
        prefs.edit().putBoolean(key, true).apply()
        return true
    }

    companion object {
        var visible by mutableStateOf<HoldHint?>(null); private set
        fun hide() { visible = null }
    }
}

/** A rounded bubble whose top edge rises into a small tail at [tailX] (px from its left). */
private class BubbleShape(private val tailX: Float, private val tail: Float, private val radius: Float) : androidx.compose.ui.graphics.Shape {
    override fun createOutline(size: androidx.compose.ui.geometry.Size, layoutDirection: androidx.compose.ui.unit.LayoutDirection, density: androidx.compose.ui.unit.Density): androidx.compose.ui.graphics.Outline {
        val top = tail
        val x = tailX.coerceIn(radius + tail, size.width - radius - tail)
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(radius, top)
            // the two short lines of the tail, rising from the top edge to the tip
            lineTo(x - tail, top); lineTo(x, 0f); lineTo(x + tail, top)
            lineTo(size.width - radius, top)
            quadraticTo(size.width, top, size.width, top + radius)
            lineTo(size.width, size.height - radius)
            quadraticTo(size.width, size.height, size.width - radius, size.height)
            lineTo(radius, size.height)
            quadraticTo(0f, size.height, 0f, size.height - radius)
            lineTo(0f, top + radius)
            quadraticTo(0f, top, radius, top)
            close()
        }
        return androidx.compose.ui.graphics.Outline.Generic(path)
    }
}

@Composable
private fun HoldBubble(hint: HoldHint, origin: Offset) {
    val visible = HoldHint.visible == hint
    LaunchedEffect(visible) { if (visible) { delay(hint.millis); HoldHint.hide() } }
    val icon = Tutorials.targets[hint.target]?.translate(-origin.x, -origin.y)
    AnimatedVisibility(visible && icon != null, enter = fadeIn(), exit = fadeOut()) {
        if (icon == null) return@AnimatedVisibility
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val density = LocalDensity.current
            val widthPx = constraints.maxWidth
            var bubbleWidth by remember { mutableStateOf(0) }
            val margin = with(density) { 8.dp.toPx() }
            val left = (icon.center.x - bubbleWidth / 2f).coerceIn(margin, (widthPx - bubbleWidth - margin).coerceAtLeast(margin))
            val tail = with(density) { 7.dp.toPx() }
            val shape = BubbleShape(icon.center.x - left, tail, with(density) { 12.dp.toPx() })
            Column(
                Modifier.offset { IntOffset(left.toInt(), (icon.bottom + 4.dp.toPx()).toInt()) }
                    .widthIn(max = 260.dp)
                    .onGloballyPositioned { bubbleWidth = it.size.width }
                    .background(Color(0xFF26323A), shape)   // dark: stands out from the top bar, tail included
                    .clickable { HoldHint.hide() }
                    .padding(start = 14.dp, end = 14.dp, top = 7.dp + 9.dp, bottom = 9.dp)
            ) {
                Text(hint.text, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
