// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.tutorial

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Tells once, ever, on the main menu, why the number of reviews stopped at its maximum: to someone who reached the default one and
 * never chose their own. Kept with the tutorials' state, so it is part of the backup.
 */
object ReviewLimitTip {
    const val DEFAULT_LIMIT = 50
    private const val DONE = "review_limit_known"   // told, or changed by the user

    var pending by mutableStateOf(false)
        private set

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("michi_tutorials", Context.MODE_PRIVATE)

    /** The main menu shows [due] reviews. */
    fun menuShown(context: Context, due: Int) {
        if (due < DEFAULT_LIMIT || prefs(context).getBoolean(DONE, false)) return
        val limit = context.getSharedPreferences("michi_review_settings", Context.MODE_PRIVATE).getInt("review_limit", DEFAULT_LIMIT)
        if (limit == DEFAULT_LIMIT) pending = true else changed(context)
    }

    /** The user chose a maximum: nothing to tell any more. */
    fun changed(context: Context) = prefs(context).edit().putBoolean(DONE, true).apply()

    /** Read: only now does it count as told, so that closing the app before does not lose it. */
    fun close(context: Context) { pending = false; changed(context) }
}

@Composable
internal fun ReviewLimitTipDialog() {
    val context = androidx.compose.ui.platform.LocalContext.current
    ReviewLimitTipCard { ReviewLimitTip.close(context) }
}
