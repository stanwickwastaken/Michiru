// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.screens.settings

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.drawBehind
import androidx.compose.material.icons.outlined.Info
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.example.michi.translate.Text
import com.example.michi.ui.components.AppTopBar
import com.example.michi.ui.theme.AppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

private const val FEEDBACK_ADDRESS = "contact.wolferstudio@gmail.com"
private const val MAX_FILES = 5
private const val MAX_FILE_BYTES = 10L * 1024 * 1024

private val CATEGORIES = listOf("Bug", "Suggestion", "Content error", "Other")

/** What the message starts with after a crash; the user adds the rest. */
private const val CRASH_MESSAGE = "I am reporting a crash. What I was doing just before:"

private class Attachment(val name: String, val file: File)

/** Suggestions and bug reports: the message, files and a contact address are put into an e-mail opened in the user's mail app. */
@Composable
fun FeedbackScreen(onHomeClick: () -> Unit, onSearchClick: () -> Unit, onBackClick: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Opened from the box about a crash: a bug, with the phone's details and the report, and the message already begun.
    var crashPath by rememberSaveable { mutableStateOf(com.example.michi.data.repository.CrashReport.take(context)?.path) }
    val crash = remember(crashPath) { crashPath?.let(::File)?.takeIf { it.isFile } }
    var category by rememberSaveable { mutableStateOf(if (crashPath != null) "Bug" else null) }
    var message by rememberSaveable { mutableStateOf(if (crashPath != null) com.example.michi.translate.UiText.of(CRASH_MESSAGE) + "\n" else "") }
    var includeInfo by rememberSaveable { mutableStateOf(crashPath != null) }
    var note by remember { mutableStateOf<String?>(null) }
    val attachments = remember { mutableStateListOf<Attachment>() }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        scope.launch {
            for (uri in uris) {
                if (attachments.size >= MAX_FILES) { note = "At most $MAX_FILES files can be attached."; break }
                val copied = withContext(Dispatchers.IO) { copyAttachment(context, uri) }
                if (copied == null) note = "A file was too large (the limit is 10 MB each) or could not be read." else attachments.add(copied)
            }
        }
    }

    // Content (meanings, translations) is written and checked in English only: in another language it is translated
    // automatically on the phone, so content errors can only be reported with the app in English.
    val translationBlocked = category == "Content error" && com.example.michi.translate.TranslationService.targetCode != "en"
    val ready = category != null && message.isNotBlank() && !translationBlocked
    val shape = RoundedCornerShape(14.dp)
    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        AppTopBar(onHomeClick = onHomeClick, onSettingsClick = com.example.michi.navigation.LocalTopBarActions.current?.settings ?: onBackClick, onSearchClick = onSearchClick)
        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Feedback", color = AppColors.TextPrimary, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            // One flat page, no boxes: what it is about, the message, the extras, send.
            Text("About", color = AppColors.TextSecondary, fontSize = 13.sp)
            CATEGORIES.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { option ->
                        val chosen = category == option
                        Box(
                            Modifier.weight(1f).height(44.dp).clip(shape).clickable {
                                // The details help with a bug, so they come on for it and go off for the others; the switch can still be changed by hand.
                                if (category != option) { category = option; includeInfo = option == "Bug" }
                            }
                                .background(if (chosen) AppColors.Accent else AppColors.Accent.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(option, color = if (chosen) androidx.compose.ui.graphics.Color.White else AppColors.TextPrimary, fontSize = 15.sp, fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
                        }
                    }
                }
            }

            if (translationBlocked) {
                // A soft warning (not an alarm): a dusty-red edge and icon on a light tint of it, a short heading, then
                // why and what to do. Red rather than amber, which would melt into the app's warm colours.
                val amber = if (com.example.michi.ui.theme.ThemeState.isDark) Color(0xFFE8857A) else Color(0xFFC8503F)
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(amber.copy(alpha = 0.10f))
                        .drawBehind { drawRect(amber, size = androidx.compose.ui.geometry.Size(3.dp.toPx(), size.height)) }
                        .padding(start = 15.dp, end = 12.dp, top = 11.dp, bottom = 11.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Outlined.Info, contentDescription = null,
                        tint = amber, modifier = Modifier.size(20.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Content errors can only be reported in English", color = AppColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text("In other languages, meanings and translations are machine-translated on your phone, so mistakes may come from that.",
                            color = AppColors.TextSecondary, fontSize = 13.sp, lineHeight = 18.sp)
                        Text("To report one, switch to English in Settings → Appearance and language.",
                            color = AppColors.TextSecondary, fontSize = 13.sp, lineHeight = 18.sp)
                    }
                }
            }
            // A filled field (no thin outline): a tinted block that gets a little stronger when typing.
            androidx.compose.material3.TextField(
                value = message, onValueChange = { message = it },
                modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp),
                shape = RoundedCornerShape(14.dp),
                placeholder = { Text("What happened, or what would you like to see?") },
                colors = androidx.compose.material3.TextFieldDefaults.colors(
                    focusedContainerColor = AppColors.Accent.copy(alpha = 0.16f),
                    unfocusedContainerColor = AppColors.Accent.copy(alpha = 0.10f),
                    focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                    unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                    focusedTextColor = AppColors.TextPrimary, unfocusedTextColor = AppColors.TextPrimary
                )
            )

            crash?.let { CrashAttachment(it) }

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                androidx.compose.material3.Button(
                    onClick = { picker.launch(arrayOf("image/*", "video/*", "text/*", "application/pdf", "application/json", "application/zip")) },
                    enabled = attachments.size < MAX_FILES,
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = AppColors.Accent.copy(alpha = 0.22f), contentColor = AppColors.TextPrimary,
                        disabledContainerColor = AppColors.Accent.copy(alpha = 0.08f)
                    )
                ) { Text("Attach a file") }
                Text(
                    if (attachments.isEmpty()) "Up to $MAX_FILES files, 10 MB each" else "${attachments.size} attached",
                    color = AppColors.TextSecondary, fontSize = 13.sp
                )
            }
            if (attachments.isNotEmpty()) Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                attachments.forEach { item ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${item.name}  ·  ${item.file.length() / 1024} KB", color = AppColors.TextPrimary, fontSize = 13.sp, maxLines = 1, modifier = Modifier.weight(1f))
                        Text(
                            "Remove", color = AppColors.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable { item.file.delete(); attachments.remove(item) }.padding(start = 12.dp, top = 4.dp, bottom = 4.dp)
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                com.example.michi.ui.components.MichiSwitch(checked = includeInfo, onCheckedChange = { includeInfo = it })
                Column(Modifier.padding(start = 12.dp)) {
                    Text("Add app and phone details", color = AppColors.TextPrimary)
                    Text("Version, Android and phone model: they help to find a bug.", color = AppColors.TextSecondary, fontSize = 12.sp)
                }
            }

            androidx.compose.material3.Button(
                onClick = {
                    note = null
                    note = sendFeedback(context, category.orEmpty(), message.trim(), includeInfo, listOfNotNull(crash) + attachments.map { it.file })
                },
                enabled = ready,
                modifier = Modifier.fillMaxWidth()
            ) { Text(when { translationBlocked -> "Only available in English"; ready -> "Open my mail app"; else -> "Choose a category and write a message" }) }
            note?.let { Text(it, color = AppColors.TextSecondary, fontSize = 13.sp) }
        }
    }
}

