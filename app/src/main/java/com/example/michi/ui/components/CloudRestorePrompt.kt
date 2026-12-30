// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.example.michi.data.repository.CloudBackup
import com.example.michi.data.repository.ProfileRepository
import com.example.michi.data.repository.WordRepository
import com.example.michi.translate.Text

/** After a reinstall or on a new phone: offers to restore the backup Android put back from the user's Google account. */
@Composable
fun CloudRestorePrompt(wordRepository: WordRepository, profileRepository: ProfileRepository, dictionaryReady: Boolean) {
    val context = LocalContext.current
    // the quick check first: the whole backup is only read when one is waiting
    var backup by remember { mutableStateOf(if (CloudBackup.hasPending(context)) CloudBackup.pending(context) else null) }
    var error by remember { mutableStateOf<String?>(null) }
    val data = backup ?: return
    if (!dictionaryReady) return   // restoring writes word progress into the dictionary
    // Numbers only (23/12/2026 at 22:54), so no month name is left untranslated.
    val savedAt = runCatching { java.time.Instant.parse(data.optString("exportedAt")).atZone(java.time.ZoneId.systemDefault()) }.getOrNull()
    val date = savedAt?.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")).orEmpty()
    val time = savedAt?.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")).orEmpty()
    val user = data.optString("username").ifBlank { "unknown user" }
    AlertDialog(
        onDismissRequest = {},
        title = { Text("Restore your progress?") },
        text = {
            Text(
                error?.let { "Could not restore the backup: $it" }
                    ?: "A backup of $user (level ${data.optInt("level")}) from $date at $time was found on your Google account.\n\nRestore it?\nThe app restarts afterwards."
            )
        },
        confirmButton = {
            TextButton(onClick = {
                runCatching { CloudBackup.accept(context, data, wordRepository, profileRepository) }
                    .onFailure { error = it.message ?: it.javaClass.simpleName }
            }) { Text("Restore") }
        },
        dismissButton = {
            TextButton(onClick = { CloudBackup.decline(context, data); backup = null; com.example.michi.ui.tutorial.Tutorials.releaseWelcome() }) { Text("Start fresh") }
        }
    )
}
