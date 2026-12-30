package com.example.michi.ui.screens.cram

import com.example.michi.ui.components.EntryInformationDialog

import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import com.example.michi.translate.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import com.example.michi.translate.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Undo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.michi.data.model.MichiWord
import com.example.michi.data.repository.WordRepository
import com.example.michi.data.repository.configureMichiTts
import com.example.michi.data.repository.safeSpeakMichiTts
import com.example.michi.ui.screens.review.ReviewContent
import com.example.michi.ui.components.AppTopBar
import com.example.michi.ui.theme.AppColors
import kotlinx.coroutines.delay

data class CramHistory(
    val queue: List<String>,
    val answerShown: Boolean,
    val completed: Boolean,
    val priorityOrder: List<String>,
    /** The word as it was before a ghost or removal took it out of the run. */
    val restore: MichiWord? = null,
    /** The words failed in the last review as they were, when "Move to end" took this one out of them. */
    val lastFailed: List<String>? = null
)

/** What to put back when the last ghosted / mastered review action is undone. */
class ArchiveUndo(val word: MichiWord, val countBefore: Int)

/** One cram run: the shuffled queue (one entry per repetition) and the screen's state. */
class CramSession(val wordIds: List<String>, repetitions: Int) {
    val totalState = androidx.compose.runtime.mutableIntStateOf(wordIds.size * repetitions.coerceAtLeast(1))
    var total: Int
        get() = totalState.intValue
        set(value) { totalState.intValue = value }
    val queue = androidx.compose.runtime.mutableStateOf(buildQueue(wordIds, repetitions.coerceAtLeast(1)))
    val answerShown = androidx.compose.runtime.mutableStateOf(false)
    val sentenceAnalysisOpen = androidx.compose.runtime.mutableStateOf(false)
    val exampleDisplaySession = androidx.compose.runtime.mutableStateOf(0)
    val completed = androidx.compose.runtime.mutableStateOf(wordIds.isEmpty())
    val history = androidx.compose.runtime.mutableStateListOf<CramHistory>()
    val archiveUndo = androidx.compose.runtime.mutableStateListOf<ArchiveUndo>()

    private companion object {
        /** Every word `repetitions` times, in random order, avoiding the same word twice in a row. */
        fun buildQueue(ids: List<String>, repetitions: Int): List<String> {
            val all = ids.flatMap { id -> List(repetitions) { id } }.shuffled().toMutableList()
            for (i in 1 until all.size) {
                if (all[i] == all[i - 1]) {
                    val swap = (i + 1 until all.size).firstOrNull { all[it] != all[i] && (i + 1 >= all.size || all[it] != all.getOrNull(i + 1)) }
                    if (swap != null) { val t = all[i]; all[i] = all[swap]; all[swap] = t }
                }
            }
            return all
        }
    }
}

