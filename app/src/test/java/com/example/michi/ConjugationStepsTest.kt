// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi

import com.example.michi.data.repository.SentenceConjugationStep
import com.example.michi.data.repository.shownConjugationSteps
import org.junit.Assert.assertEquals
import org.junit.Test

/** The sentence analysis never shows a conjugation step without its meaning. */
class ConjugationStepsTest {
    private fun step(form: String?, meaning: String?) = SentenceConjugationStep(form, meaning, null)

    @Test fun otherSpellingWithoutMeaningIsLeftOut() {
        val steps = listOf(step("眠る", "to sleep"), step("眠れる", "can sleep"), step("眠れない", "cannot sleep"),
            step("眠れなかった", "could not sleep (past)"))
        assertEquals(steps, shownConjugationSteps(steps + step("ねむれなかった", null)))
    }

    @Test fun blankStepsInTheMiddleAreLeftOut() {
        val open = step("開く", "to open"); val opened = step("開きました", "opened (polite past)")
        assertEquals(listOf(open, opened), shownConjugationSteps(listOf(open, step("開いた（あいた）", ""), step(null, "x"), opened)))
    }

    @Test fun completeStepsAreUntouched() {
        val steps = listOf(step("食べる", "to eat"), step("食べさせる", "to make eat"))
        assertEquals(steps, shownConjugationSteps(steps))
    }
}
