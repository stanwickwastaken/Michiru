package com.example.michi.ui.screens.kana

import androidx.compose.foundation.layout.width
import com.example.michi.ui.tutorial.tutorialTarget
import androidx.compose.material.icons.filled.SwapHoriz
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.Icon
import com.example.michi.translate.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.IntOffset
import android.speech.tts.TextToSpeech
import com.example.michi.data.repository.configureMichiTts
import com.example.michi.data.repository.safeSpeakMichiTts
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.example.michi.data.kana.Kana
import com.example.michi.data.kana.KanaData
import com.example.michi.data.kana.KanaRow
import com.example.michi.data.kana.KanaScript
import com.example.michi.data.kana.KanaVariant
import com.example.michi.data.repository.ProfileRepository
import com.example.michi.data.repository.XpRules
import com.example.michi.ui.components.PrimaryButton
import com.example.michi.ui.components.SectionTitle
import com.example.michi.ui.components.SegmentedTabs
import com.example.michi.ui.components.SubScreenHeader
import com.example.michi.ui.theme.AppColors

internal const val KANA_PREFS = "michi_kana"
private const val PREF_PRACTICE_SELECTION = "practice_selection"
private const val PREF_PRACTICE_VARIANTS = "practice_variants"

internal val CorrectGreen = Color(0xFF2E9E5B)
internal val CorrectGreenLight = Color(0xFFD6F2E0)
internal val WrongRed = Color(0xFFD14B4B)
internal val WrongRedLight = Color(0xFFF7D9D9)

/** Choose characters, then a multiple-choice quiz: which romaji is this kana? */
@Composable
fun KanaPracticeScreen(profileRepository: ProfileRepository, onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(KANA_PREFS, Context.MODE_PRIVATE) }
    val lists = remember { PracticeLists(prefs) }
    var tab by remember { mutableIntStateOf(lists.tab) }           // 0 hiragana, 1 katakana, 2 both
    var variant by remember { mutableStateOf(lists.variant) }      // one kind of kana at a time
    var selected by remember(tab, variant) { mutableStateOf(lists.selection(tab, variant)) }
    var quizPool by remember { mutableStateOf<List<Kana>?>(null) }
    // Off: a kana is shown, pick its romaji. On: the romaji is shown, pick the kana.
    var inverted by remember { mutableStateOf(prefs.getBoolean("practice_inverted", false)) }

    val pool = quizPool
    if (pool == null) {
        KanaSelection(
            tab = tab,
            onTabChange = { tab = it; lists.tab = it },
            selected = selected,
            onSelectionChange = { selected = it; lists.save(tab, variant, it) },
            variant = variant,
            onVariantChange = { variant = it; lists.variant = it },
            inverted = inverted,
            onInvertedChange = { inverted = it; prefs.edit().putBoolean("practice_inverted", it).apply() },
            onStart = { quizPool = lists.shown(tab, variant).filter { it.id in selected } },
            onBack = onBack
        )
    } else {
        BackHandler { quizPool = null }
        com.example.michi.ui.components.ScreenGlow { KanaQuiz(
            pool = pool,
            inverted = inverted,
            profileRepository = profileRepository,
            onBackToSelection = { quizPool = null }
        ) }
    }
}

/**
 * What is chosen to practise. Every page of the screen (hiragana, katakana or both, times the kind of kana) has a
 * selection of its own, made only of kana shown on that page: what is practised is always what is on screen.
 */
internal class PracticeLists(private val prefs: android.content.SharedPreferences) {
    var tab: Int
        get() = prefs.getInt("practice_tab", 0).coerceIn(0, 2)
        set(value) = prefs.edit().putInt("practice_tab", value).apply()

