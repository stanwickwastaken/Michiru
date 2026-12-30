// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.tutorial

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.DisposableEffect
import kotlinx.coroutines.delay

/** How much guidance the user wants when they open a place for the first time. */
enum class GuideMode { ALL, HIDDEN, NONE }

/**
 * One tip: what it points at ([target], a name given with [tutorialTarget]; null = no spotlight, centred), what it
 * says, and whether it shows something that cannot be guessed ([hidden]: holding, double-tapping, dragging...).
 * [title] and [examples] (Japanese to what it means, one per line) keep a longer explanation easy to read.
 */
class Tip(val target: String?, val text: String, val hidden: Boolean, val title: String? = null, val examples: List<Pair<String, String>> = emptyList())

/**
 * The tips of one place of the app. [menu] groups them in the settings list.
 */
class Tutorial(val id: String, val menu: String, val title: String, val tips: List<Tip>)

/**
 * Tutorials: shown once when a place is first reached (filtered by the guidance mode), skippable at any time,
 * listed and replayable in the settings. Also the first-launch welcome.
 * State is kept in the "michi_tutorials" preferences (part of the backup).
 */
object Tutorials {
    /** Test version: every tutorial and the welcome come back at each app start (debug builds only). */
    const val RESET_ON_START = false

    val all: List<Tutorial> = listOf(
        Tutorial("home", "Home", "Home screen", listOf(
            Tip("home.review", "Your reviews: the words and grammar you added come back here when it's time to review them.", hidden = false),
            Tip("home.progress", "Swipe this card sideways to switch between your vocabulary and grammar progress.", hidden = true),
            Tip("topbar.search", "Search any word, kanji or grammar point, from any screen.", hidden = false),
            Tip("topbar.music", "Tap to play calm music while you study. Hold it to put your own music.", hidden = true),
        )),
        // For those who said at the first launch that they do not know them (see answerKnowsKana).
        Tutorial("kana", "Kana", "The two alphabets", listOf(
            Tip("kana.tabs", "Japanese uses both. The sounds are the same, only the shapes change.", hidden = true,
                title = "Two alphabets", examples = listOf("あ  ア" to "a", "か  カ" to "ka")),
            Tip("kana.hiragana", "Start with this one. It writes Japanese words and grammar.", hidden = true,
                title = "Hiragana", examples = listOf("ねこ" to "cat", "です" to "is")),
            Tip("kana.katakana", "Learn it next. It writes foreign words and names.", hidden = true,
                title = "Katakana", examples = listOf("コーヒー" to "coffee", "アメリカ" to "America")),
        )),
        Tutorial("vocab", "Vocabulary", "New words", listOf(
            Tip("vocab.add", "Adds new words to your reviews, the easiest first. Hold it to choose how many are added each time.", hidden = false),
            Tip("vocab.level", "Tap a level to see all its words. Hold it to take back the words of that level you added but never reviewed yet.", hidden = true),
        )),
        Tutorial("vocab.list", "Vocabulary", "Word lists", listOf(
            Tip("vocab.word", "Tap a word to add it to your reviews, or to take it back. Hold it to see its details: readings, meanings, examples.", hidden = true),
        )),
        Tutorial("review", "Reviews", "Example sentences", listOf(
            Tip("review.example", "Hold an example sentence to see its analysis: every word with its reading and meaning.", hidden = true),
            Tip("review.play", "Tap to hear the sentence. Double-tap to hear it on a loop.", hidden = true),
        )),
        Tutorial("analysis", "Reviews", "Sentence analysis", listOf(
            Tip("analysis.add", "Adds this sentence to your writing practice: you will find it in Write sentences, under Added. Tap again to take it out.", hidden = true),
        )),
        Tutorial("grammar", "Grammar", "Grammar menu", listOf(
            Tip("grammar.lesson", "Hold a lesson to choose its review level yourself, for example to mark it as already known.", hidden = true),
        )),
        Tutorial("grammar.lesson", "Grammar", "Grammar lessons", listOf(
            Tip("lesson.furigana", "Shows or hides the readings over the kanji.", hidden = false),
            Tip("lesson.example", "Tap a word of an example to see its meaning. Hold the sentence to see its full analysis.", hidden = true),
            Tip("lesson.add", "Once you have read the lesson, add it to your reviews: its sentences will come back for practice.", hidden = false),
        )),
        Tutorial("library", "Stories", "Library", listOf(
            Tip("library.book", "Hold a book to mark it as read, or to start it over.", hidden = true),
        )),
        Tutorial("book", "Stories", "Inside a book", listOf(
            Tip(null, "Swipe sideways to turn the pages of the book.", hidden = true),
        )),
        Tutorial("reader", "Stories", "Reading a story", listOf(
            Tip("reader.sentence", "Tap a word to see its reading and meaning, and to add it to your reviews.", hidden = false),
            Tip("reader.sentence", "Hold a sentence to see its full analysis, word by word.", hidden = true),
            Tip("reader.play", "Tap to hear the sentence. Double-tap to hear it on a loop.", hidden = true),
            Tip("reader.translate", "Shows the translation of the sentence.", hidden = false),
            Tip("reader.colors", "Colours the vocabulary: words in blue can be added to your reviews, words in green are already in them. Tap to turn the colours on or off.", hidden = false),
            Tip("reader.tts", "Reads the whole story; double-tap to loop it. Hold it, then tap where to start and where to stop in the text, to read only that part.", hidden = true),
            Tip("reader.bookmark", "Drag the bookmark onto the text to keep your place. Drag it back here to remove it.", hidden = true),
        )),
        Tutorial("search", "Search", "Search results", listOf(
            Tip("search.result", "Tap a result to add it to your reviews, or to take it back. Hold it to see its details.", hidden = true),
        )),
        Tutorial("cram", "Cram", "Cram lists", listOf(
            Tip("cram.word", "Hold a word to see its details.", hidden = true),
        )),
    )

