// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.data.kana

enum class KanaScript(val label: String) { HIRAGANA("Hiragana"), KATAKANA("Katakana") }

enum class KanaVariant(val label: String, val sample: String) {
    MONOGRAPH("Monographs", "か"),
    DIACRITIC("Diacritics", "が"),
    DIGRAPH("Digraphs", "きゃ")
}

/**
 * One kana card. [romaji] holds every accepted spelling; the first one is shown as the answer.
 * [id] is unique across both scripts, e.g. "h:し" or "k:シ".
 */
data class Kana(
    val text: String,
    val romaji: List<String>,
    val script: KanaScript,
    val variant: KanaVariant,
    val rowKey: String,
    val rowLabel: String
) {
    val id: String get() = (if (script == KanaScript.HIRAGANA) "h:" else "k:") + text
    val answer: String get() = romaji.first()
}

data class KanaRow(val key: String, val label: String, val variant: KanaVariant, val kana: List<Kana>)

object KanaData {
    // Hiragana source table: row key, row label, then (kana, romaji alternatives).
    private val monographRows: List<Triple<String, String, List<Pair<String, List<String>>>>> = listOf(
        Triple("a", "A", listOf("あ" to listOf("a"), "い" to listOf("i"), "う" to listOf("u"), "え" to listOf("e"), "お" to listOf("o"))),
        Triple("k", "K", listOf("か" to listOf("ka"), "き" to listOf("ki"), "く" to listOf("ku"), "け" to listOf("ke"), "こ" to listOf("ko"))),
        Triple("s", "S", listOf("さ" to listOf("sa"), "し" to listOf("shi", "si"), "す" to listOf("su"), "せ" to listOf("se"), "そ" to listOf("so"))),
        Triple("t", "T", listOf("た" to listOf("ta"), "ち" to listOf("chi", "ti"), "つ" to listOf("tsu", "tu"), "て" to listOf("te"), "と" to listOf("to"))),
        Triple("n", "N", listOf("な" to listOf("na"), "に" to listOf("ni"), "ぬ" to listOf("nu"), "ね" to listOf("ne"), "の" to listOf("no"))),
        Triple("h", "H", listOf("は" to listOf("ha"), "ひ" to listOf("hi"), "ふ" to listOf("fu", "hu"), "へ" to listOf("he"), "ほ" to listOf("ho"))),
        Triple("m", "M", listOf("ま" to listOf("ma"), "み" to listOf("mi"), "む" to listOf("mu"), "め" to listOf("me"), "も" to listOf("mo"))),
        Triple("y", "Y", listOf("や" to listOf("ya"), "ゆ" to listOf("yu"), "よ" to listOf("yo"))),
        Triple("r", "R", listOf("ら" to listOf("ra"), "り" to listOf("ri"), "る" to listOf("ru"), "れ" to listOf("re"), "ろ" to listOf("ro"))),
        Triple("w", "W", listOf("わ" to listOf("wa"), "を" to listOf("wo", "o"), "ん" to listOf("n", "nn")))
    )
    private val diacriticRows = listOf(
        Triple("g", "G", listOf("が" to listOf("ga"), "ぎ" to listOf("gi"), "ぐ" to listOf("gu"), "げ" to listOf("ge"), "ご" to listOf("go"))),
        Triple("z", "Z", listOf("ざ" to listOf("za"), "じ" to listOf("ji", "zi"), "ず" to listOf("zu"), "ぜ" to listOf("ze"), "ぞ" to listOf("zo"))),
        Triple("d", "D", listOf("だ" to listOf("da"), "ぢ" to listOf("ji", "di"), "づ" to listOf("zu", "du"), "で" to listOf("de"), "ど" to listOf("do"))),
        Triple("b", "B", listOf("ば" to listOf("ba"), "び" to listOf("bi"), "ぶ" to listOf("bu"), "べ" to listOf("be"), "ぼ" to listOf("bo"))),
        Triple("p", "P", listOf("ぱ" to listOf("pa"), "ぴ" to listOf("pi"), "ぷ" to listOf("pu"), "ぺ" to listOf("pe"), "ぽ" to listOf("po")))
    )
    private val digraphRows = listOf(
        Triple("ky", "KY", listOf("きゃ" to listOf("kya"), "きゅ" to listOf("kyu"), "きょ" to listOf("kyo"))),
        Triple("sh", "SH", listOf("しゃ" to listOf("sha", "sya"), "しゅ" to listOf("shu", "syu"), "しょ" to listOf("sho", "syo"))),
        Triple("ch", "CH", listOf("ちゃ" to listOf("cha", "tya", "cya"), "ちゅ" to listOf("chu", "tyu", "cyu"), "ちょ" to listOf("cho", "tyo", "cyo"))),
        Triple("ny", "NY", listOf("にゃ" to listOf("nya"), "にゅ" to listOf("nyu"), "にょ" to listOf("nyo"))),
        Triple("hy", "HY", listOf("ひゃ" to listOf("hya"), "ひゅ" to listOf("hyu"), "ひょ" to listOf("hyo"))),
        Triple("my", "MY", listOf("みゃ" to listOf("mya"), "みゅ" to listOf("myu"), "みょ" to listOf("myo"))),
        Triple("ry", "RY", listOf("りゃ" to listOf("rya"), "りゅ" to listOf("ryu"), "りょ" to listOf("ryo"))),
        Triple("gy", "GY", listOf("ぎゃ" to listOf("gya"), "ぎゅ" to listOf("gyu"), "ぎょ" to listOf("gyo"))),
        Triple("j", "J", listOf("じゃ" to listOf("ja", "jya", "zya"), "じゅ" to listOf("ju", "jyu", "zyu"), "じょ" to listOf("jo", "jyo", "zyo"))),
        Triple("by", "BY", listOf("びゃ" to listOf("bya"), "びゅ" to listOf("byu"), "びょ" to listOf("byo"))),
        Triple("py", "PY", listOf("ぴゃ" to listOf("pya"), "ぴゅ" to listOf("pyu"), "ぴょ" to listOf("pyo")))
    )

