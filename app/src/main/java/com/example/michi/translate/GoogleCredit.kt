// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.translate

import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.sp
import com.example.michi.ui.theme.AppColors

/** The credit Google asks for next to its translations: never translated, shown only when machine translation is in use. */
@Composable
fun GoogleTranslateCredit(always: Boolean = false, modifier: Modifier = Modifier) {
    if (!always && !TranslationService.isTranslating) return
    val links = LocalUriHandler.current
    androidx.compose.material3.Text(
        "powered by Google Translate", color = AppColors.TextSecondary, fontSize = 11.sp,
        modifier = modifier.clickable { runCatching { links.openUri("https://translate.google.com") } }.padding(vertical = 4.dp)
    )
}
