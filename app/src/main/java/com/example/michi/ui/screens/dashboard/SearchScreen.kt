package com.example.michi.ui.screens.dashboard

import com.example.michi.ui.tutorial.tutorialTarget
import com.example.michi.translate.translated
import com.example.michi.ui.components.EntryInformationDialog

import androidx.compose.foundation.layout.defaultMinSize

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import com.example.michi.translate.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.michi.data.model.JlptLevel
import com.example.michi.data.model.MichiWord
import com.example.michi.data.model.VocabularyLevel
import com.example.michi.data.repository.WordRepository
import com.example.michi.ui.components.AppTopBar
import com.example.michi.ui.theme.AppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Pick mode (used by Cram's custom review): taps select words instead of toggling their review state. */
class SearchPick(
    val selected: Set<String>,
    val onToggle: (MichiWord) -> Unit,
    val onDone: () -> Unit
)

@Composable
fun SearchScreen(
    wordRepository: WordRepository,
    onHomeClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onSearchClick: () -> Unit,
    pick: SearchPick? = null
) {
    // Replaying the search tutorial: a search is made so there are results to point at.
    var query by remember { mutableStateOf(if (com.example.michi.ui.tutorial.Tutorials.replayPending("search")) "食べる" else "") }
    var results by remember { mutableStateOf<List<MichiWord>>(emptyList()) }
    var spResults by remember { mutableStateOf<List<MichiWord>>(emptyList()) }
    var isSpLoading by remember { mutableStateOf(false) }
    var selectedWordId by remember { mutableStateOf<String?>(null) }
    val allWords by wordRepository.words.collectAsState()
    var jlptResultsVersion by remember { mutableIntStateOf(0) }
    val listState = rememberLazyListState()
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        keyboard?.show()
    }

    LaunchedEffect(query) {
        val submitted = query.trim()
        // Hide stale SP rows immediately on every query change, while retaining the fast
        // JLPT-first behavior for the newly typed query.
        spResults = emptyList()
        isSpLoading = submitted.isNotEmpty()
        if (submitted.isEmpty()) {
            results = emptyList()
            isSpLoading = false
        } else {
            delay(120)
            fun matchesFullRomaji(words: List<MichiWord>): List<MichiWord> {
                if (!submitted.all { it.lowercaseChar() in 'a'..'z' || it == '\'' }) return words
                val normalized = submitted.lowercase()
                return words.filter { word ->
                    word.text.contains(submitted, ignoreCase = true) ||
                        word.reading.orEmpty().contains(submitted, ignoreCase = true) ||
                        word.meaningEn.orEmpty().contains(submitted, ignoreCase = true) ||
                        word.readingMeanings.any { group ->
                            group.reading.contains(submitted, ignoreCase = true) ||
                                kanaToRomaji(group.reading).contains(normalized) ||
                                group.meanings.any { it.contains(submitted, ignoreCase = true) }
                        } ||
                        kanaToRomaji(word.text).contains(normalized) ||
                        kanaToRomaji(word.reading.orEmpty()).contains(normalized)
                }
            }
            val kanaQuery = romajiToHiragana(submitted)
            results = withContext(Dispatchers.IO) {
                matchesFullRomaji(wordRepository.searchJlptOnlyWords(
                    query = submitted,
                    kanaQuery = kanaQuery,
                    limitPerLevel = 120
                ))
            }
            // Reset to N5 only after the new JLPT result set has loaded, not on every keystroke
            // or when the slower SP results arrive.
            jlptResultsVersion++
            // The expensive unlevelled dictionary query starts only after JLPT results are
            // already visible. SP is published atomically when the new query finishes.
            val loadedSp = withContext(Dispatchers.IO) {
                matchesFullRomaji(wordRepository.searchSpWords(
                    query = submitted,
                    kanaQuery = kanaQuery,
                    limitPerLevel = 120
                ))
            }
            spResults = loadedSp
            isSpLoading = false
        }
    }

    LaunchedEffect(jlptResultsVersion) {
        if (jlptResultsVersion > 0 && results.isNotEmpty()) listState.scrollToItem(0)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
    ) {
        AppTopBar(
            onHomeClick = onHomeClick,
            onSettingsClick = onSettingsClick,
            onSearchClick = onSearchClick
        )
        if (pick != null) Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Search · ${pick.selected.size} selected",
                fontSize = 20.sp,
                color = AppColors.TextPrimary,
                modifier = Modifier.weight(1f)
            )
            androidx.compose.material3.Button(onClick = pick.onDone) { Text("Done") }
        }

        TextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .focusRequester(focusRequester),
            placeholder = { Text("Search Japanese words") },
            singleLine = true
        )

        if (query.isBlank()) {
            // Intentionally keep the page empty until the user types at least one character.
            Spacer(Modifier.height(0.dp))
        } else if (results.isEmpty() && spResults.isEmpty() && !isSpLoading) {
            Text(
                text = "No words found",
                color = AppColors.TextSecondary,
                modifier = Modifier.padding(20.dp)
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // The tutorial points at the first result shown.
                val firstLevel = listOf(JlptLevel.N5, JlptLevel.N4, JlptLevel.N3, JlptLevel.N2, JlptLevel.N1).firstOrNull { l -> results.any { it.jlptLevel == l } }
                (listOf(JlptLevel.N5, JlptLevel.N4, JlptLevel.N3, JlptLevel.N2, JlptLevel.N1))
                    .forEach { level ->
                        val levelWords = results.filter { it.jlptLevel == level }
                        if (levelWords.isNotEmpty()) {
                            item(key = "header_${level.name}") {
                                Text(
                                    text = "${level.name} · ${levelWords.size}${if (levelWords.size == 120) "+" else ""} found",
                                    fontSize = 16.sp,
                                    color = AppColors.TextPrimary,
                                    modifier = Modifier.padding(start = 2.dp, top = 3.dp, bottom = 1.dp)
                                )
                            }
                            item(key = "words_${level.name}") {
                                if (level == firstLevel) com.example.michi.ui.tutorial.TutorialPlace("search")
                                com.example.michi.ui.components.TwoColumnMasonry(items = levelWords) { word ->
                                    SearchWordCell(
                                        word = word,
                                        modifier = Modifier.fillMaxWidth().then(if (level == firstLevel && word == levelWords.first()) Modifier.tutorialTarget("search.result") else Modifier),
                                        selected = pick?.selected?.contains(word.id) == true,
                                        onToggleReview = if (pick != null) { { pick.onToggle(word) } } else {
                                            {
                                                wordRepository.toggleReview(word.id)
                                                // Read back: adding a new word also gives it its first level (and colour).
                                                wordRepository.getWordById(word.id)?.let { updated ->
                                                    results = results.map { if (it.id == updated.id) updated else it }
                                                }
                                            }
                                        },
                                        onLongPress = { selectedWordId = word.id }
                                    )
                                }
                            }
                        }
                    }
                val spWords = spResults.filter { it.jlptLevel == JlptLevel.SP }
                if (spWords.isNotEmpty()) {
                    item(key = "header_SP") {
                        Text(
                            text = "SP · ${spWords.size}${if (spWords.size == 120) "+" else ""} found",
                            fontSize = 16.sp,
                            color = AppColors.TextPrimary,
                            modifier = Modifier.padding(start = 2.dp, top = 3.dp, bottom = 1.dp)
                        )
                    }
                    item(key = "words_SP") {
                        com.example.michi.ui.components.TwoColumnMasonry(items = spWords) { word ->
                            SearchWordCell(
                                word = word,
                                modifier = Modifier.fillMaxWidth(),
                                selected = pick?.selected?.contains(word.id) == true,
                                onToggleReview = if (pick != null) { { pick.onToggle(word) } } else {
                                    {
                                        wordRepository.toggleReview(word.id)
                                        wordRepository.getWordById(word.id)?.let { updated ->
                                            spResults = spResults.map { if (it.id == updated.id) updated else it }
                                        }
                                    }
                                },
                                onLongPress = { selectedWordId = word.id }
                            )
                        }
                    }
                }
                if (isSpLoading) {
                    item(key = "sp_loading") {
                        Text(
                            text = "Searching SP words…",
                            fontSize = 13.sp,
                            color = AppColors.TextSecondary,
                            modifier = Modifier.padding(start = 2.dp, top = 4.dp, bottom = 8.dp)
                        )
                    }
                }
            }
        }
    }

    val infoWord = selectedWordId?.let { id ->
        allWords.firstOrNull { it.id == id }
            ?: results.firstOrNull { it.id == id }
            ?: spResults.firstOrNull { it.id == id }
    }
    if (infoWord != null) {
        EntryInformationDialog(
            word = infoWord,
            onDismiss = { selectedWordId = null },
            onSrsChange = { value ->
                wordRepository.setSrs(infoWord.id, value)
                wordRepository.getWordById(infoWord.id)?.let { updated ->
                    results = results.map { if (it.id == updated.id) updated else it }
                    spResults = spResults.map { if (it.id == updated.id) updated else it }
                }
            },
            onToggleGhost = {
                wordRepository.toggleGhosted(infoWord.id)
                wordRepository.getWordById(infoWord.id)?.let { updated ->
                    results = results.map { if (it.id == updated.id) updated else it }
                    spResults = spResults.map { if (it.id == updated.id) updated else it }
                }
            }
        )
    }
}

