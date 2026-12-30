// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.screens.kana

import androidx.compose.ui.text.font.FontFamily
import android.content.Context
import android.speech.tts.TextToSpeech
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.IntOffset
import com.example.michi.ui.components.rememberKept
import com.example.michi.data.repository.configureMichiTts
import com.example.michi.data.repository.safeSpeakMichiTts
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.os.SystemClock
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.Dispatchers
import androidx.compose.material3.Text as RawText
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.example.michi.translate.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import com.example.michi.data.kana.Kana
import com.example.michi.data.kana.KanaData
import com.example.michi.data.kana.KanaScript
import com.example.michi.data.kana.KanaVariant
import com.example.michi.data.repository.ProfileRepository
import com.example.michi.data.repository.XpRules
import kotlinx.coroutines.delay

internal val HayakanaBackground = Color(0xFF1F1E24)
private val GameBackground = HayakanaBackground
private val GameTile = Color(0xFF2A2931)
private val GameTileOn = Color(0xFF4A3A3A)
/** The navigation bar under the game: a shade above its background, so it blends but stays distinct. */
internal val HayakanaNavBar = Color(0xFF2A2931)
private val GameText = Color(0xFFF1EEE6)
private val GameDim = Color(0xFF9D9AA6)
private val GameAccent = Color(0xFFF29E7A)   // apricot
private val GameWrong = Color(0xFFE0525C)
private val GameCard = Color(0xFFF7F0E3)
private val GameCardBack = Color(0xFFCFC6B8)
private val GameInk = Color(0xFF2B2630)
private val CardShape = RoundedCornerShape(28.dp)

private const val THROW_MS = 750
private const val CARD_RATIO = 1.45f                  // width : height, a landscape card

private enum class HayakanaPhase { SETUP, PLAYING, DONE }

/**
 * Hayakana (早かな, "fast kana"): every chosen kana appears once, in random order; type its
 * romaji as fast as possible. A correct answer reads the kana aloud and throws the card away;
 * a wrong letter shakes the card red and clears the field. Tapping the card turns it over to show
 * the reading. Only runs without a turned card set a best time (typing slips are allowed: they cost time).
 */
