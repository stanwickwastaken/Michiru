// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.screens.dashboard

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.michi.data.model.JlptLevel
import com.example.michi.data.repository.DashboardData
import com.example.michi.data.repository.DashboardRepository
import com.example.michi.data.repository.GrammarRepository
import com.example.michi.data.repository.JlptProgress
import com.example.michi.data.repository.ProfileRepository
import com.example.michi.data.repository.WordRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

class DashboardViewModel(
    private val dashboardRepository: DashboardRepository,
    wordRepository: WordRepository,
    profileRepository: ProfileRepository,
    private val grammarRepository: GrammarRepository,
    context: Context
) : ViewModel() {

    private val timeRefresh = MutableStateFlow(0L)

    // The progress bars of the last session, shown at once while the dictionary loads;
    // the real counts replace them as soon as the words are in.
    private val cache = context.applicationContext
        .getSharedPreferences("michi_dashboard_cache", Context.MODE_PRIVATE)
    private val cachedVocabProgress = readProgress("vocab")
    private val grammarProgress = MutableStateFlow(readProgress("grammar"))

    init {
        refreshGrammarProgress()
    }

    fun refreshTimeDependentData() {
        timeRefresh.value = timeRefresh.value + 1L
        refreshGrammarProgress()
    }

    private fun refreshGrammarProgress() {
        viewModelScope.launch(Dispatchers.Default) {
            val fresh = JlptLevel.values()
                .filter { it != JlptLevel.SP }
                .associate { level ->
                    val points = grammarRepository.byLevel(level)
                    // Same SRS bands as the vocabulary bars.
                    val srs = points.map { grammarRepository.srs(it.id) }
                    level.name to JlptProgress(
                        total = points.size,
                        beginner = srs.count { it in 1..5 },
                        advanced = srs.count { it in 6..8 },
                        expert = srs.count { it in 9..11 },
                        master = srs.count { it >= 12 }
                    )
                }
            if (fresh != grammarProgress.value) {
                grammarProgress.value = fresh
                writeProgress("grammar", fresh)
            }
        }
    }

    /** True once the dashboard has its first real data (until then it shows a placeholder: zero reviews due...). */
    val loaded = kotlinx.coroutines.flow.MutableStateFlow(false)

    val dashboardData: StateFlow<DashboardData> =
        combine(
            wordRepository.words,
            profileRepository.profile,
            timeRefresh,
            wordRepository.dueReady,
            grammarProgress
        ) { words, profile, _, dueReady, grammar ->
            val data = dashboardRepository.getDashboardData(words = words, profile = profile)
            val vocab = if (words.isEmpty() && cachedVocabProgress.isNotEmpty()) {
                cachedVocabProgress
            } else {
                if (words.isNotEmpty() && data.progress != cachedVocabProgress) {
                    writeProgress("vocab", data.progress)
                }
                data.progress
            }
            data.copy(
                progress = vocab,
                grammarProgress = grammar,
                reviewsDue = if (dueReady) wordRepository.getDueWords().size else 0
            ).also { if (dueReady) loaded.value = true }
        // Counts and database queries, run again after every answer: not on the screen's thread.
        }.flowOn(kotlinx.coroutines.Dispatchers.Default).stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue =
                dashboardRepository.getDashboardData(
                    words = emptyList(),
                    profile = profileRepository.profile.value
                ).copy(progress = cachedVocabProgress, grammarProgress = grammarProgress.value)
        )

    private fun readProgress(key: String): Map<String, JlptProgress> = runCatching {
        val json = JSONObject(cache.getString(key, null) ?: return emptyMap())
        json.keys().asSequence().associateWith { level ->
            val a = json.getJSONArray(level)
            JlptProgress(a.getInt(0), a.getInt(1), a.getInt(2), a.getInt(3), a.getInt(4))
        }
    }.getOrDefault(emptyMap())

    private fun writeProgress(key: String, progress: Map<String, JlptProgress>) {
        val json = JSONObject()
        progress.forEach { (level, p) ->
            json.put(level, JSONArray(listOf(p.total, p.beginner, p.advanced, p.expert, p.master)))
        }
        cache.edit().putString(key, json.toString()).apply()
    }
}