@Composable
private fun SearchWordCell(
    word: MichiWord,
    modifier: Modifier,
    selected: Boolean = false,
    onToggleReview: () -> Unit,
    onLongPress: () -> Unit
) {
    val isGhosted = word.rawReviewLevel == VocabularyLevel.GHOSTED
    val isMastered = word.srs == WordRepository.MAX_SRS
    val locked = isGhosted || isMastered
    val background = com.example.michi.ui.components.wordBoxColor(word)
    val (fg, fg2) = com.example.michi.ui.components.wordBoxTextColors(background)

    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 96.dp)
            .background(background, RoundedCornerShape(6.dp))
            .then(if (selected) Modifier.border(3.dp, AppColors.Accent, RoundedCornerShape(6.dp)) else Modifier)
            .pointerInput(word.id, word.inReview, word.srs, selected) {
                detectTapGestures(
                    onTap = { if (!locked) onToggleReview() },
                    onLongPress = { onLongPress() }
                )
            }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = word.text,
                fontSize = if (word.text.length > 7) 14.sp else 20.sp,
                color = fg,
                modifier = Modifier.weight(1f)
            )
            if (selected || word.inReview || isGhosted || isMastered) {
                Text("✓", fontSize = 16.sp, color = fg)
            }
        }
        val readingGroups = if (com.example.michi.ui.components.singleReadingSetting()) word.readingMeanings.take(1) else word.readingMeanings
        if (readingGroups.isEmpty()) {
            if (!word.reading.isNullOrBlank()) {
                Text(word.reading, fontSize = 11.sp, color = fg2)
            }
            if (!word.meaningEn.isNullOrBlank()) {
                Text(com.example.michi.translate.translatedMeaning(word.meaningEn, word.id), fontSize = 12.sp, color = fg2)
            }
        } else {
            readingGroups.forEach { group ->
                Text(group.reading, fontSize = 11.sp, color = fg2)
                if (group.meanings.isNotEmpty()) {
                    Text(com.example.michi.translate.translatedMeaning(group.meanings.joinToString("; "), word.id), fontSize = 12.sp,
                        color = fg2)
                }
            }
        }
    }
}

