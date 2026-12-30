// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.data.model

/** Example sentence attached to a dictionary element for review display. */
data class ReviewExampleSentence(
    val sentenceJa: String,
    val sentenceEn: String,
    val targetForm: String
)
