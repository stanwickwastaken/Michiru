// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.screens.cram

import com.example.michi.ui.tutorial.tutorialTarget
import com.example.michi.ui.components.EntryInformationDialog

import android.content.Context
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import com.example.michi.ui.components.NumberField
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import com.example.michi.translate.Button
import androidx.compose.material3.ButtonDefaults
import com.example.michi.translate.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.michi.data.model.MichiWord
import com.example.michi.data.repository.WordRepository
import com.example.michi.ui.components.rememberKept
import com.example.michi.ui.theme.AppColors

@Composable
fun CramScreen(
    wordRepository: WordRepository,
    onStartReview: (List<String>, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var refreshVersion by remember { mutableStateOf(0) }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) refreshVersion++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val preferences = remember(context) {
        context.getSharedPreferences("michi_cram_preferences", Context.MODE_PRIVATE)
    }
    var repetitionsText by remember {
        mutableStateOf(preferences.getInt("repetitions", 1).toString())
    }
    var leastMasteredText by remember(preferences) {
        mutableStateOf(preferences.getString("least_mastered_count", "0") ?: "0")
    }
    var recentlyAddedText by remember(preferences) {
        mutableStateOf(preferences.getString("recently_added_count", "10") ?: "10")
    }
    var customizeMode by rememberKept("cram.customize") { mutableStateOf(com.example.michi.ui.tutorial.Tutorials.replayPending("cram")) }   // the replayed tutorial is about this list
    var customSearching by rememberKept("cram.searching") { mutableStateOf(false) }
    var selectedCustomIds by rememberKept("cram.selected") { mutableStateOf<Set<String>>(emptySet()) }

    val repetitions = repetitionsText.toPositiveInt(1)
    val leastMasteredLimit = leastMasteredText.toIntOrNull()?.coerceAtLeast(0) ?: 0
    val recentlyAddedLimit = recentlyAddedText.toPositiveInt(10)

    // The lists are preloaded at app start and kept (CramCache): they show at once and are refreshed quietly.
    androidx.compose.runtime.LaunchedEffect(refreshVersion) { CramCache.refresh(wordRepository) }
    val data = CramCache.data
    val leastMastered = if (leastMasteredLimit == 0) data.lastSessionFailed else data.allPriorityFailed.take(leastMasteredLimit)
    val recentlyAddedCandidates = data.recentlyAddedCandidates
    val recentlyAdded: List<MichiWord> = recentlyAddedCandidates.take(recentlyAddedLimit)
    // The full list is only needed (and only loaded) in Customize mode.
    val customCandidates: List<MichiWord> = remember(refreshVersion, customizeMode) {
        if (customizeMode) wordRepository.getCustomCramCandidates() else emptyList()
    }

    fun start(ids: List<String>) {
        if (ids.isNotEmpty()) {
            onStartReview(ids, repetitions)
        }
    }

    // One step back: from the search to the selection, from there to the menu.
    androidx.activity.compose.BackHandler(enabled = customizeMode) { if (customSearching) customSearching = false else customizeMode = false }

    if (customizeMode && customSearching) {
        com.example.michi.ui.screens.dashboard.SearchScreen(
            wordRepository = wordRepository,
            onHomeClick = {}, onSettingsClick = {}, onSearchClick = {},
            pick = com.example.michi.ui.screens.dashboard.SearchPick(
                selected = selectedCustomIds,
                onToggle = { word ->
                    selectedCustomIds = if (word.id in selectedCustomIds) selectedCustomIds - word.id else selectedCustomIds + word.id
                },
                onDone = { customSearching = false }
            )
        )
        return
    }

    if (customizeMode) {
        CustomCramView(
            wordRepository = wordRepository,
            candidates = customCandidates,
            selectedIds = selectedCustomIds,
            onToggle = { id ->
                selectedCustomIds = if (id in selectedCustomIds) {
                    selectedCustomIds - id
                } else {
                    selectedCustomIds + id
                }
            },
            onBack = {
                customizeMode = false
            },
            onSearch = { customSearching = true },
            onStart = {
                val fromList = customCandidates.filter { it.id in selectedCustomIds }.map { it.id }
                // Words picked through the search that are not in the list follow, in the order picked.
                val picked = selectedCustomIds.filter { it !in fromList }
                start(fromList + picked)
            },
            modifier = modifier
        )
        return
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .verticalScroll(androidx.compose.foundation.rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        Column(Modifier.padding(bottom = 2.dp)) {
            Text(
                text = "Cram",
                fontSize = 24.sp,
                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                color = AppColors.TextPrimary
            )
            Text(
                text = "Drill elements until they stick",
                fontSize = 13.sp,
                color = AppColors.TextSecondary
            )
        }

        CramCard(
            glyph = "回",
            title = "Repetitions",
            subtitle = "Times each element comes back",
            trailing = {
                NumberField(repetitionsText, { value ->
                    repetitionsText = value.filter(Char::isDigit)
                    repetitionsText.toIntOrNull()
                        ?.takeIf { it > 0 }
                        ?.let { preferences.edit().putInt("repetitions", it).apply() }
                })
            }
        )

        CramCard(
            glyph = "失",
            title = "Recently failed",
            subtitle = "Available: ${leastMastered.size}",
            note = "0 = all failed last review",
            trailing = {
                NumberField(leastMasteredText, { value ->
                    // The field remains editable; the latest-review failed set is used.
                    leastMasteredText = value.filter(Char::isDigit)
                    preferences.edit().putString("least_mastered_count", leastMasteredText).apply()
                })
            }
        ) {
            CramStartButton(
                text = "Cram last failed",
                color = AppColors.Header,
                enabled = leastMastered.isNotEmpty(),
                onClick = { start(leastMastered.map { it.id }) }
            )
        }

        CramCard(
            glyph = "新",
            title = "Recently added",
            subtitle = "Available: ${recentlyAddedCandidates.size}",
            trailing = {
                NumberField(recentlyAddedText, {
                    recentlyAddedText = it.filter(Char::isDigit)
                    preferences.edit().putString("recently_added_count", recentlyAddedText).apply()
                })
            }
        ) {
            CramStartButton(
                text = "Cram recently added",
                color = AppColors.Header,
                enabled = recentlyAdded.isNotEmpty(),
                onClick = { start(recentlyAdded.map { it.id }) }
            )
        }

        CramCard(
            glyph = "選",
            title = "Custom",
            subtitle = "Pick the elements yourself"
        ) {
            CramStartButton(
                text = "Customize review",
                color = AppColors.Header,
                enabled = true,
                onClick = {
                    selectedCustomIds = emptySet()
                    customizeMode = true
                }
            )
        }
    }
}

/** One option of the Cram menu: a compact card with a tinted kanji badge, title, optional field and button. */
@Composable
private fun CramCard(
    glyph: String,
    title: String,
    subtitle: String,
    trailing: (@Composable () -> Unit)? = null,
    note: String? = null,
    modifier: Modifier = Modifier,
    content: (@Composable ColumnScope.() -> Unit)? = null
) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(AppColors.CardBackground, shape)
            .border(1.dp, AppColors.CardBorder, shape)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(AppColors.ButtonBackground, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(glyph, fontSize = 18.sp, color = AppColors.TextPrimary, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 16.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, color = AppColors.TextPrimary)
                Text(subtitle, fontSize = 12.sp, color = AppColors.TextSecondary, lineHeight = 15.sp)
                if (note != null) Text(note, fontSize = 12.sp, color = AppColors.TextSecondary, lineHeight = 15.sp)
            }
            if (trailing != null) {
                Spacer(Modifier.width(8.dp))
                trailing()
            }
        }
        if (content != null) content()
    }
}