    private lateinit var prefs: SharedPreferences

    var mode by mutableStateOf(GuideMode.ALL); private set
    /** False until the welcome (level question and guidance choice) has been answered. */
    var welcomeDone by mutableStateOf(true); private set
    /** True while the app offers to restore a backup from the Google account: the welcome and tips wait for the answer. */
    var welcomeHeld by mutableStateOf(false); private set

    // ---- What is on screen right now ----
    /** The tutorial being shown and the index of its tip. */
    var active by mutableStateOf<Pair<List<Tip>, Int>?>(null); private set
    private var activeId: String? = null
    /** 0 = no welcome; 1 = welcome and level question; 2 = pointer to the kana; 3 = guidance choice. */
    var welcomeStep by mutableStateOf(0); private set
    /** A replay asked from the settings: started when its place is reached, whatever the mode and the seen marks. */
    private var forcedValue: String? = null
    private var forcedAt = 0L
    /** Expires after a minute: a replay whose place is never reached does not hold the other tutorials back. */
    private var forced: String?
        get() = forcedValue?.takeIf { System.currentTimeMillis() - forcedAt < 60_000L }
        set(value) { forcedValue = value; forcedAt = System.currentTimeMillis() }
    /** Asked from the settings: the stories page opens a story so the reader's tutorial can be shown. */
    var openStoryForTutorial = false
    /** Asked from the settings: the stories page opens a book so the book's tutorial can be shown. */
    var openBookForTutorial = false

