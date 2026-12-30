// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.screens.kana

import android.content.Context
import androidx.activity.compose.BackHandler
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.example.michi.ui.components.rememberKept
import com.example.michi.translate.Text
import com.example.michi.translate.translated
import androidx.compose.ui.graphics.toArgb
import com.example.michi.ui.components.NumberField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.michi.data.kana.KanaText
import com.example.michi.data.model.JlptLevel
import com.example.michi.data.model.KanaWord
import com.example.michi.data.model.MichiWord
import com.example.michi.data.repository.ProfileRepository
import com.example.michi.data.repository.WordRepository
import com.example.michi.data.repository.XpRules
import com.example.michi.data.repository.configureMichiTts
import com.example.michi.data.repository.safeSpeakMichiTts
import com.example.michi.ui.components.EntryInformationDialog
import com.example.michi.ui.components.MichiCard
import com.example.michi.ui.components.PrimaryButton
import com.example.michi.ui.components.SecondaryButton
import com.example.michi.ui.components.SectionTitle
import com.example.michi.ui.components.SubScreenHeader
import com.example.michi.ui.components.ToggleTile
import com.example.michi.ui.theme.AppColors

private data class WordCard(val word: KanaWord, val katakana: Boolean)

/**
 * Read real words written only in kana: x hiragana words and y katakana words from the
 * dictionary, shuffled together. Type the reading in romaji; with "repeat missed" on, a
 * wrong word comes back later until every word of the loop has been read right.
 */
@Composable
fun KanaReadingScreen(
    wordRepository: WordRepository,
    profileRepository: ProfileRepository,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(KANA_PREFS, Context.MODE_PRIVATE) }
    var hiraText by remember { mutableStateOf(prefs.getInt("words_hira", 5).toString()) }
    var kataText by remember { mutableStateOf(prefs.getInt("words_kata", 5).toString()) }
    val hiraCount = hiraText.toIntOrNull() ?: 0
    val kataCount = kataText.toIntOrNull() ?: 0
    var repeatMissed by remember { mutableStateOf(prefs.getBoolean("words_repeat", true)) }
    var levels by remember {
        mutableStateOf(
            prefs.getStringSet("words_levels", null)?.mapNotNull { runCatching { JlptLevel.valueOf(it) }.getOrNull() }?.toSet()
                ?: setOf(JlptLevel.N5)
        )
    }
    val states = com.example.michi.ui.components.kept()
    var session by rememberKept("reading.session") { mutableStateOf<List<WordCard>?>(null) }

    // Connected to the voice while the words are being chosen, so the first answer is spoken at once.
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    DisposableEffect(Unit) {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) engine?.let {
                runCatching { configureMichiTts(context, it) }
                tts = it
            }
        }
        onDispose { engine?.stop(); engine?.shutdown(); tts = null }
    }

    val current = session
    if (current == null) {
        Column(Modifier.fillMaxSize().navigationBarsPadding()) {
            SubScreenHeader("Kana reading", onBack)
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SectionTitle("Words in the loop")
                MichiCard(padding = 10.dp) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        CountField("Hiragana", hiraText, Modifier.weight(1f)) {
                            hiraText = it
                            prefs.edit().putInt("words_hira", it.toIntOrNull() ?: 0).apply()
                        }
                        Spacer(Modifier.width(16.dp))
                        CountField("Katakana", kataText, Modifier.weight(1f)) {
                            kataText = it
                            prefs.edit().putInt("words_kata", it.toIntOrNull() ?: 0).apply()
                        }
                    }
                }
                SectionTitle("Word levels")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(JlptLevel.N5, JlptLevel.N4, JlptLevel.N3, JlptLevel.N2, JlptLevel.N1).forEach { level ->
                        ToggleTile(
                            selected = level in levels,
                            onClick = { levels = if (level in levels && levels.size > 1) levels - level else levels + level },
                            modifier = Modifier.weight(1f).height(44.dp)
                        ) {
                            Text(level.name, color = if (level in levels) androidx.compose.ui.graphics.Color.White else AppColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                MichiCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Repeat missed words", color = AppColors.TextPrimary, modifier = Modifier.weight(1f))
                        com.example.michi.ui.components.MichiSwitch(checked = repeatMissed, onCheckedChange = { repeatMissed = it })
                    }
                }
            }
            Column(Modifier.padding(16.dp)) {
                PrimaryButton(
                    text = "Start",
                    enabled = hiraCount + kataCount > 0,
                    onClick = {
                        prefs.edit()
                            .putInt("words_hira", hiraCount)
                            .putInt("words_kata", kataCount)
                            .putBoolean("words_repeat", repeatMissed)
                            .putStringSet("words_levels", levels.map { it.name }.toSet())
                            .apply()
                        val hira = wordRepository.getKanaOnlyWords(false, hiraCount, levels).map { WordCard(it, false) }
                        val kata = wordRepository.getKanaOnlyWords(true, kataCount, levels).map { WordCard(it, true) }
                        session = (hira + kata).shuffled()
                    }
                )
            }
        }
    } else {
        val leave = { session = null; states.forget("reading.") }
        BackHandler { leave() }
        ReadingSession(current, repeatMissed, tts, wordRepository, profileRepository, onExit = leave)
    }
}

/** A label with its small number box (at most 200). */
@Composable
private fun CountField(label: String, value: String, modifier: Modifier, onChange: (String) -> Unit) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), color = AppColors.TextPrimary, fontSize = 15.sp)
        NumberField(value, { raw ->
            val digits = raw.take(3)
            onChange(if ((digits.toIntOrNull() ?: 0) > 200) "200" else digits)
        }, Modifier.width(60.dp))
    }
}

