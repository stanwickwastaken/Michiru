package com.example.michi.ui.screens.review

import com.example.michi.ui.tutorial.tutorialTarget
import com.example.michi.translate.translated
import com.example.michi.ui.components.EntryInformationDialog

import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Undo
import com.example.michi.translate.Button
import androidx.compose.material3.ButtonDefaults
import com.example.michi.translate.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import com.example.michi.translate.Text
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.michi.data.model.MichiWord
import com.example.michi.data.model.MichiWordKind
import com.example.michi.data.model.ReviewRating
import com.example.michi.data.model.ReviewExampleSentence
import com.example.michi.data.repository.ReadingSentence
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import com.example.michi.data.model.VocabularyLevel
import com.example.michi.data.repository.configureMichiTts
import com.example.michi.data.repository.safeSpeakMichiTts
import com.example.michi.data.repository.ProfileRepository
import com.example.michi.data.repository.WordRepository
import com.example.michi.ui.components.AppTopBar
import com.example.michi.ui.theme.AppColors
import kotlin.math.min
import kotlin.random.Random
import kotlinx.coroutines.delay
import java.util.Locale
import android.graphics.Paint
import com.example.michi.data.repository.JapaneseReadingAnalyzer
import com.example.michi.data.repository.StoryAnnotation
import com.example.michi.ui.screens.read.EntryInformationCard
import com.example.michi.ui.screens.read.StoryInlineControl
import com.example.michi.ui.screens.read.resolveStoryAnnotationRanges


data class ReviewHistoryEntry(
    val word: MichiWord,
    val profile: com.example.michi.data.model.UserProfile,
    val queue: List<String>,
    val againQueue: List<String>,
    val currentIndex: Int,
    val answerShown: Boolean
)

