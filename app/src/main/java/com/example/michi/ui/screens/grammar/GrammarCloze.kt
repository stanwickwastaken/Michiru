// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.screens.grammar

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.michi.data.japanese.AnswerCheck
import com.example.michi.data.repository.GrammarExample
import com.example.michi.data.repository.GrammarPoint
import com.example.michi.data.repository.GrammarRepository
import com.example.michi.data.repository.ProfileRepository
import com.example.michi.data.repository.XpRules
import com.example.michi.translate.Text
import com.example.michi.translate.TextButton
import com.example.michi.ui.components.PrimaryButton
import com.example.michi.ui.components.SecondaryButton
import com.example.michi.ui.components.SubScreenHeader
import com.example.michi.ui.components.rememberAnswerBox
import com.example.michi.ui.theme.AppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Green = Color(0xFF2E9E5B)
private val Red = Color(0xFFD14B4B)
private val Orange = Color(0xFFD9822B)
private val TargetTint = Color(0xFF2F8A83)

/** The translation, the part that stands for the tested grammar marked (in English only: the marks are on it). */
@Composable
private fun TestedEnglish(example: GrammarExample) = GrammarEnglish(example, 15f, TextAlign.Center)

@Composable
internal fun GrammarEnglish(example: GrammarExample, fontSize: Float, textAlign: TextAlign? = null) {
    val context = LocalContext.current
    MarkedEnglish(example.ja, example.target, example.en, fontSize, textAlign) { GrammarEnglishMarks.of(context, example) }
}

/**
 * [en], or its bundled translation, with the part that stands for [target] in [ja] coloured: [parts] in English, the marks made for
 * the five languages whose lessons are translated by hand otherwise. A translation made on the phone is shown plain.
 */
@Composable
internal fun MarkedEnglish(ja: String, target: String, en: String, fontSize: Float, textAlign: TextAlign? = null, parts: () -> List<String>) {
    val code = com.example.michi.translate.TranslationService.targetCode
    // Read off the screen's thread: the first time, a whole file of marks is loaded.
    val marked by produceState<Pair<String, List<String>>?>(null, ja, target, en, code) {
        value = withContext(Dispatchers.Default) {
            if (code == "en") en to parts()
            else com.example.michi.translate.LessonText.lookup(en)?.let { it to com.example.michi.translate.LessonText.marksOf(ja, target) }
        }
    }
    val (shown, coloured) = marked?.takeIf { it.second.isNotEmpty() } ?: run {
        Text(en, color = AppColors.TextSecondary, fontSize = fontSize.sp, textAlign = textAlign)
        return
    }
    androidx.compose.material3.Text(
        buildAnnotatedString {
            append(shown)
            coloured.forEach { spec -> markedRange(shown, spec)?.let { addStyle(SpanStyle(color = AppColors.StudiedPart, fontWeight = FontWeight.Bold), it.first, it.last + 1) } }
        },
        color = AppColors.TextSecondary, fontSize = fontSize.sp, textAlign = textAlign
    )
}

/** Where [spec] stands in [text]: "Hello#2" is the second "Hello". Whole words first ("a" in "a cat", not the one inside "cat"). */
internal fun markedRange(text: String, spec: String): IntRange? {
    val part = spec.substringBefore('#')
    val nth = (spec.substringAfter('#', "1").toIntOrNull() ?: 1) - 1
    if (part.isEmpty()) return null
    // Languages written without spaces have no words to look for.
    if (part.any { it in '\u3040'..'\u30ff' || it in '\u3400'..'\u9fff' }) return Regex.fromLiteral(part).findAll(text).elementAtOrNull(nth)?.range
    val whole = Regex("(?<![\\p{L}\\p{M}])" + Regex.escape(part) + "(?![\\p{L}\\p{M}])").findAll(text).elementAtOrNull(nth)
    return (whole ?: Regex.fromLiteral(part).findAll(text).elementAtOrNull(nth))?.range
}

/** assets/grammar_english.json: "sentence|tested part" to the parts of its translation, separated by |. */
private object GrammarEnglishMarks {
    @Volatile private var marks: org.json.JSONObject? = null

    fun of(context: android.content.Context, example: GrammarExample): List<String> {
        val all = marks ?: synchronized(this) { marks ?: runCatching {
            org.json.JSONObject(context.assets.open("grammar_english.json").bufferedReader().use { it.readText() })
        }.getOrDefault(org.json.JSONObject()).also { marks = it } }
        return all.optString(example.ja + "|" + example.target).split('|').filter { it.isNotEmpty() }
    }
}