@Composable
@Suppress("UNUSED_PARAMETER") // no back button here: the system back gesture leaves the screen
fun HayakanaScreen(profileRepository: ProfileRepository, onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(KANA_PREFS, Context.MODE_PRIVATE) }
    var scripts by remember {
        mutableStateOf(
            prefs.getStringSet("haya_scripts", null)?.mapNotNull { runCatching { KanaScript.valueOf(it) }.getOrNull() }?.toSet()
                ?: setOf(KanaScript.HIRAGANA)
        )
    }
    var variants by remember {
        mutableStateOf(
            prefs.getStringSet("haya_variants", null)?.mapNotNull { runCatching { KanaVariant.valueOf(it) }.getOrNull() }?.toSet()
                ?: setOf(KanaVariant.MONOGRAPH)
        )
    }
    var phase by rememberKept("haya.phase") { mutableStateOf(HayakanaPhase.SETUP) }
    var deck by rememberKept("haya.deck") { mutableStateOf(emptyList<Kana>()) }
    var index by rememberKept("haya.index") { mutableIntStateOf(0) }
    var input by remember { mutableStateOf("") }          // letters typed so far for the current card
    var turned by rememberKept("haya.turned") { mutableIntStateOf(-1) }      // index of the card turned over
    var slips by rememberKept("haya.slips") { mutableIntStateOf(0) }
    var peeked by rememberKept("haya.peeked") { mutableStateOf(false) }      // a card was turned over to see its reading
    var slipped by rememberKept("haya.slipped") { mutableStateOf(setOf<String>()) }
    var startedAt by remember { mutableLongStateOf(0L) }
    var elapsed by rememberKept("haya.elapsed") { mutableLongStateOf(0L) }
    var flashWrong by remember { mutableIntStateOf(0) }
    var finishing by rememberKept("haya.finishing") { mutableStateOf(false) }
    var flying by remember { mutableStateOf(listOf<Triple<Int, Kana, Boolean>>()) }   // cards thrown away: index, kana, turned over
    val shake = remember { Animatable(0f) }
    val red = remember { Animatable(0f) }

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
    // Every kana of the chosen set is rendered ahead (setup time, then in the background) and played from memory.
    val voices = remember { KanaVoiceCache(context) }
    DisposableEffect(Unit) { voices.start(); onDispose { voices.shutdown() } }
    LaunchedEffect(scripts, variants) {
        kotlinx.coroutines.delay(300)
        if (!voices.awaitReady()) return@LaunchedEffect
        withContext(Dispatchers.IO) {
            KanaData.select(scripts, variants).forEach { voices.render("haya-${it.id}", it.text) }
        }
    }
    var newBest by rememberKept("haya.newBest") { mutableStateOf(false) }
    // Speaking configures the voice first, which is slow: done off the main thread so typing never waits.
    val scope = rememberCoroutineScope()
    val speech = remember { Dispatchers.IO.limitedParallelism(1) }

    val configKey = "haya_best_" + scripts.map { it.name }.sorted().joinToString("+") + "_" +
        variants.map { it.name }.sorted().joinToString("+")
    val best = prefs.getLong(configKey, -1L)

    fun start() {
        prefs.edit()
            .putStringSet("haya_scripts", scripts.map { it.name }.toSet())
            .putStringSet("haya_variants", variants.map { it.name }.toSet())
            .apply()
        deck = KanaData.select(scripts, variants).shuffled()
        index = 0; input = ""; turned = -1; slips = 0; slipped = emptySet(); peeked = false; newBest = false
        finishing = false; flying = emptyList(); flashWrong = 0
        startedAt = SystemClock.elapsedRealtime(); elapsed = 0L
        phase = HayakanaPhase.PLAYING
    }

    fun finish() {
        elapsed = SystemClock.elapsedRealtime() - startedAt
        // A run where a card was turned over does not count as a best time.
        if (!peeked && (best < 0 || elapsed < best)) {
            prefs.edit().putLong(configKey, elapsed).apply()
            newBest = true
        }
        val clean = deck.size - slipped.size
        profileRepository.award(clean * XpRules.KANA_CORRECT_XP + if (slips == 0 && slipped.isEmpty()) deck.size else 0)
        // The result screen follows once the last card has flown off.
        index = deck.size
        finishing = true
    }

    /** The letters typed for the current card. True when the field is to be emptied (card done, or a slip). */
    fun type(raw: String): Boolean {
        val typed = raw.lowercase().filter { it in 'a'..'z' || it == '\'' }
        val kana = deck.getOrNull(index) ?: return true
        return when {
            typed.isEmpty() -> { input = ""; false }
            kana.romaji.any { it == typed } -> {
                input = ""
                flying = flying + Triple(index, kana, turned == index)
                if (index + 1 >= deck.size) finish() else index++
                // The rendered voice starts at once; a kana not rendered yet is spoken the usual way.
                if (!voices.play("haya-${kana.id}")) scope.launch(speech) { safeSpeakMichiTts(tts, kana.text, "haya-${kana.id}", context, quick = true) }
                true
            }
            kana.romaji.any { it.startsWith(typed) } -> { input = typed; false }
            else -> {
                slips++
                slipped = slipped + kana.id
                flashWrong++
                input = ""
                true
            }
        }
    }

    BackHandler(enabled = phase != HayakanaPhase.SETUP) { phase = HayakanaPhase.SETUP }

    Column(
        Modifier
            .fillMaxSize()
            .background(GameBackground)
            .navigationBarsPadding()
            .imePadding()
    ) {
        when (phase) {
            HayakanaPhase.SETUP -> Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("早かな", color = GameAccent, fontSize = 36.sp, fontWeight = FontWeight.Bold)
                    Text("Hayakana", color = GameText, fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, letterSpacing = 4.sp, modifier = Modifier.padding(bottom = 4.dp))
                }
                Spacer(Modifier.height(6.dp))
                Text("Type each kana's romaji as fast as you can.", color = GameDim, fontSize = 14.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(28.dp))
                GameLabel("Writing system")
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    KanaScript.entries.forEach { script ->
                        GameTileButton(
                            big = if (script == KanaScript.HIRAGANA) "か" else "カ",
                            label = script.label,
                            on = script in scripts,
                            modifier = Modifier.weight(1f)
                        ) { scripts = if (script in scripts) scripts - script else scripts + script }
                    }
                }
                Spacer(Modifier.height(24.dp))
                GameLabel("Variants")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KanaVariant.entries.forEach { variant ->
                        GameTileButton(
                            big = variant.sample,
                            label = variant.label,
                            on = variant in variants,
                            modifier = Modifier.weight(1f)
                        ) { variants = if (variant in variants) variants - variant else variants + variant }
                    }
                }
                Spacer(Modifier.height(24.dp))
                val count = KanaData.select(scripts, variants).size
                Text(
                    if (best >= 0) "$count kana  ·  ${count * 60_000L / best.coerceAtLeast(1)} per minute  ·  best ${formatExact(best)}" else "$count kana",
                    color = GameDim,
                    fontSize = 14.sp
                )
                Spacer(Modifier.height(14.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .background(if (count > 0) GameAccent else GameTile, RoundedCornerShape(50))
                        .clickable(enabled = count > 0) { start() }
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Start", color = if (count > 0) GameInk else GameDim, fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                }
                Spacer(Modifier.height(24.dp))
            }

            HayakanaPhase.PLAYING -> {
                val current = deck.getOrNull(index)
                LaunchedEffect(finishing) {
                    if (finishing) {
                        delay(THROW_MS.toLong())
                        phase = HayakanaPhase.DONE
                    } else {
                        // The time spent on another page (Settings…) does not count.
                        startedAt = SystemClock.elapsedRealtime() - elapsed
                        while (true) {
                            elapsed = SystemClock.elapsedRealtime() - startedAt
                            delay(100L)
                        }
                    }
                }
                LaunchedEffect(flashWrong) {
                    if (flashWrong > 0) {
                        launch {
                            red.snapTo(1f)
                            red.animateTo(0f, tween(450))
                        }
                        shake.snapTo(0f)
                        shake.animateTo(0f, keyframes {
                            durationMillis = 360
                            -16f at 45
                            14f at 105
                            -10f at 165
                            6f at 225
                            -3f at 285
                        })
                    }
                }
                Column(
                    Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(Modifier.height(14.dp))
                    // Score strip: time, a progress line, cards done.
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(formatTime(elapsed), color = GameAccent, fontSize = 24.sp, fontFamily = FontFamily.Monospace)
                        Spacer(Modifier.width(14.dp))
                        Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(50)).background(GameTile)) {
                            Box(
                                Modifier
                                    .fillMaxWidth(if (deck.isEmpty()) 0f else index.toFloat() / deck.size)
                                    .height(6.dp)
                                    .background(GameAccent)
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Text("${deck.size - index} left", color = GameText, fontSize = 16.sp, fontFamily = FontFamily.Monospace)
                    }
                    Spacer(Modifier.height(12.dp))
                    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        // The cards shrink when the keyboard leaves little room, so nothing overlaps.
                        val cardHeight = minOf(170.dp, maxHeight - 28.dp, (maxWidth - 48.dp) / CARD_RATIO).coerceAtLeast(60.dp)
                        val cardWidth = cardHeight * CARD_RATIO
                        // A fanned deck behind the current card.
                        val behind = (deck.size - index - 1).coerceIn(0, 2)
                        for (layer in behind downTo 1) {
                            Box(
                                Modifier
                                    .size(cardWidth, cardHeight)
                                    .graphicsLayer { rotationZ = if (layer == 1) -5f else 6f }
                                    .background(GameCardBack, CardShape)
                            )
                        }
                        if (current != null) {
                            key(index) {
                                val flip by animateFloatAsState(if (turned == index) 180f else 0f, tween(200), label = "flip")
                                KanaGameCard(
                                    current,
                                    cardHeight,
                                    Modifier
                                        .offset { IntOffset(shake.value.dp.roundToPx(), 0) }
                                        .graphicsLayer { rotationY = flip; cameraDistance = 12f * density }
                                        .clickable(remember { MutableInteractionSource() }, indication = null) {
                                            if (turned == index) turned = -1
                                            else {
                                                turned = index
                                                peeked = true
                                                slipped = slipped + current.id
                                            }
                                        },
                                    red.value,
                                    showBack = flip > 90f
                                )
                            }
                        }
                        flying.forEach { (id, kana, shownBack) ->
                            key(id) {
                                val progress = remember { Animatable(0f) }
                                LaunchedEffect(Unit) {
                                    // Fast at the start, so the next card shows at once.
                                    progress.animateTo(1f, tween(THROW_MS, easing = LinearOutSlowInEasing))
                                    flying = flying.filterNot { it.first == id }
                                }
                                KanaGameCard(
                                    kana,
                                    cardHeight,
                                    Modifier.graphicsLayer {
                                        // A card that was turned over keeps showing its romaji as it leaves.
                                        if (shownBack) { rotationY = 180f; cameraDistance = 12f * density }
                                        translationX = progress.value * 420.dp.toPx()
                                        rotationZ = progress.value * 24f
                                    },
                                    0f,
                                    showBack = shownBack
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    // The keyboard writes into an invisible native field; the letters are drawn above it.
                    Box(
                        Modifier
                            .width(180.dp)
                            .height(56.dp)
                            .background(GameTile, RoundedCornerShape(50))
                            .border(2.dp, lerp(GameAccent, GameWrong, red.value), RoundedCornerShape(50)),
                        contentAlignment = Alignment.Center
                    ) {
                        KanaInputField(onText = ::type, modifier = Modifier.fillMaxSize()) {
                            setTextColor(android.graphics.Color.TRANSPARENT)
                            isCursorVisible = false
                            isLongClickable = false
                        }
                        RawText(input, color = GameText, fontSize = 24.sp, maxLines = 1)
                    }
                    Spacer(Modifier.height(14.dp))
                }
            }

            HayakanaPhase.DONE -> Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(12.dp))
                Column(
                    Modifier.fillMaxWidth().background(GameTile, CardShape).padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(formatExact(elapsed), color = GameAccent, fontSize = 48.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        when {
                            newBest -> "New best time!"
                            peeked -> "Runs with a turned card do not count for the best time"
                            best >= 0 -> "Best: ${formatExact(best)}"
                            else -> ""
                        },
                        color = GameText,
                        fontSize = 15.sp,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        "${deck.size} kana  ·  ${deck.size * 60_000L / elapsed.coerceAtLeast(1)} per minute",
                        color = GameDim,
                        fontSize = 14.sp
                    )
                }
                if (slipped.isNotEmpty()) {
                    Spacer(Modifier.height(22.dp))
                    GameLabel("To practice")
                    Text(
                        slipped.mapNotNull { KanaData.byId(it) }.joinToString("   ") { "${it.text} ${it.answer}" },
                        color = GameText,
                        fontSize = 18.sp,
                        textAlign = TextAlign.Center
                    )
                }
                Spacer(Modifier.height(30.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    GameTextButton("Again") { start() }
                    GameTextButton("Change") { phase = HayakanaPhase.SETUP }
                }
            }
        }
    }
}

