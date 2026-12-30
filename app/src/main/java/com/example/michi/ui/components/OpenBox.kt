// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** The sentence whose word box is open: one box at a time on a page, whatever the sentence it belongs to. */
object OpenBox {
    var owner by mutableStateOf<Any?>(null)
}

/** Room at the end of a page of sentences, so that the box of a word in the last one can be scrolled into view. */
val BOX_ROOM = 220.dp

@Composable
fun BoxRoom() = Spacer(Modifier.height(BOX_ROOM))