/** Says that the crash report goes with the message, whatever the other choices, and shows what is in it. */
@Composable
private fun CrashAttachment(report: File) {
    var open by rememberSaveable { mutableStateOf(false) }
    val text = remember(report) { runCatching { report.readText() }.getOrDefault("") }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(AppColors.Accent.copy(alpha = 0.10f)).clickable { open = !open }.padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Crash report attached", color = AppColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text(if (open) "Hide" else "View", color = AppColors.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        // The error itself, never translated.
        if (open) androidx.compose.foundation.text.selection.SelectionContainer {
            androidx.compose.material3.Text(text.take(4_000), color = AppColors.TextSecondary, fontSize = 11.sp, lineHeight = 15.sp,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

/** Copies a picked file into the cache (so the mail app can be given access to it); null when it is too big or unreadable. */
private fun copyAttachment(context: Context, uri: Uri): Attachment? = runCatching {
    var name = "attachment"
    var size = -1L
    context.contentResolver.query(uri, null, null, null, null)?.use { c ->
        if (c.moveToFirst()) {
            val n = c.getColumnIndex(OpenableColumns.DISPLAY_NAME); if (n >= 0) name = c.getString(n) ?: name
            val s = c.getColumnIndex(OpenableColumns.SIZE); if (s >= 0 && !c.isNull(s)) size = c.getLong(s)
        }
    }
    if (size > MAX_FILE_BYTES) return null
    val directory = File(context.cacheDir, "feedback_attachments").apply { mkdirs() }
    val target = File(directory, "${UUID.randomUUID()}_${name.replace(Regex("[^A-Za-z0-9._-]"), "_")}")
    var copied = 0L
    context.contentResolver.openInputStream(uri)?.use { input ->
        target.outputStream().use { output ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                copied += n
                if (copied > MAX_FILE_BYTES) { target.delete(); return null }
                output.write(buffer, 0, n)
            }
        }
    } ?: return null
    Attachment(name, target)
}.getOrNull()

/** Opens the user's mail app with the message ready; returns what to tell the user. */
private fun sendFeedback(context: Context, category: String, message: String, includeInfo: Boolean, files: List<File>): String {
    val short = category.substringBefore(" (")
    val subject = "[Michiru] $short"
    val body = buildString {
        append(message)
        append("\n\n—\nCategory: ").append(category)
        if (includeInfo) {
            val version = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull()
            append("\nApp: ").append(version ?: "?")
            append("\nAndroid: ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")")
            append("\nPhone: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
        }
    }
    val uris = ArrayList(files.map { FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", it) })
    val intent = if (uris.isEmpty()) {
        Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
            putExtra(Intent.EXTRA_EMAIL, arrayOf(FEEDBACK_ADDRESS)); putExtra(Intent.EXTRA_SUBJECT, subject); putExtra(Intent.EXTRA_TEXT, body)
        }
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "message/rfc822"
            putExtra(Intent.EXTRA_EMAIL, arrayOf(FEEDBACK_ADDRESS)); putExtra(Intent.EXTRA_SUBJECT, subject); putExtra(Intent.EXTRA_TEXT, body)
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            clipData = ClipData.newRawUri("attachments", uris.first()).also { clip -> uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) } }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
    return try {
        context.startActivity(Intent.createChooser(intent, "Send feedback with…").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        "Your mail app opened. Press Send there to finish."
    } catch (_: ActivityNotFoundException) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val crash = files.firstOrNull { it.name == "crash_report.txt" }?.let { runCatching { "\n\n" + it.readText().take(8_000) }.getOrNull() }.orEmpty()
        clipboard.setPrimaryClip(ClipData.newPlainText("Feedback", "To: $FEEDBACK_ADDRESS\nSubject: $subject\n\n$body$crash"))
        "No mail app was found. The message was copied: paste it into an e-mail to $FEEDBACK_ADDRESS."
    }
}
