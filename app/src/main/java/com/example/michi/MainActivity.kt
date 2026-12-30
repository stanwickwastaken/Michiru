// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi

import android.os.Bundle
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import com.example.michi.translate.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.example.michi.data.repository.DashboardRepository
import com.example.michi.data.repository.ProfileRepository
import com.example.michi.data.repository.WordRepository
import com.example.michi.navigation.AppNavigation
import com.example.michi.sharing.AndroidShareCardManager
import com.example.michi.ui.screens.dashboard.DashboardViewModel
import com.example.michi.ui.theme.MichiTheme
import com.example.michi.music.MusicLibraryRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val usagePrefs by lazy {
        getSharedPreferences("michi_usage_time", MODE_PRIVATE)
    }

    override fun onResume() {
        super.onResume()
        usagePrefs.edit().putLong("session_started_elapsed", SystemClock.elapsedRealtime()).apply()
        com.example.michi.data.repository.Stats.sessionStarted()
        if (hasAudioPermission()) {
            lifecycleScope.launch(Dispatchers.IO) {
                runCatching { MusicLibraryRepository.refresh(applicationContext) }
            }
            MusicLibraryRepository.registerObserver(this) {
                MusicLibraryRepository.refresh(applicationContext)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        com.example.michi.data.repository.VoiceWarmUp.start(this)
    }

    override fun onStop() {
        super.onStop()
        com.example.michi.data.repository.VoiceWarmUp.stop()
        // Keep the copy that Android backs up to the user's Google account up to date (a few KB, off the main thread).
        val app = application as MichiApp
        Thread {
            runCatching { com.example.michi.data.repository.CloudBackup.save(applicationContext, app.wordRepository, app.profileRepository) }
        }.start()
    }

    override fun onPause() {
        val started = usagePrefs.getLong("session_started_elapsed", -1L)
        if (started >= 0L) {
            val elapsed = (SystemClock.elapsedRealtime() - started).coerceAtLeast(0L)
            usagePrefs.edit()
                .putLong("total_foreground_ms", usagePrefs.getLong("total_foreground_ms", 0L) + elapsed)
                .remove("session_started_elapsed")
                .apply()
        }
        com.example.michi.data.repository.Stats.sessionEnded()
        MusicLibraryRepository.unregisterObserver(this)
        super.onPause()
    }

    private fun hasAudioPermission(): Boolean {
        val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
            else Manifest.permission.READ_EXTERNAL_STORAGE
        return checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    }

    override fun onCreate(
        savedInstanceState: Bundle?
    ) {
        super.onCreate(savedInstanceState)
        // Test version of the tutorials: a fresh opening of the app starts as for a new user (debug builds only).
        if (savedInstanceState == null) com.example.michi.ui.tutorial.Tutorials.resetForTesting(this)

        val app = application as MichiApp
        val wordRepository = app.wordRepository
        val shareCardManager = AndroidShareCardManager()

        // Every screen starts with the blue top bar (or the dark Hayakana screen), so the
        // clock and battery icons are drawn in white.
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
            .isAppearanceLightStatusBars = false

        val dashboardViewModel =
            ViewModelProvider(
                this,
                DashboardViewModelFactory(
                    dashboardRepository = app.dashboardRepository,
                    wordRepository = wordRepository,
                    profileRepository = app.profileRepository,
                    grammarRepository = app.grammarRepository,
                    context = applicationContext
                )
            )[DashboardViewModel::class.java]

        // Keep Android's opening logo until the home screen has its real data (review counts, progress), so the first
        // thing shown after the logo is the finished menu, never a placeholder. A safety limit shows the app anyway after 3 s.
        val holdStart = android.os.SystemClock.uptimeMillis()
        val content = findViewById<android.view.View>(android.R.id.content)
        content.viewTreeObserver.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                val ready = (dashboardViewModel.loaded.value && wordRepository.dueReady.value) ||
                    wordRepository.initializationError.value != null ||
                    android.os.SystemClock.uptimeMillis() - holdStart > 3000
                if (ready) content.viewTreeObserver.removeOnPreDrawListener(this)
                return ready
            }
        })

        setContent {
            val dictionaryReady by wordRepository.ready.collectAsState()
            val reviewCountReady by wordRepository.dueReady.collectAsState()
            val dictionaryError by wordRepository.initializationError.collectAsState()

            // Phones narrower than 360 dp get the whole interface scaled down in proportion, so they look like a slightly smaller
            // copy of a 360 dp phone instead of cramming it. At 360 dp and wider nothing changes (factor 1).
            val screenWidthDp = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
            val baseDensity = androidx.compose.ui.platform.LocalDensity.current
            val fit = (screenWidthDp / 360f).coerceAtMost(1f)
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides
                    if (fit < 1f) androidx.compose.ui.unit.Density(baseDensity.density * fit, baseDensity.fontScale) else baseDensity
            ) {
            MichiTheme {
                // After a reinstall: offer the backup Android restored from the Google account (a dialog, above everything).
                com.example.michi.ui.components.CloudRestorePrompt(wordRepository, app.profileRepository, dictionaryReady)
                when {
                    // Open the app at once; screens that need words wait for the dictionary themselves.
                    dictionaryError == null -> Box(Modifier.fillMaxSize()) {
                        AppNavigation(
                        dashboardViewModel = dashboardViewModel,
                        wordRepository = wordRepository,
                        profileRepository = app.profileRepository,
                        dictionaryReady = dictionaryReady,
                        reviewCountReady = reviewCountReady,
                        onShareCardClick = { bitmap ->
                            shareCardManager.shareProfileCard(
                                context = this@MainActivity,
                                bitmap = bitmap
                            )
                        }
                    )
                        // Tutorials, the first-launch welcome and the music hint, above every screen.
                        com.example.michi.ui.tutorial.TutorialOverlay()
                    }

                    dictionaryError != null -> Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Could not initialize the dictionary:\n$dictionaryError",
                            modifier = Modifier.padding(24.dp)
                        )
                    }

                    else -> Unit
                }
            }
            }
        }
    }
}

class DashboardViewModelFactory(
    private val dashboardRepository: DashboardRepository,
    private val wordRepository: WordRepository,
    private val profileRepository: ProfileRepository,
    private val grammarRepository: com.example.michi.data.repository.GrammarRepository,
    private val context: android.content.Context
) : ViewModelProvider.Factory {

    override fun <T : ViewModel> create(
        modelClass: Class<T>
    ): T {
        if (
            modelClass.isAssignableFrom(
                DashboardViewModel::class.java
            )
        ) {
            @Suppress("UNCHECKED_CAST")
            return DashboardViewModel(
                dashboardRepository = dashboardRepository,
                wordRepository = wordRepository,
                profileRepository = profileRepository,
                grammarRepository = grammarRepository,
                context = context
            ) as T
        }

        throw IllegalArgumentException(
            "Unknown ViewModel class: ${modelClass.name}"
        )
    }
}