/** Practice of one lesson: complete each of its sentences with the missing part. */
@Composable
internal fun GrammarPractice(
    point: GrammarPoint,
    grammarRepository: GrammarRepository,
    profileRepository: ProfileRepository,
    speak: (String) -> Unit,
    onExit: () -> Unit
) {
    var round by rememberSaveable { mutableIntStateOf(0) }
    // The order of the sentences; saved like the rest, to come back to the same one from another page.
    val order = rememberSaveable { kotlin.random.Random.nextInt() }
    // The same setting as the lesson's and the reviews', so it stays as chosen.
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("michi_grammar", android.content.Context.MODE_PRIVATE) }
    var furigana by remember { mutableStateOf(prefs.getBoolean("lesson_furigana", false)) }
    val sentences = remember(round) { point.examples.shuffled(kotlin.random.Random(order + round)) }
    // The keyboard does not open by itself; once the user has opened it, the next sentences do.
    var typing by rememberSaveable { mutableStateOf(false) }
    var index by rememberSaveable(round) { mutableIntStateOf(0) }
    var firstTry by rememberSaveable(round) { mutableIntStateOf(0) }
    val example = sentences.getOrNull(index)
    var answered by rememberSaveable(round, index) { mutableStateOf(false) }
    var attempt by rememberSaveable(round) { mutableIntStateOf(0) }
    // Sentences whose result is already counted: answering them again after going back changes nothing.
    var counted by rememberSaveable(round) { mutableStateOf(listOf<Int>()) }
    fun back() {
        if (!answered && index > 0) index--
        answered = false
        attempt++
    }
    androidx.activity.compose.BackHandler(enabled = example != null && (answered || index > 0)) { back() }

    // The right/wrong glow covers the whole page under the app bar, the lesson's header included.
    com.example.michi.ui.components.ScreenGlow {
    Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
        SubScreenHeader(point.shownPattern, onExit) {
            if (example != null && (answered || index > 0)) UndoAnswerButton(::back)
            Text(
                "${(index + 1).coerceAtMost(sentences.size)} / ${sentences.size}",
                modifier = Modifier.padding(end = 10.dp),
                color = AppColors.TextSecondary
            )
            FuriganaButton(furigana) { furigana = !furigana; prefs.edit().putBoolean("lesson_furigana", furigana).apply() }
        }
        if (example == null) {
            LaunchedEffect(Unit) { grammarRepository.recordScore(point.id, firstTry) }
            Column(
                Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("$firstTry / ${sentences.size}", fontSize = 44.sp, fontWeight = FontWeight.Bold,
                    color = if (firstTry == sentences.size) Green else AppColors.TextPrimary)
                Text("right first time", color = AppColors.TextSecondary, fontSize = 16.sp)
                Spacer(Modifier.height(28.dp))
                PrimaryButton("Practice again", { round++ })
                Spacer(Modifier.height(10.dp))
                SecondaryButton("Back to the lesson", onExit, Modifier.fillMaxWidth())
            }
            return@Column
        }
        key(round, index, attempt) {
            GrammarCloze(
                repository = grammarRepository,
                example = example,
                speak = speak,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                furigana = furigana,
                autoFocus = typing,
                onTyping = { typing = true },
                optionSeed = round * 1000 + index,
                onMiss = { if (index !in counted) profileRepository.award(0, correct = false) },
                onSolved = { clean ->
                    answered = true
                    if (index !in counted) {
                        counted = ArrayList(counted + index)
                        if (clean) firstTry++
                        profileRepository.award(if (clean) XpRules.GRAMMAR_CORRECT_XP else 0, correct = clean)
                    }
                }
            ) { solved ->
                if (solved) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HearAgainButton({ speak(example.ja) }, Modifier.weight(1f))
                    PrimaryButton("Next", { index++ }, Modifier.weight(1f))
                }
            }
        }
    }
    }
}

/** The blank: spaces that do not break, underlined, so that the line has no gaps (a row of ＿ does in most fonts). */
private const val BLANK = "\u00A0\u00A0\u00A0\u00A0\u00A0\u00A0\u00A0\u00A0\u00A0\u00A0\u00A0\u00A0"

/** What to change in a valid answer that is not the expected one. */
private fun adviceFor(other: com.example.michi.data.repository.OtherAnswer, register: String): String = when {
    other.kind == "N" -> "That works too, but another form is expected: ${other.hint}"
    register == "polite" -> "Right form, but use polite speech here"
    register == "casual" -> "Right form, but use casual speech here"
    else -> "Right form, but use formal speech here"
}