    private fun build(script: KanaScript): List<KanaRow> {
        fun rows(source: List<Triple<String, String, List<Pair<String, List<String>>>>>, variant: KanaVariant) =
            source.map { (key, label, items) ->
                KanaRow(
                    key = key,
                    label = label,
                    variant = variant,
                    kana = items.map { (hira, romaji) ->
                        Kana(
                            text = if (script == KanaScript.HIRAGANA) hira else KanaText.toKatakana(hira),
                            romaji = romaji,
                            script = script,
                            variant = variant,
                            rowKey = key,
                            rowLabel = label
                        )
                    }
                )
            }
        return rows(monographRows, KanaVariant.MONOGRAPH) +
            rows(diacriticRows, KanaVariant.DIACRITIC) +
            rows(digraphRows, KanaVariant.DIGRAPH)
    }

    val hiraganaRows: List<KanaRow> = build(KanaScript.HIRAGANA)
    val katakanaRows: List<KanaRow> = build(KanaScript.KATAKANA)
    val all: List<Kana> = (hiraganaRows + katakanaRows).flatMap { it.kana }
    private val byId = all.associateBy { it.id }

    fun rows(script: KanaScript) = if (script == KanaScript.HIRAGANA) hiraganaRows else katakanaRows
    fun byId(id: String): Kana? = byId[id]

    fun select(scripts: Set<KanaScript>, variants: Set<KanaVariant>): List<Kana> =
        all.filter { it.script in scripts && it.variant in variants }
}

/** Kana and romaji conversions used to check typed answers. */
object KanaText {
    fun toKatakana(hiragana: String): String = buildString {
        hiragana.forEach { c -> append(if (c in 'ぁ'..'ゖ') c + 0x60 else c) }
    }

