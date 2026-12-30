// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.screens.grammar

import androidx.compose.ui.layout.layout
import com.example.michi.ui.tutorial.tutorialTarget
import android.graphics.Paint
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.michi.data.repository.GrammarPoint
import com.example.michi.data.repository.GrammarRepository
import com.example.michi.data.repository.JapaneseReadingAnalyzer
import com.example.michi.data.repository.TypicalExample
import com.example.michi.translate.Text
import com.example.michi.ui.components.SectionTitle
import com.example.michi.ui.components.SubScreenHeader
import com.example.michi.ui.components.srsLevelColor
import com.example.michi.ui.components.wordBoxTextColors
import com.example.michi.ui.theme.AppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val LessonTint = Color(0xFF2F8A83)

/** One lesson in the list, filled with the colour of its level. Tap opens it, hold sets its level. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun GrammarCell(point: GrammarPoint, srs: Int, best: Int, onClick: () -> Unit, onLongClick: () -> Unit) {
    val fill = srsLevelColor(srs)
    val (main, secondary) = wordBoxTextColors(fill)
    val shape = RoundedCornerShape(8.dp)
    Column(
        Modifier.fillMaxWidth().heightIn(min = 68.dp).clip(shape).background(fill, shape)
            .border(1.dp, AppColors.CardBorder, shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(point.shownPattern, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = main)
        Text(point.meaning, fontSize = 12.sp, color = secondary, lineHeight = 16.sp)
        if (best >= 0) Text("$best/5", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = main,
            textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
    }
}

/** Rounded tinted button with an icon: the look of "Hear again" and "Add to review". */
@Composable
internal fun PillButton(
    label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit,
    modifier: Modifier = Modifier, fill: Color = AppColors.ButtonBackground, accent: Color = AppColors.Accent
) {
    val shape = RoundedCornerShape(26.dp)
    Row(
        modifier.height(52.dp).clip(shape).background(fill, shape)
            .border(1.5.dp, accent.copy(alpha = 0.55f), shape)
            .clickable(onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(icon, null, tint = accent, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(8.dp))
        val (main, _) = wordBoxTextColors(fill)
        Text(label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = main, textAlign = TextAlign.Center, lineHeight = 18.sp)
    }
}

@Composable
internal fun HearAgainButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    PillButton("Hear again", Icons.AutoMirrored.Filled.VolumeUp, onClick, modifier)
}

private fun isKanji(c: Char) = c in '\u4E00'..'\u9FFF' || c in '\u3400'..'\u4DBF' || c == '々'
private fun hiragana(c: Char) = if (c.code in 0x30A1..0x30F6) (c.code - 0x60).toChar() else c

/** Readings for the kanji of [text]; the kana around them (okurigana) is left without reading. */
private fun rubies(text: String): List<Ruby> = JapaneseReadingAnalyzer.tokenize(text).mapNotNull { token ->
    val reading = token.reading ?: return@mapNotNull null
    val surface = token.surface
    if (surface.none(::isKanji)) return@mapNotNull null
    var head = 0
    while (head < surface.length && head < reading.length && !isKanji(surface[head]) && hiragana(surface[head]) == reading[head]) head++
    var tail = 0
    while (tail < surface.length - head && tail < reading.length - head && !isKanji(surface[surface.length - 1 - tail]) &&
        hiragana(surface[surface.length - 1 - tail]) == reading[reading.length - 1 - tail]) tail++
    val core = reading.substring(head, reading.length - tail)
    if (core.isEmpty()) null else Ruby(token.start + head, token.end - tail, core)
}

/**
 * Text of a lesson with optional furigana. The readings are drawn over the text as it is actually
 * displayed (also after translation of the interface), in the extra line height made for them.
 */
