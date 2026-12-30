// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.translate

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text as MaterialText
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private val englishWord = Regex("[A-Za-z]{2,}")
private val acronym = Regex("[A-Z]{1,4}")
private val levelLabel = Regex("\\bN[1-5]\\b")

/** True for text that should stay as it is: Japanese, numbers, symbols, or already translated. */
private fun keepAsIs(text: String): Boolean {
    if (text.length < 2 || text.length > 5000) return true
    val letters = text.count { it.isLetter() }
    if (letters == 0) return true
    // Pure Japanese stays; any English words in mixed text are translated and the Japanese kept (translateMixed).
    if (!englishWord.containsMatchIn(text)) return true   // also formulas like "X + を"
    if ("(also: " in text) return true
    // Acronyms and level labels (SP, N5…N1) are names, not words.
    if (text.trim().matches(acronym) || text.replace(levelLabel, "").none { it.isLetter() }) return true
    return TranslationService.isOutput(text)
}

/**
 * Drop-in replacement for material3 `Text`: every English label of the interface passes through here, so the
 * whole interface follows the chosen meaning language. Japanese text is never touched.
 */
@Composable
fun Text(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    onTextLayout: (TextLayoutResult) -> Unit = {},
    style: TextStyle = LocalTextStyle.current
) {
    val translatable = !keepAsIs(text)
    if (translatable && !TranslationService.isTranslating) TranslationService.noteSeen(text)
    val shown = if (TranslationService.isTranslating && translatable) translated(text) else text
    // Interface text keeps the width of its English original: a longer translation is squeezed horizontally
    // (same height, same place) and never widened when it is shorter.
    val measurer = rememberTextMeasurer(64)
    var effModifier = modifier
    var effSoftWrap = softWrap
    var effMaxLines = maxLines
    val mode = LocalSqueeze.current
    if (mode != 0 && shown != text && '\n' !in text && text.length <= 120 && (maxLines == Int.MAX_VALUE || maxLines == 1)) {
        if (mode == 1) {
            // Only when the translation really overflows its space: it is shrunk to fit, otherwise left alone.
            effModifier = modifier.squeezeTo(Int.MAX_VALUE, textAlign)
            effSoftWrap = false
            effMaxLines = 1
        } else {
            val resolved = style.merge(TextStyle(
                fontSize = fontSize, fontStyle = fontStyle, fontWeight = fontWeight, fontFamily = fontFamily,
                letterSpacing = letterSpacing, textDecoration = textDecoration, lineHeight = lineHeight
            ))
            val widths = remember(text, shown, resolved) {
                measurer.measure(AnnotatedString(text), resolved, softWrap = false, maxLines = 1).size.width to
                    measurer.measure(AnnotatedString(shown), resolved, softWrap = false, maxLines = 1).size.width
            }
            if (widths.second > widths.first) {
                effModifier = modifier.squeezeTo(widths.first, textAlign)
                effSoftWrap = false
                effMaxLines = 1
            }
        }
    }
    MaterialText(text = joinedBlanks(shown), modifier = effModifier, color = color, fontSize = fontSize, fontStyle = fontStyle,
        fontWeight = fontWeight, fontFamily = fontFamily, letterSpacing = letterSpacing, textDecoration = textDecoration,
        textAlign = textAlign, lineHeight = lineHeight, overflow = if (effSoftWrap == softWrap) overflow else TextOverflow.Clip, softWrap = effSoftWrap, maxLines = effMaxLines,
        minLines = minLines, onTextLayout = onTextLayout, style = style)
}

private val blank = Regex("_{2,}")

/**
 * A blank ("not as ___ as") as one line: a row of _ leaves gaps between the characters, underlined spaces do not. One
 * space (as wide as a digit, never broken over two lines) for each _, so positions in the text stay the same.
 */
private fun joinedBlanks(text: String): AnnotatedString = joinedBlanks(AnnotatedString(text))

/** The same for text that has colours or bold of its own, which stay where they are. */
fun joinedBlanks(text: AnnotatedString): AnnotatedString {
    if ("__" !in text.text) return text
    val line = blank.findAll(text.text).map {
        AnnotatedString.Range(androidx.compose.ui.text.SpanStyle(textDecoration = TextDecoration.Underline), it.range.first, it.range.last + 1)
    }.toList()
    return AnnotatedString(text.text.replace(blank) { "\u2007".repeat(it.value.length) }, text.spanStyles + line, text.paragraphStyles)
}

/** Measures the text at its natural width, then scales it horizontally to [target] px (same height). */
private fun Modifier.squeezeTo(target: Int, align: TextAlign?): Modifier = this.layout { measurable, c ->
    val p = measurable.measure(Constraints(minWidth = 0, maxWidth = Constraints.Infinity, minHeight = c.minHeight, maxHeight = c.maxHeight))
    // Never below ~55% of the natural width, so the text stays readable.
    val shownWidth = min(max(target, (p.width * 0.55f).roundToInt()), c.maxWidth)
    val scale = if (p.width > shownWidth && p.width > 0) shownWidth.toFloat() / p.width else 1f
    val contentW = (p.width * scale).roundToInt()
    val w = c.constrainWidth(max(contentW, c.minWidth))
    layout(w, p.height) {
        val x = when (align) {
            TextAlign.Center -> (w - contentW) / 2
            TextAlign.End, TextAlign.Right -> w - contentW
            else -> 0
        }
        p.placeWithLayer(x, 0) {
            scaleX = scale
            transformOrigin = TransformOrigin(0f, 0.5f)
        }
    }
}

@Composable
fun Text(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    inlineContent: Map<String, androidx.compose.foundation.text.InlineTextContent> = mapOf(),
    onTextLayout: (TextLayoutResult) -> Unit = {},
    style: TextStyle = LocalTextStyle.current
) {
    val plain = text.spanStyles.isEmpty() && text.paragraphStyles.isEmpty() && inlineContent.isEmpty() &&
        text.getStringAnnotations(0, text.length).isEmpty()
    if (plain) {
        // Plain text takes the same path as a String, including the width squeeze.
        Text(text.text, modifier, color, fontSize, fontStyle, fontWeight, fontFamily, letterSpacing, textDecoration,
            textAlign, lineHeight, overflow, softWrap, maxLines, minLines, onTextLayout, style)
        return
    }
    val shown = text
    MaterialText(text = shown, modifier = modifier, color = color, fontSize = fontSize, fontStyle = fontStyle,
    fontWeight = fontWeight, fontFamily = fontFamily, letterSpacing = letterSpacing, textDecoration = textDecoration,
    textAlign = textAlign, lineHeight = lineHeight, overflow = overflow, softWrap = softWrap, maxLines = maxLines,
    minLines = minLines, inlineContent = inlineContent, onTextLayout = onTextLayout, style = style)
}
