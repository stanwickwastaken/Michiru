// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.example.michi.music.AUDIO_PERMISSION
import com.example.michi.music.MusicPlaybackMode
import com.example.michi.music.MusicPreferences
import com.example.michi.music.hasAudioPermission
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import com.example.michi.ui.tutorial.tutorialTarget
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import com.example.michi.translate.Text
import androidx.compose.runtime.remember
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.michi.ui.theme.AppColors

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppTopBar(
    onHomeClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onSearchClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    // Follows the player itself, so the note turns back to black when the music is paused from anywhere.
    val musicPlaying = AmbientMusicController.isPlaying
    fun toggleMusic() {
        if (AmbientMusicController.toggle(context)) com.example.michi.ui.tutorial.HoldHint.MUSIC.buttonUsed(context)
    }
    // "My music" needs access to the audio files: the play button asks for it, then plays.
    val audioPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) toggleMusic()
        else android.widget.Toast.makeText(context, com.example.michi.translate.UiText.of("Allow audio access"), android.widget.Toast.LENGTH_SHORT).show()
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(AppColors.TopBar)   // same colour in light and dark mode
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(56.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Black icons on the coloured bar (the bar keeps its light-mode colour in dark mode too).
            val iconTint = Color.Black
            Box(modifier = Modifier.fillMaxSize()) {
                IconButton(
                    onClick = onHomeClick,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Home,
                        contentDescription = com.example.michi.translate.UiText.of("Dashboard"),
                        tint = iconTint
                    )
                }

                if (onSearchClick != null) {
                    IconButton(
                        onClick = onSearchClick,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = 56.dp)
                    ) {
                        Icon(
                            modifier = Modifier.tutorialTarget("topbar.search"),
                            imageVector = Icons.Default.Search,
                            contentDescription = com.example.michi.translate.UiText.of("Search"),
                            tint = iconTint
                        )
                    }
                }

                Text(
                    text = remember {
                        // The real version of the installed app (versionName in app/build.gradle.kts).
                        "Michiru " + runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
                    },
                    color = Color.White,
                    fontSize = 23.sp,
                    modifier = Modifier.align(Alignment.Center)
                )

                Row(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    fun tapMusic() {
                        val needsAccess = !AmbientMusicController.isPlaying &&
                            MusicPreferences(context).mode() == MusicPlaybackMode.CUSTOM && !hasAudioPermission(context)
                        if (needsAccess) audioPermission.launch(AUDIO_PERMISSION) else toggleMusic()
                    }
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            // The same two actions for TalkBack, which does not touch the screen itself.
                            .semantics(mergeDescendants = true) {
                                role = androidx.compose.ui.semantics.Role.Button
                                onClick { tapMusic(); true }
                                onLongClick { if (!AmbientMusicController.menuOpen) AmbientMusicController.onOpenSettings?.invoke(); true }
                            }
                            // A tap toggles the music at once; only a 0.2 s hold opens its menu (nothing when it is already open).
                            // A double tap has no meaning of its own.
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    awaitFirstDown()
                                    val inMenu = AmbientMusicController.menuOpen
                                    val released = withTimeoutOrNull(HOLD_MILLIS) { waitForUpOrCancellation() }
                                    when {
                                        released == null -> {
                                            // A hold opens the menu (nothing happens when it is already open).
                                            if (!inMenu) {
                                                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                                AmbientMusicController.onOpenSettings?.invoke()
                                            }
                                            waitForUpOrCancellation()   // swallow the rest of the press
                                        }
                                        released.isConsumed -> {}
                                        else -> {
                                            // A tap plays or stops the music, at once.
                                            tapMusic()
                                        }
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            modifier = Modifier.tutorialTarget("topbar.music"),
                            imageVector = Icons.Default.MusicNote,
                            contentDescription = if (musicPlaying) {
                                com.example.michi.translate.UiText.of("Stop ambient music; hold for music settings")
                            } else {
                                com.example.michi.translate.UiText.of("Play ambient music; hold for music settings")
                            },
                            tint = if (musicPlaying) Color(0xFFFFD08A) else iconTint
                        )
                    }

                    IconButton(onClick = onSettingsClick) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = com.example.michi.translate.UiText.of("Settings"),
                            tint = iconTint
                        )
                    }
                }
            }
        }
    }
}
