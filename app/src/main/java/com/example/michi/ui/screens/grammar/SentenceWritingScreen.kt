package com.example.michi.ui.screens.grammar

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import android.speech.tts.TextToSpeech
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Lightbulb
import com.example.michi.ui.components.PrimaryButton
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
import com.example.michi.data.repository.PracticeSentence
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
    var session by remember { mutableStateOf<List<PracticeSentence>?>(null) }
    val writePrefs = remember { context.getSharedPreferences("michi_sentence_practice", android.content.Context.MODE_PRIVATE) }
    // Every choice of this menu is kept, also after a restart.
    var tab by remember { mutableIntStateOf(writePrefs.getInt("write_tab", 0)) }
    var levels by remember { mutableStateOf(writePrefs.getString("write_levels", null)?.split(",")?.filter { it.isNotBlank() } ?: listOf("N5")) }
    var countText by remember { mutableStateOf(writePrefs.getInt("write_count", 10).toString()) }
    val count = countText.toIntOrNull() ?: 0
    var guide by rememberSaveable { mutableStateOf(false) }
    if (guide) KanaTypingGuide { guide = false }
    var version by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(false) }

    val current = session
    if (current != null) {
        WritingSession(current, wordRepository, practice, prefs.getBoolean("live_kana_input", true), onExit = { session = null; version++ })
        return
    }
    Column(Modifier.fillMaxSize()) {
    SubScreenHeader("Write sentences", onBack)
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SegmentedTabs(listOf("New sentences", "My list (${remember(version) { practice.saved().size }})"), tab, { tab = it; writePrefs.edit().putInt("write_tab", it).apply() })
        if (tab == 0) {
            MichiCard(Modifier.fillMaxWidth()) {
                Text("Write the sentence", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = AppColors.TextPrimary)
                Text("You see the English, write the Japanese, then the real sentence is shown. Keep the ones worth practicing.",
                    fontSize = 14.sp, color = AppColors.TextSecondary, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
                LevelChips(levels, { levels = it; writePrefs.edit().putString("write_levels", it.joinToString(",")).apply() }, Modifier.fillMaxWidth(), soft = true)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 10.dp)) {
                    Text("Sentences", color = AppColors.TextPrimary, modifier = Modifier.weight(1f))
                    NumberField(countText, { value ->
                        countText = value
                        value.toIntOrNull()?.takeIf { it > 0 }?.let { writePrefs.edit().putInt("write_count", it).apply() }
                    })
                }
                Button(
                    onClick = {
                        loading = true
                        scope.launch {
                            val byId = wordRepository.words.value.associateBy { it.id }
                            val picked = withContext(Dispatchers.IO) {
                                // The example sentences of the lessons only stand in when the bank has nothing.
                                WritingSentenceBank.pick(context, levels, count).ifEmpty {
                                    wordRepository.sampleSentences(count) { id -> byId[id]?.jlptLevel?.name in levels }
                                }
                            }
                            loading = false
                            session = picked.takeIf { it.isNotEmpty() }
                        }
                    },
                    enabled = !loading && levels.isNotEmpty() && count > 0,
                    modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Header, contentColor = Color.White)
                ) { Text(if (loading) "Finding sentences…" else "Start", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
            }
            PillButton("How to type kana", Icons.Default.Keyboard, { guide = true }, Modifier.fillMaxWidth())
        } else {
            val saved = remember(version) { practice.saved() }
            // null: closed; "" : a new sentence; otherwise the Japanese of the one being edited.
            var editing by rememberSaveable { mutableStateOf<String?>(null) }
            editing?.let { key ->
                val old = saved.firstOrNull { it.ja == key }
                OwnSentenceDialog(old?.ja.orEmpty(), old?.en.orEmpty(), onDismiss = { editing = null }) { ja, en ->
                    practice.put(ja, en, replacing = old?.ja)
                    editing = null
                    version++
                }
            }
            PillButton("Add my own sentence", Icons.Default.Add, { editing = "" }, Modifier.fillMaxWidth())
            if (saved.isEmpty()) {
                MichiCard(Modifier.fillMaxWidth()) {
                    Text("Nothing here yet. Add your own sentences, or keep one after writing it.", color = AppColors.TextSecondary)
                }
            } else {
                Button(
                    onClick = {
                        scope.launch {
                            session = withContext(Dispatchers.IO) {
                                saved.shuffled().map { WritingSentenceBank.find(context, it.ja) ?: PracticeSentence("", it.ja, it.en, it.target) }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Header, contentColor = Color.White)
                ) { Text("Practice my ${saved.size} sentences", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
                saved.sortedBy { if (it.lastGood == false) 0 else if (it.lastGood == null) 1 else 2 }.forEach { s ->
                    MichiCard(Modifier.fillMaxWidth().clickable { editing = s.ja }, padding = 12.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(s.en, fontSize = 15.sp, color = AppColors.TextPrimary)
                                Text(s.ja, fontSize = 14.sp, color = AppColors.TextSecondary)
                                Text(
                                    if (s.seen == 0) "Not practiced yet" else "${s.good}/${s.seen} written right" +
                                        (if (s.lastGood == false) " · last time missed" else ""),
                                    fontSize = 12.sp, color = if (s.lastGood == false) Color(0xFFB74645) else AppColors.TextSecondary
                                )
                            }
                            IconButton(onClick = { practice.remove(s.ja); version++ }) {
                                Icon(Icons.Default.Delete, com.example.michi.translate.UiText.of("Remove"), tint = AppColors.TextSecondary)
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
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
private fun WritingSession(sentences: List<PracticeSentence>, wordRepository: WordRepository, practice: SentencePracticeRepository, liveKana: Boolean, onExit: () -> Unit) {
    val context = LocalContext.current
    var index by rememberSaveable { mutableIntStateOf(0) }
    var typed by remember(index) { mutableStateOf(TextFieldValue("")) }
    var checked by remember(index) { mutableStateOf(false) }
    var right by rememberSaveable { mutableIntStateOf(0) }
    var savedVersion by remember(index) { mutableIntStateOf(0) }
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    var guide by rememberSaveable { mutableStateOf(false) }
    if (guide) KanaTypingGuide { guide = false }
    DisposableEffect(Unit) {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) engine?.let { runCatching { configureMichiTts(context, it) }; tts = it }
        }
        onDispose { engine?.stop(); engine?.shutdown(); tts = null }
    }
    val prefs = remember { context.getSharedPreferences("michi_sentence_practice", android.content.Context.MODE_PRIVATE) }
    var furigana by remember { mutableStateOf(prefs.getBoolean("write_furigana", false)) }
    // Back leaves the practice for the menu of the sentences.
    BackHandler(onBack = onExit)
    if (index >= sentences.size) {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Done: $right of ${sentences.size} written right", fontSize = 20.sp, color = AppColors.TextPrimary, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(16.dp))
            PrimaryButton("Back to the menu", onExit)
        }
        return
    }
    val sentence = sentences[index]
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
    var popupIndex by remember(index) { mutableIntStateOf(-1) }
    var analysisOpen by remember(index) { mutableStateOf<com.example.michi.data.repository.ReadingSentence?>(null) }
    // A sentence of the bank lists its accepted wordings; the others get rule-based ones.
    val fromBank = sentence.element.isNotEmpty()
    val accepted by produceState(false, checked, wordings) {
        val alternatives = wordings
        value = checked && alternatives != null &&
            withContext(Dispatchers.Default) {
                if (fromBank) (listOf(sentence.ja) + sentence.accept).any { AlternateWordings.accepts(typed.text, it, emptyList()) }
                else AlternateWordings.accepts(typed.text, sentence.ja, alternatives)
            }
    }
    val exact = accepted && AnswerCheck.clean(typed.text) == AnswerCheck.clean(sentence.ja)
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
            onPopupActivate = { popupIndex = position }, popupActive = popupIndex == position,
            showTranslation = false
        )
    }

    Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
        SubScreenHeader("Write sentences", onExit) {
            FuriganaButton(furigana) { furigana = !furigana; prefs.edit().putBoolean("write_furigana", furigana).apply() }
        }
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${index + 1}/${sentences.size}", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = AppColors.TextPrimary, modifier = Modifier.weight(1f))
            PillButton("How to type kana", Icons.Default.Keyboard, { guide = true })
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            MichiCard(Modifier.fillMaxWidth()) {
                Text("Write this in Japanese", fontSize = 13.sp, color = AppColors.TextSecondary)
                Text(sentence.en, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = AppColors.TextPrimary, modifier = Modifier.padding(top = 4.dp))
            }
            OutlinedTextField(
                value = typed,
                onValueChange = { v ->
                    if (checked) return@OutlinedTextField
                    typed = if (liveKana) liveKanaInput(typed, v, noSpaces = true) else withoutSpaces(v)
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = !checked,
                label = { Text(if (liveKana) "Type romaji — it turns into kana" else "Your sentence") },
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(autoCorrectEnabled = false),
                textStyle = androidx.compose.ui.text.TextStyle(fontFamily = com.example.michi.ui.theme.JapaneseFont.family, fontSize = 20.sp, color = AppColors.TextPrimary),
                minLines = 2
            )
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
                Button(onClick = { checked = true; WritingSentenceBank.practised(context, sentence.element) },
                    enabled = wordings != null,
                    modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Header, contentColor = Color.White)) {
                    Text("Check", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (checked) {
                MichiCard(Modifier.fillMaxWidth(), color = if (accepted) Color(0x332E9E5B) else AppColors.CardBackground) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (exact) "Exactly right" else if (accepted) "Right, another wording" else "The sentence",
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
                LaterToggle(isSaved) { practice.toggle(sentence); savedVersion++ }
            }
        }
        // Next stays at the bottom; there is nothing there while writing.
        if (checked) Button(onClick = {
            // Counted right only if the answer was recognised.
            if (accepted) right++
            if (practice.isSaved(sentence.ja)) practice.record(sentence.ja, accepted)
            index++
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
