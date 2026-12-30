// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.update

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Box
import com.example.michi.translate.Button
import com.example.michi.translate.OutlinedButton
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.michi.translate.Text
import com.example.michi.translate.TextButton
import com.example.michi.ui.components.MichiCard
import com.example.michi.ui.components.MichiSwitch
import com.example.michi.ui.components.SubScreenHeader
import com.example.michi.ui.theme.AppColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/**
 * Looking for a newer version on GitHub (GitHub version only). Nothing about the user is sent: it is one request for the
 * public list of releases, at most when the app opens, and when asked for on the Updates page.
 */
object UpdateFeature {
    const val available = true

    private fun prefs(context: Context) = context.getSharedPreferences("michi_updates", Context.MODE_PRIVATE)
    private fun enabled(context: Context) = prefs(context).getBoolean("popup", true)
    private fun setEnabled(context: Context, on: Boolean) = prefs(context).edit().putBoolean("popup", on).apply()

    /** No check and no message before this day (days since 1970). */
    // Only for the version that asked for it: after an install, the app looks again.
    private fun quietUntil(context: Context) =
        if (prefs(context).getString("quiet_version", null) == installed(context)) prefs(context).getLong("quiet_until", 0L) else 0L
    private fun quietToday(context: Context) = prefs(context).edit()
        .putLong("quiet_until", LocalDate.now().toEpochDay() + 1).putString("quiet_version", installed(context)).apply()

    private fun installed(context: Context): String =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()

    private fun open(context: Context, link: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    private var found by mutableStateOf<List<Release>>(emptyList())

    /** The message about a newer version: update, be reminded tomorrow, or never be told again. */
    @Composable
    fun Popup() {
        val context = LocalContext.current
        // Looks at every opening of the app, also when it comes back from the background.
        var opening by remember { mutableStateOf(0) }
        val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
        androidx.compose.runtime.DisposableEffect(owner) {
            val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                if (event == androidx.lifecycle.Lifecycle.Event.ON_START) opening++
            }
            owner.lifecycle.addObserver(observer)
            onDispose { owner.lifecycle.removeObserver(observer) }
        }
        LaunchedEffect(opening) {
            if (opening == 0 || found.isNotEmpty() || !enabled(context) || LocalDate.now().toEpochDay() < quietUntil(context)) return@LaunchedEffect
            // No connection or no answer: silently try again at the next opening.
            val releases = withContext(Dispatchers.IO) { runCatching { Releases.fetch() }.getOrNull() } ?: return@LaunchedEffect
            val current = installed(context)
            val newer = releases.filter { Releases.compare(it.version, current) > 0 }
            found = newer
        }
        val latest = found.firstOrNull() ?: return
        fun later() { quietToday(context); found = emptyList() }
        Dialog(onDismissRequest = ::later) {
            Column(
                Modifier.fillMaxWidth().background(AppColors.CardBackground, RoundedCornerShape(20.dp)).padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("New version available", color = AppColors.TextPrimary, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                val maxList = (LocalConfiguration.current.screenHeightDp * 0.4f).dp
                NotesPanel(found, maxList)
                // Without the extra room Android adds around each button, so that the space between them is the one set here.
                CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
                    Column(Modifier.fillMaxWidth().padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val button = Modifier.fillMaxWidth().heightIn(min = 46.dp)
                        val shape = RoundedCornerShape(12.dp)
                        // The message stays quiet for the rest of the day: the download may not be finished or installed.
                        Button(onClick = { later(); open(context, latest.download) }, modifier = button, shape = shape) { Text("Update") }
                        OutlinedButton(onClick = ::later, modifier = button, shape = shape,
                            border = BorderStroke(1.dp, AppColors.Accent.copy(alpha = 0.5f))) { Text("Remind me tomorrow") }
                        Text(
                            "Don't show update messages again", color = AppColors.TextSecondary, fontSize = 13.sp, textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().clip(shape).clickable {
                                setEnabled(context, false)
                                found = emptyList()
                                android.widget.Toast.makeText(context, com.example.michi.translate.UiText.of("You can turn this back on in Settings, under Updates."),
                                    android.widget.Toast.LENGTH_LONG).show()
                            }.padding(vertical = 8.dp)
                        )
                    }
                }
            }
        }
    }

