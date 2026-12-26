package com.example.michi.ui.screens.grammar

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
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
private val TargetTint = Color(0xFF2F8A83)

/** The translation, the part that stands for the tested grammar marked (in English only: the marks are on it). */
@Composable
private fun TestedEnglish(example: GrammarExample) {
    val context = LocalContext.current
    val english = com.example.michi.translate.TranslationService.targetCode == "en"
    val parts = remember(example, english) { if (english) GrammarEnglishMarks.of(context, example) else emptyList() }
    if (parts.isEmpty()) {
        Text(example.en, color = AppColors.TextSecondary, fontSize = 15.sp, textAlign = TextAlign.Center)
        return
    }
    androidx.compose.material3.Text(
        buildAnnotatedString {
            append(example.en)
            parts.forEach { part ->
                // A whole word where there is one ("a" in "a cat", not the one inside "cat").
                val at = Regex("(?<![A-Za-z])" + Regex.escape(part) + "(?![A-Za-z])").find(example.en)?.range?.first ?: example.en.indexOf(part)
                if (at >= 0) addStyle(SpanStyle(color = TargetTint, fontWeight = FontWeight.Bold), at, at + part.length)
            }
        },
        color = AppColors.TextSecondary, fontSize = 15.sp, textAlign = TextAlign.Center
    )
}

/** assets/grammar_english.json: "sentence|tested part" to the parts of its translation, separated by |. */
private object GrammarEnglishMarks {
    private var marks: org.json.JSONObject? = null

    fun of(context: android.content.Context, example: GrammarExample): List<String> {
        val all = marks ?: runCatching {
            org.json.JSONObject(context.assets.open("grammar_english.json").bufferedReader().use { it.readText() })
        }.getOrDefault(org.json.JSONObject()).also { marks = it }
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
    var round by remember { mutableIntStateOf(0) }
    // The same setting as the lesson's and the reviews', so it stays as chosen.
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("michi_grammar", android.content.Context.MODE_PRIVATE) }
    var furigana by remember { mutableStateOf(prefs.getBoolean("lesson_furigana", false)) }
    val sentences = remember(round) { point.examples.shuffled() }
    // The keyboard does not open by itself; once the user has opened it, the next sentences do.
    var typing by rememberSaveable { mutableStateOf(false) }
    var index by remember(round) { mutableIntStateOf(0) }
    var firstTry by remember(round) { mutableIntStateOf(0) }
    val example = sentences.getOrNull(index)

