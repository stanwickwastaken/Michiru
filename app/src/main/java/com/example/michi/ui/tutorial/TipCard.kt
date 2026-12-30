// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.tutorial

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.michi.translate.Text
import com.example.michi.ui.components.PrimaryButton
import com.example.michi.ui.theme.AppColors
import com.example.michi.ui.theme.JapaneseFont
import kotlinx.coroutines.delay

/**
 * A tip told once: a small picture of what it is about, on the colour of the menu it belongs to, a title that says it all, one line
 * more, and a button. Only the button closes it, and only after a second: a tip can open in the middle of quick taps.
 */
@Composable
internal fun TipCard(title: String, body: String, tint: Color, onClose: () -> Unit, picture: @Composable () -> Unit) =
    TipCard(title, body, tint, picture) { closable ->
        PrimaryButton("Got it", onClose, enabled = closable)
    }

/** The same card with [buttons] of its own. */
@Composable
internal fun TipCard(title: String, body: String, tint: Color, picture: @Composable () -> Unit, buttons: @Composable (closable: Boolean) -> Unit) {
    var closable by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(1_000); closable = true }
    Dialog(onDismissRequest = { }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.padding(horizontal = 28.dp).widthIn(max = 380.dp).fillMaxWidth(),
            shape = RoundedCornerShape(24.dp), color = AppColors.CardBackground, shadowElevation = 12.dp
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.fillMaxWidth().height(148.dp).background(tint.copy(alpha = if (com.example.michi.ui.theme.ThemeState.isDark) 0.26f else 0.15f)),
                    contentAlignment = Alignment.Center
                ) { picture() }
                Text(title, fontSize = 21.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold, color = AppColors.TextPrimary,
                    textAlign = TextAlign.Center, modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 20.dp))
                Text(body, fontSize = 16.sp, lineHeight = 23.sp, color = AppColors.TextSecondary,
                    textAlign = TextAlign.Center, modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp))
                Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) { buttons(closable) }
            }
        }
    }
}

/** A finger held down: a dot, with rings that spread from it. */
@Composable
private fun HeldFinger(color: Color, modifier: Modifier = Modifier) {
    val wave by rememberInfiniteTransition(label = "hold").animateFloat(0f, 1f,
        infiniteRepeatable(tween(1_500, easing = LinearEasing), RepeatMode.Restart), label = "wave")
    Canvas(modifier.size(56.dp)) {
        val full = size.minDimension / 2f
        for (k in 0..1) {
            val at = (wave + k * 0.5f) % 1f
            drawCircle(color.copy(alpha = (1f - at) * 0.7f), radius = full * (0.28f + 0.72f * at), style = Stroke(2.5.dp.toPx()))
        }
        drawCircle(color.copy(alpha = 0.9f), radius = full * 0.26f)
    }
}

@Composable
private fun Japanese(text: String, size: Int, color: Color, weight: FontWeight = FontWeight.Medium) =
    androidx.compose.material3.Text(text, fontSize = size.sp, color = color, fontWeight = weight, fontFamily = JapaneseFont.family, maxLines = 1)

private val PaperShape = RoundedCornerShape(12.dp)

@Composable
internal fun ReviewLimitTipCard(onClose: () -> Unit) {
    // A help, not a wall: the calm green and a tick, no lock and no red.
    val tint = AppColors.TileSolid(2)
    TipCard("Your reviews won't pile up", "Michiru pauses at 50, so you never have too many at once. Do a few and the next ones come in. You can change this number in Settings, under Reviews.", tint, onClose) {
        // The menu's own Review button.
        Row(
            Modifier.background(AppColors.CardBackground, RoundedCornerShape(16.dp)).border(1.dp, AppColors.CardBorder, RoundedCornerShape(16.dp)).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(Modifier.size(50.dp).background(AppColors.TileSolid(0), PaperShape), contentAlignment = Alignment.Center) { Japanese("復", 26, Color.White) }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    androidx.compose.material3.Text("50", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = AppColors.TextPrimary)
                    Icon(Icons.Default.CheckCircle, null, tint = tint, modifier = Modifier.size(20.dp))
                }
                Box(Modifier.width(120.dp).height(8.dp).background(tint, RoundedCornerShape(4.dp)))
            }
        }
    }
}

@Composable
internal fun SentenceTipCard(onClose: () -> Unit) {
    val tint = AppColors.TileSolid(3)
    TipCard("Hold a sentence", "You will see it part by part, with the meaning of each part and the steps of its conjugations.", tint, onClose) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Box(Modifier.background(AppColors.CardBackground, PaperShape).border(1.dp, AppColors.CardBorder, PaperShape).padding(horizontal = 18.dp, vertical = 11.dp)) {
                    Japanese("雨が降っても行きます。", 19, AppColors.TextPrimary)
                }
                HeldFinger(tint, Modifier.align(Alignment.CenterEnd).offset(x = 16.dp, y = 12.dp))
            }
            // What the analysis makes of it.
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("雨が", "降っても", "行きます").forEach {
                    Box(Modifier.background(tint, RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 5.dp)) { Japanese(it, 14, Color.White) }
                }
            }
        }
    }
}

@Composable
internal fun RemoveWordsTipCard(onClose: () -> Unit) {
    val tint = AppColors.TileSolid(2)
    TipCard("Added too many words?", "In Vocab, hold a level (N5–N1) to remove all its words you have not reviewed yet.", tint, onClose) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(26.dp)) {
            // A level box of the Vocab page.
            Box {
                Column(
                    Modifier.width(128.dp).background(AppColors.CardBackground, RoundedCornerShape(14.dp)).border(1.dp, AppColors.CardBorder, RoundedCornerShape(14.dp)).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    androidx.compose.material3.Text("N5", fontSize = 24.sp, fontWeight = FontWeight.SemiBold, color = AppColors.TextPrimary)
                    Box(Modifier.fillMaxWidth().height(6.dp).background(AppColors.ProgressBackground, RoundedCornerShape(3.dp))) {
                        Box(Modifier.fillMaxWidth(0.6f).height(6.dp).background(AppColors.Accent, RoundedCornerShape(3.dp)))
                    }
                }
                HeldFinger(tint, Modifier.align(Alignment.BottomEnd).offset(x = 14.dp, y = 14.dp))
            }
            Box(Modifier.size(54.dp).background(tint, RoundedCornerShape(27.dp)), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.DeleteSweep, null, tint = Color.White, modifier = Modifier.size(28.dp))
            }
        }
    }
}

/** At the start after the app closed by an error: offers to send the report through the feedback page. */
@Composable
internal fun CrashCard() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val tint = AppColors.TileSolid(4)
    TipCard("Michiru closed unexpectedly", "Sorry about that! You can send the crash report to help fix it.", tint, picture = {
        Box(Modifier.size(76.dp).background(tint, RoundedCornerShape(38.dp)), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.BugReport, null, tint = Color.White, modifier = Modifier.size(42.dp))
        }
    }) { closable ->
        PrimaryButton("Report", com.example.michi.data.repository.CrashReport::report, enabled = closable)
        androidx.compose.material3.TextButton(onClick = { com.example.michi.data.repository.CrashReport.dismiss(context) }, enabled = closable) {
            Text("Not now", fontSize = 16.sp, color = AppColors.TextSecondary)
        }
    }
}
