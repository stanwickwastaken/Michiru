// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration

/** How long the music button is held to open its menu, and a sentence to open its analysis. */
const val HOLD_MILLIS = 200L

/** What is held inside [content] answers after [HOLD_MILLIS] instead of the system's half second. */
@Composable
fun QuickHold(content: @Composable () -> Unit) {
    val base = LocalViewConfiguration.current
    val quick = remember(base) {
        object : ViewConfiguration by base {
            override val longPressTimeoutMillis: Long get() = HOLD_MILLIS
        }
    }
    CompositionLocalProvider(LocalViewConfiguration provides quick, content = content)
}