    /** The release notes. When there are more than fit, a scroll bar and a fade at the bottom say so. */
    @Composable
    private fun NotesPanel(releases: List<Release>, maxHeight: Dp) {
        val scroll = rememberScrollState()
        val panel = AppColors.Accent.copy(alpha = 0.08f).compositeOver(AppColors.CardBackground)
        val bar = AppColors.Accent.copy(alpha = 0.55f)
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(panel)) {
            Column(
                Modifier.fillMaxWidth().heightIn(max = maxHeight)
                    .drawWithContent {
                        drawContent()
                        if (scroll.maxValue in 1 until Int.MAX_VALUE) {
                            val margin = 6.dp.toPx()
                            val track = size.height - 2 * margin
                            val thumb = (track * size.height / (size.height + scroll.maxValue)).coerceAtLeast(24.dp.toPx())
                            val top = margin + (track - thumb) * scroll.value / scroll.maxValue
                            drawRoundRect(bar, Offset(size.width - 7.dp.toPx(), top), Size(3.dp.toPx(), thumb), CornerRadius(2.dp.toPx()))
                        }
                    }
                    .verticalScroll(scroll).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Everything added since the installed version, the latest first.
                releases.forEach { Notes(it) }
            }
            if (scroll.canScrollForward) {
                Box(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(40.dp)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, panel)))
                )
            }
        }
    }

    @Composable
    private fun Notes(release: Release) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            androidx.compose.material3.Text("Michiru ${release.version}", color = AppColors.Accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            if (release.notes.isNotBlank()) Text(release.notes, color = AppColors.TextSecondary, fontSize = 14.sp, lineHeight = 20.sp)
        }
    }

    private sealed interface State {
        object Idle : State
        object Checking : State
        object Failed : State
        class Done(val releases: List<Release>) : State
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var state by mutableStateOf<State>(State.Idle)
    /** The last list received: it stays on the page while a new check runs, or fails. */
    private var known by mutableStateOf<List<Release>?>(null)

    /** Asks GitHub now, unless a request is already on its way. Called as soon as the Updates button is pressed. */
    fun check() {
        if (state == State.Checking) return
        state = State.Checking
        scope.launch { state = runCatching { State.Done(Releases.fetch().also { known = it }) }.getOrElse { State.Failed } }
    }

    /** Settings → Updates: check on demand, get the newest or an earlier version, turn the message on or off. */
    @Composable
    fun Screen(onBack: () -> Unit) {
        val context = LocalContext.current
        val current = remember { installed(context) }
        // Normally already started by the button that opened this page.
        LaunchedEffect(Unit) { if (state == State.Idle) check() }
        var popup by remember { mutableStateOf(enabled(context)) }
        Column(Modifier.fillMaxSize().navigationBarsPadding()) {
            SubScreenHeader("Updates", onBack)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                MichiCard(Modifier.fillMaxWidth()) {
                    Text("Installed version: $current", color = AppColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Button(onClick = ::check, enabled = state != State.Checking, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        Text("Check for updates")
                    }
                    Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Tell me about new versions", color = AppColors.TextPrimary, fontSize = 15.sp)
                            Text("A message when the app opens and a newer version is out.", color = AppColors.TextSecondary, fontSize = 12.sp, lineHeight = 16.sp)
                        }
                        MichiSwitch(checked = popup, onCheckedChange = {
                            popup = it
                            setEnabled(context, it)
                            // Turned on again: the next start looks at once.
                            if (it) prefs(context).edit().remove("quiet_until").apply()
                        })
                    }
                }
                val done = state as? State.Done
                val releases = known
                val latest = releases?.firstOrNull()?.takeIf { Releases.compare(it.version, current) > 0 }
                // The answer as plain text; only a new version, which can be downloaded, gets a box.
                if (latest == null) Text(
                    when {
                        done != null -> "You have the latest version."
                        state == State.Failed -> "Could not check for updates. Check your connection and try again."
                        else -> "Checking…"
                    },
                    color = AppColors.TextPrimary, fontSize = 15.sp, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                )
                if (releases != null) {
                    if (latest != null) MichiCard(Modifier.fillMaxWidth()) {
                            Text("Version ${latest.version} is available", color = AppColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            if (latest.notes.isNotBlank()) Text(latest.notes, color = AppColors.TextSecondary, fontSize = 14.sp, lineHeight = 20.sp,
                                modifier = Modifier.padding(top = 6.dp))
                            Button(onClick = { open(context, latest.download) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Download") }
                    }
                }
                TextButton(onClick = { open(context, Releases.PAGE) }, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Open the GitHub page") }
                if (releases != null) {
                    val older = releases.filter { Releases.compare(it.version, current) < 0 }
                    if (older.isNotEmpty()) MichiCard(Modifier.fillMaxWidth()) {
                        Text("Earlier versions", color = AppColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Text("Android does not install an earlier version over a newer one. Save your data to a file first, uninstall Michiru, then install the earlier version and load your file.",
                            color = AppColors.TextSecondary, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 4.dp))
                        older.forEach { release ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                androidx.compose.material3.Text("Michiru ${release.version}  ·  ${release.date}", color = AppColors.TextPrimary,
                                    fontSize = 14.sp, modifier = Modifier.weight(1f))
                                TextButton(onClick = { open(context, release.download) }) { Text("Download") }
                            }
                        }
                    }
                }
            }
        }
    }
}
