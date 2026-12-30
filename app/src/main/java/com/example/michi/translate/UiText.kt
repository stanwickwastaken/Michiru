// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.translate

import android.content.Context
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/**
 * Bundled translations of the interface (assets/ui_text/<code>.json, one per language of [Languages], made with
 * tools/ui_i18n). For these languages an interface text found here is shown as it is, without the machine
 * translator; anything else (meanings, story texts, unknown labels) still goes through [TranslationService].
 * A language without a file is not affected.
 *
 * Keys are the English texts as written in the code; `{1}`, `{2}`… stand for values filled in at run time, so
 * "12 words due" is found through "{1} words due".
 */
object UiText {
    /** Languages that have a bundled interface translation: every assets/ui_text/<code>.json. */
    @Volatile var languages: Set<String> = emptySet()
        private set

    private lateinit var appContext: Context
    @Volatile private var table: Table? = null
    private val lock = Any()

    /**
     * [fixed]: how much text of the key is not a placeholder; the most specific template is tried first.
     * [loose]: nothing but words around the placeholders ("{1} to {2}", "In {1}"), so ordinary English could match it.
     */
    private class Template(val regex: Regex, val anchor: String, val translation: String, val fixed: Int, val loose: Boolean)
    private class Table(val code: String, val exact: Map<String, String>, val templates: List<Template>) {
        /** [exact] by lowercased key, for labels shown in another case. */
        val lower: Map<String, String> = HashMap<String, String>(exact.size * 2).also { m -> exact.forEach { (k, v) -> m.putIfAbsent(k.lowercase(), v) } }
        /** Results for texts already looked up, misses included (stored as the empty string). */
        val results = ConcurrentHashMap<String, String>()
    }

    fun init(context: Context) {
        appContext = context.applicationContext
        languages = runCatching { appContext.assets.list("ui_text").orEmpty().filter { it.endsWith(".json") }.map { it.removeSuffix(".json") }.toSet() }
            .getOrDefault(emptySet())
        preload()
    }

    /** Loads the chosen language's table in the background, so the first screen finds it ready. */
    fun preload() {
        if (!::appContext.isInitialized || TranslationService.targetCode !in languages) return
        Thread { runCatching { tableFor(TranslationService.targetCode) } }.start()
    }

    /** The bundled translation of [text] in the chosen language, or null if there is none. */
    fun lookup(text: String): String? {
        val code = TranslationService.targetCode
        if (code !in languages || !::appContext.isInitialized || text.isBlank()) return null
        val t = tableFor(code) ?: return null
        t.results[text]?.let { return it.ifEmpty { null } }
        val found = find(t, text)
        t.results[text] = found ?: ""
        return found
    }

    /**
     * For an English text that means different things in different places ("Close" a dialog / "Close" = nearly
     * right): the translation stored under "text@context". English, and languages without a table, get [text] itself.
     */
    fun inContext(text: String, context: String): String {
        val code = TranslationService.targetCode
        if (code !in languages || !::appContext.isInitialized) return text
        val found = tableFor(code)?.exact?.get("$text@$context") ?: return text
        return TranslationService.markOutput(found)
    }

    /** [text] for places drawn outside the app's own Text (pop-ups, the widget, the notification). */
    fun of(text: String): String = lookup(text) ?: text

    private fun find(t: Table, text: String): String? {
        val lead = text.takeWhile { it.isWhitespace() }
        val trail = text.takeLastWhile { it.isWhitespace() }
        if (lead.length == text.length) return null
        val core = text.substring(lead.length, text.length - trail.length)
        // Keys keep their own spaces (" · last time missed" is appended to another text), so try the text whole first.
        (t.exact[text] ?: t.exact[core]?.let { lead + it.trim() + trail })?.let { return it }
        // The same label shown in another case, e.g. a section title in capitals ("APPEARANCE AND LANGUAGE").
        t.lower[core.lowercase()]?.let { return lead + sameCase(core, it.trim()) + trail }
        for (tp in t.templates) {
            if (!core.contains(tp.anchor, ignoreCase = true)) continue
            val m = tp.regex.matchEntire(core) ?: continue
            // A short pattern ("In {1}", "{1} to {2}") must not swallow a whole sentence that only starts or ends like
            // it: when a filled-in part is long and the pattern's own words are less than half the text, it is not that
            // label, and the sentence goes to the on-device translator whole instead.
            if (tp.fixed * 2 < core.length && m.groupValues.drop(1).any { v -> v.length > 40 || v.count { it == ' ' } >= 4 }) continue
            // Such a pattern is only for counters and labels: "0 to 300", "Review ghosted", never "to meet; to see".
            if (tp.loose && !fillsLabel(t, m.groupValues.drop(1))) continue
            if (core.any { it.isLetter() } && core.none { it.isLowerCase() } && tp.translation.any { it.isLowerCase() }) {
                // A template matched in capitals: fill it, then show it in capitals too.
                var up = tp.translation
                m.groupValues.drop(1).forEachIndexed { i, value -> up = up.replace("{${i + 1}}", t.lower[value.lowercase()] ?: value) }
                return lead + up.uppercase() + trail
            }
            var out = tp.translation
            m.groupValues.drop(1).forEachIndexed { i, value ->
                // A value that is itself an interface label (a list name, a level kind) is shown translated too.
                val shown = if (value.any { it.isDigit() }) value else t.exact[value] ?: label(t, value) ?: value
                out = out.replace("{${i + 1}}", shown)
            }
            // A value put first in the sentence keeps the capital the English text starts with.
            if (core[0].isUpperCase() && out.isNotEmpty() && out[0].isLowerCase()) out = out.replaceFirstChar { it.uppercase() }
            return lead + out + trail
        }
        return null
    }