    /** Where each target currently is, in window coordinates. */
    val targets = mutableStateMapOf<String, Rect>()

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences("michi_tutorials", Context.MODE_PRIVATE)
        // Someone who already used the app before tutorials existed is not welcomed as a beginner.
        if (!prefs.contains("welcome_done")) {
            val used = context.getSharedPreferences("michi_usage_time", Context.MODE_PRIVATE).getLong("total_foreground_ms", 0L)
            if (used > 30 * 60_000L) prefs.edit().putBoolean("welcome_done", true).apply()
        }
        // The alphabets are only explained to those who say they do not know them: someone already past the welcome was told then.
        if (!prefs.contains("seen_kana") && prefs.getBoolean("welcome_done", false) && !prefs.contains("kana_unknown"))
            prefs.edit().putBoolean("seen_kana", true).apply()
        load()
        welcomeHeld = com.example.michi.data.repository.CloudBackup.hasPending(context)
    }

    /** The user chose to start fresh instead of restoring: the welcome can show. */
    fun releaseWelcome() { welcomeHeld = false }

    private fun load() {
        mode = runCatching { GuideMode.valueOf(prefs.getString("mode", "ALL") ?: "ALL") }.getOrDefault(GuideMode.ALL)
        welcomeDone = prefs.getBoolean("welcome_done", false)
    }

    /** Test version: called when the app's screen is opened afresh; everything comes back as for a new user. */
    fun resetForTesting(context: Context) {
        val debuggable = context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0
        if (!RESET_ON_START || !debuggable || !::prefs.isInitialized) return
        prefs.edit().clear().commit()
        active = null; activeId = null; welcomeStep = 0; forced = null
        load()
    }

    fun setGuideMode(value: GuideMode) { mode = value; prefs.edit().putString("mode", value.name).apply() }

    fun isSeen(id: String) = prefs.getBoolean("seen_$id", false)
    fun reset(id: String) { prefs.edit().remove("seen_$id").apply(); version++ }
    fun resetAll() {
        val edit = prefs.edit()
        all.map { it.id }.forEach { edit.remove("seen_$it") }
        edit.apply(); version++
    }
    private fun markSeen(id: String) { prefs.edit().putBoolean("seen_$id", true).apply(); version++ }
    /** Bumped when a seen mark changes, so the settings list redraws. */
    var version by mutableStateOf(0); private set

    /** Replay from the settings: shown when its place is next reached. */
    fun requestReplay(id: String) { forced = id }
    /** A replay of [id] was asked: its screen opens what the tips point at (a group of words, the answer of a card...). */
    fun replayPending(id: String) = forced == id

    /** A place of the app was reached (called by the screens): shows its tutorial if it is due. */
    fun reached(id: String) {
        if (!::prefs.isInitialized || active != null || welcomeStep != 0 || welcomeHeld) return
        if (id == "home" && !welcomeDone) { welcomeStep = welcomeResumeStep(); return }
        // A replay asked from the settings is on its way: other places wait their turn.
        if (forced != null && forced != id) return
        val tutorial = all.firstOrNull { it.id == id }
        val isForced = forced == id
        if (tutorial != null && (isForced || (!isSeen(id) && mode != GuideMode.NONE && welcomeDone))) {
            val tips = if (isForced || mode == GuideMode.ALL) tutorial.tips else tutorial.tips.filter { it.hidden }
            if (isForced) forced = null
            if (tips.isNotEmpty()) { activeId = id; active = tips to 0; activeIsReplay = isForced }
        }
    }

    fun next() {
        val (tips, i) = active ?: return
        if (i + 1 < tips.size) active = tips to i + 1 else finish()
    }
    fun skip() = finish()
    private fun finish() {
        val id = activeId
        active = null; activeId = null
        if (id != null) markSeen(id)
        // A tutorial replayed from the settings list goes back to that list when it ends (or is skipped).
        if (activeIsReplay) { activeIsReplay = false; backToList = true }
    }
    private var activeIsReplay = false
    /** Set when a replayed tutorial ends: the navigation goes back to the tutorials list and clears it. */
    var backToList by mutableStateOf(false)

    // ---- First launch ----
    // Each answer is kept at once: leaving the app before answering shows the same message again next time,
    // an answered one never comes back.
    fun answerKnowsKana(knows: Boolean) {
        prefs.edit().putBoolean("welcome_answered", true).putBoolean("kana_pointer_due", !knows)
            .putBoolean("kana_unknown", !knows).putBoolean("seen_kana", knows).apply()
        welcomeStep = if (knows) 3 else 2
    }
    fun kanaPointerDone() {
        prefs.edit().putBoolean("kana_pointer_due", false).apply()
        welcomeStep = 3
    }
    /** Where an unfinished welcome starts again: the first question, the kana pointer, or the guidance choice. */
    private fun welcomeResumeStep(): Int = when {
        !prefs.getBoolean("welcome_answered", false) -> 1
        prefs.getBoolean("kana_pointer_due", false) -> 2
        else -> 3
    }
    fun chooseGuidance(value: GuideMode) {
        setGuideMode(value)
        welcomeDone = true
        prefs.edit().putBoolean("welcome_done", true).apply()
        welcomeStep = 0
        reached("home")
    }

}

/** Names this element for the tutorials: they can then point at it. */
fun Modifier.tutorialTarget(id: String): Modifier = composed {
    DisposableEffect(id) { onDispose { Tutorials.targets.remove(id) } }
    onGloballyPositioned { if (it.isAttached) Tutorials.targets[id] = it.boundsInWindow() }
}

/** Put on a screen (or a part of one that appears later): when it has been shown a moment, its tutorial may start. */
@Composable
fun TutorialPlace(id: String) {
    LaunchedEffect(id, Tutorials.welcomeDone, Tutorials.welcomeHeld) {
        delay(700)          // laid out, and any opening animation over
        Tutorials.reached(id)
    }
}
