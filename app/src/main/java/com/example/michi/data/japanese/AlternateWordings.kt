package com.example.michi.data.japanese

import com.example.michi.data.repository.JapaneseReadingAnalyzer
import com.example.michi.data.repository.JapaneseReadingAnalyzer.Morpheme

/** Another natural way of writing a sentence, with what changes. */
data class Wording(val label: String, val text: String)

/**
 * The sentence data holds one wording per sentence, so the other accepted ones are worked out here with safe,
 * rule-based changes: politeness of the final verb, spoken contractions, an omitted "私は", and the all-kana
 * spelling. A rule that does not clearly apply produces nothing.
 */
object AlternateWordings {
    fun of(sentence: String): List<Wording> {
        val tokens = JapaneseReadingAnalyzer.morphemes(sentence)
        val result = ArrayList<Wording>()
        casual(tokens)?.let { result += Wording("Casual", it) }
        polite(tokens)?.let { result += Wording("Polite", it) }
        contracted(tokens)?.let { result += Wording("Spoken", it) }
        SUBJECTS.firstOrNull { sentence.startsWith(it) }?.let {
            result += Wording("Without ${it.trimEnd('、')}", sentence.removePrefix(it).removePrefix("、"))
        }
        val kana = tokens.joinToString("") { it.reading }
        if (AnswerCheck.clean(kana) != AnswerCheck.clean(sentence)) result += Wording("In kana", kana)
        return result.filter { it.text != sentence }.distinctBy { it.text }
    }

    /** True when [typed] is the sentence or one of its other wordings, in kanji, kana or romaji. */
    fun accepts(typed: String, sentence: String, wordings: List<Wording>): Boolean {
        // Each wording, with and without its "私は".
        val candidates = (listOf(sentence) + wordings.map { it.text }).flatMap { text ->
            listOfNotNull(text, SUBJECTS.firstOrNull { text.startsWith(it) }?.let { text.removePrefix(it).removePrefix("、") })
        }.distinct()
        if (candidates.any { AnswerCheck.clean(it) == AnswerCheck.clean(typed) }) return true
        // Kana or romaji answers: compare with the readings, particles both as written and as spoken.
        return candidates.any { candidate ->
            val tokens = JapaneseReadingAnalyzer.morphemes(candidate)
            val written = tokens.joinToString("") { it.reading }
            val spoken = tokens.joinToString("") {
                if (it.pos == "助詞" && it.surface == "は") "わ" else if (it.pos == "助詞" && it.surface == "へ") "え" else it.reading
            }
            AnswerCheck.matches(typed, candidate, listOf(written, spoken))
        }
    }

    private val SUBJECTS = listOf("私は", "わたしは", "僕は")

    private class Split(val body: List<Morpheme>, val ending: String)

    /** Sets aside the final punctuation and ね / よ; a question keeps its register (no safe rewrite). */
    private fun split(tokens: List<Morpheme>): Split? {
        var end = tokens.size
        while (end > 0 && (tokens[end - 1].pos == "記号" ||
                (tokens[end - 1].pos == "助詞" && tokens[end - 1].surface in setOf("ね", "よ")))) end--
        if (end == 0 || tokens[end - 1].surface == "か") return null
        return Split(tokens.subList(0, end), tokens.subList(end, tokens.size).joinToString("") { it.surface })
    }

    private fun text(tokens: List<Morpheme>) = tokens.joinToString("") { it.surface }

    private fun casual(tokens: List<Morpheme>): String? {
        val split = split(tokens) ?: return null
        val body = split.body
        val surfaces = body.map { it.surface }
        fun endsWith(vararg last: String) = surfaces.size > last.size && surfaces.takeLast(last.size) == last.toList()
        fun rewrite(drop: Int, make: (Morpheme) -> String?): String? {
            val at = body.size - drop - 1
            val verb = body.getOrNull(at) ?: return null
            if (verb.pos != "動詞") return null
            val made = make(verb) ?: return null
            return text(body.subList(0, at)) + made + split.ending
        }
        return when {
            endsWith("ませ", "ん", "でし", "た") -> rewrite(4) { negative(it)?.dropLast(1)?.plus("かった") }
            endsWith("ませ", "ん") -> rewrite(2) { negative(it) }
            endsWith("まし", "た") -> rewrite(2) { past(it) }
            endsWith("ましょ", "う") -> rewrite(2) { volitional(it) }
            endsWith("ます") -> rewrite(1) { it.base }
            endsWith("ください") && body[body.size - 2].surface in setOf("て", "で") ->
                text(body.dropLast(1)) + split.ending
            endsWith("です") -> {
                val before = body[body.size - 2]
                val head = text(body.dropLast(1))
                when {
                    before.pos == "形容詞" || before.base in setOf("ない", "たい") -> head + split.ending
                    before.pos == "名詞" -> head + "だ" + split.ending
                    else -> null
                }
            }
            endsWith("でし", "た") && body[body.size - 3].pos == "名詞" -> text(body.dropLast(2)) + "だった" + split.ending
            else -> null
        }
    }

