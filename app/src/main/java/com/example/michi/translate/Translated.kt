// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.translate

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState

/**
 * [text] (English) in the chosen language. It shows the English at once and swaps in the translation when it
 * is ready. Only English is ever translated: Japanese inside the text (examples, particles, quoted words) is
 * kept exactly as written, see [translateMixed].
 */
@Composable
fun translated(text: String?): String = translated(text, interfaceText = true)

/**
 * The meaning [text] of the word [id]: its bundled translation if there is one ([MeaningText]). It is never taken for an interface label written the same way ("home" is a house here, not the home page).
 */
@Composable
fun translatedMeaning(text: String?, id: String?): String {
    val code = TranslationService.targetCode
    val bundled = androidx.compose.runtime.remember(text, id, code) {
        if (text.isNullOrBlank() || id == null) null else MeaningText.lookup(id, text)?.let(TranslationService::markOutput)
    }
    return bundled ?: translated(text, interfaceText = false)
}

@Composable
private fun translated(text: String?, interfaceText: Boolean): String {
    if (text.isNullOrBlank()) return text.orEmpty()
    val code = TranslationService.targetCode
    if (code == "en") return text
    val value by produceState(initialValue = TranslationService.cachedMixed(text, interfaceText) ?: text, text, code) {
        TranslationService.noteSeen(text)
        value = translateMixed(text, interfaceText = interfaceText)
    }
    return value
}

/** Japanese characters, with the punctuation and brackets that belong to Japanese writing. */
private fun isJa(c: Char) =
    c in '\u3040'..'\u30FF' || c in '\u3400'..'\u4DBF' || c in '\u4E00'..'\u9FFF' || c in '\uFF66'..'\uFF9F' ||
        c in '\u3000'..'\u303F' || c in '\uFF00'..'\uFF65' || c == '々' || c == 'ー' || c == '〜' || c == '～'

private class Piece(val text: String, val ja: Boolean)

/** Splits into alternating Japanese and non-Japanese pieces. Spaces between two Japanese runs stay with them. */
private fun split(text: String): List<Piece> {
    val out = ArrayList<Piece>()
    var i = 0
    while (i < text.length) {
        val ja = isJa(text[i])
        var j = i
        while (j < text.length && isJa(text[j]) == ja) j++
        out += Piece(text.substring(i, j), ja)
        i = j
    }
    return out
}

private fun hasEnglishWords(s: String) = Regex("\\p{L}{2,}").containsMatchIn(s.filterNot(::isJa))

private fun mixedPlan(text: String): List<Piece>? {
    val pieces = split(text)
    return if (pieces.any { it.ja } && pieces.any { !it.ja && hasEnglishWords(it.text) }) pieces else null
}

/** Cached result for [text] if it is already known (no work). */
fun TranslationService.cachedMixed(text: String, interfaceText: Boolean = true): String? = finished(text, interfaceText)?.let(::markOutput)

/**
 * The finished result for [text]. A bundled interface translation ([UiText]) comes first. For plain English it is the model's own translation, kept once; the FINAL copy
 * exists only for texts made of parts (Japanese inside, "a / b / c" lists), whose result differs from it.
 */
internal fun TranslationService.finished(text: String, interfaceText: Boolean = true): String? =
    (if (interfaceText) UiText.lookup(text) else null) ?: LessonText.lookup(text) ?: cached(text, FINAL) ?: if (isPlain(text)) cached(text) else null

private fun isPlain(text: String) = mixedPlan(text) == null && " / " !in text

/** Cache source for finished results: what the screen shows for an English text, whatever path made it. */
internal const val FINAL = "fin"

private fun placeholdered(pieces: List<Piece>): String {
    var n = 0
    return pieces.joinToString("") { if (it.ja) "[${++n}]" else it.text }
}

/** Puts the Japanese back into [translated]; null if a placeholder was lost or duplicated by the model. */
private fun restore(translated: String, pieces: List<Piece>): String? {
    val jas = pieces.filter { it.ja }
    var out = translated
    for ((i, p) in jas.withIndex()) {
        val tag = "[${i + 1}]"
        if (out.split(tag).size != 2) return null
        out = out.replace(tag, p.text)
    }
    return out
}

/**
 * Translates English text that may contain Japanese. The Japanese runs are swapped for placeholders, the
 * English is translated as one sentence (so the grammar stays coherent) and the Japanese is put back untouched.
 * If the model garbles a placeholder, every English piece is translated on its own instead.
 */
suspend fun translateMixed(text: String, background: Boolean = false, interfaceText: Boolean = true): String {
    TranslationService.finished(text, interfaceText)?.let { return TranslationService.markOutput(it) }
    val code = TranslationService.targetCode
    val out = translateMixedRaw(text, background)
    // Stored only if every part really came back (a failure returns the English) and the language did not change meanwhile.
    // Plain English is already cached under its own text by the model call: no second copy.
    if (code == TranslationService.targetCode && !isPlain(text) && out != text) TranslationService.store(text, FINAL, out)
    return TranslationService.markOutput(out)
}

private suspend fun translateMixedRaw(text: String, background: Boolean): String {
    val pieces = mixedPlan(text) ?: return if (!hasEnglishWords(text)) text else translateEnglish(text, background)
    val whole = translateEnglish(placeholdered(pieces), background)
    restore(whole, pieces)?.let { return it }
    val sb = StringBuilder()
    for (it in pieces) {
        if (it.ja || !hasEnglishWords(it.text)) { sb.append(it.text); continue }
        val lead = it.text.takeWhile { c -> c.isWhitespace() }
        val trail = it.text.takeLastWhile { c -> c.isWhitespace() }
        sb.append(lead).append(translateEnglish(it.text.trim(), background)).append(trail)
    }
    return sb.toString()
}

/**
 * Short alternatives such as "is / am / are" are translated one by one: as a whole, the model often leaves
 * some untouched ("est / am / sont"). Equal results are merged and one that came back unchanged is dropped.
 */
private suspend fun translateEnglish(text: String, background: Boolean): String {
    val parts = text.split(" / ")
    if (parts.size < 2 || parts.any { it.isBlank() || it.trim().split(' ').size > 4 }) return TranslationService.translate(text, background = background)
    val done = parts.map { it.trim() to TranslationService.translate(it.trim(), background = background) }
    val changed = done.filter { (en, out) -> !out.equals(en, ignoreCase = true) || !hasEnglishWords(en) }.map { it.second }
    val kept = (changed.ifEmpty { done.map { it.second } }).distinctBy { it.lowercase() }
    return kept.joinToString(" / ")
}