@Composable
private fun RegisterChip(register: String) {
    val label = when (register) { "polite" -> "Polite"; "casual" -> "Casual"; "formal" -> "Formal"; else -> return }
    Text(label, color = TargetTint, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.background(TargetTint.copy(alpha = 0.14f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 3.dp))
}

/**
 * One sentence with a blank where the grammar goes. The missing part is typed (kana, kanji or romaji); the user
 * can switch to four suggestions in a 2x2 grid, and that choice is remembered.
 * Right: soft green glow and the sentence is read aloud. Wrong: it shakes with a red glow, try again.
 * Give each new question its own `key` so that it starts clean.
 *
 * With [autoFocus] off the keyboard waits until the field is touched; [onTyping] is called when the field is used.
 * [onMiss] is called at the first mistake, [onSolved] once with true when it was right first time.
 */
@Composable
internal fun GrammarCloze(
    repository: GrammarRepository,
    example: GrammarExample,
    speak: (String) -> Unit,
    modifier: Modifier = Modifier,
    onMiss: () -> Unit = {},
    onSolved: (firstTry: Boolean) -> Unit,
    furigana: Boolean = false,
    autoFocus: Boolean = true,
    onTyping: () -> Unit = {},
    optionSeed: Int = 0,   // keeps the suggestions in the same order when the question comes back
    below: @Composable ColumnScope.(solved: Boolean) -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("michi_grammar", android.content.Context.MODE_PRIVATE) }
    val liveKana = remember {
        context.getSharedPreferences("michi_review_settings", android.content.Context.MODE_PRIVATE).getBoolean("live_kana_input", true)
    }
    var suggestions by remember { mutableStateOf(prefs.getBoolean("cloze_suggestions", false)) }
    val options = rememberSaveable { ArrayList((example.distractors + example.target).distinct().shuffled(kotlin.random.Random(example.ja.hashCode() + optionSeed))) }
    var typed by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue("")) }
    var wrong by rememberSaveable { mutableStateOf(listOf<String>()) }
    var solved by rememberSaveable { mutableStateOf(false) }
    var revealed by rememberSaveable { mutableStateOf(false) }
    var missed by rememberSaveable { mutableStateOf(false) }
    // A valid answer that is not the expected one: what to change, until the next try.
    var advice by remember { mutableStateOf<String?>(null) }
    var alsoRight by rememberSaveable { mutableStateOf<String?>(null) }
    val guide by produceState<com.example.michi.data.repository.AnswerGuide?>(null) {
        value = withContext(Dispatchers.Default) { repository.answerGuide(example) }
    }
    val readings by produceState<List<String>?>(null) {
        value = withContext(Dispatchers.Default) { repository.answerReadings(example) }
    }
    val scope = rememberCoroutineScope()
    val flash = com.example.michi.ui.components.LocalScreenGlow.current
    val shake = remember { Animatable(0f) }
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    var firstShown by remember { mutableStateOf(true) }
    LaunchedEffect(suggestions) {
        val wanted = autoFocus || !firstShown   // choosing "Type it instead" always opens the keyboard
        firstShown = false
        if (suggestions) focusManager.clearFocus() else if (!solved && wanted) runCatching { focus.requestFocus() }
    }

    fun miss() {
        if (!missed) { missed = true; onMiss() }
    }

    fun finish(right: Boolean) {
        solved = true
        focusManager.clearFocus()
        onSolved(right && !missed)
        if (com.example.michi.data.repository.readsAnswersAloud(context)) speak(example.ja)
        if (right) {
            flash(Green, 0.30f, 750)
        }
    }

    fun answer(text: String) {
        if (solved || AnswerCheck.clean(text).isEmpty()) return
        advice = null
        val other = if (AnswerCheck.matches(text, example.target, readings.orEmpty())) null
            else guide?.others?.firstOrNull { AnswerCheck.matches(text, it.text, listOf(it.reading)) }
        if (other == null && AnswerCheck.matches(text, example.target, readings.orEmpty())) {
            finish(true)
        } else if (other?.kind == "OK") {
            alsoRight = other.text
            finish(true)
        } else if (other != null) {
            // Valid, but not what is asked: no mistake counted, a small shake and what to change.
            advice = adviceFor(other, guide?.register.orEmpty())
            flash(Orange, 0.24f, 650)
            scope.launch {
                shake.snapTo(0f)
                shake.animateTo(0f, keyframes {
                    durationMillis = 300
                    -6f at 45; 5f at 105; -4f at 165; 2f at 225
                })
            }
        } else {
            miss()
            if (text !in wrong) wrong = wrong + text
            flash(Red, 0.34f, 650)
            scope.launch {
                shake.snapTo(0f)
                shake.animateTo(0f, keyframes {
                    durationMillis = 360
                    -12f at 45; 10f at 105; -8f at 165; 5f at 225; -2f at 285
                })
            }
        }
    }

    Box(modifier) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Once answered the instruction goes, so that the lesson moves up.
            if (!solved) {
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (suggestions) "Choose the missing part" else "Type the missing part", color = AppColors.TextSecondary, fontSize = 14.sp)
                    // The register expected, so that a polite and a casual answer are not a guess.
                    guide?.let { RegisterChip(it.register) }
                }
                Spacer(Modifier.height(18.dp))
            } else Spacer(Modifier.height(8.dp))
            val start = example.ja.indexOf(example.target)
            val shownSentence = @Composable {
            LessonText(
                buildAnnotatedString {
                    if (start < 0) { append(example.ja); return@buildAnnotatedString }
                    append(example.ja.substring(0, start))
                    if (solved) withStyle(SpanStyle(color = Green, fontWeight = FontWeight.Bold)) { append(example.target) }
                    else withStyle(SpanStyle(color = AppColors.StudiedPart, fontWeight = FontWeight.Bold, textDecoration = TextDecoration.Underline)) { append(BLANK) }
                    append(example.ja.substring(start + example.target.length))
                },
                furigana = furigana,
                fontSize = 24f,
                color = AppColors.TextPrimary,
                modifier = Modifier.heightIn(min = if (solved) 0.dp else 76.dp).offset { IntOffset(shake.value.dp.roundToPx(), 0) },
                textAlign = TextAlign.Center
            )
            }
            // Once answered, its words can be tapped and held like those of any example.
            if (solved) AnalysedSentence(example.ja, example.en, example.target, furigana, speak = speak, plain = shownSentence)
            else shownSentence()
            Spacer(Modifier.height(8.dp))
            // The word to conjugate, so that only the grammar has to be found.
            if (!solved) remember(example) { repository.verbHint(example) }?.let {
                LessonText(it, furigana = false, fontSize = 18f, color = TargetTint, textAlign = TextAlign.Center, translate = false)
                Spacer(Modifier.height(8.dp))
            }
            // The translation is always shown: for some points a wrong choice is still grammatical.
            TestedEnglish(example)
            Spacer(Modifier.height(4.dp))
            if (!solved || revealed || alsoRight != null) Text(
                when {
                    revealed -> "Answer shown"
                    solved -> "Your answer is right too: $alsoRight"
                    advice != null -> advice.orEmpty()
                    !solved && wrong.isNotEmpty() -> "Not that one, try again"
                    else -> " "
                },
                color = when { revealed -> AppColors.TextSecondary; solved -> Green; advice != null -> Orange; else -> Red },
                fontSize = 14.sp, textAlign = TextAlign.Center,
                fontWeight = if (advice != null && !solved) FontWeight.SemiBold else null
            )
            Spacer(Modifier.height(if (solved) 8.dp else 14.dp))
            if (!solved) {
                if (suggestions) {
                    options.chunked(2).forEach { pair ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 5.dp).height(IntrinsicSize.Max),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEach { option ->
                                val isWrong = option in wrong
                                Box(
                                    Modifier.weight(1f).fillMaxHeight().heightIn(min = 60.dp)
                                        .background(if (isWrong) Red.copy(alpha = 0.16f) else AppColors.CardBackground, RoundedCornerShape(12.dp))
                                        .border(1.5.dp, if (isWrong) Red else AppColors.CardBorder, RoundedCornerShape(12.dp))
                                        .clickable(enabled = !isWrong) { answer(option) }
                                        .padding(horizontal = 8.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(option, fontSize = 18.sp, textAlign = TextAlign.Center,
                                        color = if (isWrong) Red else AppColors.TextPrimary,
                                        textDecoration = if (isWrong) TextDecoration.LineThrough else null)
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                } else {
                    val box = rememberAnswerBox()
                    with(box) {
                        OutlinedTextField(
                            value = typed,
                            onValueChange = { v ->
                                val before = typed.text
                                typed = if (liveKana) liveKanaInput(typed, v) else v
                                if (typed.text != before) advice = null
                            },
                            modifier = Modifier.fillMaxWidth().outline().focusRequester(focus).onFocusChanged { if (it.isFocused) onTyping() },
                            shape = shape, colors = colors(), interactionSource = source,
                            placeholder = { Text(if (liveKana) "Type romaji, it turns into kana" else "Kana or romaji",
                                color = AppColors.TextSecondary, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
                            textStyle = TextStyle(fontFamily = com.example.michi.ui.theme.JapaneseFont.family, fontSize = 20.sp, color = AppColors.TextPrimary, textAlign = TextAlign.Center),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { if (readings != null) answer(typed.text) })
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    PrimaryButton("Check", { answer(typed.text) }, enabled = readings != null && typed.text.isNotBlank())
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = {
                        suggestions = !suggestions
                        prefs.edit().putBoolean("cloze_suggestions", suggestions).apply()
                    }) { Text(if (suggestions) "Type it instead" else "Show suggestions") }
                    TextButton(onClick = { miss(); revealed = true; finish(false) }) { Text("Show answer") }
                }
            }
            below(solved)
            if (solved) {
                com.example.michi.ui.tutorial.SentencePage(example.ja)
                com.example.michi.ui.components.BoxRoom()
            } else Spacer(Modifier.height(24.dp))
        }
    }
}
