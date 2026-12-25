package com.example.michi.ui.screens.learn

import com.example.michi.ui.tutorial.tutorialTarget
import com.example.michi.translate.translated
import com.example.michi.ui.components.EntryInformationDialog

import androidx.compose.foundation.layout.defaultMinSize

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import com.example.michi.translate.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.michi.data.model.JlptLevel
import com.example.michi.data.model.LearnCategory
import com.example.michi.data.model.MichiWord
import com.example.michi.data.model.VocabularyLevel
import com.example.michi.data.repository.WordRepository
import com.example.michi.ui.components.AppTopBar
import com.example.michi.ui.theme.AppColors

private const val SESSION_SIZE = 50

@Composable
fun LearnLevelScreen(
    wordRepository: WordRepository,
    level: JlptLevel,
    category: LearnCategory,
    onSettingsClick: () -> Unit,
    onHomeClick: () -> Unit,
    onSearchClick: (() -> Unit)? = null
) {
    val words by wordRepository.words.collectAsState()

    var selectedWordForLevel by remember {
        mutableStateOf<String?>(null)
    }

    // Replaying the word-list tutorial: the first group opens by itself, so there are words to point at.
    var expandedSession by remember {
        mutableIntStateOf(if (com.example.michi.ui.tutorial.Tutorials.replayPending("vocab.list")) 0 else -1)
    }

    val tipPrefs = androidx.compose.ui.platform.LocalContext.current.getSharedPreferences("michi_learn", android.content.Context.MODE_PRIVATE)
    var showRemoveTip by remember { mutableStateOf(false) }
    if (showRemoveTip) {
        // It opens in the middle of quick taps: only its button closes it, and only after a second, so it is not dismissed unread.
        var closable by remember { mutableStateOf(false) }
        androidx.compose.runtime.LaunchedEffect(Unit) { kotlinx.coroutines.delay(1_000); closable = true }
        AlertDialog(
            onDismissRequest = { },
            text = { Text("Remember: in Vocab, you can hold a level box (N5–N1) to remove all the unreviewed words you added.") },
            confirmButton = { TextButton(onClick = { showRemoveTip = false }, enabled = closable) { Text("Got it") } }
        )
    }

    val listState =
        rememberLazyListState()

    val levelWords =
        words.filter { word ->
            when (category) {
                LearnCategory.VOCAB -> word.jlptLevel == level &&
                    (word.kind.name == "VOCAB" || word.kind.name == "KANJI")
                LearnCategory.NAME -> word.jlptLevel == level && word.kind.name == "NAME"
            }
        }

    val sessions =
        if (levelWords.isEmpty()) {
            emptyList()
        } else {
            levelWords.chunked(
                SESSION_SIZE
            )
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
                .fillMaxWidth()
                .padding(
                    horizontal = 16.dp,
                    vertical = 14.dp
                )
        ) {
            Text(
                text =
                    "${level.name} — Vocab",
                fontSize = 24.sp
            )

            Spacer(
                modifier =
                    Modifier.height(4.dp)
            )

            Text(
                text =
                    "${levelWords.count { it.isChecked }}/${levelWords.size} in review",
                fontSize = 14.sp,
                color =
                    AppColors.TextSecondary
            )

            Spacer(
                modifier =
                    Modifier.height(12.dp)
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding =
                    PaddingValues(
                        bottom = 48.dp
                    )
            ) {
                sessions.forEachIndexed {
                        sessionIndex,
                        sessionWords ->

                    item(
                        key =
                            "session_header_$sessionIndex"
                    ) {
                        SessionHeader(
                            sessionNumber =
                                sessionIndex + 1,
                            words =
                                sessionWords,
                            expanded =
                                expandedSession ==
                                        sessionIndex,
                            onClick = {
                                expandedSession =
                                    if (
                                        expandedSession ==
                                        sessionIndex
                                    ) {
                                        -1
                                    } else {
                                        sessionIndex
                                    }
                            }
                        )
                    }

                    if (
                        expandedSession ==
                        sessionIndex
                    ) {
                        item(
                            key =
                                "session_words_$sessionIndex"
                        ) {
                            SessionWordGrid(
                                words =
                                    sessionWords,
                                onToggleReview = {
                                        word ->
                                    if (level != JlptLevel.SP && UncheckedWords.toggled(word, tipPrefs)) showRemoveTip = true
                                    wordRepository
                                        .toggleReview(
                                            word.id
                                        )
                                },
                                onLongPress = {
                                        word ->
                                    selectedWordForLevel =
                                        word.id
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    // Holding a word opens its entry; the level is chosen from its "SRS level" button.
    val heldWord = selectedWordForLevel?.let { id -> words.firstOrNull { it.id == id } }
    if (heldWord != null) {
        EntryInformationDialog(
            word = heldWord,
            onDismiss = { selectedWordForLevel = null },
            onSrsChange = { srs -> wordRepository.setSrs(heldWord.id, srs) },
            onToggleGhost = { wordRepository.toggleGhosted(heldWord.id) }
        )
    }
}

/**
 * The never-reviewed words taken off by hand since Vocab was opened. At [TIP_AT] of them the user has probably added too
 * many, and is told once that they can all be removed together.
 */
internal object UncheckedWords {
    private const val TIP_AT = 10
    private const val TIP_SHOWN = "remove_unreviewed_tip_shown"
    private val ids = HashSet<String>()

    fun clear() = ids.clear()

    /** Called as [word] is about to be put in or out of the reviews; true when the tip is due (only once ever). */
    fun toggled(word: MichiWord, prefs: android.content.SharedPreferences): Boolean {
        if (!word.inReview) { ids -= word.id; return false }
        if (word.srs != 1 || word.reviewCount != 0 || com.example.michi.data.repository.Stats.isLearned(word.id)) return false
        ids += word.id
        if (ids.size < TIP_AT || prefs.getBoolean(TIP_SHOWN, false)) return false
        prefs.edit().putBoolean(TIP_SHOWN, true).apply()
        return true
    }
}

/** The words that show a ✓, and that every count of a level includes: in review, mastered or ghosted. */
internal val MichiWord.isChecked: Boolean
    get() = inReview || srs == WordRepository.MAX_SRS || rawReviewLevel == VocabularyLevel.GHOSTED

@Composable
private fun SessionHeader(
    sessionNumber: Int,
    words: List<MichiWord>,
    expanded: Boolean,
    onClick: () -> Unit
) {
    val reviewCount =
        words.count { it.isChecked }

    Column(
        modifier = Modifier
            .fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 64.dp)
                .clickable(
                    onClick = onClick
                ),
            verticalAlignment =
                Alignment.CenterVertically
        ) {
            Column(
                modifier =
                    Modifier.weight(1f)
            ) {
                Text(
                    text =
                        "Session $sessionNumber",
                    fontSize = 19.sp
                )

                Text(
                    text =
                        "$reviewCount review / ${words.size}",
                    fontSize = 13.sp,
                    color =
                        AppColors.TextSecondary
                )
            }

            Icon(
                imageVector =
                    if (expanded) {
                        Icons.Default
                            .KeyboardArrowUp
                    } else {
                        Icons.Default
                            .KeyboardArrowDown
                    },
                contentDescription =
                    if (expanded) {
                        "Collapse session"
                    } else {
                        "Expand session"
                    }
            )
        }

        Spacer(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(
                    AppColors.TextPrimary
                )
        )
    }
}

@Composable
private fun SessionWordGrid(
    words: List<MichiWord>,
    onToggleReview:
        (MichiWord) -> Unit,
    onLongPress:
        (MichiWord) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                top = 8.dp,
                bottom = 8.dp
            ),
        verticalArrangement =
            Arrangement.spacedBy(8.dp)
    ) {
        // The words appear when a group is opened: its tutorial waits for them.
        com.example.michi.ui.tutorial.TutorialPlace("vocab.list")
        com.example.michi.ui.components.TwoColumnMasonry(items = words) { word ->
            LearnWordCell(
                word = word,
                modifier = Modifier.fillMaxWidth().then(if (word == words.first()) Modifier.tutorialTarget("vocab.word") else Modifier),
                onToggleReview = { onToggleReview(word) },
                onLongPress = { onLongPress(word) }
            )
        }
    }
}

@Composable
private fun LearnWordCell(
    word: MichiWord,
    modifier: Modifier,
    onToggleReview: () -> Unit,
    onLongPress: () -> Unit
) {
    val isGhosted =
        word.rawReviewLevel == VocabularyLevel.GHOSTED

    val isMastered =
        word.srs ==
                WordRepository.MAX_SRS

    val isLocked =
        isGhosted || isMastered

    val background = com.example.michi.ui.components.wordBoxColor(word)
    val (fg, fg2) = com.example.michi.ui.components.wordBoxTextColors(background)
    val singleReading = com.example.michi.ui.components.singleReadingSetting()

    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 72.dp)
            .background(
                color = background,
                shape =
                    RoundedCornerShape(6.dp)
            )
            .pointerInput(
                word.id,
                word.srs,
                word.inReview
            ) {
                detectTapGestures(
                    onTap = {
                        if (!isLocked) {
                            onToggleReview()
                        }
                    },
                    onLongPress = {
                        onLongPress()
                    }
                )
            }
            .padding(
                horizontal = 10.dp,
                vertical = 8.dp
            ),
        verticalArrangement =
            Arrangement.Center
    ) {
        Row(
            modifier =
                Modifier.fillMaxWidth(),
            verticalAlignment =
                Alignment.CenterVertically
        ) {
            Text(
                text = word.text,
                fontSize = if (word.text.length > 7) 14.sp else 20.sp,
                color = fg,
                maxLines = 2,
                modifier =
                    Modifier.weight(1f)
            )

            Text(
                text =
                    if (word.isChecked) {
                        "✓"
                    } else {
                        ""
                    },
                fontSize = 16.sp,
                color = fg
            )
        }

        val meaningColor = fg2
        if (word.readingMeanings.isEmpty()) {
            if (!word.reading.isNullOrBlank()) Text(word.reading, fontSize = 11.sp, color = fg2)
            if (!word.meaningEn.isNullOrBlank()) Text(com.example.michi.translate.translatedMeaning(word.meaningEn, word.id), fontSize = 12.sp, color = meaningColor, softWrap = true)
        } else {
            (if (singleReading) word.readingMeanings.take(1) else word.readingMeanings).forEach { group ->
                Text(group.reading, fontSize = 11.sp, color = fg2)
                if (group.meanings.isNotEmpty()) {
                    Text(com.example.michi.translate.translatedMeaning(group.meanings.joinToString("; "), word.id), fontSize = 12.sp, color = meaningColor, softWrap = true)
                }
            }
        }
    }
}