@Composable
fun CramReviewScreen(
    wordRepository: WordRepository,
    session: CramSession,
    onHomeClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onSearchClick: (() -> Unit)? = null,
    archive: String? = null            // "ghost" / "master": looking back over ghosted or mastered words instead of cramming
) {
    val context = LocalContext.current
    val words by wordRepository.words.collectAsState()
    val answerAtOnce = archive == "ghost"
    val archiveReviews = remember { com.example.michi.data.repository.ArchiveReviews(context) }
    var archiveTick by remember { mutableStateOf(0) }

    val wordIds = session.wordIds
    val selectedWords = remember(wordIds, words) {
        wordIds.mapNotNull { id ->
            words.firstOrNull { it.id == id }
        }
    }

    val availableWordIds = selectedWords.map { it.id }
    val totalCramNumber = session.total   // read in composition: shrinks if some words are unavailable
    LaunchedEffect(Unit) {
        context.getSharedPreferences("michi_cram_session", android.content.Context.MODE_PRIVATE)
            .edit().clear().apply()
    }

    // The session lives in AppNavigation, so opening Settings or Search and coming back keeps it.
    var queue by session.queue
    var answerShown by session.answerShown
    // Replaying the reviews tutorial: the card opens with its answer and example sentences shown.
    LaunchedEffect(Unit) { if (com.example.michi.ui.tutorial.Tutorials.let { it.replayPending("review") || it.replayPending("analysis") }) answerShown = true }
    var sentenceAnalysisOpen by session.sentenceAnalysisOpen
    var exampleDisplaySession by session.exampleDisplaySession
    var completed by session.completed
    val history = session.history
    val currentId = queue.firstOrNull()

    val reviewPrefs = remember(context) {
        context.getSharedPreferences("michi_review_settings", android.content.Context.MODE_PRIVATE)
    }
    var showExamples by remember { mutableStateOf(reviewPrefs.getBoolean("show_examples_cram", reviewPrefs.getBoolean("show_examples", true))) }
    var showAllExampleFurigana by remember { mutableStateOf(reviewPrefs.getBoolean("show_all_example_furigana", false)) }
    var highlightExampleTargetForm by remember { mutableStateOf(reviewPrefs.getBoolean("highlight_example_target_form", true)) }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, reviewPrefs) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                showExamples = reviewPrefs.getBoolean("show_examples_cram", reviewPrefs.getBoolean("show_examples", true))
                showAllExampleFurigana = reviewPrefs.getBoolean("show_all_example_furigana", false)
                highlightExampleTargetForm = reviewPrefs.getBoolean("highlight_example_target_form", true)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var currentWord by remember {
        mutableStateOf<MichiWord?>(null)
    }
    var showWordInfo by remember { mutableStateOf(false) }
    var infoWordId by remember { mutableStateOf<String?>(null) }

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

        engine = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val tts = engine ?: return@TextToSpeech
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

    LaunchedEffect(availableWordIds) {
        // Drop words that disappeared from the dictionary while the session was open.
        val cleaned = queue.filter { it in availableWordIds }
        if (cleaned != queue) {
            session.total = (session.total - (queue.size - cleaned.size)).coerceAtLeast(0)
            queue = cleaned
            answerShown = answerAtOnce
            completed = cleaned.isEmpty()
        }
    }

    currentWord = selectedWords.firstOrNull { it.id == currentId }

    val prefetchNext = queue.getOrNull(1)
    LaunchedEffect(currentId, prefetchNext) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            currentId?.let(wordRepository::prefetchCardData)
            prefetchNext?.let(wordRepository::prefetchCardData)
        }
    }

    fun saveHistory() {
        history.add(CramHistory(
            queue = queue,
            answerShown = answerShown,
            completed = completed,
            priorityOrder = wordRepository.getCramPriorityOrderSnapshot()
        ))
    }

    fun undoLastAction() {
        // From the answer: back to its own question first, then to the card before.
        if (answerShown && !answerAtOnce) { answerShown = false; return }
        val previous = history.removeLastOrNull() ?: run { answerShown = answerAtOnce; return }
        queue = previous.queue
        answerShown = answerAtOnce
        completed = previous.completed
        if (archive != null) {
            // Back over a ghosted / mastered word: its state and review count return as they were.
            session.archiveUndo.removeLastOrNull()?.let { undo ->
                wordRepository.restoreWordState(undo.word)
                archiveReviews.set(undo.word.id, undo.countBefore)
                archiveTick++
            }
        } else wordRepository.restoreCramPriorityOrder(previous.priorityOrder)
        previous.restore?.let(wordRepository::restoreWordState)
        previous.lastFailed?.let(wordRepository::setLastReviewFailedIds)
    }

    // Success consumes one repetition; Again puts the card back after 70% of the cards still waiting.
    fun advanceCurrentWord(consumeRepetition: Boolean) {
        val id = currentId ?: return
        val rest = queue.drop(1)
        queue = if (consumeRepetition) rest else rest.toMutableList().also {
            it.add((rest.size * 0.7).let { x -> kotlin.math.ceil(x).toInt() }.coerceIn(0, rest.size), id)
        }
        answerShown = answerAtOnce
        completed = queue.isEmpty()
    }

    // Ghost or removal of the card's own entry: it leaves the run, the box closes, and "undo" brings it back.
    fun changeCurrentEntry(change: () -> Unit) {
        val word = currentWord ?: return change()
        val entry = CramHistory(queue, answerShown, completed, wordRepository.getCramPriorityOrderSnapshot(), word)
        change()
        val after = wordRepository.getWordById(word.id)
        if (archive != null || (after != null && after.inReview && after.rawReviewLevel.name != "GHOSTED")) return
        history.add(entry)
        showWordInfo = false
        queue = queue.filter { it != word.id }
        answerShown = answerAtOnce
        completed = queue.isEmpty()
    }

    // The phone's back button does what the arrow of this page does; it leaves only where there is nothing to go back to.
    BackHandler(enabled = !completed && currentWord != null && (history.isNotEmpty() || (answerShown && !answerAtOnce))) { undoLastAction() }

    Column(
        modifier = Modifier
            .fillMaxSize()
    ) {
        AppTopBar(
            onHomeClick = onHomeClick,
            onSettingsClick = onSettingsClick,
            onSearchClick = onSearchClick
        )

        // Match regular Review: TTS sits in the fixed action row below the top bar.
        if (!sentenceAnalysisOpen) Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            contentAlignment = Alignment.Center
        ) {
            val remainingOccurrences = queue.size
            Text(
                text = "${((totalCramNumber - remainingOccurrences) + if (currentWord != null) 1 else 0).coerceIn(0, totalCramNumber)}/$totalCramNumber",
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = AppColors.TextPrimary,
                textAlign = TextAlign.Center
            )
            if (archive != null && currentWord != null && !completed) {
                val reviewed = remember(currentId, archiveTick) { currentId?.let { archiveReviews.count(it) } ?: 0 }
                Text(
                    text = when (reviewed) { 0 -> "Never re-checked"; 1 -> "Reviewed 1 time"; else -> "Reviewed $reviewed times" },
                    fontSize = 13.sp, color = AppColors.TextSecondary,
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 16.dp)
                )
            }
            if (history.isNotEmpty() || (answerShown && !answerAtOnce)) {
                IconButton(onClick = { undoLastAction() }, modifier = Modifier.align(Alignment.CenterStart)) {
                    Icon(Icons.Default.Undo, contentDescription = com.example.michi.translate.UiText.of("Return"), tint = AppColors.TextPrimary)
                }
            }
        }

        if (completed || currentWord == null) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (archive != null) "All done." else "Cram complete.",
                    fontSize = 22.sp,
                    color = AppColors.TextSecondary
                )
            }
        } else {
            val exampleSentences = remember(currentWord!!.id, wordRepository) {
                wordRepository.getExampleSentences(currentWord!!.id)
            }
            ReviewContent(
                word = currentWord!!,
                wordRepository = wordRepository,
                answerShown = answerShown,
                exampleSentences = exampleSentences,
                elementId = currentWord!!.id,
                reviewPrefs = reviewPrefs,
                showAllExampleFurigana = showAllExampleFurigana,
                furiganaResetKey = exampleDisplaySession,
                highlightExampleTargetForm = highlightExampleTargetForm,
                onToggleAllExampleFurigana = {
                    showAllExampleFurigana = !showAllExampleFurigana
                    reviewPrefs.edit().putBoolean("show_all_example_furigana", showAllExampleFurigana).apply()
                    reviewPrefs.all.keys.filter { it.startsWith("example_furigana_") }
                        .forEach { key -> reviewPrefs.edit().remove(key).apply() }
                },
                onPlayExample = { text, utteranceId -> toggleExampleSpeech(text, utteranceId, false) },
                onLoopExample = { text, utteranceId -> toggleExampleSpeech(text, utteranceId, true) },
                onPlayEntry = { text, utteranceId -> toggleExampleSpeech(text, utteranceId, false) },
                onLoopEntry = { text, utteranceId -> toggleExampleSpeech(text, utteranceId, true) },
                activeExampleId = activeExampleId,
                loopingExampleId = exampleLoopRequest?.second,
                onSentenceAnalysisRequest = { example ->
                    wordRepository.getExampleSentenceAnalysis(currentWord!!.id, example.sentenceJa)
                        ?: com.example.michi.data.repository.ReadingSentence(
                            id = "review-example-${ currentWord!!.id }-${example.sentenceJa.hashCode()}",
                            text = example.sentenceJa,
                            translationEn = example.sentenceEn,
                            annotations = emptyList()
                        )
                },
                onWordClick = { infoWordId = currentWord!!.id; showWordInfo = true },
                onDashboardHomeClick = onHomeClick,
                onDashboardSettingsClick = onSettingsClick,
                onDashboardSearchClick = onSearchClick,
                onSentenceAnalysisVisibilityChanged = { sentenceAnalysisOpen = it },
                showExamples = showExamples,
                modifier = Modifier.weight(1f).fillMaxWidth()
            )

            if (!sentenceAnalysisOpen) Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                if (!answerShown) {
                    Button(
                        onClick = {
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
                        Text("Show Answer", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                }

                if (archive != null) {
                    ArchiveButtonRow(
                        enabled = answerShown,
                        keepText = if (archive == "ghost") "Keep ghosted" else "Still mastered",
                        changeText = if (archive == "ghost") "Unghost" else "Unmaster",
                        onKeep = {
                            saveHistory()
                            currentWord?.let { session.archiveUndo.add(ArchiveUndo(it, archiveReviews.count(it.id))) }
                            currentId?.let { archiveReviews.increment(it) }
                            archiveTick++
                            advanceCurrentWord(consumeRepetition = true)
                        },
                        // Unghosted words start again at SRS 0, unmastered ones at SRS 1.
                        onChange = {
                            saveHistory()
                            currentWord?.let { session.archiveUndo.add(ArchiveUndo(it, archiveReviews.count(it.id))) }
                            currentId?.let {
                                wordRepository.setSrs(it, if (archive == "ghost") 0 else 1)
                                archiveReviews.reset(it)   // out of the list: it counts from zero if it ever comes back
                            }
                            advanceCurrentWord(consumeRepetition = true)
                        }
                    )
                } else CramButtonRow(
                    enabled = answerShown,
                    onAgain = {
                        saveHistory()
                        currentId?.let(wordRepository::noteLookalikeMiss)
                        advanceCurrentWord(consumeRepetition = false)
                    },
                    onSuccess = {
                        saveHistory()
                        advanceCurrentWord(consumeRepetition = true)
                    },
                    onMoveToEnd = {
                        val id = currentId
                        if (id != null) {
                            saveHistory()
                            history[history.lastIndex] = history.last().copy(lastFailed = wordRepository.getLastReviewFailedIds())
                            wordRepository.moveCramWordToEnd(id)
                            wordRepository.removeFromLastReviewFailed(id)
                            queue = queue.filter { it != id }
                            completed = queue.isEmpty()
                            answerShown = false
                        }
                    }
                )
            }
        }
    }

    if (showWordInfo && infoWordId != null) {
        val infoWord = words.firstOrNull { it.id == infoWordId }
        if (infoWord != null) {
            EntryInformationDialog(
                word = infoWord,
                onDismiss = { showWordInfo = false },
                onSrsChange = { value ->
                    if (infoWord.id == currentId) changeCurrentEntry { wordRepository.setSrs(infoWord.id, value) }
                    else wordRepository.setSrs(infoWord.id, value)
                },
                onToggleGhost = {
                    if (infoWord.id == currentId) changeCurrentEntry { wordRepository.toggleGhosted(infoWord.id) }
                    else wordRepository.toggleGhosted(infoWord.id)
                }
            )
        }
    }
}

