// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.tutorial

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.michi.translate.Text
import com.example.michi.ui.theme.AppColors

/**
 * "What's new" after an update. Each release adds an entry at the TOP of [entries], with the same versionCode as in
 * app/build.gradle.kts. After an update, every entry newer than the version the user last saw is shown, the most
 * recent first, once (closing the box marks them all as seen). A new install shows nothing.
 * It waits for the first-launch welcome to be answered and for any tutorial to end.
 */
object WhatsNew {
    class Entry(val versionCode: Int, val versionName: String, val items: List<String>)

    /** Nothing for 1.0, the first version. Then: Entry(2, "1.1", listOf("…")), */
    val entries: List<Entry> = listOf(
    )

    private lateinit var prefs: SharedPreferences
    private var current = 0
    /** The entries to show now (newest first); empty when there is nothing new. */
    var pending by mutableStateOf<List<Entry>>(emptyList()); private set

    fun init(context: Context) {
        prefs = context.getSharedPreferences("michi_whats_new", Context.MODE_PRIVATE)
        val info = runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull() ?: return
        current = androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(info).toInt()
        if (!prefs.contains("seen")) {
            // Never recorded: a new install has nothing to catch up on; an older install being updated gets the notes.
            val freshInstall = info.firstInstallTime == info.lastUpdateTime
            if (freshInstall) { prefs.edit().putInt("seen", current).apply(); return }
        }
        val seen = prefs.getInt("seen", 0)
        pending = entries.filter { it.versionCode in (seen + 1)..current }.sortedByDescending { it.versionCode }
    }

    fun close() {
        pending = emptyList()
        if (current > 0) prefs.edit().putInt("seen", current).apply()
    }
}

@Composable
internal fun WhatsNewDialog() {
    val list = WhatsNew.pending
    Dialog(onDismissRequest = WhatsNew::close) {
        Column(
            Modifier.fillMaxWidth().background(AppColors.CardBackground, RoundedCornerShape(20.dp)).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("What's new", color = AppColors.TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            // At most about half the screen's height: longer notes scroll inside the box, the title and button stay put.
            val maxList = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.55f).dp
            Column(Modifier.heightIn(max = maxList).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                list.forEach { entry ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Version ${entry.versionName}", color = AppColors.Accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        entry.items.forEach { item ->
                            Text("•  $item", color = AppColors.TextSecondary, fontSize = 14.sp, lineHeight = 20.sp)
                        }
                    }
                }
            }
            androidx.compose.material3.Button(onClick = WhatsNew::close, modifier = Modifier.fillMaxWidth()) { Text("Close") }
        }
    }
}