    var variant: KanaVariant
        // A set, from when several kinds could be chosen.
        get() = prefs.getStringSet(PREF_PRACTICE_VARIANTS, null).orEmpty()
            .let { stored -> KanaVariant.entries.firstOrNull { it.name in stored } ?: KanaVariant.MONOGRAPH }
        set(value) = prefs.edit().putStringSet(PREF_PRACTICE_VARIANTS, setOf(value.name)).apply()

    fun shown(tab: Int, variant: KanaVariant): List<Kana> = KanaData.select(scriptsOf(tab).toSet(), setOf(variant))

    private fun key(tab: Int, variant: KanaVariant) = "practice_selection_${listOf("hiragana", "katakana", "both")[tab]}_${variant.name.lowercase()}"

    /** The page's own selection; until it is first changed, its part of the single one older versions had, or its first row. */
    fun selection(tab: Int, variant: KanaVariant): Set<String> {
        val stored = prefs.getStringSet(key(tab, variant), null) ?: prefs.getStringSet(PREF_PRACTICE_SELECTION, null)
            ?: return KanaData.rows(scriptsOf(tab).first()).first { it.variant == variant }.kana.map { it.id }.toSet()
        return shown(tab, variant).map { it.id }.filter { it in stored }.toSet()
    }

    fun save(tab: Int, variant: KanaVariant, ids: Set<String>) = prefs.edit().putStringSet(key(tab, variant), ids).apply()

    companion object {
        fun scriptsOf(tab: Int): List<KanaScript> = when (tab) {
            0 -> listOf(KanaScript.HIRAGANA)
            1 -> listOf(KanaScript.KATAKANA)
            else -> listOf(KanaScript.HIRAGANA, KanaScript.KATAKANA)
        }
    }
}

@Composable
private fun KanaSelection(
    tab: Int,
    onTabChange: (Int) -> Unit,
    selected: Set<String>,
    onSelectionChange: (Set<String>) -> Unit,
    variant: KanaVariant,
    onVariantChange: (KanaVariant) -> Unit,
    inverted: Boolean,
    onInvertedChange: (Boolean) -> Unit,
    onStart: () -> Unit,
    onBack: () -> Unit
) {
    val scripts = PracticeLists.scriptsOf(tab)
    val chosen = selected.size

    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        SubScreenHeader("Select kana to practice", onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            com.example.michi.ui.tutorial.TutorialPlace("kana")
            SegmentedTabs(listOf("Hiragana", "Katakana", "Both"), tab, onTabChange, Modifier.tutorialTarget("kana.tabs"),
                tutorialTargets = listOf("kana.hiragana", "kana.katakana"))
            // Which kind of kana is shown (and practised): quieter than the alphabets above, each with an example.
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                KanaVariant.entries.forEach { kind ->
                    KindTile(
                        sample = when (kind) { KanaVariant.MONOGRAPH -> "か"; KanaVariant.DIGRAPH -> "きゃ"; else -> "が" }
                            .let { if (tab == 1) it.map { c -> if (c in 'ぁ'..'ゖ') c + 0x60 else c }.joinToString("") else it },
                        label = if (kind == KanaVariant.MONOGRAPH) "Normal" else kind.label,
                        on = kind == variant, modifier = Modifier.weight(1f)
                    ) { onVariantChange(kind) }
                }
            }
            scripts.forEach { script ->
                val rows = KanaData.rows(script).filter { it.variant == variant }
                KanaTable(if (scripts.size > 1) script.label else null, rows, inverted, selected, onSelectionChange)
            }
            Spacer(Modifier.height(4.dp))
        }
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // What a question shows and what is asked for, beside the button that starts it.
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onInvertedChange(!inverted) }.padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Question and answer", Modifier.weight(1f), color = AppColors.TextSecondary, fontSize = 14.sp)
                androidx.compose.material3.Text(if (inverted) "a → あ" else "あ → a", color = AppColors.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Icon(Icons.Default.SwapHoriz, null, tint = AppColors.Accent, modifier = Modifier.padding(start = 8.dp).size(22.dp))
            }
            PrimaryButton(
                text = if (chosen == 0) "Select some kana" else "Start practice ($chosen kana)",
                onClick = onStart,
                enabled = chosen > 0
            )
        }
    }
}