    // The right/wrong glow covers the whole page under the app bar, the lesson's header included.
    ScreenGlow {
    Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
        SubScreenHeader(point.shownPattern, onExit) {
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
        key(round, index) {
            GrammarCloze(
                repository = grammarRepository,
                example = example,
                speak = speak,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                furigana = furigana,
                autoFocus = typing,
                onTyping = { typing = true },
                onMiss = { profileRepository.award(0, correct = false) },
                onSolved = { clean ->
                    if (clean) firstTry++
                    profileRepository.award(if (clean) XpRules.GRAMMAR_CORRECT_XP else 0, correct = clean)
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

/** Lets [GrammarCloze] flash its glow over the whole screen given here instead of over its own area. */
private val LocalScreenGlow = androidx.compose.runtime.staticCompositionLocalOf<((Color, Float, Int) -> Unit)?> { null }

@Composable
private fun ScreenGlow(content: @Composable () -> Unit) {
    val glow = remember { Animatable(0f) }
    var color by remember { mutableStateOf(Green) }
    val scope = rememberCoroutineScope()
    val flash: (Color, Float, Int) -> Unit = { c, strength, ms ->
        color = c
        scope.launch { glow.snapTo(strength); glow.animateTo(0f, tween(ms)) }
    }
    Box(Modifier.fillMaxSize()) {
        androidx.compose.runtime.CompositionLocalProvider(LocalScreenGlow provides flash) { content() }
        if (glow.value > 0.001f) GlowLayer(color, glow.value)
    }
}

@Composable
private fun GlowLayer(color: Color, strength: Float) {
    Box(
        Modifier.fillMaxSize().drawBehind {
            drawRect(Brush.radialGradient(0.35f to Color.Transparent, 1f to color.copy(alpha = strength), center = center, radius = size.maxDimension * 0.6f))
        }
    )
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
    below: @Composable ColumnScope.(solved: Boolean) -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("michi_grammar", android.content.Context.MODE_PRIVATE) }
    val liveKana = remember {
        context.getSharedPreferences("michi_review_settings", android.content.Context.MODE_PRIVATE).getBoolean("live_kana_input", true)
    }
    var suggestions by remember { mutableStateOf(prefs.getBoolean("cloze_suggestions", false)) }
    val options = rememberSaveable { ArrayList((example.distractors + example.target).distinct().shuffled()) }
    var typed by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue("")) }
    var wrong by rememberSaveable { mutableStateOf(listOf<String>()) }
    var solved by rememberSaveable { mutableStateOf(false) }
    var revealed by rememberSaveable { mutableStateOf(false) }
    var missed by rememberSaveable { mutableStateOf(false) }
    val readings by produceState<List<String>?>(null) {
        value = withContext(Dispatchers.Default) { repository.answerReadings(example) }
    }
    val scope = rememberCoroutineScope()
    val glow = remember { Animatable(0f) }
    var glowColor by remember { mutableStateOf(Green) }
    val screenGlow = LocalScreenGlow.current
    fun flash(c: Color, strength: Float, ms: Int) {
        if (screenGlow != null) screenGlow(c, strength, ms)
        else { glowColor = c; scope.launch { glow.snapTo(strength); glow.animateTo(0f, tween(ms)) } }
    }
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
        speak(example.ja)
        if (right) {
            flash(Green, 0.30f, 750)
        }
    }

    fun answer(text: String) {
        if (solved || AnswerCheck.clean(text).isEmpty()) return
        if (AnswerCheck.matches(text, example.target, readings.orEmpty())) {
            finish(true)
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
                Text(if (suggestions) "Choose the missing part" else "Type the missing part", color = AppColors.TextSecondary, fontSize = 14.sp)
                Spacer(Modifier.height(18.dp))
            } else Spacer(Modifier.height(8.dp))
            val start = example.ja.indexOf(example.target)
            LessonText(
                buildAnnotatedString {
                    if (start < 0) { append(example.ja); return@buildAnnotatedString }
                    append(example.ja.substring(0, start))
                    if (solved) withStyle(SpanStyle(color = Green, fontWeight = FontWeight.Bold)) { append(example.target) }
                    else withStyle(SpanStyle(color = TargetTint, fontWeight = FontWeight.Bold)) { append(" ＿＿＿ ") }
                    append(example.ja.substring(start + example.target.length))
                },
                furigana = furigana,
                fontSize = 24f,
                color = AppColors.TextPrimary,
                modifier = Modifier.heightIn(min = if (solved) 0.dp else 76.dp).offset { IntOffset(shake.value.dp.roundToPx(), 0) },
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            // The word to conjugate, so that only the grammar has to be found.
            if (!solved) remember(example) { repository.verbHint(example) }?.let {
                LessonText(it, furigana = false, fontSize = 18f, color = TargetTint, textAlign = TextAlign.Center, translate = false)
                Spacer(Modifier.height(8.dp))
            }
            // The translation is always shown: for some points a wrong choice is still grammatical.
            TestedEnglish(example)
            Spacer(Modifier.height(4.dp))
            if (!solved || revealed) Text(
                when {
                    revealed -> "Answer shown"
                    !solved && wrong.isNotEmpty() -> "Not that one, try again"
                    else -> " "
                },
                color = if (revealed) AppColors.TextSecondary else Red, fontSize = 14.sp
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
                                typed = if (liveKana) liveKanaInput(typed, v) else v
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
            } else {
                readings?.firstOrNull()?.takeIf { it != example.target }?.let {
                    Text("${example.target}（$it）", fontSize = 16.sp, color = AppColors.TextPrimary, modifier = Modifier.padding(bottom = 12.dp))
                }
            }
            below(solved)
            Spacer(Modifier.height(24.dp))
        }
        if (glow.value > 0.001f) GlowLayer(glowColor, glow.value)
    }
}