@Composable
private fun KanaGameCard(kana: Kana, height: Dp, modifier: Modifier, red: Float, showBack: Boolean = false) {
    Box(
        modifier
            .size(height * CARD_RATIO, height)
            .background(lerp(GameCard, GameWrong, red * 0.55f), CardShape),
        contentAlignment = Alignment.Center
    ) {
        val scale = height / 170.dp
        if (showBack) {
            // Mirrored back, so it reads the right way round once the card has turned.
            RawText(kana.answer, fontSize = (56 * scale).sp, color = GameInk, modifier = Modifier.graphicsLayer { rotationY = 180f })
        } else {
            RawText(kana.text, fontSize = ((if (kana.text.length > 1) 64 else 92) * scale).sp, color = GameInk)
        }
    }
}

@Composable
private fun GameLabel(text: String) {
    Text(text, color = GameAccent, fontSize = 17.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, letterSpacing = 2.sp, modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp))
}

@Composable
private fun GameTileButton(big: String, label: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .height(96.dp)
            .background(if (on) GameTileOn else GameTile, RoundedCornerShape(22.dp))
            .border(2.dp, if (on) GameAccent else Color.Transparent, RoundedCornerShape(22.dp))
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(big, color = GameText, fontSize = 30.sp)
        Text(label, color = GameText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun GameTextButton(text: String, onClick: () -> Unit) {
    Box(
        Modifier
            .border(2.dp, GameAccent, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 28.dp, vertical = 10.dp)
    ) {
        Text(text, color = GameAccent, fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
    }
}

private fun formatTime(ms: Long): String {
    val totalSeconds = ms / 1000
    return "%02d:%02d".format(java.util.Locale.ROOT, totalSeconds / 60, totalSeconds % 60)
}

/** The result of a run, to the hundredth of a second. */
private fun formatExact(ms: Long): String =
    "%02d:%02d.%02d".format(java.util.Locale.ROOT, ms / 60_000, ms / 1000 % 60, ms / 10 % 100)