/** One kind of kana: a sample and its name. */
@Composable
private fun KindTile(sample: String, label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier.clip(shape)
            .background(if (on) AppColors.Accent.copy(alpha = 0.16f) else Color.Transparent, shape)
            .border(if (on) 1.5.dp else 1.dp, if (on) AppColors.Accent else AppColors.CardBorder, shape)
            .clickable(onClick = onClick).padding(vertical = 9.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center
    ) {
        androidx.compose.material3.Text(sample, fontSize = 17.sp, color = if (on) AppColors.Accent else AppColors.TextSecondary, fontWeight = FontWeight.SemiBold)
        Text(label, Modifier.padding(start = 6.dp), fontSize = 13.sp, color = AppColors.TextPrimary, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
    }
}

/**
 * The kana of one alphabet in a single table, as in any kana chart: a row for each consonant, whose name takes or leaves the
 * whole row. One line above says how many are taken and takes or clears them all.
 */
@Composable
private fun KanaTable(title: String?, rows: List<KanaRow>, inverted: Boolean, selected: Set<String>, onSelectionChange: (Set<String>) -> Unit) {
    val ids = rows.flatMap { it.kana }.map { it.id }.toSet()
    val taken = ids.count { it in selected }
    val columns = if (rows.any { it.variant == KanaVariant.DIGRAPH }) 3 else 5
    com.example.michi.ui.components.MichiCard(Modifier.fillMaxWidth(), padding = 12.dp) {
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (title != null) Text(title, Modifier.padding(end = 10.dp), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AppColors.TextPrimary)
            Text("$taken of ${ids.size} selected", Modifier.weight(1f), fontSize = 13.sp, color = AppColors.TextSecondary)
            val all = taken == ids.size
            Text(if (all) "Clear all" else "Select all", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Accent,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onSelectionChange(if (all) selected - ids else selected + ids) }
                    .padding(horizontal = 8.dp, vertical = 6.dp))
        }
        rows.forEach { row ->
            val rowIds = row.kana.map { it.id }.toSet()
            val whole = rowIds.all { it in selected }
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    Modifier.width(40.dp).height(44.dp).clip(RoundedCornerShape(8.dp))
                        .clickable { onSelectionChange(if (whole) selected - rowIds else selected + rowIds) },
                    contentAlignment = Alignment.Center
                ) {
                    androidx.compose.material3.Text(row.label, fontSize = 15.sp, maxLines = 1, softWrap = false,
                        fontWeight = if (whole) FontWeight.Bold else FontWeight.Medium, color = if (whole) AppColors.Accent else AppColors.TextSecondary)
                }
                row.kana.forEach { kana ->
                    val on = kana.id in selected
                    Box(
                        Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(9.dp))
                            .background(if (on) AppColors.Accent else AppColors.ButtonBackground)
                            .clickable { onSelectionChange(if (on) selected - kana.id else selected + kana.id) },
                        contentAlignment = Alignment.Center
                    ) {
                        // Reversed practice: the table shows what the questions will show.
                        Text(if (inverted) kana.answer else kana.text, fontSize = if (inverted) 16.sp else 20.sp,
                            maxLines = 1, color = if (on) Color.White else AppColors.TextPrimary)
                    }
                }
                repeat(columns - row.kana.size) { Spacer(Modifier.weight(1f)) }   // short rows (Y, W) keep the same columns
            }
        }
    }
}