@Composable
internal fun LessonText(
    text: AnnotatedString,
    furigana: Boolean,
    fontSize: Float,
    color: Color = AppColors.TextPrimary,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight? = null,
    reading: String? = null,   // checked kana of the whole text; the analyser is used without it
    textAlign: androidx.compose.ui.text.style.TextAlign? = null
) {
    // The app's Text does this too, but the text is drawn here with Material's own (see below).
    @Suppress("NAME_SHADOWING") val text = remember(text) { com.example.michi.translate.joinedBlanks(text) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val shown = layout?.layoutInput?.text?.text.orEmpty()
    val readings by produceState(emptyList<Ruby>() to "", shown, furigana, reading, text.text) {
        value = withContext(Dispatchers.Default) {
            (if (furigana) reading?.takeIf { shown == text.text }?.let { alignRubies(shown, it) } ?: rubies(shown) else emptyList()) to shown
        }
    }
    val density = LocalDensity.current
    val rubyColor = Color(0xFF367E9C).toArgb()
    val lineHeight = (fontSize * 1.45f).sp   // the same with or without furigana: readings fit in the line gap
    // Material Text: the string was already translated by the caller; the app's Text would translate it again.
    androidx.compose.material3.Text(
        text = text,
        modifier = modifier.drawWithContent {
            drawContent()
            val result = layout ?: return@drawWithContent
            val (list, forText) = readings
            if (!furigana || forText != result.layoutInput.text.text) return@drawWithContent
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = with(density) { (fontSize * 0.36f).sp.toPx() }
                this.color = rubyColor
                typeface = com.example.michi.ui.theme.JapaneseFont.typeface()
                this.textAlign = Paint.Align.CENTER
            }
            val rise = with(density) { (fontSize * 0.93f).sp.toPx() }
            drawIntoCanvas { canvas ->
                list.forEach { ruby ->
                    if (ruby.end > forText.length) return@forEach
                    val line = result.getLineForOffset(ruby.start)
                    val boxes = (ruby.start until ruby.end).filter { result.getLineForOffset(it) == line }.map(result::getBoundingBox)
                    if (boxes.isEmpty()) return@forEach
                    val half = paint.measureText(ruby.reading) / 2f
                    val center = (boxes.minOf { it.left } + boxes.maxOf { it.right }) / 2f
                    val x = center.coerceIn(half, maxOf(half, size.width - half))
                    canvas.nativeCanvas.drawText(ruby.reading, x, result.getLineBaseline(line) - rise, paint)
                }
            }
        },
        color = color,
        fontSize = fontSize.sp,
        fontWeight = fontWeight,
        onTextLayout = { layout = it },
        overflow = androidx.compose.ui.text.style.TextOverflow.Visible,   // readings over the first line may reach above the box
        style = LocalTextStyle.current.copy(
            lineHeight = lineHeight,
            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Bottom, LineHeightStyle.Trim.None)
        ).let { if (textAlign != null) it.copy(textAlign = textAlign) else it }
    )
}

@Composable
internal fun LessonText(
    text: String, furigana: Boolean, fontSize: Float, color: Color = AppColors.TextPrimary,
    modifier: Modifier = Modifier, fontWeight: FontWeight? = null, reading: String? = null,
    translate: Boolean = true, textAlign: androidx.compose.ui.text.style.TextAlign? = null
) {
    // Plain strings go through the interface translation first (not titles/patterns: translate = false).
    val shown = if (translate && com.example.michi.translate.TranslationService.isTranslating) com.example.michi.translate.translated(text) else text
    LessonText(AnnotatedString(shown), furigana, fontSize, color, modifier, fontWeight, reading, textAlign)
}

/** [text] with the first occurrence of [part] in bold (and tinted). */
private fun marked(text: String, part: String, ignoreCase: Boolean = false) = buildAnnotatedString {
    val start = if (part.isEmpty()) -1 else text.indexOf(part, ignoreCase = ignoreCase)
    if (start < 0) { append(text); return@buildAnnotatedString }
    append(text.substring(0, start))
    withStyle(SpanStyle(color = AppColors.StudiedPart, fontWeight = FontWeight.Bold)) { append(text.substring(start, start + part.length)) }
    append(text.substring(start + part.length))
}

