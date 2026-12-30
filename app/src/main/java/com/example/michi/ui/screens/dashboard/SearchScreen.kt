// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.screens.dashboard

import com.example.michi.ui.tutorial.tutorialTarget
import com.example.michi.ui.components.EntryInformationDialog

import androidx.compose.foundation.layout.defaultMinSize

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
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
    var query by com.example.michi.ui.components.rememberKept("search.query") { mutableStateOf(if (com.example.michi.ui.tutorial.Tutorials.replayPending("search")) "食べる" else "") }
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
            val (kanaQuery, form) = com.example.michi.data.kana.KanaText.searchQuery(submitted)
            // は is said "wa" at the end of a greeting: こんにちは is found by "konnichiwa" too.
            val asGreeting = form?.takeIf { it.endsWith("wa") }?.let { kanaQuery.dropLast(1) + "は" to it.dropLast(2) + "ha" }
            fun matches(words: List<MichiWord>, form: String?) = if (form == null) words else words.filter { word ->
                fun found(text: String?) = !text.isNullOrEmpty() && (text.contains(submitted, ignoreCase = true) ||
                    com.example.michi.data.kana.KanaText.searchForm(text).contains(form))
                found(word.text) || found(word.reading) || word.meaningEn.orEmpty().contains(submitted, ignoreCase = true) ||
                    word.readingMeanings.any { group -> found(group.reading) || group.meanings.any { it.contains(submitted, ignoreCase = true) } }
            }
            fun search(find: (String) -> List<MichiWord>): List<MichiWord> =
                (matches(find(kanaQuery), form) + asGreeting?.let { (kana, greeting) -> matches(find(kana), greeting) }.orEmpty()).distinctBy { it.id }
            results = withContext(Dispatchers.IO) {
                search { kana -> wordRepository.searchJlptOnlyWords(query = submitted, kanaQuery = kana, limitPerLevel = 120) }
            }
            // Reset to N5 only after the new JLPT result set has loaded, not on every keystroke
            // or when the slower SP results arrive.
            jlptResultsVersion++
            // The expensive unlevelled dictionary query starts only after JLPT results are
            // already visible. SP is published atomically when the new query finishes.
            val loadedSp = withContext(Dispatchers.IO) {
                search { kana -> wordRepository.searchSpWords(query = submitted, kanaQuery = kana, limitPerLevel = 120) }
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
        if (pick == null) AppTopBar(   // choosing words for a cram, the page is under that one's bar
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
            .combinedClickable(null, null, role = androidx.compose.ui.semantics.Role.Button, onLongClick = onLongPress) { if (!locked) onToggleReview() }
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
