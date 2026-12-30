// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.update

import androidx.compose.runtime.Composable

/** The store version has no update check: the store updates the app itself (see src/github for the other one). */
object UpdateFeature {
    const val available = false

    fun check() = Unit

    @Composable
    fun Popup() = Unit

    @Composable
    fun Screen(onBack: () -> Unit) = Unit
}