/** Title of a group of sentences: clearly nearer to them (each keeps some room above it for its readings) than to what is above. */
@Composable
private fun SentencesTitle(text: String) = Text(text.uppercase(), Modifier.padding(start = 4.dp, top = 18.dp),
    color = AppColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)

@Composable
private fun Divider() = Box(Modifier.fillMaxWidth().height(1.dp).background(AppColors.CardBorder))

@Composable
private fun SentenceRow(ja: AnnotatedString, en: String, note: String, furigana: Boolean, target: String = "", speak: (String) -> Unit, english: @Composable () -> Unit = { Text(en, fontSize = 14.sp, color = AppColors.TextSecondary) }) {
    val onPlay = { speak(ja.text) }
    AnalysedSentence(ja.text, en, target, furigana, Modifier.trimTop(if (furigana) 0.dp else 8.dp).padding(bottom = 6.dp), speak, plain = { Row(Modifier.fillMaxWidth().clickable(onClick = onPlay).padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            LessonText(ja, furigana, 17f)
            english()
            if (note.isNotBlank()) LessonText(note, furigana, 13f, LessonTint)
        }
        Icon(Icons.AutoMirrored.Filled.VolumeUp, com.example.michi.translate.UiText.of("Play"), tint = AppColors.TextSecondary,
            modifier = Modifier.padding(start = 8.dp).size(22.dp))
    } }) {
        Column(Modifier.padding(start = 44.dp)) {
            english()
            if (note.isNotBlank()) LessonText(note, furigana, 13f, LessonTint)
        }
    }
}

/** Same button as in the stories: shows readings over the kanji. */
@Composable
internal fun FuriganaButton(on: Boolean, onToggle: () -> Unit) {
    Text(
        text = if (on) "あ 文" else "あ", fontSize = 19.sp,
        color = if (on) AppColors.HighlightText else AppColors.TextPrimary,
        modifier = Modifier.padding(end = 10.dp)
            .background(if (on) AppColors.Highlight else Color.Transparent, RoundedCornerShape(6.dp))
            .clickable(onClick = onToggle)
            .padding(horizontal = 10.dp, vertical = 7.dp)
    )
}

/** Takes [amount] off the empty room at the top of the element. */
private fun Modifier.trimTop(amount: androidx.compose.ui.unit.Dp): Modifier = this.then(Modifier.layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val cut = amount.roundToPx().coerceAtMost(placeable.height)
    layout(placeable.width, placeable.height - cut) { placeable.place(0, -cut) }
})