/** A compact tinted pill with an icon, for the secondary actions of this screen. */
@Composable
private fun SoftButton(text: String, icon: ImageVector, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(
        Modifier
            .clip(shape)
            .background(AppColors.SelectedFill, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(icon, null, tint = AppColors.TextPrimary, modifier = Modifier.size(18.dp))
        Text(text, color = AppColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun CheckSquare(checked: Boolean, partial: Boolean = false) {
    Box(
        modifier = Modifier
            .size(22.dp)
            .background(if (checked) AppColors.Header else Color.Transparent, RoundedCornerShape(5.dp))
            .border(1.5.dp, if (checked || partial) AppColors.Accent else AppColors.TextSecondary, RoundedCornerShape(5.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (checked) Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(16.dp))
        else if (partial) Box(Modifier.size(width = 10.dp, height = 2.dp).background(AppColors.Header))
    }
}

/**
 * One round = every chosen kana once, shuffled. A right answer is read aloud with a soft
 * green glow and moves on by itself; a wrong one shakes the kana, glows red and lets you try
 * again. A kana that needed a retry comes back three cards later.
 */
@Composable
private fun KanaQuiz(pool: List<Kana>, inverted: Boolean, profileRepository: ProfileRepository, onBackToSelection: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var round by remember { mutableIntStateOf(0) }
    var queue by remember(round) { mutableStateOf(pool.shuffled()) }
    var correctFirstTry by remember(round) { mutableIntStateOf(0) }
    var missed by remember(round) { mutableStateOf(setOf<String>()) }
    var wrongChoices by remember(round) { mutableStateOf(setOf<String>()) }
    var rightChoice by remember(round) { mutableStateOf<String?>(null) }
    val current = queue.firstOrNull()

    // Page glow and kana shake.
    val flash = com.example.michi.ui.components.LocalScreenGlow.current
    val shake = remember { Animatable(0f) }

    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    DisposableEffect(Unit) {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                engine?.let { runCatching { configureMichiTts(context, it) }; tts = it }
            }
        }
        onDispose { engine?.stop(); engine?.shutdown(); tts = null }
    }

    val options = remember(current, round, queue.size) {
        current?.let { if (inverted) makeKanaOptions(it, pool) else makeOptions(it, pool) }.orEmpty()
    }

    fun answer(option: String) {
        val kana = current ?: return
        if (rightChoice != null || option in wrongChoices) return
        if (option == if (inverted) kana.text else kana.answer) {
            rightChoice = option
            val firstTry = wrongChoices.isEmpty()
            if (firstTry && kana.id !in missed) correctFirstTry++
            profileRepository.award(if (firstTry) XpRules.KANA_CORRECT_XP else 0, correct = firstTry)
            safeSpeakMichiTts(tts, kana.text, "kana-${kana.id}", context)
            flash(CorrectGreen, 0.30f, 750)
            scope.launch {
                delay(700L)
                val rest = queue.drop(1).toMutableList()
                if (!firstTry) rest.add(minOf(3, rest.size), kana)
                queue = rest
                wrongChoices = emptySet()
                rightChoice = null
            }
        } else {
            if (wrongChoices.isEmpty()) profileRepository.award(0, correct = false)
            wrongChoices = wrongChoices + option
            missed = missed + kana.id
            flash(WrongRed, 0.34f, 650)
            scope.launch {
                shake.snapTo(0f)
                shake.animateTo(
                    0f,
                    keyframes {
                        durationMillis = 360
                        -14f at 45
                        12f at 105
                        -9f at 165
                        6f at 225
                        -3f at 285
                    }
                )
            }
        }
    }

    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        SubScreenHeader("Kana practice", onBackToSelection) {
            Text(
                "${pool.size - queue.map { it.id }.toSet().size} / ${pool.size}",
                modifier = Modifier.padding(end = 16.dp),
                color = AppColors.TextSecondary
            )
        }
        if (current == null) {
            Column(
                Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("Round complete", fontSize = 26.sp, fontWeight = FontWeight.SemiBold, color = AppColors.TextPrimary)
                Spacer(Modifier.height(8.dp))
                val accuracy = if (pool.isEmpty()) 0 else correctFirstTry * 100 / pool.size
                Text("$accuracy % right first time", fontSize = 17.sp, color = AppColors.TextSecondary)
                if (missed.isNotEmpty()) {
                    Spacer(Modifier.height(20.dp))
                    SectionTitle("To work on")
                    Text(
                        missed.mapNotNull { KanaData.byId(it) }.joinToString("   ") { "${it.text} ${it.answer}" },
                        fontSize = 18.sp,
                        textAlign = TextAlign.Center,
                        color = AppColors.TextPrimary
                    )
                }
                Spacer(Modifier.height(28.dp))
                PrimaryButton("Practice again", { round++ })
                Spacer(Modifier.height(10.dp))
                SoftButton("Back to selection", Icons.AutoMirrored.Filled.ArrowBack, onBackToSelection)
            }
            return@Column
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            Column(
                Modifier.fillMaxSize().padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(12.dp))
                Text(if (!inverted) "What is the romaji for this character?"
                    else if (current.script == KanaScript.HIRAGANA) "Which hiragana is this?" else "Which katakana is this?", color = AppColors.TextSecondary, fontSize = 15.sp)
                Spacer(Modifier.weight(0.6f))
                Text(
                    if (inverted) current.answer else current.text,
                    modifier = Modifier.offset { IntOffset(shake.value.dp.roundToPx(), 0) },
                    fontSize = if (current.text.length > 1) 84.sp else 110.sp,
                    color = when {
                        rightChoice != null -> CorrectGreen
                        else -> AppColors.TextPrimary
                    }
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (wrongChoices.isNotEmpty() && rightChoice == null) "Not that one, try again" else " ",
                    color = WrongRed,
                    fontSize = 14.sp
                )
                Spacer(Modifier.weight(0.2f))
                options.chunked(2).forEach { pair ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        pair.forEach { option ->
                            val isRight = option == rightChoice
                            val isWrong = option in wrongChoices
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(60.dp)
                                    .background(
                                        when {
                                            isRight -> CorrectGreenLight
                                            isWrong -> WrongRedLight
                                            else -> AppColors.CardBackground
                                        },
                                        RoundedCornerShape(12.dp)
                                    )
                                    .border(
                                        1.5.dp,
                                        when {
                                            isRight -> CorrectGreen
                                            isWrong -> WrongRed
                                            else -> AppColors.CardBorder
                                        },
                                        RoundedCornerShape(12.dp)
                                    )
                                    .clickable(enabled = rightChoice == null && !isWrong) { answer(option) },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    option,
                                    fontSize = if (inverted) 30.sp else 20.sp,
                                    color = if (isWrong) WrongRed.copy(alpha = 0.7f) else AppColors.TextPrimary,
                                    textDecoration = if (isWrong) TextDecoration.LineThrough else null
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
                Spacer(Modifier.weight(0.4f))
                Spacer(Modifier.height(40.dp))
            }
        }
    }
}

/** The kana asked for and three others of the same writing and kind, none read the same. */
private fun makeKanaOptions(kana: Kana, pool: List<Kana>): List<String> {
    val others = (pool.shuffled() + KanaData.all.shuffled())
        .filter { it.script == kana.script && it.variant == kana.variant && it.answer != kana.answer }
        .distinctBy { it.answer }
        .take(3)
        .map { it.text }
    return (others + kana.text).shuffled()
}

/** The right answer plus three wrong ones, preferring look-alikes from the same kind of kana. */
private fun makeOptions(kana: Kana, pool: List<Kana>): List<String> {
    val sameKind = (pool + KanaData.all)
        .filter { it.script == kana.script && it.variant == kana.variant && it.answer != kana.answer }
        .map { it.answer }
        .distinct()
        .shuffled()
    val wrong = (sameKind + KanaData.all.map { it.answer }.shuffled())
        .filter { it != kana.answer }
        .distinct()
        .take(3)
    return (wrong + kana.answer).shuffled()
}