    fun toHiragana(text: String): String = buildString {
        text.forEach { c -> append(if (c in 'ァ'..'ヶ') c - 0x60 else c) }
    }

    // Typed romaji to hiragana. Longest match first (up to 4 letters).
    private val romajiTable: Map<String, String> = buildMap {
        val vowels = mapOf("a" to "あ", "i" to "い", "u" to "う", "e" to "え", "o" to "お")
        putAll(vowels)
        val rows = mapOf(
            "k" to "かきくけこ", "s" to "さしすせそ", "t" to "たちつてと", "n" to "なにぬねの",
            "h" to "はひふへほ", "m" to "まみむめも", "r" to "らりるれろ", "g" to "がぎぐげご",
            "z" to "ざじずぜぞ", "d" to "だぢづでど", "b" to "ばびぶべぼ", "p" to "ぱぴぷぺぽ"
        )
        val order = listOf("a", "i", "u", "e", "o")
        rows.forEach { (c, kana) -> order.forEachIndexed { i, v -> put(c + v, kana[i].toString()) } }
        putAll(mapOf(
            "ya" to "や", "yu" to "ゆ", "yo" to "よ", "wa" to "わ", "wo" to "を", "wi" to "うぃ", "we" to "うぇ",
            "shi" to "し", "chi" to "ち", "tsu" to "つ", "fu" to "ふ", "ji" to "じ",
            "fa" to "ふぁ", "fi" to "ふぃ", "fe" to "ふぇ", "fo" to "ふぉ", "fyu" to "ふゅ",
            "she" to "しぇ", "che" to "ちぇ", "je" to "じぇ", "ye" to "いぇ",
            "thi" to "てぃ", "dhi" to "でぃ", "twu" to "とぅ", "dwu" to "どぅ", "tsa" to "つぁ",
            "va" to "ゔぁ", "vi" to "ゔぃ", "vu" to "ゔ", "ve" to "ゔぇ", "vo" to "ゔぉ",
            "xa" to "ぁ", "xi" to "ぃ", "xu" to "ぅ", "xe" to "ぇ", "xo" to "ぉ",
            "la" to "ぁ", "li" to "ぃ", "lu" to "ぅ", "le" to "ぇ", "lo" to "ぉ",
            "xya" to "ゃ", "xyu" to "ゅ", "xyo" to "ょ", "xtu" to "っ", "ltu" to "っ", "xtsu" to "っ",
            "-" to "ー", "nn" to "ん", "n'" to "ん"
        ))
        val yoon = mapOf(
            "ky" to "き", "gy" to "ぎ", "sy" to "し", "zy" to "じ", "jy" to "じ", "ty" to "ち", "cy" to "ち",
            "dy" to "ぢ", "ny" to "に", "hy" to "ひ", "by" to "び", "py" to "ぴ", "my" to "み", "ry" to "り"
        )
        val small = mapOf("a" to "ゃ", "u" to "ゅ", "o" to "ょ")
        yoon.forEach { (c, base) -> small.forEach { (v, s) -> put(c + v, base + s) } }
        listOf("sh" to "し", "ch" to "ち", "j" to "じ").forEach { (c, base) ->
            small.forEach { (v, s) -> put(c + v, base + s) }
        }
    }