/** Small local romaji-to-hiragana converter used for substring search, not formal transliteration. */
private fun romajiToHiragana(input: String): String {
    val katakanaNormalized = input.lowercase().map { ch ->
        if (ch.code in 0x30A1..0x30F6) (ch.code - 0x60).toChar() else ch
    }.joinToString("")
    val syllables = mapOf(
        "kya" to "きゃ", "kyu" to "きゅ", "kyo" to "きょ", "sha" to "しゃ", "shu" to "しゅ", "sho" to "しょ",
        "cha" to "ちゃ", "chu" to "ちゅ", "cho" to "ちょ", "nya" to "にゃ", "nyu" to "にゅ", "nyo" to "にょ",
        "hya" to "ひゃ", "hyu" to "ひゅ", "hyo" to "ひょ", "mya" to "みゃ", "myu" to "みゅ", "myo" to "みょ",
        "rya" to "りゃ", "ryu" to "りゅ", "ryo" to "りょ", "gya" to "ぎゃ", "gyu" to "ぎゅ", "gyo" to "ぎょ",
        "ja" to "じゃ", "ju" to "じゅ", "jo" to "じょ", "bya" to "びゃ", "byu" to "びゅ", "byo" to "びょ",
        "pya" to "ぴゃ", "pyu" to "ぴゅ", "pyo" to "ぴょ",
        "shi" to "し", "chi" to "ち", "tsu" to "つ", "fu" to "ふ", "ji" to "じ",
        "ka" to "か", "ki" to "き", "ku" to "く", "ke" to "け", "ko" to "こ",
        "sa" to "さ", "su" to "す", "se" to "せ", "so" to "そ", "ta" to "た", "te" to "て", "to" to "と",
        "na" to "な", "ni" to "に", "nu" to "ぬ", "ne" to "ね", "no" to "の",
        "ha" to "は", "hi" to "ひ", "he" to "へ", "ho" to "ほ", "ma" to "ま", "mi" to "み", "mu" to "む", "me" to "め", "mo" to "も",
        "ya" to "や", "yu" to "ゆ", "yo" to "よ", "ra" to "ら", "ri" to "り", "ru" to "る", "re" to "れ", "ro" to "ろ",
        "wa" to "わ", "wo" to "を", "ga" to "が", "gi" to "ぎ", "gu" to "ぐ", "ge" to "げ", "go" to "ご",
        "za" to "ざ", "zi" to "じ", "zu" to "ず", "ze" to "ぜ", "zo" to "ぞ", "da" to "だ", "di" to "ぢ", "du" to "づ", "de" to "で", "do" to "ど",
        "ba" to "ば", "bi" to "び", "bu" to "ぶ", "be" to "べ", "bo" to "ぼ", "pa" to "ぱ", "pi" to "ぴ", "pu" to "ぷ", "pe" to "ぺ", "po" to "ぽ",
        "a" to "あ", "i" to "い", "u" to "う", "e" to "え", "o" to "お"
    )
    val result = StringBuilder()
    var i = 0
    while (i < katakanaNormalized.length) {
        val c = katakanaNormalized[i]
        if (c == 'n' && i == katakanaNormalized.lastIndex) {
            result.append('ん'); i++; continue
        }
        if (c == 'n' && i + 1 < katakanaNormalized.length && katakanaNormalized[i + 1] == '\'') {
            result.append('ん'); i += 2; continue
        }
        if (c.isLetter() && c !in "aeioun" && i + 1 < katakanaNormalized.length && katakanaNormalized[i + 1] == c) {
            result.append('っ'); i++; continue
        }
        if (c == 'n' && i + 1 < katakanaNormalized.length && katakanaNormalized[i + 1] !in "aiueoyn'") {
            result.append('ん'); i++; continue
        }
        var matched = false
        for (length in 3 downTo 1) {
            if (i + length <= katakanaNormalized.length) {
                val part = katakanaNormalized.substring(i, i + length)
                val kana = syllables[part]
                if (kana != null) {
                    result.append(kana); i += length; matched = true; break
                }
            }
        }
        if (!matched) {
            // A trailing consonant can be the start of an unfinished romaji syllable.
            // Keep the preceding kana as a candidate prefix; the full romaji query is
            // checked against each candidate after the database lookup.
            val remaining = katakanaNormalized.substring(i)
            if (remaining.all { it in "bcdfghjklmnpqrstvwxyz" }) break
            result.append(c)
            i++
        }
    }
    return result.toString()
}


