// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi

import android.app.Application
import com.example.michi.data.repository.InMemoryDashboardRepository
import com.example.michi.data.repository.ProfileRepository
import com.example.michi.data.repository.WordRepository
import com.example.michi.data.repository.StoryRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MichiApp : Application() {

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        com.example.michi.data.repository.CrashReport.install(this)
        Thread { com.example.michi.data.repository.CrashReport.lookForOne(this) }.start()
        // Google's translation library queues usage statistics in a database that grows with every start until they are sent;
        // they are of no use to the app, so the queue is emptied at every start.
        runCatching { deleteDatabase("com.google.android.datatransport.events") }
        com.example.michi.translate.TranslationService.init(this)
        com.example.michi.data.repository.Stats.init(this)
        com.example.michi.data.repository.DictionaryExtra.init(this)
        com.example.michi.ui.tutorial.Tutorials.init(this)
        com.example.michi.ui.tutorial.WhatsNew.init(this)
        registerTranslationSources()
        Thread { com.example.michi.data.repository.StorageHygiene.sweep(this) }.start()
        com.example.michi.ui.theme.ThemeState.load(this)
        com.example.michi.ui.theme.JapaneseFont.load(this)

        // Everything the screens would otherwise load when they are first opened, one thing after
        // the other once the dictionary is in, so it does not compete with the first frames.
        applicationScope.launch {
            fun step(name: String, block: () -> Unit) = runCatching(block)
                .onFailure { android.util.Log.e("MichiApp", "Preload of $name failed", it) }
            runCatching { wordRepository.ready.first { it } }
            runCatching { wordRepository.warmUpReview() }
                .onFailure { android.util.Log.e("MichiApp", "Review preload failed", it) }
            step("settings pictures") { com.example.michi.ui.screens.settings.SettingsFocus.preload(this@MichiApp) }
            step("analyzer") { com.example.michi.data.repository.JapaneseReadingAnalyzer.warmUp() }
            step("grammar") { grammarRepository.points }
            step("look-alike kanji") { kanjiLookalikeRepository.preload() }
            step("extra words") { com.example.michi.data.repository.DictionaryExtra.preload() }
            step("expressions") { com.example.michi.data.repository.ExpressionRepository(this@MichiApp).lessons }
        }

        // Start loading the story index as soon as the process starts. This runs
        // independently of the first screen and alongside dictionary initialization.
        applicationScope.launch {
            runCatching {
                com.example.michi.data.repository.LibraryRepository(this@MichiApp).sections
                storyRepository.loadAllStories()
                // The story "Continue reading" opens, and the word suggestions its pages use.
                getSharedPreferences("michi_story_progress", MODE_PRIVATE).getString("last_opened_story_id", null)
                    ?.let(storyRepository::getStory)
                storyRepository.warmUp()
            }
                .onFailure {
                    android.util.Log.e("MichiApp", "Background story initialization failed", it)
                }
        }
        // The Cram menu's lists, ready before it is opened and kept up to date as words change.
        applicationScope.launch {
            runCatching {
                wordRepository.ready.first { it }
                wordRepository.words.collectLatest {
                    kotlinx.coroutines.delay(1500)
                    com.example.michi.ui.screens.cram.CramCache.refresh(wordRepository)
                }
            }.onFailure { android.util.Log.e("MichiApp", "Cram preload failed", it) }
        }
    }

    val dashboardRepository =
        InMemoryDashboardRepository()

    val storyRepository by lazy {
        StoryRepository(applicationContext)
    }

    val profileRepository by lazy {
        ProfileRepository(applicationContext)
    }

    /** One for the whole app, prepared at start-up: the look-alike kanji page opens without "Loading…". */
    val kanjiLookalikeRepository by lazy { com.example.michi.data.repository.KanjiLookalikeRepository(this, wordRepository) }

    val grammarRepository by lazy {
        com.example.michi.data.repository.GrammarRepository(applicationContext)
    }

    val wordRepository by lazy {
        WordRepository(applicationContext)
    }

    /**
     * What the background translation pass prepares, in this order (the interface texts already seen come first,
     * inside the service): grammar lessons, expression lessons, then the meanings of the JLPT words, N5 to N1.
     * The texts are exactly the ones the screens pass to the translation, so the screens find them in the cache.
     */
    private fun registerTranslationSources() {
        val service = com.example.michi.translate.TranslationService
        service.addPrefetchSource("grammar") {
            grammarRepository.points.flatMap { p ->
                listOf(p.meaning, p.summary, p.typicalExample?.en.orEmpty()) +
                    p.explanation.split("\n\n").map { it.trim() } + p.notes +
                    p.examples.map { it.en } + p.particularCases.flatMap { listOf(it.en, it.note) }
            }
        }
        service.addPrefetchSource("expressions") {
            com.example.michi.data.repository.ExpressionRepository(this@MichiApp).lessons.flatMap { l ->
                listOf(l.meaning, l.register, l.usage, l.notes) + l.examples.map { it.en }
            }
        }
        service.addPrefetchSource("words") {
            wordRepository.ready.first { it }
            wordRepository.words.value.filter { it.jlptLevel != null && it.jlptLevel != com.example.michi.data.model.JlptLevel.SP }.sortedBy { it.jlptLevel!!.ordinal }.flatMap { w ->
                (listOfNotNull(w.meaningEn) + w.readingMeanings.map { it.meanings.joinToString("; ") })
                    // Already translated in the app for this language: nothing to prepare.
                    .filter { com.example.michi.translate.MeaningText.lookup(w.id, it) == null }
            }
        }
        service.startPrefetch()
    }
}