    /** Convert typed romaji to hiragana; letters that cannot be converted are kept as-is. */
    fun romajiToHiragana(input: String): String {
        val s = input.lowercase().trim().replace('ー', '-').replace("’", "'")
        val out = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            // Doubled consonant: small tsu.
            if (i + 1 < s.length && c == s[i + 1] && c in "bcdfghjklmpqrstvwxyz" && c != 'n') {
                out.append('っ'); i++; continue
            }
            if (c == 't' && s.startsWith("tch", i)) { out.append('っ'); i++; continue }
            if (c == 'n') {
                val next = s.getOrNull(i + 1)
                // "n" before a consonant (other than y) or at the end is ん; "nn" before a vowel is ん + n-row.
                if (next == null || (next !in "aiueoy" && next != 'n' && next != '\'')) {
                    out.append('ん'); i++; continue
                }
                if (next == 'n') {
                    val after = s.getOrNull(i + 2)
                    if (after != null && after in "aiueoy") { out.append('ん'); i++; continue }
                }
            }
            var matched = false
            for (len in 4 downTo 1) {
                if (i + len > s.length) continue
                val kana = romajiTable[s.substring(i, i + len)] ?: continue
                out.append(kana); i += len; matched = true; break
            }
            if (!matched) { out.append(c); i++ }
        }
        return out.toString()
    }

    /**
     * Converts the romaji in [text] as it is typed: complete syllables become hiragana while a lone trailing
     * "n" or an unfinished syllable ("k", "ky", "sh") stays as typed until the next letter decides it.
     * Everything that is not romaji (kana, kanji, spaces) is left alone; "," "." "?" "!" become 、。？！.
     */
    fun liveRomaji(text: String): String {
        val out = StringBuilder()
        val run = StringBuilder()
        fun flush() {
            if (run.isEmpty()) return
            val raw = run.toString()
            val pendingN = raw.endsWith("n") && !raw.endsWith("nn")
            val body = if (pendingN) raw.dropLast(1) else raw
            val lower = body.lowercase()
            // keep capital letters that start a name; only lower-case romaji is converted
            out.append(if (body.any { it.isUpperCase() }) body else romajiToHiragana(lower))
            if (pendingN) out.append('n')
            run.clear()
        }
        for (c in text) {
            when {
                c in 'a'..'z' || c in 'A'..'Z' || c == '\'' || c == '’' || c == '-' -> run.append(c)
                else -> {
                    flush()
                    out.append(when (c) { ',' -> '、'; '.' -> '。'; '?' -> '？'; '!' -> '！'; else -> c })
                }
            }
        }
        flush()
        return out.toString()
    }

    /** Kana in Latin letters for a search: long vowels doubled, no apostrophes. The same for two spellings of one sound. */
    fun searchForm(kana: String): String = buildString {
        toRomaji(kana.lowercase()).forEach { c ->
            when (c) { 'ā' -> append("aa"); 'ī' -> append("ii"); 'ū' -> append("uu"); 'ē' -> append("ee"); 'ō' -> append("oo"); '\'' -> {}; else -> append(c) }
        }
    }

    // The start of a syllable still being typed: "k" in "tak", "ky", "sh"… A last "n" is taken as ん.
    private val unfinished = Regex("(ny|[bcdfghjklmpqrstvwxyz]+)$")

    /**
     * A search typed in Latin letters: the kana to look for, and the form that [searchForm] of a match contains
     * ("konnic" gives こんに and "konnic"). Other text comes back as hiragana, with no form.
     */
    fun searchQuery(typed: String): Pair<String, String?> {
        val query = typed.trim().lowercase().replace('’', '\'')
        if (query.isEmpty() || !query.all { it in 'a'..'z' || it == '\'' || it == '-' }) return toHiragana(romajiToHiragana(query)) to null
        val rest = unfinished.find(query)?.value.orEmpty()
        val kana = romajiToHiragana(query.dropLast(rest.length))
        return kana to searchForm(kana) + rest
    }

    private val vowelOf: Map<Char, Char> = buildMap {
        "あかさたなはまやらわがざだばぱぁゃ".forEach { put(it, 'あ') }
        "いきしちにひみりぎじぢびぴぃ".forEach { put(it, 'い') }
        "うくすつぬふむゆるぐずづぶぷぅゅゔ".forEach { put(it, 'う') }
        "えけせてねへめれげぜでべぺぇ".forEach { put(it, 'え') }
        "おこそとのほもよろをごぞどぼぽぉょ".forEach { put(it, 'お') }
    }

    // Spellings that sound the same and are typed differently by different people.
    private val folds = listOf(
        "てぃ" to "ち", "でぃ" to "じ", "とぅ" to "つ", "どぅ" to "ず",
        "ゔぁ" to "ば", "ゔぃ" to "び", "ゔぇ" to "べ", "ゔぉ" to "ぼ", "ゔ" to "ぶ",
        "ぢ" to "じ", "づ" to "ず", "を" to "お", "ゎ" to "わ"
    )

    /** A loose comparison form: hiragana, long-vowel mark spelled out, same-sound spellings merged. */
    fun normalize(text: String): String {
        var h = toHiragana(text.trim())
        folds.forEach { (from, to) -> h = h.replace(from, to) }
        val out = StringBuilder()
        h.forEach { c ->
            if (c == 'ー' || c == '-') {
                val previous = out.lastOrNull()
                out.append(previous?.let { vowelOf[it] } ?: 'ー')
            } else out.append(c)
        }
        return out.toString()
    }

    /** True when typed romaji (or kana) reads as [kanaWord]. */
    fun matches(typed: String, kanaWord: String): Boolean {
        val t = typed.trim()
        if (t.isEmpty()) return false
        val asKana = if (t.any { it in 'a'..'z' || it in 'A'..'Z' }) romajiToHiragana(t) else t
        val typedForm = normalize(asKana)
        // A long-vowel mark can also be typed as a doubled consonant ("teppu" for テープ): the same
        // stretch of sound written as a small tsu, so it counts as right.
        return typedForm == normalize(kanaWord) || ('ー' in kanaWord && typedForm == normalize(kanaWord.replace('ー', 'っ')))
    }

    private val readingMap: Map<String, String> = buildMap {
        KanaData.hiraganaRows.flatMap { it.kana }.forEach { put(it.text, it.answer) }
        putAll(mapOf(
            "ぁ" to "a", "ぃ" to "i", "ぅ" to "u", "ぇ" to "e", "ぉ" to "o", "ゃ" to "ya", "ゅ" to "yu", "ょ" to "yo",
            "ふぁ" to "fa", "ふぃ" to "fi", "ふぇ" to "fe", "ふぉ" to "fo", "うぃ" to "wi", "うぇ" to "we", "うぉ" to "wo",
            "てぃ" to "ti", "でぃ" to "di", "とぅ" to "tu", "どぅ" to "du", "しぇ" to "she", "ちぇ" to "che",
            "じぇ" to "je", "いぇ" to "ye", "つぁ" to "tsa", "ゔぁ" to "va", "ゔぃ" to "vi", "ゔ" to "vu",
            "ゔぇ" to "ve", "ゔぉ" to "vo", "ぢゃ" to "ja", "ぢゅ" to "ju", "ぢょ" to "jo", "ゎ" to "wa"
        ))
    }

    /** Hepburn-style romaji for a kana word, e.g. カレー -> "karē", がっこう -> "gakkou". */
    fun toRomaji(kanaWord: String): String {
        val h = toHiragana(kanaWord)
        val out = StringBuilder()
        var i = 0
        var doubleNext = false
        while (i < h.length) {
            val c = h[i]
            if (c == 'っ') { doubleNext = true; i++; continue }
            if (c == 'ー') {
                val last = out.lastOrNull()
                if (last != null) {
                    out.setLength(out.length - 1)
                    out.append(when (last) { 'a' -> 'ā'; 'i' -> 'ī'; 'u' -> 'ū'; 'e' -> 'ē'; 'o' -> 'ō'; else -> last })
                }
                i++; continue
            }
            val two = if (i + 1 < h.length) readingMap[h.substring(i, i + 2)] else null
            val piece = two ?: readingMap[c.toString()] ?: c.toString()
            if (doubleNext) {
                out.append(if (piece.startsWith("ch")) "t" else piece.take(1))
                doubleNext = false
            }
            if (piece == "n" && i + 1 < h.length && (readingMap[h[i + 1].toString()]?.firstOrNull() ?: ' ') in "aiueoy") {
                out.append("n'")
            } else out.append(piece)
            i += if (two != null) 2 else 1
        }
        return out.toString()
    }
}