/** Converts kana to Hepburn-like romaji for verifying partial Latin-letter searches. */
private fun kanaToRomaji(input: String): String {
    val normalized = input.lowercase().map { ch ->
        if (ch.code in 0x30A1..0x30F6) (ch.code - 0x60).toChar() else ch
    }.joinToString("")
    val kana = mapOf(
        "きゃ" to "kya", "きゅ" to "kyu", "きょ" to "kyo", "しゃ" to "sha", "しゅ" to "shu", "しょ" to "sho",
        "ちゃ" to "cha", "ちゅ" to "chu", "ちょ" to "cho", "にゃ" to "nya", "にゅ" to "nyu", "にょ" to "nyo",
        "ひゃ" to "hya", "ひゅ" to "hyu", "ひょ" to "hyo", "みゃ" to "mya", "みゅ" to "myu", "みょ" to "myo",
        "りゃ" to "rya", "りゅ" to "ryu", "りょ" to "ryo", "ぎゃ" to "gya", "ぎゅ" to "gyu", "ぎょ" to "gyo",
        "じゃ" to "ja", "じゅ" to "ju", "じょ" to "jo", "びゃ" to "bya", "びゅ" to "byu", "びょ" to "byo",
        "ぴゃ" to "pya", "ぴゅ" to "pyu", "ぴょ" to "pyo",
        "あ" to "a", "い" to "i", "う" to "u", "え" to "e", "お" to "o",
        "か" to "ka", "き" to "ki", "く" to "ku", "け" to "ke", "こ" to "ko",
        "さ" to "sa", "し" to "shi", "す" to "su", "せ" to "se", "そ" to "so",
        "た" to "ta", "ち" to "chi", "つ" to "tsu", "て" to "te", "と" to "to",
        "な" to "na", "に" to "ni", "ぬ" to "nu", "ね" to "ne", "の" to "no",
        "は" to "ha", "ひ" to "hi", "ふ" to "fu", "へ" to "he", "ほ" to "ho",
        "ま" to "ma", "み" to "mi", "む" to "mu", "め" to "me", "も" to "mo",
        "や" to "ya", "ゆ" to "yu", "よ" to "yo", "ら" to "ra", "り" to "ri", "る" to "ru", "れ" to "re", "ろ" to "ro",
        "わ" to "wa", "を" to "wo", "ん" to "n",
        "が" to "ga", "ぎ" to "gi", "ぐ" to "gu", "げ" to "ge", "ご" to "go",
        "ざ" to "za", "じ" to "ji", "ず" to "zu", "ぜ" to "ze", "ぞ" to "zo",
        "だ" to "da", "ぢ" to "ji", "づ" to "zu", "で" to "de", "ど" to "do",
        "ば" to "ba", "び" to "bi", "ぶ" to "bu", "べ" to "be", "ぼ" to "bo",
        "ぱ" to "pa", "ぴ" to "pi", "ぷ" to "pu", "ぺ" to "pe", "ぽ" to "po",
        "ぁ" to "a", "ぃ" to "i", "ぅ" to "u", "ぇ" to "e", "ぉ" to "o", "っ" to ""
    )
    val result = StringBuilder()
    var i = 0
    while (i < normalized.length) {
        val pair = if (i + 1 < normalized.length) normalized.substring(i, i + 2) else ""
        val syllable = kana[pair]
        if (syllable != null) {
            result.append(syllable)
            i += 2
            continue
        }
        val ch = normalized[i]
        if (ch == 'っ' && i + 1 < normalized.length) {
            // Geminate the first consonant of the next syllable when possible.
            val nextPair = if (i + 2 < normalized.length) normalized.substring(i + 1, i + 3) else ""
            val next = kana[nextPair] ?: kana[normalized.substring(i + 1, i + 2)].orEmpty()
            if (next.isNotEmpty() && next[0] in "bcdfghjklmnpqrstvwxyz") result.append(next[0])
            i++
            continue
        }
        result.append(kana[ch.toString()] ?: ch.toString())
        i++
    }
    return result.toString()
}
