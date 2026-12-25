package com.example.michi.data.model

enum class MichiWordKind {
    VOCAB,
    KANJI,
    GRAMMAR,
    NAME
}

enum class LearnCategory {
    VOCAB,
    NAME
}

data class WordReadingMeaning(
    val reading: String,
    val meanings: List<String>
)

data class MichiWord(
    val id: String,
    val text: String,
    val reading: String?,
    val kind: MichiWordKind,
    val jlptLevel: JlptLevel?,
    val meaningEn: String?,
    val rawReviewLevel: VocabularyLevel,
    val readingLevel: VocabularyLevel,
    val srs: Int,
    val reviewTimeout: Long?,
    val inReview: Boolean,
    val reviewCount: Int,
    val readingMeanings: List<WordReadingMeaning> = emptyList(),
    val isContextEntry: Boolean = false
)