    /** True when [values] are what the interface puts in a loose pattern: a number among them, or only labels, plural endings and non-English text. */
    private fun fillsLabel(t: Table, values: List<String>): Boolean {
        fun english(v: String) = v.any { it in 'a'..'z' }
        if (values.any { v -> v.any(Char::isDigit) && !english(v) }) return true
        return values.all { v -> !english(v) || v == "s" || v.lowercase() in t.lower }
    }

    /** [translation] in the case [original] is shown in: all capitals, or a small first letter. */
    private fun sameCase(original: String, translation: String): String = when {
        original.any { it.isLetter() } && original.none { it.isLowerCase() } -> translation.uppercase()
        original.first().isLowerCase() -> translation.replaceFirstChar { it.lowercase() }
        else -> translation
    }

    /** A label shown in another case ("Review ghosted" is made from "Ghosted"): its translation, in the same case. */
    private fun label(t: Table, value: String): String? {
        if (value.isEmpty() || !value[0].isLowerCase()) return null
        val tr = t.exact[value.replaceFirstChar { it.uppercase() }] ?: return null
        return tr.replaceFirstChar { it.lowercase() }
    }

    private fun tableFor(code: String): Table? {
        table?.let { if (it.code == code) return it }
        synchronized(lock) {
            table?.let { if (it.code == code) return it }
            val loaded = runCatching { load(code) }
                .onFailure { android.util.Log.w("UiText", "No interface translation for $code", it) }
                .getOrNull() ?: return null
            table = loaded
            return loaded
        }
    }

    private val placeholder = Regex("\\{(\\d+)\\}")

    private fun load(code: String): Table {
        val json = appContext.assets.open("ui_text/$code.json").bufferedReader().use { it.readText() }
        val obj = JSONObject(json)
        val exact = HashMap<String, String>(obj.length() * 2)
        val templates = ArrayList<Template>()
        for (key in obj.keys()) {
            val value = obj.getString(key)
            if (!placeholder.containsMatchIn(key)) { exact[key] = value; continue }
            // "{1} words due" -> (.+?) words due, needing enough fixed text to be specific. Matched against the
            // text without its outer spaces, which find() puts back.
            val k = key.trim()
            val literals = k.split(placeholder)
            if (literals.sumOf { part -> part.count { it.isLetter() } } < 2) continue
            val pattern = buildString {
                var last = 0
                for (m in placeholder.findAll(k)) {
                    append(Regex.escape(k.substring(last, m.range.first)))
                    append("(.+?)")
                    last = m.range.last + 1
                }
                append(Regex.escape(k.substring(last)))
            }
            // Group n must fill {n}: renumber if the key's placeholders are not in order 1, 2, 3...
            val order = placeholder.findAll(k).map { it.groupValues[1] }.toList()
            var translation = value.trim()
            if (order != order.indices.map { (it + 1).toString() }) {
                order.forEachIndexed { i, n -> translation = translation.replace("{$n}", "\u0000${i + 1}\u0000") }
                translation = translation.replace(Regex("\u0000(\\d+)\u0000"), "{$1}")
            }
            val anchor = literals.maxByOrNull { it.length }.orEmpty()
            templates += Template(Regex(pattern, setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)), anchor, translation, literals.sumOf { it.length },
                loose = literals.all { part -> part.all { it.isLetter() || it == ' ' || it == '\'' } })
        }
        templates.sortByDescending { it.fixed }
        return Table(code, exact, templates)
    }
}
