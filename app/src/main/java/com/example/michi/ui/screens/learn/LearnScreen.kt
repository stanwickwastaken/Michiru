// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.screens.learn

import com.example.michi.ui.tutorial.tutorialTarget

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import com.example.michi.translate.Text
import com.example.michi.translate.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.michi.data.model.JlptLevel
import com.example.michi.data.model.LearnCategory
import com.example.michi.data.repository.WordRepository
import com.example.michi.ui.components.AppTopBar
import com.example.michi.ui.theme.AppColors

@Composable
fun LearnScreen(
    wordRepository: WordRepository,
    onSettingsClick: () -> Unit,
    onHomeClick: () -> Unit,
    onLevelClick: (
        JlptLevel,
        LearnCategory
    ) -> Unit,
    onSearchClick: (() -> Unit)? = null,
    onWordsAdded: (Int) -> Unit = {},
    onLookalikeClick: () -> Unit = {},
    onArchiveClick: (mode: String, ids: List<String>) -> Unit = { _, _ -> }
) {
    val words by wordRepository.words.collectAsState()

    val selectedCategory = LearnCategory.VOCAB

    // The amount the user typed is kept between launches.
    val learnPrefs = androidx.compose.ui.platform.LocalContext.current.getSharedPreferences("michi_learn", android.content.Context.MODE_PRIVATE)
    var newWordAmount by remember {
        mutableIntStateOf(learnPrefs.getInt("new_word_amount", 10).coerceAtLeast(1))
    }

    var showAddConfirmation by remember {
        mutableStateOf(false)
    }

    var showAmountDialog by remember {
        mutableStateOf(false)
    }

    var cleanupLevel by remember {
        mutableStateOf<JlptLevel?>(null)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
    ) {
        AppTopBar(
            onHomeClick = onHomeClick,
            onSettingsClick = onSettingsClick,
            onSearchClick = onSearchClick
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(androidx.compose.foundation.rememberScrollState())
                .navigationBarsPadding()
                .padding(
                    horizontal = 20.dp,
                    vertical = 20.dp
                )
        ) {

            com.example.michi.ui.tutorial.TutorialPlace("vocab")
            // Learn new words: tap to add, long press to choose the amount.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .tutorialTarget("vocab.add")
                    .height(84.dp)
                    .background(AppColors.LearnCram, RoundedCornerShape(14.dp))
                    .border(1.dp, AppColors.LearnAccent.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                    .combinedClickable(null, null, role = androidx.compose.ui.semantics.Role.Button,
                        onLongClickLabel = com.example.michi.translate.UiText.of("Choose amount"),
                        onLongClick = { showAmountDialog = true }) { showAddConfirmation = true },
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(text = "Learn $newWordAmount new", fontSize = 26.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                    Text(text = "Long press to choose amount", fontSize = 13.sp, color = AppColors.TextSecondary)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Look-alike kanji sits right under it.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .background(AppColors.Cram, RoundedCornerShape(14.dp))
                    .border(1.dp, AppColors.CramAccent.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                    .clickable(null, null, role = androidx.compose.ui.semantics.Role.Button, onClick = onLookalikeClick)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(40.dp).background(AppColors.CardBackground.copy(alpha = 0.75f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) { Text("未末", fontSize = 16.sp, color = AppColors.CramAccent) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Look-alike kanji", fontSize = 17.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                    Text("Tell similar kanji apart", fontSize = 13.sp, color = AppColors.TextSecondary)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Looking back over what you ghosted or mastered: unghost / unmaster what you want back.
            val archives = remember(words) {
                val ghosted = ArrayList<String>()
                val mastered = ArrayList<String>()
                for (word in words) {
                    val kind = word.kind.name
                    // JLPT words only: the others (SP) are not part of the levels.
                    if (kind != "VOCAB" && kind != "KANJI" || word.jlptLevel?.name !in setOf("N5", "N4", "N3", "N2", "N1")) continue
                    if (word.rawReviewLevel.name == "GHOSTED") ghosted += word.id
                    else if (word.srs == WordRepository.MAX_SRS) mastered += word.id
                }
                ghosted to mastered
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val archiveContext = androidx.compose.ui.platform.LocalContext.current
                val archiveReviews = remember { com.example.michi.data.repository.ArchiveReviews(archiveContext) }
                listOf(
                    listOf("Ghosted", "ghost", archives.first, AppColors.Cram, AppColors.CramAccent),
                    listOf("Mastered", "master", archives.second, AppColors.Cram, AppColors.CramAccent)
                ).forEach { entry ->
                    val label = entry[0] as String
                    val mode = entry[1] as String
                    @Suppress("UNCHECKED_CAST") val ids = entry[2] as List<String>
                    val fill = entry[3] as androidx.compose.ui.graphics.Color
                    val accent = entry[4] as androidx.compose.ui.graphics.Color
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(64.dp)
                            .background(fill, RoundedCornerShape(14.dp))
                            .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                            .clickable(null, null, enabled = ids.isNotEmpty(), role = androidx.compose.ui.semantics.Role.Button) {
                                // Words that left their list start again from zero; the least reviewed come first.
                                archiveReviews.prune((archives.first + archives.second).toSet())
                                onArchiveClick(mode, archiveReviews.order(ids, wordRepository::archivedAt))
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text("Review $label".lowercase().replaceFirstChar { it.uppercase() }, fontSize = 16.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, color = if (ids.isEmpty()) AppColors.TextSecondary else AppColors.TextPrimary)
                        Text("${ids.size} words (JLPT only)", fontSize = 12.sp, color = AppColors.TextSecondary)
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text("Levels", fontSize = 13.sp, color = AppColors.TextSecondary)
            Spacer(modifier = Modifier.height(6.dp))

            // One pass over the word list for every level's counts.
            val stats = remember(words) {
                val total = IntArray(JlptLevel.entries.size)
                val inReviewCount = IntArray(JlptLevel.entries.size)
                for (word in words) {
                    val level = word.jlptLevel ?: continue
                    val kind = word.kind.name
                    if (kind != "VOCAB" && kind != "KANJI") continue
                    val i = level.ordinal
                    total[i]++
                    if (word.inReview || (level != JlptLevel.SP && word.isChecked)) inReviewCount[i]++
                }
                total to inReviewCount
            }
            val levels = listOf(JlptLevel.N5, JlptLevel.N4, JlptLevel.N3, JlptLevel.N2, JlptLevel.N1, JlptLevel.SP)
            levels.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { level ->
                        LevelCard(
                            level = level,
                            inReview = stats.second[level.ordinal],
                            total = stats.first[level.ordinal],
                            modifier = Modifier.weight(1f).then(if (level == JlptLevel.N5) Modifier.tutorialTarget("vocab.level") else Modifier),
                            onClick = { onLevelClick(level, selectedCategory) },
                            onLongPress = { if (level != JlptLevel.SP) cleanupLevel = level }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }

    // Add new words confirmation

    if (showAddConfirmation) {
        AlertDialog(
            onDismissRequest = {
                showAddConfirmation = false
            },

            title = {
                Text("Add $newWordAmount entries?")
            },

            text = {
                Text("Add $newWordAmount new vocab entries to your review list?")
            },

            confirmButton = {
                TextButton(
                    onClick = {
                        // As many as were left: none give no XP.
                        onWordsAdded(wordRepository.addNewWords(selectedCategory, newWordAmount))

                        showAddConfirmation = false
                    }
                ) {
                    Text("Add")
                }
            },

            dismissButton = {
                TextButton(
                    onClick = {
                        showAddConfirmation = false
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    // Choose amount

    if (showAmountDialog) {
        NewWordAmountDialog(
            currentAmount = newWordAmount,

            onDismiss = {
                showAmountDialog = false
            },

            onAmountSelected = {
                newWordAmount = it
                learnPrefs.edit().putInt("new_word_amount", it).apply()
                showAmountDialog = false
            }
        )
    }

    // Remove unreviewed words

    cleanupLevel?.let { level ->

        val levelWords = words.filter { word ->
            word.jlptLevel == level &&
                (word.kind.name == "VOCAB" || word.kind.name == "KANJI")
        }

        val unreviewedWords = levelWords.filter { word ->
            word.inReview && word.srs == 1 && word.reviewCount == 0 && !com.example.michi.data.repository.Stats.isLearned(word.id)   // the same words as removeUnreviewedFromReview: not the ghosted ones
        }

        RemoveUnreviewedDialog(
            level = level,
            category = selectedCategory,
            count = unreviewedWords.size,

            onDismiss = {
                cleanupLevel = null
            },

            onConfirm = {
                wordRepository.removeUnreviewedFromReview(
                    unreviewedWords
                        .map { it.id }
                        .toSet()
                )

                cleanupLevel = null
            }
        )
    }
}

@Composable
private fun NewWordAmountDialog(
    currentAmount: Int,
    onDismiss: () -> Unit,
    onAmountSelected: (Int) -> Unit
) {
    var text by remember { mutableStateOf(currentAmount.toString()) }
    val amount = text.toIntOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose amount") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.filter(Char::isDigit).take(4) },
                label = { Text("New words per click") },
                singleLine = true,
                // A clear frame in the accent colour, thicker when typing.
                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                    unfocusedBorderColor = AppColors.Accent.copy(alpha = 0.75f),
                    focusedBorderColor = AppColors.Accent,
                    unfocusedLabelColor = AppColors.TextSecondary,
                    focusedLabelColor = AppColors.Accent
                ),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(enabled = amount != null && amount > 0, onClick = { amount?.let(onAmountSelected) }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun RemoveUnreviewedDialog(
    level: JlptLevel,
    category: LearnCategory,
    count: Int,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val categoryName = "vocabulary"

    AlertDialog(
        onDismissRequest = onDismiss,

        title = {
            Text("Remove unreviewed words?")
        },

        text = {
            if (count == 0) {
                Text(
                    "There are no $categoryName words in " +
                            "${level.name} that were added to review " +
                            "but have never been successfully reviewed."
                )
            } else {
                Text(
                    "This will remove $count $categoryName " +
                            "words from the ${level.name} review list " +
                            "because they have never been successfully " +
                            "guessed.\n\n" +
                            "Words that have been successfully reviewed " +
                            "at least once will not be removed."
                )
            }
        },

        confirmButton = {
            if (count > 0) {
                TextButton(
                    onClick = onConfirm
                ) {
                    Text("Remove $count")
                }
            }
        },

        dismissButton = {
            TextButton(
                onClick = onDismiss
            ) {
                Text("Cancel")
            }
        }
    )
}
/** One JLPT level: its name, how many words are in review, and a thin progress bar. */
@Composable
private fun LevelCard(
    level: JlptLevel,
    inReview: Int,
    total: Int,
    modifier: Modifier,
    onClick: () -> Unit,
    onLongPress: () -> Unit
) {
    val special = level == JlptLevel.SP
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .height(92.dp)
            .background(if (special) AppColors.SelectedFill else AppColors.CardBackground, shape)
            .border(1.dp, if (special) AppColors.Accent else AppColors.CardBorder, shape)
            .combinedClickable(null, null, role = androidx.compose.ui.semantics.Role.Button, onLongClick = onLongPress, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(level.name, fontSize = 26.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
            Text(
                if (special) "$inReview in review" else "$inReview/$total",
                fontSize = 14.sp,
                color = AppColors.TextSecondary
            )
        }
        if (!special) {
            Box(Modifier.fillMaxWidth().height(6.dp).background(AppColors.ProgressBackground, RoundedCornerShape(3.dp))) {
                Box(
                    Modifier.fillMaxWidth(if (total == 0) 0f else (inReview.toFloat() / total).coerceIn(0f, 1f))
                        .height(6.dp).background(AppColors.Accent, RoundedCornerShape(3.dp))
                )
            }
        } else {
            Text("Outside JLPT lists", fontSize = 12.sp, color = AppColors.TextSecondary)
        }
    }
}
