// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.data.repository

import com.example.michi.data.model.JlptLevel
import com.example.michi.data.model.MichiWord
import com.example.michi.data.model.MichiWordKind
import com.example.michi.data.model.UserProfile
import com.example.michi.data.model.VocabularyLevel

class InMemoryDashboardRepository : DashboardRepository {

    override fun getDashboardData(
        words: List<MichiWord>,
        profile: UserProfile
    ): DashboardData {
        val progress =
            JlptLevel.entries.associate { level ->
                val levelWords = words.filter { word ->
                    (word.jlptLevel == level ||
                            (level == JlptLevel.SP && word.jlptLevel == null &&
                                (word.kind == MichiWordKind.VOCAB || word.kind == MichiWordKind.KANJI))) &&
                        (word.kind == MichiWordKind.VOCAB || word.kind == MichiWordKind.KANJI)
                }

                level.name to JlptProgress(
                    total = levelWords.size,
                    beginner = levelWords.count { it.srs in 1..5 },
                    advanced = levelWords.count { it.srs in 6..8 },
                    expert = levelWords.count { it.srs in 9..11 },
                    master = levelWords.count { it.srs == 12 }
                )
            }

        val now = System.currentTimeMillis()
        // Keep the dashboard count aligned with WordRepository.getDueWords()
        // and ReviewScreen: every dictionary entry kind is eligible.
        // Ghosted entries, mastered entries, and not-yet-due entries are excluded.
        val reviewsDue = words.count { word ->
            word.rawReviewLevel != VocabularyLevel.GHOSTED &&
                word.inReview &&
                word.srs in 1 until WordRepository.MAX_SRS &&
                word.reviewTimeout?.let { timeout ->
                    timeout >= 0L && timeout <= now
                } == true
        }

        return DashboardData(
            profile = profile.copy(
                masteredWords = words.count { it.srs == 12 }
            ),
            progress = progress,
            reviewsDue = reviewsDue
        )
    }
}
