// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.screens.review

import androidx.compose.runtime.LaunchedEffect
import com.example.michi.ui.tutorial.tutorialTarget
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.PlaylistAddCheck
import kotlinx.coroutines.launch
import android.graphics.Paint
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import com.example.michi.translate.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.michi.data.repository.JapaneseReadingAnalyzer
import com.example.michi.data.repository.ReadingSentence
import com.example.michi.data.repository.StoryAnnotation
import com.example.michi.data.repository.WordRepository
import com.example.michi.ui.screens.read.resolveStoryAnnotationRanges
import com.example.michi.ui.theme.AppColors

@Composable
fun ReviewSentenceAnalysisScreen(
    sentence: ReadingSentence,
    subtitle: String,
    wordRepository: WordRepository,
    onBack: () -> Unit,
    isStory: Boolean = false
) {
    BackHandler(onBack = onBack)
    val tipContext = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) { com.example.michi.ui.tutorial.SentenceTip.held(tipContext) }
    val analysis = sentence.advancedAnalysis
    var showFurigana by remember(sentence.id) { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(AppColors.Paper)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("‹", fontSize = 32.sp, color = AppColors.TextPrimary,
                modifier = Modifier.clickable(onClick = onBack).padding(end = 12.dp))
            Column(Modifier.weight(1f)) {
                Text("Sentence analysis", fontSize = 19.sp, fontWeight = FontWeight.SemiBold, color = AppColors.TextPrimary)
                Text(subtitle, fontSize = 13.sp, color = AppColors.TextSecondary, maxLines = 1)
            }
            val english = analysis?.translation ?: sentence.translationEn
            if (!english.isNullOrBlank()) AddToWritingButton(
                (analysis?.originalSentence?.takeIf { it.isNotBlank() } ?: sentence.text).filterNot { it == '\r' || it == '\n' },
                english, wordRepository
            )
            Text("あ", fontSize = 17.sp, fontWeight = FontWeight.Bold,
                color = if (showFurigana) AppColors.HighlightText else AppColors.TextSecondary,
                modifier = Modifier.clickable { showFurigana = !showFurigana }.padding(8.dp))
        }
        androidx.compose.material3.Divider(color = AppColors.CardBorder)
        SelectionContainer {
        LazyColumn(
            Modifier.fillMaxSize().navigationBarsPadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 48.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            item {
                SectionTitle("Original sentence")
                Spacer(Modifier.height(10.dp))
                val originalText = (analysis?.originalSentence?.takeIf { it.isNotBlank() } ?: sentence.text)
                    .filterNot { it == '\r' || it == '\n' }
                Box(Modifier.fillMaxWidth()) {
                    InteractiveJapaneseSentence(
                        text = originalText,
                        annotations = sentence.annotations,
                        showFurigana = showFurigana,
                        selectedAnnotationIndex = null,
                        onAnnotationClick = {},
                        wordRepository = wordRepository
                    )
                }
                val translation = analysis?.translation ?: sentence.translationEn
                if (!translation.isNullOrBlank()) Text(translation, Modifier.padding(top = 2.dp), fontSize = 16.sp, lineHeight = 22.sp, color = AppColors.TextSecondary)
            }
            item {
                SectionTitle("Sentence decomposition")
                Spacer(Modifier.height(10.dp))
                val chunks = analysis?.decomposition.orEmpty()
                if (chunks.isEmpty()) {
                    Text("No detailed decomposition is available for this sentence. Add the sentence pipeline output file sentence_examples.jsonl to the app assets to display its analysis.", fontSize = 14.sp, color = AppColors.TextSecondary)
                } else Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    chunks.forEachIndexed { index, chunk ->
                        Surface(color = AppColors.Surface2, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                FuriganaText(
                                    text = chunk.text ?: "Part ${index + 1}",
                                    showFurigana = showFurigana,
                                    fontSize = 18.sp,
                                    lineHeight = 25.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                chunk.reading?.takeIf { it.isNotBlank() }?.let { FuriganaDetailLine("Reading", it, showFurigana) }
                                chunk.meaning?.let { FuriganaDetailLine(null, it, showFurigana) }
                                chunk.baseForm?.let { FuriganaDetailLine("Base form", it, showFurigana) }
                                chunk.conjugation?.let { FuriganaDetailLine("Conjugation", it, showFurigana) }
                                chunk.grammar?.let { FuriganaDetailLine("Grammar", it, showFurigana) }
                                chunk.contribution?.let { FuriganaDetailLine("Contribution", it, showFurigana) }
                            }
                        }
                    }
                }
            }
            if (!analysis?.conjugationDetails.isNullOrEmpty()) item {
                SectionTitle("Conjugation steps")
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    analysis!!.conjugationDetails.forEach { detail ->
                        Surface(color = AppColors.Surface2, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                FuriganaText(
                                    text = "${detail.surfaceForm.orEmpty()} ← ${detail.baseWord.orEmpty()}",
                                    showFurigana = showFurigana,
                                    fontSize = 17.sp,
                                    lineHeight = 24.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                detail.steps.forEachIndexed { i, step ->
                                    // Keep story conjugation steps in the same learner-facing
                                    // form — direct English translation format used by cram/review.
                                    val meaning = com.example.michi.translate.ConjugationText.step(detail.baseWord, detail.steps.firstOrNull()?.meaning, step.form.orEmpty(), step.meaning.orEmpty(), i == 0)
                                    FuriganaText(
                                        // Marked as already translated: it must not go through the translator again as a whole.
                                        text = com.example.michi.translate.TranslationService.markOutput("${step.form.orEmpty()} — $meaning"),
                                        showFurigana = showFurigana,
                                        fontSize = 14.sp,
                                        lineHeight = 20.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun InteractiveJapaneseSentence(
    text: String,
    annotations: List<StoryAnnotation>,
    showFurigana: Boolean,
    selectedAnnotationIndex: Int?,
    onAnnotationClick: (Int?) -> Unit,
    wordRepository: WordRepository
) {
    val density = LocalDensity.current
    val topPadding = 0.dp
    val fontSize = 24.sp
    val lineHeight = 38.sp
    val tokens = remember(text) { JapaneseReadingAnalyzer.tokenize(text) }
    val resolvedRanges = remember(text, annotations) { resolveStoryAnnotationRanges(text, annotations) }
    var textLayout by remember(text) { mutableStateOf<TextLayoutResult?>(null) }
    var textOriginInRoot by remember(text) { mutableStateOf(Offset.Zero) }
    var furiganaCanvasOriginInRoot by remember(text) { mutableStateOf(Offset.Zero) }

    val annotatedText = remember(text, annotations, resolvedRanges, selectedAnnotationIndex) {
        buildAnnotatedString {
            val ordered = annotations.withIndex()
                .mapNotNull { (index, annotation) -> resolvedRanges[index]?.let { Triple(index, annotation, it) } }
                .sortedBy { it.third.first }
            var cursor = 0
            ordered.forEach { (index, _, range) ->
                val (start, end) = range
                if (start < cursor || end > text.length || end <= start) return@forEach
                append(text.substring(cursor, start))
                val style = if (index == selectedAnnotationIndex) {
                    SpanStyle(color = AppColors.HighlightText, background = AppColors.Highlight)
                } else SpanStyle()
                withStyle(style) { append(text.substring(start, end)) }
                cursor = end
            }
            append(text.substring(cursor))
        }
    }

    Box(Modifier.fillMaxWidth()) {
        Text(
            text = annotatedText,
            modifier = Modifier.fillMaxWidth()
                .padding(top = topPadding)
                .onGloballyPositioned { textOriginInRoot = it.positionInRoot() },
            fontSize = fontSize,
            lineHeight = lineHeight,
            color = AppColors.Ink,
            onTextLayout = { textLayout = it }
        )
        if (showFurigana && tokens.isNotEmpty()) {
            Canvas(
                Modifier.matchParentSize()
                    .onGloballyPositioned { furiganaCanvasOriginInRoot = it.positionInRoot() }
            ) {
                val layout = textLayout ?: return@Canvas
                drawIntoCanvas { canvas ->
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        textSize = with(density) { (24f * 10f / 23f).sp.toPx() }
                        color = android.graphics.Color.rgb(54, 126, 156)
                        typeface = com.example.michi.ui.theme.JapaneseFont.typeface()
                        textAlign = Paint.Align.LEFT
                    }
                    val mainTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        textSize = with(density) { fontSize.toPx() }
                        typeface = com.example.michi.ui.theme.JapaneseFont.typeface()
                    }
                    val mainFontMetrics = mainTextPaint.fontMetrics
                    val mainFontHeight = mainFontMetrics.descent - mainFontMetrics.ascent
                    val textOriginX = textOriginInRoot.x - furiganaCanvasOriginInRoot.x
                    val textOriginY = textOriginInRoot.y - furiganaCanvasOriginInRoot.y
                    tokens.forEach { token ->
                        val reading = token.reading?.takeIf { it.isNotBlank() } ?: return@forEach
                        if (token.surface.none { it in '\u4E00'..'\u9FFF' || it in '\u3400'..'\u4DBF' }) return@forEach
                        if (token.start < 0 || token.end <= token.start || token.end > text.length) return@forEach
                        val offsets = (token.start until token.end).toList()
                        val kanjiOffsets = offsets.filter { offset ->
                            text.getOrNull(offset)?.let { it in '\u4E00'..'\u9FFF' || it in '\u3400'..'\u4DBF' } == true
                        }
                        if (kanjiOffsets.isEmpty()) return@forEach
                        val lineNumber = kanjiOffsets.groupBy(layout::getLineForOffset).maxByOrNull { it.value.size }?.key ?: return@forEach
                        val lineOffsets = offsets.filter { layout.getLineForOffset(it) == lineNumber }
                        if (lineOffsets.isEmpty()) return@forEach
                        val boxes = lineOffsets.map(layout::getBoundingBox)
                        val left = boxes.minOf { it.left }
                        val right = boxes.maxOf { it.right }
                        // Keep the same ruby baseline correction on every visual line.
                        val readingDownshiftPx = with(density) { 2.dp.toPx() }
                        val lineTop = layout.getLineTop(lineNumber)
                        val lineBottom = layout.getLineBottom(lineNumber)
                        val glyphTop = lineTop + ((lineBottom - lineTop) - mainFontHeight) / 2f
                        val readingWidth = paint.measureText(reading)
                        val x = textOriginX + (left + right) / 2f - readingWidth / 2f
                        // textOriginInRoot is measured after the Text's top padding modifier,
                        // so adding topPadding again would shift every reading downward.
                        val baseline = textOriginY + glyphTop + readingDownshiftPx - paint.fontMetrics.descent
                        canvas.nativeCanvas.drawText(reading, x, baseline, paint)
                    }
                }
            }
        }
    }
}


/** Puts the sentence in the "Added" set of the writing practice, or takes it out again. */
@Composable
private fun AddToWritingButton(japanese: String, english: String, wordRepository: WordRepository) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val practice = remember { com.example.michi.data.repository.SentencePracticeRepository(context.applicationContext) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var kept by remember(japanese) { mutableStateOf(practice.has(japanese)) }
    fun say(text: String) = android.widget.Toast.makeText(context, com.example.michi.translate.UiText.of(text), android.widget.Toast.LENGTH_SHORT).show()
    com.example.michi.ui.tutorial.TutorialPlace("analysis")
    androidx.compose.material3.IconButton(modifier = Modifier.tutorialTarget("analysis.add"), onClick = {
        if (!practice.has(japanese)) scope.launch {
            val vocab = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { wordRepository.sentenceVocabulary("", japanese) }
            practice.add(japanese, english, vocab)
            kept = true
            say("Added to writing practice")
        } else {
            // Out of wherever it is, the added ones and "My list".
            practice.removeFromAdded(japanese)
            practice.removeFromMyList(japanese)
            kept = false
            say("Removed from writing practice")
        }
    }) {
        androidx.compose.material3.Icon(
            if (kept) androidx.compose.material.icons.Icons.Default.PlaylistAddCheck else androidx.compose.material.icons.Icons.Default.PlaylistAdd,
            com.example.michi.translate.UiText.of("Add to writing practice"),
            tint = if (kept) AppColors.Header else AppColors.TextSecondary
        )
    }
}

@Composable
private fun FuriganaDetailLine(label: String?, value: String, showFurigana: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (label != null) Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = AppColors.TextSecondary)
        FuriganaText(value, showFurigana, 14.sp, 20.sp, color = AppColors.TextPrimary)
    }
}

@Composable
private fun FuriganaText(
    text: String,
    showFurigana: Boolean,
    fontSize: androidx.compose.ui.unit.TextUnit,
    lineHeight: androidx.compose.ui.unit.TextUnit,
    fontWeight: FontWeight = FontWeight.Normal,
    color: Color = AppColors.TextPrimary
) {
    val density = LocalDensity.current
    val tokens = remember(text, showFurigana) {
        if (showFurigana) JapaneseReadingAnalyzer.tokenize(text) else emptyList()
    }
    var layout by remember(text, fontSize, lineHeight) { mutableStateOf<TextLayoutResult?>(null) }
    Box(Modifier.fillMaxWidth()) {
        Text(
            text = text,
            fontSize = fontSize,
            lineHeight = lineHeight,
            fontWeight = fontWeight,
            color = color,
            onTextLayout = { layout = it }
        )
        if (showFurigana && tokens.isNotEmpty()) {
            Canvas(Modifier.matchParentSize()) {
                val result = layout ?: return@Canvas
                drawIntoCanvas { canvas ->
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        textSize = with(density) { (fontSize.value * 10f / 23f).sp.toPx() }
                        this.color = android.graphics.Color.rgb(54, 126, 156)
                        typeface = com.example.michi.ui.theme.JapaneseFont.typeface()
                        textAlign = Paint.Align.CENTER
                    }
                    tokens.forEach { token ->
                        val reading = token.reading?.takeIf { it.isNotBlank() } ?: return@forEach
                        if (token.surface.none { it in '\u4E00'..'\u9FFF' || it in '\u3400'..'\u4DBF' }) return@forEach
                        if (token.start < 0 || token.end <= token.start || token.end > text.length) return@forEach
                        val kanjiOffsets = (token.start until token.end).filter { offset ->
                            text.getOrNull(offset)?.let { it in '\u4E00'..'\u9FFF' || it in '\u3400'..'\u4DBF' } == true
                        }
                        if (kanjiOffsets.isEmpty()) return@forEach
                        val line = kanjiOffsets.groupBy(result::getLineForOffset).maxByOrNull { it.value.size }?.key ?: return@forEach
                        val boxes = (token.start until token.end)
                            .filter { result.getLineForOffset(it) == line }
                            .map(result::getBoundingBox)
                        if (boxes.isEmpty()) return@forEach
                        val x = (boxes.minOf { it.left } + boxes.maxOf { it.right }) / 2f
                        val baseline = result.getLineTop(line) + with(density) { 2.dp.toPx() } - paint.fontMetrics.descent
                        canvas.nativeCanvas.drawText(reading, x, baseline, paint)
                    }
                }
            }
        }
    }
}

@Composable private fun SectionTitle(value: String) {
    Text(value, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = AppColors.TextPrimary)
}