@Composable
fun ReviewScreen(
    wordRepository: WordRepository,
    profileRepository: ProfileRepository,
    onSettingsClick: () -> Unit,
    onHomeClick: () -> Unit,
    initialQueueOverride: List<String>? = null,
    repetitions: Int = 1,
    onSearchClick: (() -> Unit)? = null,
    sessionViewModel: ReviewSessionViewModel
) {
    val context = LocalContext.current
    val reviewPrefs = remember(context) {
        context.getSharedPreferences("michi_review_settings", android.content.Context.MODE_PRIVATE)
    }
    val storyPrefs = remember(context) {
        context.getSharedPreferences("michi_story_settings", android.content.Context.MODE_PRIVATE)
    }
    var useContextGlosses by remember(context) {
        mutableStateOf(storyPrefs.getBoolean("use_context_glosses", true))
    }
    // Keep the cap in Compose state so a change made in Settings is observed
    // when this destination resumes from the navigation back stack.
    var reviewLimit by remember(context) {
        mutableIntStateOf(reviewPrefs.getInt("review_limit", 50).coerceAtLeast(1))
    }
    var highlightExampleTargetForm by remember {
        mutableStateOf(reviewPrefs.getBoolean("highlight_example_target_form", true))
    }
    var showExamples by remember {
        mutableStateOf(reviewPrefs.getBoolean("show_examples_review", reviewPrefs.getBoolean("show_examples", true)))
    }
    var showAllExampleFurigana by remember {
        mutableStateOf(reviewPrefs.getBoolean("show_all_example_furigana", false))
    }

    val words by wordRepository.words.collectAsState()
    val repositoryReady by wordRepository.ready.collectAsState()

    // Settings may be changed on a destination placed above Review. Refresh them
    // when Review becomes active again.
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, reviewPrefs) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                highlightExampleTargetForm =
                    reviewPrefs.getBoolean("highlight_example_target_form", true)
                showAllExampleFurigana =
                    reviewPrefs.getBoolean("show_all_example_furigana", false)
                showExamples = reviewPrefs.getBoolean("show_examples_review", reviewPrefs.getBoolean("show_examples", true))
                reviewLimit = reviewPrefs.getInt("review_limit", 50).coerceAtLeast(1)
                useContextGlosses = storyPrefs.getBoolean("use_context_glosses", true)
                wordRepository.refreshReviewClock()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Review accepts every dictionary entry kind; scheduling state determines eligibility.
    val initialQueue =
        remember(initialQueueOverride, repetitions, reviewLimit) {
            val baseQueue =
                initialQueueOverride
                    ?: wordRepository
                        .getDueWords()
                        .filter {
                            it.inReview &&
                                it.srs in 1 until WordRepository.MAX_SRS &&
                                it.rawReviewLevel != VocabularyLevel.GHOSTED
                        }
                        .take(reviewLimit)
                        .map { it.id }

            baseQueue.flatMap { id ->
                List(
                    repetitions.coerceAtLeast(1)
                ) {
                    id
                }
            }
        }

    // The review destination owns this ViewModel. It remains alive while Search
    // or Settings is pushed above Review on the navigation back stack.
    // Fill the session queue before the first frame; doing it in an effect left one empty
    // frame that flashed "No reviews due" after tapping Review.
    val sessionStartPending = remember(sessionViewModel) {
        booleanArrayOf(sessionViewModel.initialize(initialQueue))
    }
    var queue by sessionViewModel.queue
    var againQueue by sessionViewModel.againQueue
    var currentIndex by sessionViewModel.currentIndex
    var answerShown by sessionViewModel.answerShown
    // Furigana defaults are snapshotted when Show Answer is pressed.
    var answerFuriganaDefault by remember {
        mutableStateOf(showAllExampleFurigana)
    }
    var exampleDisplaySession by remember { mutableIntStateOf(0) }

    // Freeze the valid starting queue once the repository has finished loading.
    // This keeps the denominator stable as words are reviewed or mastered.
    var sessionInitialValidQueue by sessionViewModel.sessionInitialValidQueue

    // Remove stale IDs (for example, words deleted while a review session is open).
    // Keep the current word selected where possible and clamp the index after pruning.
    LaunchedEffect(words, repositoryReady, initialQueue, initialQueueOverride) {
        val startNow = sessionViewModel.initialize(initialQueue) || sessionStartPending[0]
        sessionStartPending[0] = false
        if (startNow) {
            wordRepository.beginReviewSession()
            profileRepository.resetCombo()
        }
        if (!repositoryReady) return@LaunchedEffect

        fun isReviewEligible(word: MichiWord): Boolean =
            word.inReview &&
                word.srs in 1 until WordRepository.MAX_SRS &&
                word.rawReviewLevel != VocabularyLevel.GHOSTED

        // The repository's list itself: the screen's copy can lag behind an "undo" by a frame.
        val eligibleIds = wordRepository.words.value.asSequence()
            .filter(::isReviewEligible)
            .map { it.id }
            .toHashSet()

        if (sessionInitialValidQueue == null) {
            sessionInitialValidQueue = initialQueue.filter { it in eligibleIds }
        } else if (initialQueueOverride == null) {
            // If the review cap was raised while Settings was open above this
            // destination, add the newly admitted due entries without resetting
            // the user's current position or re-adding entries already completed.
            val startingIds = sessionInitialValidQueue.orEmpty().toHashSet()
            val additions = initialQueue.filter { it in eligibleIds && it !in startingIds }
            if (additions.isNotEmpty()) {
                sessionInitialValidQueue = sessionInitialValidQueue.orEmpty() + additions
                queue = queue + additions.filter { it !in queue && it !in againQueue }
            }
        }

        // If a word was removed, ghosted, mastered, or otherwise taken out of
        // review while this screen was open, discard it and preserve the current
        // card when possible. This also runs when the loaded dictionary is empty.
        val currentId = queue.getOrNull(currentIndex)
        val cleanedQueue = queue.filter { it in eligibleIds }
        val cleanedAgainQueue = againQueue.filter { it in eligibleIds }
        if (cleanedAgainQueue != againQueue) {
            againQueue = cleanedAgainQueue
        }
        if (cleanedQueue != queue) {
            if (cleanedQueue.isEmpty() && cleanedAgainQueue.isNotEmpty()) {
                val deferred = cleanedAgainQueue.toMutableList()
                val nextId = deferred.removeAt(Random.nextInt(deferred.size))
                queue = listOf(nextId)
                againQueue = deferred
                currentIndex = 0
            } else {
                queue = cleanedQueue
                currentIndex = currentId?.let(cleanedQueue::indexOf)?.takeIf { it >= 0 }
                    ?: currentIndex.coerceIn(0, (cleanedQueue.size - 1).coerceAtLeast(0))
                againQueue = cleanedAgainQueue
            }
            answerShown = false
        }
    }
    // While the user thinks about the front of the card, load the back (and the next card's).
    val prefetchId = queue.getOrNull(currentIndex)
    val nextPrefetchId = queue.getOrNull(currentIndex + 1)
    LaunchedEffect(prefetchId, nextPrefetchId) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            prefetchId?.let(wordRepository::prefetchCardData)
            nextPrefetchId?.let(wordRepository::prefetchCardData)
        }
    }
    var showWordInfo by remember { mutableStateOf(false) }
    var infoWordId by remember { mutableStateOf<String?>(null) }
    // An entry may only regress its SRS once during a single review session, even if Again is pressed repeatedly.
    val alreadyRegressedThisSession = sessionViewModel.alreadyRegressedThisSession
    val originalSrsByWord = sessionViewModel.originalSrsByWord
    val history = sessionViewModel.history

    val currentWord =
        queue
            .getOrNull(currentIndex)
            ?.let { id ->
                words.firstOrNull {
                    it.id == id
                }
                    // Just brought back by "undo": the list catches up a frame later.
                    ?: wordRepository.words.value.firstOrNull { it.id == id }
            }
    var sentenceAnalysisOpen by remember(currentWord?.id) { mutableStateOf(false) }

    var ttsEngine by remember {
        mutableStateOf<TextToSpeech?>(null)
    }
    var activeExampleId by remember { mutableStateOf<String?>(null) }
    var completedExampleId by remember { mutableStateOf<String?>(null) }
    var exampleLoopRequest by remember { mutableStateOf<Pair<String, String>?>(null) }
    LaunchedEffect(exampleLoopRequest) {
        val request = exampleLoopRequest ?: return@LaunchedEffect
        val repeatDelay = context.getSharedPreferences("michi_tts", android.content.Context.MODE_PRIVATE)
            .getInt("repeat_delay_ms", 0).coerceAtLeast(0).toLong()
        while (exampleLoopRequest == request) {
            completedExampleId = null
            activeExampleId = request.second
            if (!safeSpeakMichiTts(ttsEngine, request.first, request.second, context)) {
                exampleLoopRequest = null
                activeExampleId = null
                break
            }
            while (exampleLoopRequest == request && completedExampleId != request.second) delay(50L)
            if (exampleLoopRequest == request) delay(repeatDelay)
        }
    }
    fun toggleExampleSpeech(text: String, utteranceId: String, loop: Boolean) {
        if (loop) {
            if (exampleLoopRequest?.second == utteranceId) {
                exampleLoopRequest = null
                com.example.michi.data.repository.stopMichiTts(ttsEngine)
                activeExampleId = null
            } else {
                exampleLoopRequest = text to utteranceId
                com.example.michi.data.repository.stopMichiTts(ttsEngine)
            }
        } else if (exampleLoopRequest?.second == utteranceId || activeExampleId == utteranceId) {
            exampleLoopRequest = null
            com.example.michi.data.repository.stopMichiTts(ttsEngine)
            activeExampleId = null
        } else {
            exampleLoopRequest = null
            com.example.michi.data.repository.stopMichiTts(ttsEngine)
            activeExampleId = utteranceId
            if (!safeSpeakMichiTts(ttsEngine, text, utteranceId, context)) activeExampleId = null
        }
    }

    DisposableEffect(context) {
        var engine: TextToSpeech? = null

        engine =
            TextToSpeech(context) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val tts =
                        engine
                            ?: return@TextToSpeech

                    configureMichiTts(context, tts)
                    com.example.michi.data.repository.setMichiTtsListener(tts, object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) { if (utteranceId != null) activeExampleId = utteranceId }
                        override fun onDone(utteranceId: String?) {
                            if (utteranceId != null) {
                                completedExampleId = utteranceId
                                if (activeExampleId == utteranceId && exampleLoopRequest?.second != utteranceId) activeExampleId = null
                            }
                        }
                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) { onDone(utteranceId) }
                    })
                    // Only once it is connected: before that nothing can be spoken, and the first word stayed silent.
                    ttsEngine = tts
                }
            }

        onDispose {
            com.example.michi.data.repository.stopMichiTts(engine)
            engine?.shutdown()
            ttsEngine = null
        }
    }

    // Settings → Reviews → "Read the word aloud": the element is spoken when its answer shows.
    LaunchedEffect(answerShown, currentWord?.id, ttsEngine) {
        val word = currentWord ?: return@LaunchedEffect
        if (!answerShown || ttsEngine == null) return@LaunchedEffect
        if (!context.getSharedPreferences("michi_review_settings", android.content.Context.MODE_PRIVATE).getBoolean("speak_answer", true)) return@LaunchedEffect
        com.example.michi.data.repository.safeSpeakMichiTts(ttsEngine, word.reading?.takeIf { it.isNotBlank() }?.let { com.example.michi.data.repository.firstPronunciation(it) } ?: word.text, "answer-${word.id}", context)
    }

    fun showNextAfterAction(
        word: MichiWord,
        rating: ReviewRating
    ) {
        history.add(
            ReviewHistoryEntry(
                word = word,
                profile = profileRepository.profile.value,
                queue = queue,
                againQueue = againQueue,
                currentIndex = currentIndex,
                answerShown = answerShown
            )
        )

        if (word.id !in originalSrsByWord) originalSrsByWord[word.id] = word.srs
        val originalSrs = originalSrsByWord[word.id] ?: word.srs
        val afterAgain = rating != ReviewRating.AGAIN && word.id in alreadyRegressedThisSession
        val regressSrsNow = rating != ReviewRating.AGAIN || word.id !in alreadyRegressedThisSession
        wordRepository.applyReviewAction(
            wordId = word.id,
            rating = rating,
            regressSrs = regressSrsNow,
            originalSrs = originalSrs,
            afterAgain = afterAgain
        )
        if (rating == ReviewRating.AGAIN && word.id !in alreadyRegressedThisSession) {
            alreadyRegressedThisSession.add(word.id)
        }

        profileRepository.recordReview(rating)
        if (rating == ReviewRating.AGAIN) {
            wordRepository.recordCramAgain(word.id)
        }

        val oldIndex = currentIndex
        val remaining = queue.toMutableList()
        remaining.removeAt(oldIndex)

        if (rating == ReviewRating.AGAIN) {
            // A failed card comes back after 70% of the cards still waiting (at the very end
            // when it was the last one).
            val waiting = (remaining.size - oldIndex).coerceAtLeast(0)
            val insertAt = (oldIndex + kotlin.math.ceil(waiting * 0.7).toInt()).coerceIn(0, remaining.size)
            remaining.add(insertAt, word.id)
        }

        val deferred = againQueue.toMutableList()
        if (remaining.isNotEmpty()) {
            queue = remaining
            currentIndex = if (oldIndex < remaining.size) oldIndex else 0
            againQueue = deferred
        } else if (deferred.isNotEmpty()) {
            val nextId = deferred.removeAt(Random.nextInt(deferred.size))
            queue = listOf(nextId)
            currentIndex = 0
            againQueue = deferred
        } else {
            queue = emptyList()
            currentIndex = 0
            againQueue = emptyList()
        }

        answerShown = false
    }

    fun markCurrentAsMastered() {
        val word = currentWord ?: return

        history.add(
            ReviewHistoryEntry(
                word = word,
                profile = profileRepository.profile.value,
                queue = queue,
                againQueue = againQueue,
                currentIndex = currentIndex,
                answerShown = answerShown
            )
        )

        wordRepository.markAsMastered(word.id)

        val remaining = queue.toMutableList()
        remaining.removeAt(currentIndex)

        if (remaining.isNotEmpty()) {
            queue = remaining
            currentIndex = min(currentIndex, remaining.lastIndex)
        } else if (againQueue.isNotEmpty()) {
            val deferred = againQueue.toMutableList()
            val nextId = deferred.removeAt(Random.nextInt(deferred.size))
            queue = listOf(nextId)
            againQueue = deferred
            currentIndex = 0
        } else {
            queue = emptyList()
            currentIndex = 0
        }

        answerShown = false
    }

    /**
     * Ghost, removal or level change made on the card's own entry. When it takes the card out of the reviews, the box
     * closes, the next card shows and "undo" brings everything back; the count goes on as for an answer.
     */
    fun changeCurrentEntry(change: () -> Unit) {
        val word = currentWord ?: return change()
        val entry = ReviewHistoryEntry(word, profileRepository.profile.value, queue, againQueue, currentIndex, answerShown)
        change()
        val after = wordRepository.getWordById(word.id)
        if (after != null && after.inReview && after.srs in 1 until WordRepository.MAX_SRS &&
            after.rawReviewLevel != VocabularyLevel.GHOSTED) return
        history.add(entry)
        showWordInfo = false

        val remaining = queue.toMutableList()
        remaining.remove(word.id)
        if (remaining.isNotEmpty()) {
            queue = remaining
            currentIndex = min(currentIndex, remaining.lastIndex)
        } else if (againQueue.isNotEmpty()) {
            val deferred = againQueue.toMutableList()
            queue = listOf(deferred.removeAt(Random.nextInt(deferred.size)))
            againQueue = deferred
            currentIndex = 0
        } else {
            queue = emptyList()
            currentIndex = 0
        }
        answerShown = false
    }

    fun undoLastAction() {
        // From the answer: back to its own question first, then to the card before.
        if (answerShown) { answerShown = false; return }
        val previous =
            history.removeLastOrNull()
                ?: run { answerShown = false; return }

        wordRepository.restoreWord(
            previous.word
        )

        profileRepository.restore(previous.profile)

        queue = previous.queue
        againQueue = previous.againQueue
        currentIndex = previous.currentIndex
        answerShown = false
    }

    // The phone's back button does what the arrow of this page does; it leaves only where there is nothing to go back to.
    BackHandler(enabled = currentWord != null && (answerShown || history.isNotEmpty())) { undoLastAction() }

    Column(
        modifier = Modifier
            .fillMaxSize()
    ) {
        /*
         * Same top bar used by the main dashboard.
         */
        AppTopBar(
            onHomeClick = {
                onHomeClick()
            },
            onSettingsClick = onSettingsClick,
            onSearchClick = onSearchClick
        )

        if (!sentenceAnalysisOpen) {
            /*
             * Small control row underneath the dashboard bar.
             */
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                contentAlignment = Alignment.Center
            ) {
                val validStartingQueue = sessionInitialValidQueue.orEmpty()
                val totalValidReviews = validStartingQueue.size
                val startingIds = validStartingQueue.toHashSet()
                val remainingValidReviews = queue.count { id -> id in startingIds } +
                    againQueue.count { id -> id in startingIds }
                val completedReviews = (totalValidReviews - remainingValidReviews).coerceIn(0, totalValidReviews)
                val displayedReviewNumber = if (currentWord != null) {
                    (completedReviews + 1).coerceAtMost(totalValidReviews)
                } else {
                    completedReviews
                }
                Text(
                    text = "$displayedReviewNumber/$totalValidReviews",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = AppColors.TextPrimary,
                    textAlign = TextAlign.Center
                )

                if (history.isNotEmpty() || answerShown) {
                    IconButton(
                        onClick = {
                            undoLastAction()
                        },
                        modifier = Modifier.align(Alignment.CenterStart)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Undo,
                            contentDescription = com.example.michi.translate.UiText.of("Undo"),
                            tint = AppColors.TextPrimary
                        )
                    }
                }
            }

        }

        /*
         * Main review content.
         */
        if (currentWord == null) {
            EmptyReviewState(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )
        } else {
            // Ready at once when prefetched; otherwise the word, reading and meaning show first
            // and the examples follow, without blocking the screen.
            var card by remember(currentWord.id, wordRepository) {
                mutableStateOf(wordRepository.cachedCardData(currentWord.id))
            }
            LaunchedEffect(currentWord.id, repositoryReady) {
                if (card == null) card = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    wordRepository.loadCardData(currentWord.id)
                }
            }
            val exampleSentences = card?.examples.orEmpty()
            ReviewContent(
                word = currentWord,
                wordRepository = wordRepository,
                answerShown = answerShown,
                exampleSentences = exampleSentences,
                elementId = currentWord.id,
                reviewPrefs = reviewPrefs,
                showAllExampleFurigana = answerFuriganaDefault,
                furiganaResetKey = exampleDisplaySession,
                highlightExampleTargetForm = highlightExampleTargetForm,
                onToggleAllExampleFurigana = {
                    showAllExampleFurigana = !showAllExampleFurigana
                    answerFuriganaDefault = showAllExampleFurigana
                    reviewPrefs.edit()
                        .putBoolean("show_all_example_furigana", showAllExampleFurigana)
                        .apply()
                },
                onPlayExample = { text, utteranceId -> toggleExampleSpeech(text, utteranceId, false) },
                onLoopExample = { text, utteranceId -> toggleExampleSpeech(text, utteranceId, true) },
                onPlayEntry = { text, utteranceId -> toggleExampleSpeech(text, utteranceId, false) },
                onLoopEntry = { text, utteranceId -> toggleExampleSpeech(text, utteranceId, true) },
                activeExampleId = activeExampleId,
                loopingExampleId = exampleLoopRequest?.second,
                onSentenceAnalysisRequest = { example ->
                    card?.analysis(currentWord.id, example.sentenceJa)
                        ?: com.example.michi.data.repository.ReadingSentence(
                            id = "review-example-${ currentWord.id }-${example.sentenceJa.hashCode()}",
                            text = example.sentenceJa,
                            translationEn = example.sentenceEn,
                            annotations = emptyList()
                        )
                },
                onWordClick = { infoWordId = currentWord.id; showWordInfo = true },
                onDashboardHomeClick = onHomeClick,
                onDashboardSettingsClick = onSettingsClick,
                onDashboardSearchClick = onSearchClick,
                onSentenceAnalysisVisibilityChanged = { sentenceAnalysisOpen = it },
                showExamples = showExamples,
                useContextGlosses = useContextGlosses,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )
        }

        if (!sentenceAnalysisOpen) {
            /*
             * Fixed bottom review controls.
             *
             * Weight is applied HERE, directly inside the Row,
             * rather than inside ReviewButton. This avoids the
             * RowColumnParentData compiler error.
             */
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                if (currentWord != null && !answerShown) {
                    Button(
                        onClick = {
                            answerFuriganaDefault = showAllExampleFurigana
                            exampleDisplaySession++
                            answerShown = true
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 8.dp)
                            .height(54.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AppColors.Header,
                            contentColor = Color.White
                        )
                    ) {
                        Text(
                            text = "Show Answer",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else if (currentWord != null && answerShown) {
                    Button(
                        onClick = { markCurrentAsMastered() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 8.dp)
                            .height(44.dp),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AppColors.Mastered,
                            contentColor = AppColors.TextPrimary
                        )
                    ) {
                        Text(
                            text = "Mark as mastered",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                ReviewButtonRow(
                    wordRepository = wordRepository,
                    currentWord = currentWord,
                    enabled = currentWord != null && answerShown,
                    onAgain = {
                    currentWord?.let {
                        showNextAfterAction(
                            it,
                            ReviewRating.AGAIN
                        )
                    }
                },
                onHard = {
                    currentWord?.let {
                        showNextAfterAction(
                            it,
                            ReviewRating.HARD
                        )
                    }
                },
                onGood = {
                    currentWord?.let {
                        showNextAfterAction(
                            it,
                            ReviewRating.GOOD
                        )
                    }
                },
                onEasy = {
                    currentWord?.let {
                        showNextAfterAction(
                            it,
                            ReviewRating.EASY
                        )
                    }
                }
                )
            }
        }
    }

    if (showWordInfo && infoWordId != null) {
        val infoWord = wordRepository.getWordById(infoWordId!!) ?: currentWord
        if (infoWord != null) {
        EntryInformationDialog(
            word = infoWord,
            onDismiss = { showWordInfo = false },
            onSrsChange = { value ->
                if (infoWord.id == currentWord?.id) changeCurrentEntry { wordRepository.setSrs(infoWord.id, value) }
                else wordRepository.setSrs(infoWord.id, value)
            },
            onToggleGhost = {
                if (infoWord.id == currentWord?.id) changeCurrentEntry { wordRepository.toggleGhosted(infoWord.id) }
                else wordRepository.toggleGhosted(infoWord.id)
            }
        )
        }
    }
}

private fun firstThreeMeanings(value: String?): String {
    if (value.isNullOrBlank()) return value.orEmpty()
    return value.split(Regex("""\s*[;；]\s*"""))
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .take(3)
        .joinToString("; ")
}

@Composable
internal fun ReviewContent(
    word: MichiWord,
    wordRepository: WordRepository,
    answerShown: Boolean,
    exampleSentences: List<ReviewExampleSentence>,
    elementId: String,
    reviewPrefs: android.content.SharedPreferences,
    showAllExampleFurigana: Boolean,
    furiganaResetKey: Int,
    highlightExampleTargetForm: Boolean,
    onToggleAllExampleFurigana: () -> Unit,
    onPlayExample: (String, String) -> Unit,
    onLoopExample: (String, String) -> Unit,
    onPlayEntry: (String, String) -> Unit,
    onLoopEntry: (String, String) -> Unit,
    activeExampleId: String?,
    loopingExampleId: String?,
    onSentenceAnalysisRequest: (ReviewExampleSentence) -> ReadingSentence?,
    onWordClick: () -> Unit,
    onDashboardHomeClick: () -> Unit,
    onDashboardSettingsClick: () -> Unit,
    onDashboardSearchClick: (() -> Unit)?,
    onSentenceAnalysisVisibilityChanged: (Boolean) -> Unit,
    showExamples: Boolean = true,
    useContextGlosses: Boolean = false,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    var highlightReviewVocabulary by remember(elementId, reviewPrefs) {
        mutableStateOf(reviewPrefs.getBoolean("highlight_review_vocabulary", true))
    }
    var selectedAnalysisSentence by remember(elementId) { mutableStateOf<ReadingSentence?>(null) }
    var activePopupSentenceIndex by remember(elementId) { mutableIntStateOf(-1) }
    // Replaying the tutorial of the sentence analysis: that of the first example opens by itself.
    LaunchedEffect(answerShown, exampleSentences) {
        if (answerShown && com.example.michi.ui.tutorial.Tutorials.replayPending("analysis"))
            exampleSentences.firstOrNull()?.let { selectedAnalysisSentence = onSentenceAnalysisRequest(it) }
    }
    LaunchedEffect(selectedAnalysisSentence) {
        onSentenceAnalysisVisibilityChanged(selectedAnalysisSentence != null)
    }
    DisposableEffect(Unit) {
        onDispose { onSentenceAnalysisVisibilityChanged(false) }
    }

    selectedAnalysisSentence?.let { selected ->
        // Keep analysis in the existing Review content host, like story analysis.
        // This avoids a second Dialog window, duplicate top bar and status-bar tint.
        ReviewSentenceAnalysisScreen(
            sentence = selected,
            subtitle = word.text,
            wordRepository = wordRepository,
            onBack = { selectedAnalysisSentence = null }
        )
        return
    }

    Column(
        modifier = modifier
            .verticalScroll(scrollState)
            .padding(
                horizontal = 20.dp,
                vertical = 12.dp
            ),
        horizontalAlignment =
            Alignment.CenterHorizontally
    ) {
        Spacer(
            modifier = Modifier.height(16.dp)
        )

        SelectionContainer {
            Text(
                text = word.text,
                modifier = Modifier.clickable(onClick = onWordClick),
                fontSize = when {
                    word.text.length > 10 -> 30.sp
                    word.text.length > 7 -> 38.sp
                    word.text.length > 5 -> 46.sp
                    else -> 54.sp
                },
                maxLines = 2,
                fontWeight = FontWeight.Bold,
                color = AppColors.TextPrimary,
                textAlign = TextAlign.Center
            )
        }

        Spacer(
            modifier = Modifier.height(24.dp)
        )

        if (answerShown) {
            SelectionContainer {
                Text(
                    text = word.reading ?: "—",
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Medium,
                    color = AppColors.TextPrimary,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(
                modifier = Modifier.height(14.dp)
            )

            SelectionContainer {
                Text(
                    text = com.example.michi.translate.translatedMeaning(firstThreeMeanings(word.meaningEn), word.id),
                    fontSize = 27.sp,
                    color = AppColors.TextPrimary,
                    textAlign = TextAlign.Center
                )
            }

            if (showExamples && exampleSentences.isNotEmpty()) {
                Spacer(Modifier.height(20.dp))
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Examples",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = AppColors.TextPrimary
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            // Same compact vocabulary-highlight switch used by Stories.
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .border(1.5.dp, AppColors.Hint, androidx.compose.foundation.shape.CircleShape)
                                    .clickable {
                                        highlightReviewVocabulary = !highlightReviewVocabulary
                                        reviewPrefs.edit().putBoolean("highlight_review_vocabulary", highlightReviewVocabulary).apply()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (highlightReviewVocabulary) {
                                    Box(Modifier.size(16.dp).background(Color(0xFF36C6CF), androidx.compose.foundation.shape.CircleShape))
                                }
                            }
                            TextButton(onClick = onToggleAllExampleFurigana) {
                                Text(
                                    text = if (showAllExampleFurigana) "あ  Hide all" else "あ  Show all",
                                    color = AppColors.TextPrimary,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                    exampleSentences.forEachIndexed { index, sentence ->
                        ReviewExampleSentenceItem(
                            sentence = sentence,
                            wordRepository = wordRepository,
                            analysisSentence = onSentenceAnalysisRequest(sentence),
                            elementId = elementId,
                            sentenceIndex = index,
                            reviewPrefs = reviewPrefs,
                            defaultFurigana = showAllExampleFurigana,
                            furiganaResetKey = furiganaResetKey,
                            highlightTargetForm = highlightExampleTargetForm,
                            highlightReviewVocabulary = highlightReviewVocabulary,
                            onPlayExample = onPlayExample,
                            onLoopExample = onLoopExample,
                            isPlaying = activeExampleId == "review-example-${elementId}-${index}",
                            isLooping = loopingExampleId == "review-example-${elementId}-${index}",
                            activeEntryId = activeExampleId,
                            loopingEntryId = loopingExampleId,
                            useContextGlosses = useContextGlosses,
                            onPlayEntry = onPlayEntry,
                            onLoopEntry = onLoopEntry,
                            onSentenceLongPress = { selectedAnalysisSentence = onSentenceAnalysisRequest(sentence) }
                        )
                    }
                }
            }
            if (answerShown && showExamples && exampleSentences.isNotEmpty()) {
                com.example.michi.ui.tutorial.SentencePage(elementId)
                com.example.michi.ui.components.BoxRoom()
            } else Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
internal fun ReviewExampleSentenceItem(
    sentence: ReviewExampleSentence,
    wordRepository: WordRepository,
    analysisSentence: ReadingSentence?,
    elementId: String,
    sentenceIndex: Int,
    reviewPrefs: android.content.SharedPreferences,
    defaultFurigana: Boolean,
    furiganaResetKey: Int,
    highlightTargetForm: Boolean,
    highlightReviewVocabulary: Boolean,
    onPlayExample: (String, String) -> Unit,
    onLoopExample: (String, String) -> Unit,
    isPlaying: Boolean,
    isLooping: Boolean,
    activeEntryId: String?,
    loopingEntryId: String?,
    useContextGlosses: Boolean,
    onPlayEntry: (String, String) -> Unit,
    onLoopEntry: (String, String) -> Unit,
    onSentenceLongPress: () -> Unit,
    /** Part of the sentence (the expression a lesson teaches) whose words have no "add to reviews" button. */
    fixedPart: String = "",
    showTranslation: Boolean = true   // off where the English is already on screen
) {
    var showFurigana by remember(elementId, sentenceIndex, defaultFurigana, furiganaResetKey) {
        mutableStateOf(defaultFurigana)
    }
    var translationVisible by remember(elementId, sentenceIndex) {
        mutableStateOf(false)
    }
    var selectedAnnotation by remember(elementId, sentenceIndex) { mutableStateOf<StoryAnnotation?>(null) }
    var selectedEntryPopupOffsetPx by remember(elementId, sentenceIndex) { mutableIntStateOf(0) }
    var showEntryDetails by remember(elementId, sentenceIndex) { mutableStateOf(false) }
    val density = LocalDensity.current
    // A box opened in another sentence closes this one: its word must not stay highlighted either.
    val me = remember { Any() }
    val popupActive = com.example.michi.ui.components.OpenBox.owner === me
    LaunchedEffect(popupActive) { if (!popupActive) { selectedAnnotation = null; showEntryDetails = false } }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val firstExample = sentenceIndex == 0
            if (firstExample) com.example.michi.ui.tutorial.TutorialPlace("review")
            Box(
                modifier = Modifier.size(44.dp).offset(y = 8.dp).padding(end = 2.dp)
                    .then(if (firstExample) Modifier.tutorialTarget("review.play") else Modifier),
                contentAlignment = Alignment.Center
            ) {
                StoryInlineControl(
                    kind = when { isLooping -> "loop"; isPlaying -> "pause"; else -> "play" },
                    onClick = { onPlayExample(sentence.sentenceJa, "review-example-${elementId}-${sentenceIndex}") },
                    onDoubleClick = { onLoopExample(sentence.sentenceJa, "review-example-${elementId}-${sentenceIndex}") },
                    controlSize = 30.dp,
                    glyphSize = 21.dp,
                    color = AppColors.TextSecondary
                )
            }
            // A shorter hold than the system's.
            Box(Modifier.weight(1f)) { com.example.michi.ui.components.QuickHold {
            ReviewJapaneseSentence(
                sentence = sentence,
                analysisSentence = analysisSentence,
                showFurigana = showFurigana,
                highlightTargetForm = highlightTargetForm,
                highlightReviewVocabulary = highlightReviewVocabulary,
                wordRepository = wordRepository,
                selectedAnnotation = selectedAnnotation,
                modifier = Modifier.fillMaxWidth().then(if (firstExample) Modifier.tutorialTarget("review.example") else Modifier),
                onElementClick = { annotation, glyphBottomPx ->
                    // Selecting another annotation replaces the current card in one tap.
                    selectedAnnotation = if (selectedAnnotation == annotation) null else annotation
                    selectedEntryPopupOffsetPx = glyphBottomPx.toInt() + with(density) { 8.dp.roundToPx() }
                    showEntryDetails = false
                    com.example.michi.ui.components.OpenBox.owner = me
                    if (selectedAnnotation != null && reviewPrefs.getBoolean("auto_read_entries", false)) {
                        onPlayEntry(com.example.michi.data.repository.SpokenForm.of(annotation), "review-entry-${elementId}-${sentenceIndex}-${annotation.start}")
                    }
                },
                onSentenceLongPress = onSentenceLongPress
            )
            } }
            Text(
                text = "あ",
                modifier = Modifier
                    .clickable {
                        showFurigana = !showFurigana
                    }
                    .padding(start = 9.dp, top = 2.dp, bottom = 2.dp)
                    .offset(y = 8.dp),
                color = if (showFurigana) AppColors.Accent else AppColors.TextSecondary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
            if (popupActive) selectedAnnotation?.let { annotation ->
                val regularWord = annotation.entryId?.let(wordRepository::getWordById)
                val spEntry = annotation.spProposal
                if (regularWord != null || spEntry != null ||
                    (!annotation.meaningEn.isNullOrBlank() && !annotation.entryId.isNullOrBlank()) ||
                    (!annotation.contextId.isNullOrBlank() && !annotation.contextualMeaningEn.isNullOrBlank())) {
                    val utteranceId = "review-entry-${elementId}-${sentenceIndex}-${annotation.start}"
                    Popup(
                        // Anchor the card below the selected glyph, as Stories does.
                        // Popup is outside the Row's measurement, so it cannot move text.
                        alignment = Alignment.TopStart,
                        offset = IntOffset(0, selectedEntryPopupOffsetPx),
                        onDismissRequest = { selectedAnnotation = null },
                        properties = PopupProperties(focusable = false, dismissOnClickOutside = false)
                    ) {
                        Surface(
                            modifier = Modifier.widthIn(max = 360.dp),
                            color = Color.White,
                            shape = RoundedCornerShape(10.dp),
                            shadowElevation = 8.dp
                        ) {
                            EntryInformationCard(
                                annotation = annotation,
                                regularWord = regularWord,
                                spEntry = spEntry,
                                wordRepository = wordRepository,
                                useContextGlosses = useContextGlosses,
                                isPlaying = activeEntryId == utteranceId,
                                isLooping = loopingEntryId == utteranceId,
                                onPlay = { pronunciation -> onPlayEntry(pronunciation, utteranceId) },
                                onDoublePlay = { pronunciation -> onLoopEntry(pronunciation, utteranceId) },
                                addable = fixedPart.isEmpty() || sentence.sentenceJa.indexOf(fixedPart).let { at ->
                                    at < 0 || annotation.end <= at || annotation.start >= at + fixedPart.length },
                                onOpenDetails = { if (regularWord != null) showEntryDetails = true }
                            )
                        }
                    }
                }
            }
        }

        selectedAnnotation?.let { annotation ->
            val detailsWord = selectedAnnotation?.entryId?.let(wordRepository::getWordById)
            if (showEntryDetails && detailsWord != null) {
                EntryInformationDialog(
                    word = detailsWord,
                    onDismiss = { showEntryDetails = false },
                    onSrsChange = { wordRepository.setSrs(detailsWord.id, it) },
                    onToggleGhost = { wordRepository.toggleGhosted(detailsWord.id) }
                )
            }
        }

        if (showTranslation) {
            // Hidden and shown are the same text, laid out identically: only the colours change, so revealing it moves nothing.
            val concealedColor = AppColors.ProgressBackground
            SelectionContainer {
                Text(
                    text = translated(sentence.sentenceEn),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (translationVisible) Color.Transparent else concealedColor, RoundedCornerShape(4.dp))
                        .clickable { translationVisible = !translationVisible }
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = if (translationVisible) AppColors.TextSecondary else concealedColor,
                    textAlign = TextAlign.Start
                )
            }
        }
    }
}

@Composable
private fun ReviewJapaneseSentence(
    sentence: ReviewExampleSentence,
    analysisSentence: ReadingSentence?,
    showFurigana: Boolean,
    highlightTargetForm: Boolean,
    highlightReviewVocabulary: Boolean,
    wordRepository: WordRepository,
    selectedAnnotation: StoryAnnotation?,
    modifier: Modifier = Modifier,
    onElementClick: (StoryAnnotation, Float) -> Unit,
    onSentenceLongPress: () -> Unit
) {
    val density = LocalDensity.current
    val topPadding = 17.dp
    val tokens = remember(sentence.sentenceJa, showFurigana) {
        if (showFurigana) JapaneseReadingAnalyzer.tokenize(sentence.sentenceJa) else emptyList()
    }
    var textLayout by remember(sentence.sentenceJa) { mutableStateOf<TextLayoutResult?>(null) }
    val sourceAnnotations = analysisSentence?.annotations.orEmpty()
    val resolvedAnnotationRanges = remember(sentence.sentenceJa, sourceAnnotations) {
        resolveStoryAnnotationRanges(sentence.sentenceJa, sourceAnnotations)
    }
    val annotationRanges = remember(sentence.sentenceJa, sourceAnnotations, resolvedAnnotationRanges) {
        sourceAnnotations.mapIndexedNotNull { index, annotation ->
            resolvedAnnotationRanges[index]?.let { (start, end) ->
                Triple(annotation, start, end)
            }
        }
    }
    val annotatedSentence = remember(sentence.sentenceJa, sentence.targetForm, highlightTargetForm, highlightReviewVocabulary, annotationRanges, selectedAnnotation, wordRepository, wordRepository.reviewVersion.intValue) {
        buildAnnotatedString {
            var cursor = 0
            annotationRanges.sortedBy { it.second }.forEach { (annotation, start, end) ->
                if (start < cursor || end > sentence.sentenceJa.length) return@forEach
                append(sentence.sentenceJa.substring(cursor, start))
                val annotationStart = length
                val isSelected = selectedAnnotation == annotation
                val regularWord = annotation.entryId?.let(wordRepository::getWordById)
                val effectiveLevel = regularWord?.jlptLevel?.name ?: annotation.matchedLevel
                    ?: if (annotation.kind.equals("vocab", true) || annotation.matchedKind.equals("vocab", true)) "SP" else null
                val isName = regularWord?.kind == MichiWordKind.NAME ||
                    annotation.kind.equals("name", true) || annotation.matchedKind.equals("name", true)
                val isVocabulary = !isName && annotation.contextVocab == true &&
                    effectiveLevel in wordRepository.highlightLevels()
                val spanStyle = when {
                    isSelected -> SpanStyle(color = AppColors.HighlightText, background = AppColors.Highlight)
                    highlightReviewVocabulary && isVocabulary && wordRepository.isEntryInReview(annotation.entryId, annotation.spProposal?.id, annotation.spProposal?.text ?: annotation.matchedText ?: annotation.lemma) -> SpanStyle(color = AppColors.InReviewGreen)
                    highlightReviewVocabulary && isVocabulary -> SpanStyle(color = AppColors.LinkBlue)
                    else -> SpanStyle()
                }
                withStyle(spanStyle) { append(sentence.sentenceJa.substring(start, end)) }
                addStringAnnotation("review_element", annotationRanges.indexOfFirst { it.first == annotation }.toString(), annotationStart, length)
                cursor = end
            }
            append(sentence.sentenceJa.substring(cursor))
            if (highlightTargetForm && sentence.targetForm.isNotBlank()) {
                var from = 0
                while (from < length) {
                    val found = sentence.sentenceJa.indexOf(sentence.targetForm, from)
                    if (found < 0) break
                    val overlapsSelected = selectedAnnotation?.let { selected ->
                        annotationRanges.firstOrNull { it.first == selected }?.let { (_, selectedStart, selectedEnd) ->
                            found < selectedEnd && found + sentence.targetForm.length > selectedStart
                        }
                    } == true
                    if (!overlapsSelected) {
                        addStyle(SpanStyle(color = AppColors.StudiedPart), found, found + sentence.targetForm.length)
                    }
                    from = found + sentence.targetForm.length
                }
            }
        }
    }

    Box(modifier = modifier) {
        Text(
            text = annotatedSentence,
            modifier = Modifier.fillMaxWidth().padding(top = topPadding)
                .pointerInput(annotatedSentence, annotationRanges) {
                    detectTapGestures(
                        onLongPress = { onSentenceLongPress() },
                        onTap = { point ->
                            val layout = textLayout ?: return@detectTapGestures
                            val verticalTolerance = with(density) { 4.dp.toPx() }
                            val horizontalTolerance = with(density) { 8.dp.toPx() }
                            val selected = annotationRanges.mapNotNull { candidate ->
                                val (_, start, end) = candidate
                                val distance = (start until end).map { charOffset ->
                                    val bounds = layout.getBoundingBox(charOffset)
                                    if (point.y < bounds.top - verticalTolerance ||
                                        point.y > bounds.bottom + verticalTolerance) Float.POSITIVE_INFINITY
                                    else when {
                                        point.x < bounds.left -> bounds.left - point.x
                                        point.x > bounds.right -> point.x - bounds.right
                                        else -> 0f
                                    }
                                }.minOrNull() ?: Float.POSITIVE_INFINITY
                                if (distance <= horizontalTolerance) candidate to distance else null
                            }.minByOrNull { it.second }?.first
                            selected?.let { candidate ->
                                val (_, start, end) = candidate
                                val glyphBottom = (start until end).map(layout::getBoundingBox).maxOfOrNull { it.bottom }
                                    ?: 0f
                                onElementClick(candidate.first, with(density) { topPadding.toPx() } + glyphBottom)
                            }
                        }
                    )
                },
            fontSize = 17.sp,
            lineHeight = 25.sp,
            fontWeight = FontWeight.Medium,
            color = AppColors.TextPrimary,
            textAlign = TextAlign.Start,
            onTextLayout = { textLayout = it }
        )
        if (showFurigana && tokens.isNotEmpty()) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val layout = textLayout ?: return@Canvas
                drawIntoCanvas { canvas ->
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        textSize = with(density) { 6.5.sp.toPx() }
                        color = android.graphics.Color.rgb(54, 126, 156)
                        typeface = com.example.michi.ui.theme.JapaneseFont.typeface()
                        textAlign = Paint.Align.LEFT
                    }
                    val mainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        textSize = with(density) { 17.sp.toPx() }
                        typeface = com.example.michi.ui.theme.JapaneseFont.typeface()
                    }
                    val mainFontHeight = mainPaint.fontMetrics.descent - mainPaint.fontMetrics.ascent
                    val textOriginY = with(density) { topPadding.toPx() }
                    tokens.forEach { token ->
                        val reading = token.reading ?: return@forEach
                        if (token.surface.none { it in '\u4E00'..'\u9FFF' || it in '\u3400'..'\u4DBF' }) return@forEach
                        if (token.end <= token.start || token.start < 0 || token.end > sentence.sentenceJa.length) return@forEach
                        val offsets = (token.start until token.end).toList()
                        val kanjiOffsets = offsets.filter { sentence.sentenceJa[it] in '\u4E00'..'\u9FFF' || sentence.sentenceJa[it] in '\u3400'..'\u4DBF' }
                        val lineNumber = kanjiOffsets.groupBy(layout::getLineForOffset).maxByOrNull { it.value.size }?.key
                            ?: return@forEach
                        val lineOffsets = offsets.filter { layout.getLineForOffset(it) == lineNumber }
                        if (lineOffsets.isEmpty()) return@forEach
                        val boxes = lineOffsets.map(layout::getBoundingBox)
                        val left = boxes.minOf { it.left }
                        val right = boxes.maxOf { it.right }
                        val lineTop = layout.getLineTop(lineNumber)
                        val lineBottom = layout.getLineBottom(lineNumber)
                        val glyphTop = lineTop + ((lineBottom - lineTop) - mainFontHeight) / 2f
                        // Use one baseline correction on every wrapped line. The old 6 dp
                        // correction from line two onward pushed readings into the main glyphs.
                        val downshift = with(density) { 2.dp.toPx() }
                        val x = (left + right) / 2f - paint.measureText(reading) / 2f
                        val baseline = textOriginY + glyphTop + downshift - paint.fontMetrics.descent
                        canvas.nativeCanvas.drawText(reading, x, baseline, paint)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewButtonRow(
    wordRepository: WordRepository,
    currentWord: MichiWord?,
    enabled: Boolean,
    onAgain: () -> Unit,
    onHard: () -> Unit,
    onGood: () -> Unit,
    onEasy: () -> Unit
) {
    val currentSrs = currentWord?.srs ?: 1

    val againSrs = (currentSrs - 1).coerceAtLeast(1)
    val hardSrs = currentSrs.coerceAtLeast(1)
    val goodSrs = (currentSrs + 1).coerceAtMost(12)
    val easySrs = (currentSrs + 2).coerceAtMost(12)

    val againText =
        if (currentWord == null) "" else "Now"

    val hardText =
        currentWord?.let {
            formatReviewDelay(
                wordRepository.getReviewDelayMinutes(hardSrs)
            )
        } ?: ""

    val goodText =
        currentWord?.let {
            formatReviewDelay(
                wordRepository.getReviewDelayMinutes(goodSrs)
            )
        } ?: ""

    val easyText =
        currentWord?.let {
            formatReviewDelay(
                wordRepository.getReviewDelayMinutes(easySrs)
            )
        } ?: ""

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = 14.dp,
                end = 14.dp,
                bottom = 8.dp
            ),
        horizontalArrangement =
            Arrangement.spacedBy(7.dp),
        verticalAlignment =
            Alignment.Top
    ) {
        /*
         * AGAIN
         */
        ReviewButton(
            modifier = Modifier.weight(1f),
            text = "Again",
            waitText = againText,
            enabled = enabled,
            backgroundColor = Color(0xFFB74645),
            contentColor = Color.White,
            onClick = onAgain
        )

        /*
         * HARD
         */
        ReviewButton(
            modifier = Modifier.weight(1f),
            text = "Hard",
            waitText = hardText,
            enabled = enabled,
            backgroundColor = Color(0xFF8A6510),
            contentColor = Color.White,
            onClick = onHard
        )

        /*
         * GOOD
         */
        ReviewButton(
            modifier = Modifier.weight(1f),
            text = "Good",
            waitText = goodText,
            enabled = enabled,
            backgroundColor = Color(0xFF2E774C),
            contentColor = Color.White,
            onClick = onGood
        )

        /*
         * EASY
         */
        ReviewButton(
            modifier = Modifier.weight(1f),
            text = "Easy",
            waitText = easyText,
            enabled = enabled,
            backgroundColor = Color(0xFF396EC2),
            contentColor = Color.White,
            onClick = onEasy
        )
    }
}

@Composable
private fun ReviewButton(
    modifier: Modifier,
    text: String,
    waitText: String,
    enabled: Boolean,
    backgroundColor: Color,
    contentColor: Color,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier,
        horizontalAlignment =
            Alignment.CenterHorizontally
    ) {
        Button(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .then(
                    if (enabled) Modifier.border(
                        width = 1.dp,
                        color = backgroundColor.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(9.dp)
                    ) else Modifier
                ),
            shape = RoundedCornerShape(9.dp),
            contentPadding =
                PaddingValues(
                    horizontal = 4.dp
                ),
            colors =
                ButtonDefaults.buttonColors(
                    containerColor =
                        backgroundColor,
                    contentColor =
                        contentColor,
                    disabledContainerColor = backgroundColor.copy(alpha = 0.18f),
                    disabledContentColor = contentColor
                )
        ) {
            Text(
                text = text,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(
            modifier = Modifier.height(4.dp)
        )

        Text(
            text = waitText,
            fontSize = 12.sp,
            color = AppColors.TextSecondary,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}

@Composable
private fun EmptyReviewState(
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "No reviews due.",
            fontSize = 22.sp,
            color = AppColors.TextSecondary
        )
    }
}

private fun formatReviewDelay(
    durationMinutes: Long
): String {
    if (durationMinutes <= 0L) {
        return "Now"
    }

    if (durationMinutes < 60L) {
        return if (durationMinutes == 1L) {
            "1 min"
        } else {
            "$durationMinutes min"
        }
    }

    if (durationMinutes < 24L * 60L) {
        val hours = durationMinutes / 60L
        return if (hours == 1L) {
            "1 hour"
        } else {
            "$hours hours"
        }
    }

    val durationDays = durationMinutes / (24L * 60L)

    if (
        durationDays >= 365L &&
        durationDays % 365L == 0L
    ) {
        val years = durationDays / 365L
        return if (years == 1L) {
            "1 year"
        } else {
            "$years years"
        }
    }

    if (
        durationDays >= 30L &&
        durationDays % 30L == 0L
    ) {
        val months = durationDays / 30L
        return if (months == 1L) {
            "1 month"
        } else {
            "$months months"
        }
    }

    return if (durationDays == 1L) {
        "1 day"
    } else {
        "$durationDays days"
    }
}

private fun configureJapaneseVoice(
    tts: TextToSpeech
) {
    tts.language = Locale.JAPAN

    val japaneseVoices =
        tts.voices
            ?.filter {
                it.locale.language == "ja"
            }
            .orEmpty()

    val femaleVoice =
        japaneseVoices.firstOrNull { voice ->
            val searchable =
                buildString {
                    append(voice.name)
                    append(" ")
                    append(
                        voice.features
                            ?.joinToString(" ")
                            ?: ""
                    )
                }.lowercase()

            searchable.contains("female") ||
                    searchable.contains("woman") ||
                    searchable.contains("feminine")
        }

    if (femaleVoice != null) {
        tts.voice = femaleVoice
    } else {
        japaneseVoices
            .firstOrNull()
            ?.let {
                tts.voice = it
            }
    }
}
