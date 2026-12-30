// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.translate

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import org.json.JSONObject

/**
 * The meaning of one conjugation step. Steps are stored as English fragments ("meet (polite nonpast)") that the machine
 * translator renders badly, so where the form labels have a bundled translation (assets/conjugation_labels.json) a step
 * is shown as the base word's meaning followed by those labels: "rencontrer (poli, non passé)".
 */
object ConjugationText {
    private val labelled = Regex("""^.*?\s*\(([^()]*)\)$""")
    @Volatile private var table: Map<String, Map<String, String>>? = null

    private fun labels(context: Context): Map<String, Map<String, String>> = table ?: runCatching {
        val json = JSONObject(context.assets.open("conjugation_labels.json").bufferedReader().use { it.readText() })
        json.keys().asSequence().associateWith { code ->
            val o = json.getJSONObject(code)
            o.keys().asSequence().associateWith(o::getString)
        }
    }.getOrDefault(emptyMap()).also { table = it }

    /** Some steps of these helper verbs name the word in romaji ("to Kuru") instead of giving its meaning. */
    private val romajiLeft = mapOf(
        "くる" to ("Kuru" to "come"), "いく" to ("Iku" to "go"), "おく" to ("Oku" to "put; do in advance"),
        "みる" to ("Miru" to "see; try"), "かける" to ("Kakeru" to "hang; be about to"), "きく" to ("Kiku" to "listen; ask")
    )

    private fun inEnglish(base: String?, meaning: String): String {
        val (romaji, english) = romajiLeft[base] ?: return meaning
        val found = Regex("^(to )?$romaji\\b").find(meaning) ?: return meaning
        return (if (found.value.startsWith("to ")) "to " else "") + english + meaning.substring(found.value.length)
    }

    private val pastForm = Regex("(た|んだ|いだ)$")
    private val negativeForm = Regex("(ない|ません|なかった|ませんでした)$")

    // Non-past is the normal case and goes unmentioned: only the past is marked.
    private val unmarked = setOf("nonpast", "non-past", "non past", "present")
    private val shorter = mapOf("polite nonpast" to "polite", "polite present" to "polite", "plain present" to "plain",
        "plain present continuous" to "plain continuous")

    /** True when [form] is just [base] conjugated to the past and/or the negative (会った, 会いませんでした), not a compound. */
    private fun simpleForm(base: String, form: String): Boolean {
        val (stem, ending) = when {
            base.endsWith("する") -> base.dropLast(2) to "し(た|ました|ない|ません|なかった|ませんでした)"
            base.endsWith("来る") || base == "くる" -> base.dropLast(1) to "(た|ました|ない|ません|なかった|ませんでした)"
            else -> base.dropLast(1) to "([いきぎしちにびみりえけげせてねべめれ]?(ました|ません|ませんでした)|った|いた|いだ|んだ|した|た|[わかがさたなばまら]?(ない|なかった))"
        }
        return form.startsWith(stem) && Regex(ending).matches(form.substring(stem.length))
    }

    /**
     * The grammar labels of a step: those written after its English meaning ("polite") plus the past and negative that
     * the data often carries only in the English verb ("met") but the Japanese form shows (会いました, 会わない).
     */
    private fun labelsOf(base: String, form: String, meaning: String): List<String>? {
        val written = labelled.matchEntire(meaning.trim())?.groupValues?.get(1)?.split(", ").orEmpty()
        // The copula changes its whole shape (だ, です, だった, でした), so every step of it is a simple form.
        if (written.isEmpty() && base != "だ" && !simpleForm(base, form)) return null
        val all = written.toMutableList()
        if (pastForm.containsMatchIn(form) && all.none { "past" in it || it == "ていた" }) all.add("past")
        if (!base.endsWith("ない") && negativeForm.containsMatchIn(form) && all.none { "negative" in it }) all.add("negative")
        if (written.isEmpty() && all.isEmpty()) return null
        return all.filterNot { it in unmarked }.map { shorter[it] ?: it }
    }

    /** [labels] in the chosen language ("" when none is worth showing), or null when there are none or one is unknown. */
    private fun translated(context: Context, labels: List<String>?): String? {
        val code = TranslationService.targetCode
        val known = labels(context)[code] ?: return null
        if (labels == null) return null
        val separator = when (code) { "zh" -> "、"; "ar" -> "، "; else -> ", " }
        return labels.map { known[it] ?: return null }.joinToString(separator)
    }

    /**
     * [meaning] of a step of [baseWord]'s conjugation, [first] being the meaning of the word itself (the first step).
     */
    @Composable
    fun step(baseWord: String?, first: String?, form: String, meaning: String, isFirst: Boolean): String {
        @Suppress("NAME_SHADOWING") val meaning = inEnglish(baseWord, meaning)
        @Suppress("NAME_SHADOWING") val first = first?.let { inEnglish(baseWord, it) }
        if (!TranslationService.isTranslating) return meaning
        val context = LocalContext.current
        val labels = remember(form, meaning, TranslationService.targetCode) {
            if (isFirst) null else translated(context, labelsOf(baseWord.orEmpty(), form, meaning))
        }
        val id = remember(baseWord) {
            baseWord?.let { (context.applicationContext as com.example.michi.MichiApp).wordRepository.getElementsByText(listOf(it))[it]?.id }
        }
        // Grammar words and others the translator gets wrong ("am" came out as the "a.m." of clock times) have their own entry.
        val own = remember(baseWord, TranslationService.targetCode) { labels(context)[TranslationService.targetCode]?.get("=$baseWord") }
        if (own != null && (isFirst || labels != null)) return if (labels.isNullOrEmpty()) own else "$own ($labels)"
        // A JLPT word whose English here is worded differently still has its bundled meanings.
        val hand = remember(id, first, TranslationService.targetCode) {
            id?.let { i -> first?.let { MeaningText.lookup(i, it) } ?: MeaningText.first(i) }
        }
        if (hand != null && (isFirst || labels != null)) {
            val word = hand.replaceFirstChar { it.lowercase() }
            return if (labels.isNullOrEmpty()) word else "$word ($labels)"
        }
        // Lower case throughout: the translator likes to start a lone word with a capital.
        val text = translatedMeaning(if (labels != null) first?.takeIf { it.isNotBlank() } ?: meaning else meaning, id)
            .replaceFirstChar { it.lowercase() }
        return if (labels.isNullOrEmpty()) text else "$text ($labels)"
    }
}