@Composable
private fun ReadingSession(
    cards: List<WordCard>,
    repeatMissed: Boolean,
    tts: TextToSpeech?,
    wordRepository: WordRepository,
    profileRepository: ProfileRepository,
    onExit: () -> Unit
) {
    var round by rememberKept("reading.round") { mutableIntStateOf(0) }
    var queue by rememberKept("reading.queue", round) { mutableStateOf(cards) }
    var input by remember(round) { mutableStateOf("") }
    var checked by rememberKept("reading.checked", round) { mutableStateOf<Boolean?>(null) }
    var firstTryRight by rememberKept("reading.firstTryRight", round) { mutableIntStateOf(0) }
    var missed by rememberKept("reading.missed", round) { mutableStateOf(setOf<String>()) }
    var answered by rememberKept("reading.answered") { mutableIntStateOf(0) }   // counts the words passed: a new one empties the field
    val card = queue.firstOrNull()
    var info by remember { mutableStateOf<MichiWord?>(null) }   // the word whose entry is open

    val context = LocalContext.current

    fun check() {
        val c = card ?: return
        if (checked != null) {
            // Second press: next word.
            val rest = queue.drop(1).toMutableList()
            if (checked == false && repeatMissed) rest.add(minOf(3, rest.size), c)
            queue = rest
            input = ""
            checked = null
            answered++
            return
        }
        if (input.isBlank()) return
        val right = KanaText.matches(input, c.word.text)
        checked = right
        // Spoken with the result, not before: hearing the word would give the answer away.
        safeSpeakMichiTts(tts, c.word.text, "reading-$round-$answered", context, quick = true)
        if (right && c.word.text !in missed) firstTryRight++
        if (!right) missed = missed + c.word.text
        profileRepository.award(if (right) XpRules.KANA_WORD_CORRECT_XP else 0, correct = right)
    }

    Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
        SubScreenHeader("Kana reading", onExit) {
            val done = cards.size - queue.map { it.word.text }.toSet().size
            Text("$done / ${cards.size}", modifier = Modifier.padding(end = 16.dp), color = AppColors.TextSecondary)
        }
        if (card == null) {
            Column(
                Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("Loop complete", fontSize = 26.sp, fontWeight = FontWeight.SemiBold, color = AppColors.TextPrimary)
                Spacer(Modifier.height(8.dp))
                Text("$firstTryRight of ${cards.size} read right first time", color = AppColors.TextSecondary, fontSize = 16.sp)
                if (missed.isNotEmpty()) {
                    Spacer(Modifier.height(18.dp))
                    SectionTitle("To work on")
                    missed.forEach { word ->
                        Text("$word  ·  ${KanaText.toRomaji(word)}", fontSize = 17.sp, color = AppColors.TextPrimary)
                    }
                }
                Spacer(Modifier.height(26.dp))
                PrimaryButton("Same words again", { round++ })
                Spacer(Modifier.height(10.dp))
                SecondaryButton("New words", onExit, Modifier.fillMaxWidth())
            }
            return@Column
        }

        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(16.dp))
            Text(if (card.katakana) "Katakana" else "Hiragana", color = AppColors.TextSecondary, fontSize = 14.sp)
            Spacer(Modifier.height(24.dp))
            Text(
                card.word.text,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { info = wordRepository.getWordById(card.word.id) }.padding(horizontal = 12.dp),
                fontSize = when {
                    card.word.text.length > 7 -> 38.sp
                    card.word.text.length > 4 -> 48.sp
                    else -> 60.sp
                },
                color = AppColors.TextPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(28.dp))
            val ink = AppColors.TextPrimary.toArgb()
            val hintInk = AppColors.TextSecondary.toArgb()
            val hint = translated("Reading in romaji")
            KanaInputField(
                onText = { input = it; false },
                modifier = Modifier.fillMaxWidth().height(56.dp).border(2.dp, AppColors.Accent, RoundedCornerShape(12.dp)),
                clearKey = answered to round,
                locked = checked != null,
                hideKeyboard = checked != null || info != null,
                onDone = ::check
            ) {
                setTextColor(ink)
                setHintTextColor(hintInk)
                this.hint = hint
                textSize = 20f
            }
            Spacer(Modifier.height(16.dp))
            checked?.let { right ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(if (right) CorrectGreenLight else WrongRedLight, RoundedCornerShape(12.dp))
                        .border(1.dp, if (right) CorrectGreen else WrongRed, RoundedCornerShape(12.dp))
                        .padding(14.dp)
                ) {
                    Text(if (right) "Correct" else "Not quite", fontWeight = FontWeight.SemiBold, color = if (com.example.michi.ui.theme.ThemeState.isDark) AppColors.TextPrimary else if (right) CorrectGreen else WrongRed)
                    Spacer(Modifier.height(4.dp))
                    Text(KanaText.toRomaji(card.word.text), fontSize = 20.sp, color = AppColors.TextPrimary)
                    if (card.word.meaningEn.isNotBlank()) {
                        Text(com.example.michi.translate.translatedMeaning(card.word.meaningEn.split(';').take(3).joinToString(";").trim(), card.word.id), fontSize = 15.sp, color = AppColors.TextSecondary)
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
            PrimaryButton(if (checked == null) "Check" else "Next", ::check, enabled = checked != null || input.isNotBlank())
            Spacer(Modifier.height(16.dp))
        }
    }

    info?.let { word ->
        EntryInformationDialog(
            word = word,
            onDismiss = { info = null },
            onSrsChange = { srs -> wordRepository.setSrs(word.id, srs) },
            onToggleGhost = { wordRepository.toggleGhosted(word.id) }
        )
    }
}