@Composable
private fun CramStartButton(text: String, color: androidx.compose.ui.graphics.Color, enabled: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().height(48.dp),
        shape = RoundedCornerShape(12.dp),
        // The soft, see-through look of the settings buttons: a light tint of the accent, a thin accent outline.
        colors = ButtonDefaults.buttonColors(
            containerColor = AppColors.Accent.copy(alpha = 0.14f),
            contentColor = AppColors.TextPrimary,
            disabledContainerColor = AppColors.Accent.copy(alpha = 0.06f),
            disabledContentColor = AppColors.TextPrimary.copy(alpha = 0.38f)
        ),
        border = androidx.compose.foundation.BorderStroke(1.dp, AppColors.Accent.copy(alpha = if (enabled) 0.45f else 0.2f))
    ) {
        Text(text, fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
    }
}

@Composable
private fun CustomCramView(
    wordRepository: WordRepository,
    candidates: List<MichiWord>,
    selectedIds: Set<String>,
    onToggle: (String) -> Unit,
    onBack: () -> Unit,
    onSearch: () -> Unit,
    onStart: () -> Unit,
    modifier: Modifier = Modifier
) {
    var infoWord by remember { mutableStateOf<MichiWord?>(null) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Customize review",
                fontSize = 24.sp,
                modifier = Modifier.weight(1f)
            )

            Button(
                onClick = onSearch,
                contentPadding = PaddingValues(horizontal = 12.dp)
            ) {
                Text("Search")
            }

            Spacer(Modifier.width(8.dp))

            Button(
                onClick = onBack,
                contentPadding = PaddingValues(horizontal = 12.dp)
            ) {
                Text("Back")
            }
        }

        Spacer(Modifier.height(6.dp))

        Text(
            text = "${selectedIds.size} selected / ${candidates.size}",
            fontSize = 13.sp,
            color = AppColors.TextSecondary
        )

        Spacer(Modifier.height(10.dp))

        if (candidates.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "No entries are currently in review.",
                    color = AppColors.TextSecondary
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 12.dp)
            ) {
                items(
                    items = candidates,
                    key = { it.id }
                ) { word ->
                    val first = word.id == candidates.firstOrNull()?.id
                    if (first) com.example.michi.ui.tutorial.TutorialPlace("cram")
                    CustomWordCell(
                        modifier = if (first) Modifier.tutorialTarget("cram.word") else Modifier,
                        word = word,
                        selected = word.id in selectedIds,
                        onClick = { onToggle(word.id) },
                        onLongClick = { infoWord = word }
                    )
                }
            }
        }

        Button(
            onClick = onStart,
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            enabled = selectedIds.isNotEmpty(),
            shape = RoundedCornerShape(8.dp)
        ) {
            Text("Start custom review")
        }
    }

    infoWord?.let { selectedWord ->
        EntryInformationDialog(
            word = selectedWord,
            onDismiss = { infoWord = null },
            onSrsChange = { value ->
                wordRepository.setSrs(selectedWord.id, value)
                infoWord = wordRepository.getWordById(selectedWord.id) ?: selectedWord
            },
            onToggleGhost = {
                wordRepository.toggleGhosted(selectedWord.id)
                infoWord = wordRepository.getWordById(selectedWord.id) ?: selectedWord
            }
        )
    }
}

@Composable
private fun CustomWordCell(
    word: MichiWord,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Same level colours as the lists and the progress bars; a thick outline marks the picked ones.
    val fill = com.example.michi.ui.components.wordBoxColor(word)
    val (fg, _) = com.example.michi.ui.components.wordBoxTextColors(fill)
    Column(
        modifier = modifier
            .height(76.dp)
            .fillMaxWidth()
            .background(fill, RoundedCornerShape(6.dp))
            .then(if (selected) Modifier.border(3.dp, AppColors.Accent, RoundedCornerShape(6.dp)) else Modifier)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = word.text,
                fontSize = 19.sp,
                color = fg,
                modifier = Modifier.weight(1f)
            )

            Text(
                text = if (selected) "✓" else "",
                fontSize = 16.sp,
                color = fg
            )
        }

    }
}

private fun String.toPositiveInt(default: Int): Int =
    toIntOrNull()?.takeIf { it > 0 } ?: default