@Composable
private fun CramButtonRow(
    enabled: Boolean,
    onAgain: () -> Unit,
    onSuccess: () -> Unit,
    onMoveToEnd: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = 14.dp,
                end = 14.dp,
                bottom = 8.dp
            ),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        CramButton(
            modifier = Modifier.weight(1f),
            text = "Again",
            enabled = enabled,
            backgroundColor = Color(0xFFB74645),
            onClick = onAgain
        )

        CramButton(
            modifier = Modifier.weight(1f),
            text = "Success",
            enabled = enabled,
            backgroundColor = Color(0xFF2E774C),
            onClick = onSuccess
        )

        CramButton(
            modifier = Modifier.weight(1f),
            text = "Move to end",
            enabled = enabled,
            backgroundColor = Color(0xFF396EC2),
            onClick = onMoveToEnd
        )
    }
}

@Composable
private fun CramButton(
    modifier: Modifier,
    text: String,
    enabled: Boolean,
    backgroundColor: Color,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(60.dp),
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 4.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = backgroundColor,
            contentColor = Color.White,
            disabledContainerColor = backgroundColor.copy(alpha = 0.35f),
            disabledContentColor = Color.White.copy(alpha = 0.45f)
        )
    ) {
        Text(
            text = text,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )
    }
}


@Composable
private fun ArchiveButtonRow(
    enabled: Boolean,
    keepText: String,
    changeText: String,
    onKeep: () -> Unit,
    onChange: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        CramButton(modifier = Modifier.weight(1f), text = keepText, enabled = enabled, backgroundColor = Color(0xFF2E774C), onClick = onKeep)
        CramButton(modifier = Modifier.weight(1f), text = changeText, enabled = enabled, backgroundColor = Color(0xFFB74645), onClick = onChange)
    }
}
