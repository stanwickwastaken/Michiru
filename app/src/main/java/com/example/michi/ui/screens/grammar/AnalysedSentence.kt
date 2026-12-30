// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.screens.grammar

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.michi.MichiApp
import com.example.michi.data.model.ReviewExampleSentence
import com.example.michi.ui.screens.review.ReviewExampleSentenceItem
import com.example.michi.ui.screens.review.ReviewSentenceAnalysisScreen
import com.example.michi.ui.theme.AppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A lesson's sentence with its words to tap (their entry) and to hold (the full analysis), like the example sentences of
 * the reviews; [target] is the part that shows the lesson's grammar. [plain] stands in while the analysis is read, and for
 * a sentence that has none.
 */
@Composable
internal fun AnalysedSentence(
    ja: String, en: String, target: String, furigana: Boolean,
    modifier: Modifier = Modifier,
    speak: (String) -> Unit,
    plain: @Composable () -> Unit,
    /** The part is an expression with its own review list: its words cannot be added to the vocabulary reviews. */
    targetIsWord: Boolean = false,
    below: @Composable () -> Unit = {}   // under the sentence (its English); [plain] has its own
) {
    val context = LocalContext.current
    val words = remember { (context.applicationContext as MichiApp).wordRepository }
    // One already read shows at once; otherwise the place is kept, unseen, for the few milliseconds it takes: no jump.
    var looked by remember(ja) { mutableStateOf(false) }
    val analysis by produceState(words.cachedLessonAnalysis(ja), ja) {
        if (value == null) value = withContext(Dispatchers.IO) { words.lessonAnalysis(ja) }
        looked = true
    }
    val found = analysis
    if (found == null) {
        androidx.compose.foundation.layout.Box(Modifier.alpha(if (looked) 1f else 0f)) { plain() }
        return
    }
    val prefs = remember { context.getSharedPreferences("michi_review_settings", android.content.Context.MODE_PRIVATE) }
    var open by remember(ja) { mutableStateOf(false) }
    val say = { text: String, _: String -> speak(text) }
    Column(modifier) {
        ReviewExampleSentenceItem(
            sentence = ReviewExampleSentence(ja, en, target), wordRepository = words, analysisSentence = found,
            elementId = "lesson-${ja.hashCode()}", sentenceIndex = 1, reviewPrefs = prefs,
            defaultFurigana = furigana, furiganaResetKey = 0,
            highlightTargetForm = target.isNotBlank(), highlightReviewVocabulary = prefs.getBoolean("highlight_review_vocabulary", true),
            onPlayExample = say, onLoopExample = say, isPlaying = false, isLooping = false,
            activeEntryId = null, loopingEntryId = null, useContextGlosses = true,
            onPlayEntry = say, onLoopEntry = say,
            onSentenceLongPress = { open = true },
            fixedPart = if (targetIsWord) target else "",
            showTranslation = false
        )
        below()
    }
    // Over the lesson, which stays where it was.
    if (open) Dialog(onDismissRequest = { open = false }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        androidx.compose.material3.Surface(color = AppColors.CardBackground) {
            Column {
                // The usual top bar, as on every page; its buttons close this window first.
                com.example.michi.navigation.LocalTopBarActions.current?.let { actions ->
                    com.example.michi.ui.components.AppTopBar(
                        onHomeClick = { open = false; actions.home() },
                        onSettingsClick = { open = false; actions.settings() },
                        onSearchClick = { open = false; actions.search() }
                    )
                }
                androidx.compose.foundation.layout.Box(Modifier.weight(1f)) {
                    ReviewSentenceAnalysisScreen(sentence = found, subtitle = found.text, wordRepository = words, onBack = { open = false })
                }
            }
            com.example.michi.ui.tutorial.TutorialTips()
        }
    }
}
