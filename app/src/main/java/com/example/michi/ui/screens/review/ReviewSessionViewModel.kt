// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.screens.review

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel

/**
 * Holds the in-progress review session for the lifetime of its navigation entry.
 * Navigating to Search or Settings therefore does not recreate the queue or progress.
 */
class ReviewSessionViewModel : ViewModel() {
    val queue = mutableStateOf<List<String>>(emptyList())
    val againQueue = mutableStateOf<List<String>>(emptyList())
    val currentIndex = mutableStateOf(0)
    val answerShown = mutableStateOf(false)
    val sessionInitialValidQueue = mutableStateOf<List<String>?>(null)

    val alreadyRegressedThisSession = mutableStateListOf<String>()
    val originalSrsByWord = mutableStateMapOf<String, Int>()
    val history = mutableStateListOf<ReviewHistoryEntry>()

    private var initialized = false

    fun initialize(initialQueue: List<String>): Boolean {
        if (initialized) return false
        queue.value = initialQueue
        againQueue.value = emptyList()
        currentIndex.value = 0
        answerShown.value = false
        initialized = true
        return true
    }
}