    private fun polite(tokens: List<Morpheme>): String? {
        val split = split(tokens) ?: return null
        val body = split.body
        if (body.any { it.base == "ます" || it.base == "です" }) return null
        val last = body.last()
        val before = body.getOrNull(body.size - 2)
        fun head(drop: Int) = text(body.dropLast(drop))
        fun withStem(drop: Int, verb: Morpheme, ending: String) = stem(verb)?.let { head(drop) + it + ending + split.ending }
        return when {
            last.pos == "動詞" && last.conjugationForm == "基本形" -> withStem(1, last, "ます")
            last.base == "た" && before?.pos == "動詞" -> withStem(2, before, "ました")
            last.base == "ない" && last.pos == "助動詞" && before?.pos == "動詞" -> withStem(2, before, "ません")
            last.surface == "だ" && last.base == "だ" && before?.pos == "名詞" -> head(1) + "です" + split.ending
            last.base == "た" && before?.surface == "だっ" -> head(2) + "でした" + split.ending
            last.pos == "形容詞" && last.conjugationForm == "基本形" -> head(0) + "です" + split.ending
            else -> null
        }
    }

    private fun contracted(tokens: List<Morpheme>): String? {
        val out = StringBuilder()
        var i = 0
        while (i < tokens.size) {
            val t = tokens[i]
            val next = tokens.getOrNull(i + 1)
            if (t.pos == "助詞" && t.surface in setOf("て", "で") && next?.base == "いる" && next.pos == "動詞" && next.surface.startsWith("い")) {
                out.append(t.surface).append(next.surface.drop(1)); i += 2; continue
            }
            if (t.surface == "で" && next?.surface == "は" && tokens.getOrNull(i + 2)?.base in setOf("ない", "ある")) {
                out.append("じゃ"); i += 2; continue
            }
            out.append(when (t.surface) { "という" -> "っていう"; "けれども", "けれど" -> "けど"; else -> t.surface })
            i++
        }
        val result = out.toString()
        return result.takeIf { it != text(tokens) }
    }

    private const val U = "うくぐすつぬぶむる"
    private const val I = "いきぎしちにびみり"
    private const val A = "わかがさたなばまら"
    private const val O = "おこごそとのぼもろ"

    private fun ichidan(v: Morpheme) = v.conjugationType.startsWith("一段")
    private fun godan(v: Morpheme) = v.conjugationType.startsWith("五段") && !v.conjugationType.contains("特殊") &&
        v.base.last() in U
    private fun suru(v: Morpheme) = v.conjugationType.startsWith("サ変") && v.base.endsWith("する")
    private fun kuru(v: Morpheme) = v.conjugationType.startsWith("カ変")

    /** く -> き (き / こ for くる), or the kanji 来 kept as it is. */
    private fun kuruStem(v: Morpheme, kana: String) = if (v.base.startsWith("来")) "来" else kana

    private fun row(v: Morpheme, target: String) = v.base.dropLast(1) + target[U.indexOf(v.base.last())]

    private fun stem(v: Morpheme): String? = when {
        ichidan(v) -> v.base.dropLast(1)
        godan(v) -> row(v, I)
        suru(v) -> v.base.dropLast(2) + "し"
        kuru(v) -> kuruStem(v, "き")
        else -> null
    }

    private fun negative(v: Morpheme): String? = when {
        v.base == "ある" || v.base == "有る" -> "ない"
        ichidan(v) -> v.base.dropLast(1) + "ない"
        godan(v) -> row(v, A) + "ない"
        suru(v) -> v.base.dropLast(2) + "しない"
        kuru(v) -> kuruStem(v, "こ") + "ない"
        else -> null
    }

    private fun past(v: Morpheme): String? = when {
        ichidan(v) || suru(v) || kuru(v) -> stem(v)?.plus("た")
        !godan(v) -> null
        v.base.endsWith("行く") || v.base == "いく" -> v.base.dropLast(1) + "った"
        else -> v.base.dropLast(1) + when (v.base.last()) {
            'う', 'つ', 'る' -> "った"
            'む', 'ぶ', 'ぬ' -> "んだ"
            'く' -> "いた"
            'ぐ' -> "いだ"
            else -> "した"
        }
    }

    private fun volitional(v: Morpheme): String? = when {
        ichidan(v) -> v.base.dropLast(1) + "よう"
        godan(v) -> row(v, O) + "う"
        suru(v) -> v.base.dropLast(2) + "しよう"
        kuru(v) -> kuruStem(v, "こ") + "よう"
        else -> null
    }
}
