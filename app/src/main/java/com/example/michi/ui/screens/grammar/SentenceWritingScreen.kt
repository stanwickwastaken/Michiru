// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.screens.grammar

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import android.speech.tts.TextToSpeech
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Lightbulb
import com.example.michi.ui.components.rememberKept
import com.example.michi.ui.components.SubScreenHeader
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import com.example.michi.translate.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import com.example.michi.translate.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.michi.data.japanese.AlternateWordings
import com.example.michi.data.japanese.AnswerCheck
import com.example.michi.data.japanese.Wording
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoStories
import com.example.michi.data.repository.PracticeSentence
import com.example.michi.data.repository.SavedSentence
import com.example.michi.data.repository.StudiedWords
import com.example.michi.ui.components.rememberAnswerBox
import com.example.michi.data.repository.SentencePracticeRepository
import com.example.michi.data.repository.VocabClue
import com.example.michi.data.repository.WritingSentenceBank
import com.example.michi.data.repository.WordRepository
import com.example.michi.data.repository.configureMichiTts
import com.example.michi.data.repository.safeSpeakMichiTts
import com.example.michi.ui.components.LevelChips
import com.example.michi.ui.components.MichiCard
import com.example.michi.ui.components.NumberField
import com.example.michi.ui.components.SegmentedTabs
import com.example.michi.ui.theme.AppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Writing practice: read the translation, write the Japanese, then compare with the real sentence. */
@Composable
fun SentenceWritingScreen(wordRepository: WordRepository, practice: SentencePracticeRepository, onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("michi_review_settings", android.content.Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    val states = com.example.michi.ui.components.kept()
    var session by rememberKept("writing.session") { mutableStateOf<List<PracticeSentence>?>(null) }
    val writePrefs = remember { context.getSharedPreferences("michi_sentence_practice", android.content.Context.MODE_PRIVATE) }
    // Every choice of this menu is kept, also after a restart.
    // 0 new sentences, 1 added from analyses, 2 my list (the first version had 0 new, 1 my list).
    var tab by remember { mutableIntStateOf(writePrefs.getInt("write_tab_v2", if (writePrefs.getInt("write_tab", 0) == 1) 2 else 0)) }
    var studiedOnly by remember { mutableStateOf(writePrefs.getBoolean("write_studied_only", false)) }
    fun setStudiedOnly(on: Boolean) { studiedOnly = on; writePrefs.edit().putBoolean("write_studied_only", on).apply() }
    var levels by remember { mutableStateOf(writePrefs.getString("write_levels", null)?.split(",")?.filter { it.isNotBlank() } ?: listOf("N5")) }
    var countText by remember { mutableStateOf(writePrefs.getInt("write_count", 10).toString()) }
    val count = countText.toIntOrNull() ?: 0
    var guide by rememberSaveable { mutableStateOf(false) }
    if (guide) KanaTypingGuide { guide = false }
    var version by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(false) }

    var stories by rememberSaveable { mutableStateOf(false) }
    if (stories) {
        WritingStoriesScreen(wordRepository, practice, prefs.getBoolean("live_kana_input", true)) { stories = false }
        return
    }
    val current = session
    if (current != null) {
        WritingSession(current, wordRepository, practice, prefs.getBoolean("live_kana_input", true), onExit = { session = null; states.forget("writing."); version++ })
        return
    }
    Column(Modifier.fillMaxSize()) {
    SubScreenHeader("Write sentences", onBack)
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val mineCount = remember(version) { practice.saved().size }
        val tabs = listOf("New sentences", "Added", "My list ($mineCount)")
        PillButton("Write a story", Icons.Default.AutoStories, { stories = true }, Modifier.fillMaxWidth())
        SegmentedTabs(tabs, tab, { tab = it; writePrefs.edit().putInt("write_tab_v2", it).apply() })
        val countRow: @Composable () -> Unit = {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 10.dp)) {
                Text("Sentences", color = AppColors.TextPrimary, modifier = Modifier.weight(1f))
                NumberField(countText, { value ->
                    countText = value
                    value.toIntOrNull()?.takeIf { it > 0 }?.let { writePrefs.edit().putInt("write_count", it).apply() }
                })
            }
        }
        @Composable
        fun StudiedSwitch(available: Int?) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 10.dp)) {
                Column(Modifier.weight(1f).padding(end = 10.dp)) {
                    Text("Only words in my reviews", color = AppColors.TextPrimary)
                    if (studiedOnly) Text(if (available == null) "Counting…" else "$available sentences available",
                        fontSize = 13.sp, color = AppColors.TextSecondary)
                }
                com.example.michi.ui.components.MichiSwitch(checked = studiedOnly, onCheckedChange = ::setStudiedOnly)
            }
        }
        val startColors = ButtonDefaults.buttonColors(containerColor = AppColors.Header, contentColor = Color.White)
        if (tab == 0) {
            val studied by produceState<List<Pair<PracticeSentence, StudiedWords.Fit>>?>(null, studiedOnly, levels, version) {
                value = null
                if (studiedOnly) value = withContext(Dispatchers.IO) { WritingSentenceBank.studied(context, levels, wordRepository.studiedWords()) }
            }
            MichiCard(Modifier.fillMaxWidth()) {
                Text("Write the sentence", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = AppColors.TextPrimary)
                Text("You see the English, write the Japanese, then the real sentence is shown. Keep the ones worth practicing.",
                    fontSize = 14.sp, color = AppColors.TextSecondary, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
                LevelChips(levels, { levels = it; writePrefs.edit().putString("write_levels", it.joinToString(",")).apply() }, Modifier.fillMaxWidth(), soft = true)
                countRow()
                StudiedSwitch(studied?.size)
                Button(
                    onClick = {
                        loading = true
                        scope.launch {
                            val byId = wordRepository.words.value.associateBy { it.id }
                            val only = if (studiedOnly) studied else null
                            val picked = withContext(Dispatchers.IO) {
                                // The example sentences of the lessons only stand in when the bank has nothing.
                                WritingSentenceBank.pick(context, levels, count, only).ifEmpty {
                                    if (only != null) emptyList()
                                    else wordRepository.sampleSentences(count) { id -> byId[id]?.jlptLevel?.name in levels }
                                }
                            }
                            loading = false
                            session = picked.takeIf { it.isNotEmpty() }
                        }
                    },
                    enabled = !loading && levels.isNotEmpty() && count > 0 && (!studiedOnly || !studied.isNullOrEmpty()),
                    modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(12.dp), colors = startColors
                ) { Text(if (loading) "Finding sentences…" else "Start", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
            }
            PillButton("How to type kana", Icons.Default.Keyboard, { guide = true }, Modifier.fillMaxWidth())
        } else {
            val inAdded = tab == 1
            val kept = remember(version, tab) { if (inAdded) practice.added() else practice.saved() }
            fun asPractice(s: SavedSentence) = (WritingSentenceBank.find(context, s.ja)
                // One the user rewrote the English of keeps their words.
                ?.takeIf { !s.written }) ?: PracticeSentence("", s.ja, s.en, s.target, vocab = s.vocab)
            // Counted again only when the sentences themselves change, not when one is put in "My list" too.
            val keptJa = kept.map { it.ja }
            val studied by produceState<List<Pair<PracticeSentence, StudiedWords.Fit>>?>(null, studiedOnly, keptJa, tab) {
                value = null
                if (studiedOnly) value = withContext(Dispatchers.IO) {
                    val words = wordRepository.studiedWords()
                    kept.map(::asPractice).map {
                        // A sentence of the user's own comes without clues: they are worked out from it.
                        it to words.fit(it.vocab.ifEmpty { wordRepository.sentenceVocabulary(it.elementId, it.ja) })
                    }.filter { it.second != StudiedWords.Fit.NO }
                }
            }
            // null: closed; "" : a new sentence; otherwise the Japanese of the one being edited.
            var editing by rememberSaveable { mutableStateOf<String?>(null) }
            editing?.let { key ->
                val old = kept.firstOrNull { it.ja == key }
                OwnSentenceDialog(old?.ja.orEmpty(), old?.en.orEmpty(), onDismiss = { editing = null }) { ja, en ->
                    practice.put(ja, en, replacing = old?.ja)
                    editing = null
                    version++
                }
            }
            if (!inAdded) PillButton("Add my own sentence", Icons.Default.Add, { editing = "" }, Modifier.fillMaxWidth())
            if (kept.isEmpty()) {
                MichiCard(Modifier.fillMaxWidth()) {
                    Text(if (inAdded) "Nothing here yet. Add a sentence from its analysis with the button at the top."
                        else "Nothing here yet. Add your own sentences, or keep one after writing it.", color = AppColors.TextSecondary)
                }
            } else {
                MichiCard(Modifier.fillMaxWidth()) {
                    countRow()
                    StudiedSwitch(studied?.size)
                    Button(
                        onClick = {
                            val only = studied
                            // Drawn at random; with the switch on, those with ghosted words only once the others run out.
                            session = (if (studiedOnly && only != null)
                                only.shuffled().sortedBy { it.second == StudiedWords.Fit.WITH_GHOST }.map { it.first }
                            else kept.shuffled().map(::asPractice)).take(count).shuffled().takeIf { it.isNotEmpty() }
                        },
                        enabled = count > 0 && (!studiedOnly || !studied.isNullOrEmpty()),
                        modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(12.dp), colors = startColors
                    ) { Text("Start", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
                }
                kept.forEach { s ->
                    SentenceRow(s, onClick = { session = listOf(asPractice(s)) },
                        onMyList = if (inAdded) ({ if (s.mine) practice.removeFromMyList(s.ja) else practice.addToMyList(s.ja); version++ }) else null,
                        onEdit = if (!inAdded && s.written) ({ editing = s.ja }) else null,
                        onRemove = { if (inAdded) practice.removeFromAdded(s.ja) else practice.removeFromMyList(s.ja); version++ })
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
    }
}

/** A kept sentence with its score; [onMyList] puts one of the added sentences in "My list" too, or takes it out. */
@Composable
private fun SentenceRow(s: SavedSentence, onClick: () -> Unit, onMyList: (() -> Unit)?, onEdit: (() -> Unit)?, onRemove: () -> Unit) {
    // Green when the last try was right, red when it was not.
    val color = when (s.lastGood) { true -> Color(0x332E9E5B); false -> Color(0x33D14B4B); null -> AppColors.CardBackground }
    MichiCard(Modifier.fillMaxWidth().clickable(onClick = onClick), padding = 12.dp, color = color) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(s.en, fontSize = 15.sp, color = AppColors.TextPrimary)
                Text(if (s.seen == 0) "Not tried yet" else if (s.seen == 1) "Tried once" else "Tried ${s.seen} times",
                    fontSize = 12.sp, color = AppColors.TextSecondary)
            }
            if (onMyList != null) IconButton(onClick = onMyList) {
                Icon(if (s.mine) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                    com.example.michi.translate.UiText.of(if (s.mine) "Remove from my list" else "Add to my list"), tint = AppColors.Accent)
            }
            if (onEdit != null) IconButton(onClick = onEdit) {
                Icon(Icons.Default.Edit, com.example.michi.translate.UiText.of("Edit sentence"), tint = AppColors.TextSecondary)
            }
            IconButton(onClick = onRemove) {
                Icon(Icons.Default.Delete, com.example.michi.translate.UiText.of("Remove"), tint = AppColors.TextSecondary)
            }
        }
    }
}

/** Japanese and its English for a sentence of the user's own. */
@Composable
private fun OwnSentenceDialog(japanese: String, english: String, onDismiss: () -> Unit, onSave: (ja: String, en: String) -> Unit) {
    var ja by rememberSaveable { mutableStateOf(japanese) }
    var en by rememberSaveable { mutableStateOf(english) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (japanese.isEmpty()) "My sentence" else "Edit sentence") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                BoldField("Japanese", ja) { ja = it }
                BoldField("English translation", en) { en = it }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(
                onClick = { onSave(ja.trim(), en.trim()) },
                enabled = ja.isNotBlank() && en.isNotBlank()
            ) { Text("Save") }
        },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
internal fun WritingSession(
    sentences: List<PracticeSentence>, wordRepository: WordRepository, practice: SentencePracticeRepository, liveKana: Boolean,
    /** A sentence of a story: shown as [StoryJudge.prompt], and the user says whether it was right. */
    judge: StoryJudge? = null,
    onExit: () -> Unit
) {
    val context = LocalContext.current
    // Kept with the sentences themselves: a saved index alone would outlive them when Android closes the app.
    var index by rememberKept("writing.index") { mutableIntStateOf(0) }
    var typed by rememberKept("writing.typed", index) { mutableStateOf(TextFieldValue("")) }
    var checked by rememberKept("writing.checked", index) { mutableStateOf(false) }
    // The score each passed sentence had before its attempt was recorded, to take it back with "previous".
    val before = rememberKept("writing.before") { mutableMapOf<Int, SavedSentence>() }
    var savedVersion by remember(index) { mutableIntStateOf(0) }
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    var guide by rememberSaveable { mutableStateOf(false) }
    if (guide) KanaTypingGuide { guide = false }
    DisposableEffect(Unit) {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) engine?.let { runCatching { configureMichiTts(context, it) }; tts = it }
        }
        onDispose { com.example.michi.data.repository.stopMichiTts(engine); engine?.shutdown(); tts = null }
    }
    val prefs = remember { context.getSharedPreferences("michi_sentence_practice", android.content.Context.MODE_PRIVATE) }
    var furigana by remember { mutableStateOf(prefs.getBoolean("write_furigana", false)) }
    val sentence = sentences[index]
    // The answer is hidden again, what was written kept; the try taken back is not counted.
    fun backToQuestion() {
        before.remove(index)?.let(practice::restoreScore)
        checked = false
        com.example.michi.data.repository.stopMichiTts(tts)
    }
    // Back returns from the answer to its question, then leaves the practice for the menu of the sentences.
    fun previous() {
        if (checked) backToQuestion()
        else {
            index--
            before.remove(index)?.let(practice::restoreScore)
        }
    }
    // The phone's back button does what the arrow of this page does, and leaves from the first question.
    BackHandler { if (index > 0 || checked) previous() else onExit() }
    val wordings by produceState<List<Wording>?>(null, index) {
        value = null
        value = withContext(Dispatchers.Default) { AlternateWordings.of(sentence.ja) }
    }
    // Blue / green vocabulary words, tap for the entry, hold for the full analysis (where the sentence has one).
    val analysed by produceState(emptyMap<String, com.example.michi.data.repository.ReadingSentence>(), index) {
        value = emptyMap()
        value = withContext(Dispatchers.IO) {
            (listOf(sentence.ja) + sentence.also).mapNotNull { ja -> wordRepository.writingAnalysis(ja)?.let { ja to it } }.toMap()
        }
    }
    val reviewPrefs = remember { context.getSharedPreferences("michi_review_settings", android.content.Context.MODE_PRIVATE) }
    var colored by remember { mutableStateOf(reviewPrefs.getBoolean("highlight_review_vocabulary", true)) }
    var analysisOpen by remember(index) { mutableStateOf<com.example.michi.data.repository.ReadingSentence?>(null) }
    // A sentence of the bank lists its accepted wordings; the others get rule-based ones.
    val fromBank = sentence.element.isNotEmpty()
    // Null until the answer has been judged.
    val verdict by produceState<Boolean?>(null, index, checked, wordings) {
        value = null
        val alternatives = wordings
        if (checked && alternatives != null) value = withContext(Dispatchers.Default) {
            if (fromBank || judge != null) (listOf(sentence.ja) + sentence.accept).any { AlternateWordings.accepts(typed.text, it, emptyList()) }
            else AlternateWordings.accepts(typed.text, sentence.ja, alternatives)
        }
    }
    val accepted = verdict == true
    // A try counts once it is judged, for a sentence that is kept.
    LaunchedEffect(verdict) {
        val good = verdict ?: return@LaunchedEffect
        if (index !in before) practice.find(sentence.ja)?.let { before[index] = it; practice.record(sentence.ja, good) }
    }
    val exact = accepted && AnswerCheck.clean(typed.text) == AnswerCheck.clean(sentence.ja)
    // The same sentence, polite for a casual one and the reverse.
    val otherRegister by produceState<Wording?>(null, index) {
        value = null
        value = withContext(Dispatchers.Default) { AlternateWordings.otherRegister(sentence.ja) }
    }
    // Vocabulary clues, all shown at once when asked for.
    var cluesShown by rememberSaveable(index) { mutableStateOf(false) }
    val clues by produceState<List<VocabClue>?>(null, index, cluesShown) {
        value = null
        if (cluesShown) value = sentence.vocab.ifEmpty {
            withContext(Dispatchers.IO) { wordRepository.sentenceVocabulary(sentence.elementId, sentence.ja) }
        }
    }
    analysisOpen?.let { open ->
        com.example.michi.ui.screens.review.ReviewSentenceAnalysisScreen(
            sentence = open, subtitle = open.text, wordRepository = wordRepository, onBack = { analysisOpen = null })
        return
    }
    @Composable
    fun Tokenized(ja: String, position: Int) {
        val speak = { text: String, id: String -> safeSpeakMichiTts(tts, text, id, context); Unit }
        com.example.michi.ui.screens.review.ReviewExampleSentenceItem(
            sentence = com.example.michi.data.model.ReviewExampleSentence(ja, sentence.en, ""),
            wordRepository = wordRepository, analysisSentence = analysed[ja], elementId = "write-$index",
            sentenceIndex = position, reviewPrefs = reviewPrefs, defaultFurigana = furigana, furiganaResetKey = 0,
            highlightTargetForm = false, highlightReviewVocabulary = colored,
            onPlayExample = speak, onLoopExample = speak, isPlaying = false, isLooping = false,
            activeEntryId = null, loopingEntryId = null, useContextGlosses = true,
            onPlayEntry = speak, onLoopEntry = speak,
            onSentenceLongPress = { analysisOpen = analysed[ja] },
            showTranslation = false
        )
    }

    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    // "Check", or Enter on the keyboard: the answer shows and the keyboard goes away.
    fun check() {
        if (checked || wordings == null) return
        focusManager.clearFocus()
        keyboard?.hide()
        checked = true
        if (com.example.michi.data.repository.readsAnswersAloud(context)) safeSpeakMichiTts(tts, sentence.ja, "write-${sentence.ja.hashCode()}", context)
        WritingSentenceBank.practised(context, sentence.element)
    }

    Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
        SubScreenHeader(if (judge == null) "Write sentences" else "Write a story", onExit) {
            FuriganaButton(furigana) { furigana = !furigana; prefs.edit().putBoolean("write_furigana", furigana).apply() }
        }
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (judge == null) Text("${index + 1}/${sentences.size}", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = AppColors.TextPrimary)
            else StoryScore(judge.score)
            if (index > 0 || checked) UndoAnswerButton(::previous)
            Spacer(Modifier.weight(1f))
            PillButton("How to type kana", Icons.Default.Keyboard, { guide = true })
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            MichiCard(Modifier.fillMaxWidth()) {
                Text("Write this in Japanese", fontSize = 13.sp, color = AppColors.TextSecondary)
                if (judge == null) Text(sentence.en, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = AppColors.TextPrimary, modifier = Modifier.padding(top = 4.dp))
                else androidx.compose.material3.Text(judge.prompt, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = AppColors.TextPrimary, modifier = Modifier.padding(top = 4.dp))
            }
            val box = rememberAnswerBox()
            with(box) {
                OutlinedTextField(
                    value = typed,
                    onValueChange = { v ->
                        if (checked) return@OutlinedTextField
                        // Keyboards that write a line break instead of sending their Enter action.
                        if (v.text.count { it == '\n' } > typed.text.count { it == '\n' }) { check(); return@OutlinedTextField }
                        typed = if (liveKana) liveKanaInput(typed, v, noSpaces = true) else withoutSpaces(v)
                    },
                    modifier = Modifier.fillMaxWidth().outline(),
                    enabled = !checked,
                    shape = shape, colors = colors(), interactionSource = source,
                    placeholder = { Text(if (liveKana) "Type romaji — it turns into kana" else "Your sentence", color = AppColors.TextSecondary) },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(autoCorrectEnabled = false, imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { check() }),
                    textStyle = androidx.compose.ui.text.TextStyle(fontFamily = com.example.michi.ui.theme.JapaneseFont.family, fontSize = 20.sp, color = AppColors.TextPrimary),
                    minLines = 2
                )
            }
            val found = clues
            if (cluesShown && found != null) {
                MichiCard(Modifier.fillMaxWidth(), padding = 12.dp) {
                    Text("Vocabulary", fontSize = 13.sp, color = AppColors.TextSecondary, fontWeight = FontWeight.SemiBold)
                    if (found.isEmpty()) Text("No vocabulary clue for this sentence.", fontSize = 14.sp, color = AppColors.TextSecondary)
                    found.forEach { clue ->
                        Text(clue.word + (if (clue.reading.isBlank()) "" else "（${clue.reading}）") + "  —  " + clue.meaning,
                            fontSize = 16.sp, color = AppColors.TextPrimary, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
            if (!checked && !cluesShown) {
                PillButton("Show vocabulary clues", Icons.Default.Lightbulb, { cluesShown = true }, Modifier.fillMaxWidth())
            }
            if (!checked) {
                Button(onClick = ::check,
                    enabled = wordings != null,
                    modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Header, contentColor = Color.White)) {
                    Text("Check", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (checked) {
                MichiCard(Modifier.fillMaxWidth(), color = if (accepted) Color(0x332E9E5B) else AppColors.CardBackground) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (accepted) "Correct answer" else "The sentence",
                            fontSize = 13.sp, color = if (accepted) Color(0xFF2E9E5B) else AppColors.TextSecondary,
                            fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        // Same switch as in stories and reviews: the blue / green word colours.
                        if (analysed.isNotEmpty()) Box(
                            Modifier.size(24.dp).border(1.5.dp, AppColors.Hint, CircleShape).clickable {
                                colored = !colored
                                reviewPrefs.edit().putBoolean("highlight_review_vocabulary", colored).apply()
                            },
                            contentAlignment = Alignment.Center
                        ) { if (colored) Box(Modifier.size(16.dp).background(Color(0xFF36C6CF), CircleShape)) }
                    }
                    if (analysed[sentence.ja] != null) Tokenized(sentence.ja, 0)
                    else Row(verticalAlignment = Alignment.CenterVertically) {
                        LessonText(sentence.ja, furigana, 22f, modifier = Modifier.weight(1f).padding(top = 4.dp))
                        IconButton(onClick = { safeSpeakMichiTts(tts, sentence.ja, "write-${sentence.ja.hashCode()}", context) }) {
                            Icon(Icons.AutoMirrored.Filled.VolumeUp, com.example.michi.translate.UiText.of("Play"), tint = AppColors.TextSecondary)
                        }
                    }
                    otherRegister?.let { other ->
                        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(other.label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = AppColors.TextSecondary,
                                modifier = Modifier.background(AppColors.ButtonBackground, RoundedCornerShape(50)).padding(horizontal = 9.dp, vertical = 2.dp))
                            LessonText(other.text, furigana, 16f, AppColors.TextPrimary, Modifier.padding(start = 8.dp), translate = false)
                        }
                    }
                    if (!exact && typed.text.isNotBlank()) {
                        LessonText("You wrote: ${typed.text}", furigana, 15f, AppColors.TextSecondary, Modifier.padding(top = 6.dp))
                    }
                    // Only real rewordings are listed; other spellings and politeness levels are accepted without being shown.
                    if (sentence.also.isNotEmpty()) {
                        Text("Also accepted", fontSize = 13.sp, color = AppColors.TextSecondary, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 10.dp))
                        sentence.also.forEachIndexed { i, other ->
                            if (analysed[other] != null) Tokenized(other, i + 1) else LessonText(other, furigana, 16f)
                        }
                    }
                }
                val isSaved = remember(savedVersion) { practice.isSaved(sentence.ja) }
                LaterToggle(isSaved) {
                    if (practice.toggle(sentence) && practice.find(sentence.ja)?.seen == 0) {
                        before[index] = practice.find(sentence.ja)!!
                        practice.record(sentence.ja, accepted)
                    }
                    savedVersion++
                }
                if (analysed.isNotEmpty()) {
                    com.example.michi.ui.tutorial.SentencePage(sentence.ja)
                    com.example.michi.ui.components.BoxRoom()
                }
            }
        }
        // Next stays at the bottom; there is nothing there while writing.
        if (checked && judge != null) Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(Triple("Not right", Color(0xFFB74645), false), Triple("Right", Color(0xFF2E774C), true)).forEach { (label, color, good) ->
                Button(onClick = { judge.onJudged(good); onExit() }, modifier = Modifier.weight(1f).height(54.dp), shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White)) {
                    Text(label, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }
        } else if (checked) Button(onClick = {
            if (index + 1 < sentences.size) index++ else onExit()
        }, modifier = Modifier.fillMaxWidth().padding(14.dp).height(54.dp), shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = AppColors.Header, contentColor = Color.White)) {
            Text(if (index + 1 < sentences.size) "Next" else "Finish", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** The field's value without any space or line break, the cursor staying after the same character. */
private fun withoutSpaces(value: TextFieldValue): TextFieldValue {
    if (value.text.none { it.isWhitespace() }) return value
    val cursor = value.text.take(value.selection.end).count { !it.isWhitespace() }
    return TextFieldValue(value.text.filterNot { it.isWhitespace() }, TextRange(cursor))
}

/** Keeps a sentence in "My list": a quiet row that fills in once it is saved. */
@Composable
private fun LaterToggle(saved: Boolean, onToggle: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier.fillMaxWidth()
            .background(if (saved) AppColors.Header.copy(alpha = 0.14f) else AppColors.CardBackground, shape)
            .border(1.dp, if (saved) AppColors.Header else AppColors.CardBorder, shape)
            .clickable(onClick = onToggle)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(if (saved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder, null,
            tint = if (saved) AppColors.Header else AppColors.TextSecondary)
        Column(Modifier.padding(start = 12.dp)) {
            Text(if (saved) "In my list" else "Practice this again later", fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold, color = AppColors.TextPrimary)
            Text(if (saved) "Tap to remove" else "Adds it to my list", fontSize = 12.sp, color = AppColors.TextSecondary)
        }
    }
}


/** A text box with a thick, clear outline (2 dp, 2.5 dp while typing) and its name above it. */
@Composable
private fun BoldField(label: String, value: String, onChange: (String) -> Unit) {
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val shape = RoundedCornerShape(8.dp)
    Column(Modifier.fillMaxWidth()) {
        Text(label, fontSize = 13.sp, color = if (focused) AppColors.Accent else AppColors.TextSecondary)
        androidx.compose.material3.OutlinedTextField(
            value = value, onValueChange = onChange,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                .border(if (focused) 2.5.dp else 2.dp, AppColors.Accent.copy(alpha = if (focused) 1f else 0.7f), shape),
            shape = shape,
            interactionSource = source,
            colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                focusedBorderColor = androidx.compose.ui.graphics.Color.Transparent,
                unfocusedBorderColor = androidx.compose.ui.graphics.Color.Transparent
            )
        )
    }
}
