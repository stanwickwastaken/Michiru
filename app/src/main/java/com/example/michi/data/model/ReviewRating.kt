package com.example.michi.data.model

enum class ReviewRating {
    AGAIN,
    HARD,
    GOOD,
    EASY
}

/** When newly due reviews become visible. */
enum class ReviewRelease(val label: String) {
    INSTANT("Instantly"),
    HOURLY("Every hour"),
    DAILY("Once a day")
}

/** A kana-only dictionary word used by the kana reading drill. */
data class KanaWord(val id: String, val text: String, val meaningEn: String)