/** The lesson itself: one full-width page, no nested boxes. */
@Composable
internal fun GrammarLessonPage(
    point: GrammarPoint,
    repository: GrammarRepository,
    scrollState: ScrollState,
    speak: (String) -> Unit,
    onBack: () -> Unit,
    onPractice: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("michi_grammar", android.content.Context.MODE_PRIVATE) }
    var furigana by remember { mutableStateOf(prefs.getBoolean("lesson_furigana", false)) }
    var listVersion by remember { mutableIntStateOf(0) }
    val srs = remember(listVersion, point.id) { repository.srs(point.id) }
    val typical = point.typicalExample
        ?: point.examples.firstOrNull()?.let { TypicalExample(it.ja, it.en, it.target, "") }

    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        SubScreenHeader(point.level.name + " grammar", onBack) {
            Box(Modifier.tutorialTarget("lesson.furigana")) { FuriganaButton(furigana) { furigana = !furigana; prefs.edit().putBoolean("lesson_furigana", furigana).apply() } }
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().background(AppColors.CardBackground)
                .verticalScroll(scrollState).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column {
                LessonText(point.shownPattern, furigana, 24f, fontWeight = FontWeight.Bold, translate = false)
                LessonText(point.meaning, furigana, 17f, LessonTint, fontWeight = FontWeight.Medium)
                if (srs > 0) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                        Box(Modifier.size(14.dp).background(srsLevelColor(srs), CircleShape))
                        Spacer(Modifier.width(6.dp))
                        Text(if (srs >= GrammarRepository.MAX_SRS) "Mastered" else "SRS $srs",
                            fontSize = 13.sp, color = AppColors.TextSecondary)
                    }
                }
                LessonText(point.summary, furigana, 15f)
                if (typical != null) {
                    val shape = RoundedCornerShape(8.dp)
                    Box(Modifier.padding(top = 8.dp).fillMaxWidth().background(AppColors.Surface2, shape).padding(horizontal = 10.dp)) {
                        Box(Modifier.tutorialTarget("lesson.example")) { SentenceTypical(typical, furigana, speak) }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                // Same shape as "Add to review", filled: the main thing to do here.
                if (point.examples.isNotEmpty()) PillButton("Practice", Icons.Default.PlayArrow, onPractice, Modifier.weight(1f),
                    fill = AppColors.Header, accent = Color.White)
                val inList = srs in 1 until GrammarRepository.MAX_SRS
                val mastered = srs >= GrammarRepository.MAX_SRS
                com.example.michi.ui.tutorial.TutorialPlace("grammar.lesson")
                PillButton(
                    label = when { mastered -> "Study again"; inList -> "In review"; else -> "Add to review" },
                    icon = if (inList) Icons.Default.Check else Icons.Default.Add,
                    onClick = {
                        when {
                            mastered -> { repository.removeFromList(point.id); repository.addToList(point.id) }
                            inList -> repository.removeFromList(point.id)
                            else -> repository.addToList(point.id)
                        }
                        listVersion++
                    },
                    modifier = Modifier.weight(1f).tutorialTarget("lesson.add"),
                    fill = if (inList) AppColors.LearnCram else AppColors.ButtonBackground,
                    accent = if (inList) AppColors.LearnAccent else AppColors.Accent
                )
            }
            Divider()
            Column {
                SectionTitle("Explanation")
                point.explanation.split("\n\n").filter { it.isNotBlank() }.forEachIndexed { i, paragraph ->
                    if (i > 0) Spacer(Modifier.height(8.dp))
                    LessonText(paragraph.trim(), furigana, 15f)
                }
                if (point.notes.isNotEmpty()) Spacer(Modifier.height(6.dp))
                point.notes.forEach { note ->
                    Row(Modifier.padding(top = 4.dp)) {
                        Text("•  ", color = LessonTint, fontWeight = FontWeight.Bold)
                        LessonText(note, furigana, 14f, AppColors.TextSecondary, Modifier.weight(1f))
                    }
                }
            }
            if (point.examples.isNotEmpty()) Column {
                SentencesTitle("Examples")
                point.examples.forEachIndexed { i, example ->
                    if (i > 0) Divider()
                    SentenceRow(marked(example.ja, example.target), example.en, "", furigana, example.target, speak, english = { GrammarEnglish(example, 14f) })
                }
            }
            if (point.particularCases.isNotEmpty()) Column {
                SentencesTitle("Particular cases")
                point.particularCases.forEachIndexed { i, case ->
                    if (i > 0) Divider()
                    SentenceRow(AnnotatedString(case.ja), case.en, case.note, furigana, speak = speak)
                }
            }
            com.example.michi.ui.tutorial.SentencePage(point.id)
            com.example.michi.ui.components.BoxRoom()
        }
    }
}

@Composable
private fun SentenceTypical(typical: TypicalExample, furigana: Boolean, speak: (String) -> Unit) {
    val english = @Composable { MarkedEnglish(typical.ja, typical.boldJa, typical.en, 14f) { listOf(typical.boldEn).filter { it.isNotBlank() } } }
    AnalysedSentence(typical.ja, typical.en, typical.boldJa, furigana, Modifier.padding(bottom = 6.dp), speak, plain = { Row(Modifier.fillMaxWidth().clickable { speak(typical.ja) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            LessonText(marked(typical.ja, typical.boldJa), furigana, 19f)
            english()
        }
        Icon(Icons.AutoMirrored.Filled.VolumeUp, com.example.michi.translate.UiText.of("Play"), tint = LessonTint, modifier = Modifier.padding(start = 8.dp).size(22.dp))
    } }) { Box(Modifier.padding(start = 44.dp)) { english() } }
}
