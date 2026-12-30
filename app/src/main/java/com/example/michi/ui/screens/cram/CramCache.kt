// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.screens.cram

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.michi.data.repository.WordRepository
import com.example.michi.data.model.MichiWord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class CramData(
    val lastSessionFailed: List<MichiWord> = emptyList(),
    val allPriorityFailed: List<MichiWord> = emptyList(),
    val recentlyAddedCandidates: List<MichiWord> = emptyList()
)

/** The Cram menu's lists, kept for the life of the app so the menu never has to load them on screen. */
object CramCache {
    var data by mutableStateOf(CramData())
        private set

    suspend fun refresh(wordRepository: WordRepository) {
        data = withContext(Dispatchers.Default) {
            CramData(
                lastSessionFailed = wordRepository.getLastReviewFailedIds()
                    .mapNotNull(wordRepository::getWordById)
                    .filter { it.inReview && it.srs in 1 until WordRepository.MAX_SRS },
                allPriorityFailed = wordRepository.getAllCramPriorityFailedIds().mapNotNull(wordRepository::getWordById),
                // Uses Custom study ordering, but allows any non-ghosted, non-mastered entry.
                recentlyAddedCandidates = wordRepository.getRecentlyAddedCramCandidates()
            )
        }
    }
}
