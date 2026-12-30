// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner

/**
 * What a page must still have when Settings, the search or the music page opened over it closes again: a session in progress,
 * a selection. It lives as long as the page is in the navigation, and also through a change of the phone's theme or orientation.
 */
class Kept : ViewModel() {
    private class Entry(val inputs: List<Any?>, val value: Any?)
    private val entries = HashMap<String, Entry>()

    @Suppress("UNCHECKED_CAST")
    fun <T> of(key: String, inputs: List<Any?>, make: () -> T): T {
        entries[key]?.takeIf { it.inputs == inputs }?.let { return it.value as T }
        return make().also { entries[key] = Entry(inputs, it) }
    }

    /** The session ended: the next one starts afresh. */
    fun forget(prefix: String) { entries.keys.removeAll { it.startsWith(prefix) } }
}

/** The one of the current page. */
@Composable
fun kept(): Kept {
    val owner = LocalViewModelStoreOwner.current
    return remember(owner) { if (owner == null) Kept() else ViewModelProvider(owner, ViewModelProvider.NewInstanceFactory())[Kept::class.java] }
}

/** Like remember, for what [Kept] keeps; [key] is unique in the page. */
@Composable
fun <T> rememberKept(key: String, vararg inputs: Any?, make: () -> T): T {
    val states = kept()
    return remember(states, *inputs) { states.of(key, inputs.toList(), make) }
}
