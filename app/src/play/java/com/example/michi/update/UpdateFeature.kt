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
