package com.example.michi.data.repository

import com.example.michi.data.model.MichiWord
import com.example.michi.data.model.UserProfile

data class JlptProgress(
    val total: Int,
    val beginner: Int,
    val advanced: Int,
    val expert: Int,
    val master: Int
) {
    val unlearned: Int
        get() = (total - beginner - advanced - expert - master).coerceAtLeast(0)

    val viewed: Int
        get() = total - unlearned
}

data class DashboardData(
    val profile: UserProfile,
    val progress: Map<String, JlptProgress>,
    val reviewsDue: Int,
    val grammarProgress: Map<String, JlptProgress> = emptyMap()
)

interface DashboardRepository {
    fun getDashboardData(
        words: List<MichiWord>,
        profile: UserProfile
    ): DashboardData
}
