// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.screens.settings

import androidx.compose.foundation.Canvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import kotlinx.coroutines.delay
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import kotlinx.coroutines.coroutineScope
import androidx.compose.ui.graphics.toArgb
import android.Manifest
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.example.michi.music.MusicAudioExporter
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material3.*
import com.example.michi.translate.Button
import com.example.michi.translate.OutlinedButton
import com.example.michi.translate.TextButton
import com.example.michi.translate.FilterChip
import com.example.michi.translate.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.clip
import com.example.michi.music.DeviceAudioTrack
import com.example.michi.music.MusicLibraryRepository
import com.example.michi.music.MusicPlaybackMode
import com.example.michi.music.MusicPreferences
import com.example.michi.music.MusicWaveform
import com.example.michi.music.TrackLoopSettings
import com.example.michi.music.MusicScheduleSlot
import com.example.michi.music.hasAudioPermission
import com.example.michi.ui.components.AmbientMusicController
import com.example.michi.ui.components.AppTopBar
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt
import androidx.compose.material3.ExperimentalMaterial3Api
import org.json.JSONArray
import org.json.JSONObject

@Composable
fun MusicSettingsScreen(onBackClick: () -> Unit, onSettingsClick: () -> Unit, onSearchClick: (() -> Unit)? = null, onHomeClick: (() -> Unit)? = null) {
    val base = MaterialTheme.colorScheme
    MaterialTheme(
        colorScheme = base.copy(
            primary = Color(0xFF8ABEFF),
            onPrimary = Color(0xFF10243B),
            primaryContainer = Color(0xFF24466B),
            onPrimaryContainer = Color(0xFFDCEBFF),
            secondary = Color(0xFFB9A4F4),
            onSecondary = Color(0xFF241A3D),
            secondaryContainer = Color(0xFF3B315B),
            onSecondaryContainer = Color(0xFFEAE2FF),
            tertiary = Color(0xFF79D6C6),
            onTertiary = Color(0xFF092E2A),
            background = Color(0xFF0B1728),
            onBackground = Color(0xFFF2F6FC),
            surface = Color(0xFF12243A),
            onSurface = Color(0xFFF2F6FC),
            surfaceVariant = Color(0xFF1B3552),
            surfaceContainerLowest = Color(0xFF0E1D30),
            surfaceContainerLow = Color(0xFF12243A),
            surfaceContainer = Color(0xFF16304A),
            surfaceContainerHigh = Color(0xFF183653),
            surfaceContainerHighest = Color(0xFF1B3552),
            surfaceBright = Color(0xFF1B3552),
            surfaceDim = Color(0xFF0B1728),
            surfaceTint = Color(0xFF8ABEFF),
            inverseSurface = Color(0xFFF2F6FC),
            inverseOnSurface = Color(0xFF10243B),
            onSurfaceVariant = Color(0xFFB8C9DC),
            outline = Color(0xFF6684A3),
            outlineVariant = Color(0xFF35516F),
            error = Color(0xFFFFB4AB),
            onError = Color(0xFF690005)
        )
    ) {
        MusicSettingsScreenContent(onBackClick, onSettingsClick, onSearchClick, onHomeClick ?: onBackClick)
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun MusicSettingsScreenContent(onBackClick: () -> Unit, onSettingsClick: () -> Unit, onSearchClick: (() -> Unit)? = null, onHomeClick: () -> Unit = onBackClick) {
    val context = LocalContext.current
    val prefs = remember(context) { MusicPreferences(context) }
    val tracks by MusicLibraryRepository.tracks.collectAsState()
    var mode by remember { mutableStateOf(prefs.mode()) }
    var focusMode by remember { mutableStateOf(prefs.focusMode()) }
    var volume by remember { mutableFloatStateOf(prefs.volume()) }
    var searchQuery by remember { mutableStateOf("") }
    var sortMode by remember { mutableStateOf("newest") }
    var recentSelections by remember { mutableStateOf(prefs.recentSelections()) }
    var scheduleEnabled by remember { mutableStateOf(prefs.scheduleEnabled()) }
    var previewUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var selectedUri by remember { mutableStateOf(prefs.selectedUri()) }
    var permissionGranted by remember { mutableStateOf(hasAudioPermission(context)) }
    var scanning by remember { mutableStateOf(false) }
    var scanError by remember { mutableStateOf<String?>(null) }
    // Holding "Day only" or "Night only" opens the choice of music for that period (true = day).
    var periodPick by remember { mutableStateOf<Boolean?>(null) }
    var dayUri by remember { mutableStateOf(prefs.periodUri(true)) }
    var nightUri by remember { mutableStateOf(prefs.periodUri(false)) }
    // Left through the home button while editing a track: coming back reopens the editor, at the same scroll, as long as
    // the app keeps running. When the app is started again, the music page opens on its main menu.
    val editMemory = remember { context.getSharedPreferences("michi_music_edit_memory", android.content.Context.MODE_PRIVATE) }
    val appRun = remember { android.os.Process.getStartElapsedRealtime() }   // the same until the app is restarted
    var editingTrack by remember {
        mutableStateOf(editMemory.getLong("run", -1L) == appRun && editMemory.getBoolean("editing", false) && prefs.selectedUri() != null)
    }
    var restoreScroll by remember { mutableIntStateOf(if (editingTrack) editMemory.getInt("scroll", 0) else 0) }
    var overallVolumeEdit by remember { mutableStateOf(false) }
    val screenScroll = rememberScrollState()
    // The main window and the track window share one scroll area: remember where the main window was, and go back there.
    var mainScroll by remember { mutableIntStateOf(0) }
    var wasEditing by remember { mutableStateOf(false) }
    LaunchedEffect(editingTrack) {
        if (editingTrack) {
            wasEditing = true
            if (restoreScroll > 0) {
                // Reopened from memory: wait until the window is tall enough, then go where it was left.
                val wanted = restoreScroll
                restoreScroll = 0
                kotlinx.coroutines.withTimeoutOrNull(2500) { androidx.compose.runtime.snapshotFlow { screenScroll.maxValue }.let { f -> f.first { it >= wanted - 2 } } }
                screenScroll.scrollTo(wanted)
            } else screenScroll.scrollTo(0)    // the track window starts at its top
        } else {
            if (wasEditing) {
                repeat(2) { androidx.compose.runtime.withFrameNanos { } }   // after the main window is laid out again
                screenScroll.scrollTo(mainScroll)
                wasEditing = false
            }
            androidx.compose.runtime.snapshotFlow { screenScroll.value }.collect { mainScroll = it }
        }
    }
    androidx.activity.compose.BackHandler(enabled = editingTrack) { editingTrack = false }
    LaunchedEffect(editingTrack) {
        editMemory.edit().putLong("run", appRun).putBoolean("editing", editingTrack).apply()
        if (editingTrack) androidx.compose.runtime.snapshotFlow { screenScroll.value }.collect { editMemory.edit().putInt("scroll", it).apply() }
    }
    var valueEdit by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionGranted = granted
    }
    // The music button of the top bar can ask for the access too: look again when its dialog closes.
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        permissionGranted = hasAudioPermission(context)
        onPauseOrDispose { }
    }

    LaunchedEffect(permissionGranted) {
        // The app already scans at start and watches for changes; rescanning on every open made the screen slow.
        if (permissionGranted && MusicLibraryRepository.tracks.value.isEmpty()) {
            scanning = true
            runCatching { MusicLibraryRepository.refresh(context) }
                .onFailure { scanError = it.message ?: "Could not scan audio files" }
            scanning = false
        }
    }

    val selectedTrack = tracks.firstOrNull { it.uri == selectedUri }

    var exportDialog by remember { mutableStateOf(false) }
    var exportName by remember(selectedUri) { mutableStateOf(selectedTrack?.let { "mloop_${it.title}" } ?: "mloop") }
    var exportFadeIn by remember { mutableFloatStateOf(0f) }
    var exportFadeOut by remember { mutableFloatStateOf(0f) }
    
    var exportBusy by remember { mutableStateOf(false) }
    var exportMessage by remember { mutableStateOf<String?>(null) }
    val waveformFlow = remember(selectedUri) { MusicWaveform.state(context, selectedUri) }
    val waveformState by waveformFlow.collectAsState()
    val waveform = waveformState.peaks
    val waveformLoading = waveformState.isLoading
    LaunchedEffect(selectedUri) {
        MusicWaveform.activate(context, selectedUri)
    }
    val trackListState = androidx.compose.foundation.lazy.rememberLazyListState()
    val visibleTracks = remember(tracks, searchQuery, sortMode, recentSelections) {
        tracks.filter { it.title.contains(searchQuery.trim(), ignoreCase = true) && (sortMode != "used" || it.uri.toString() in recentSelections) }
            .sortedWith(Comparator { a, b ->
                when (sortMode) {
                    "used" -> {
                        // Most recently selected or played in Michiru first; never-used tracks follow, by name.
                        val ia = recentSelections.indexOf(a.uri.toString()).let { if (it < 0) Int.MAX_VALUE else it }
                        val ib = recentSelections.indexOf(b.uri.toString()).let { if (it < 0) Int.MAX_VALUE else it }
                        ia.compareTo(ib).takeIf { it != 0 } ?: a.title.compareTo(b.title, ignoreCase = true)
                    }
                    "newest" -> b.dateAddedSeconds.compareTo(a.dateAddedSeconds).takeIf { it != 0 } ?: a.title.compareTo(b.title, ignoreCase = true)
                    "oldest" -> a.dateAddedSeconds.compareTo(b.dateAddedSeconds).takeIf { it != 0 } ?: a.title.compareTo(b.title, ignoreCase = true)
                    "name_desc" -> b.title.compareTo(a.title, ignoreCase = true)
                    else -> a.title.compareTo(b.title, ignoreCase = true)
                }
            })
    }
    var loop by remember(selectedUri, selectedTrack?.durationMs) {
        mutableStateOf(
            selectedUri?.let { prefs.loopSettings(it).let { saved -> saved.copy(crossfadeMs = saved.crossfadeMs.coerceIn(0L, 10_000L)) } } ?: TrackLoopSettings()
        )
    }
    var longRanges by remember { mutableStateOf(prefs.longRanges()) }
    val pitchMin = MusicPreferences.MIN_RATE
    val pitchMax = if (longRanges) MusicPreferences.MAX_RATE else MusicPreferences.SHORT_MAX_PITCH
    val speedMin = if (longRanges) MusicPreferences.MIN_RATE else MusicPreferences.SHORT_MIN_SPEED
    val speedMax = if (longRanges) MusicPreferences.MAX_RATE else MusicPreferences.SHORT_MAX_SPEED
    val volumeMax = if (longRanges) MusicPreferences.MAX_TRACK_VOLUME else MusicPreferences.SHORT_MAX_TRACK_VOLUME
    // Opaque blue navigation bar (the window's own colour) while the music window is open; the transparent bar returns on leaving.
    val navView = androidx.compose.ui.platform.LocalView.current
    val transparentBar = com.example.michi.ui.theme.ThemeState.navBarTransparent
    SideEffect {
        if (!transparentBar) (navView.context as? android.app.Activity)?.window?.let { w ->
            @Suppress("DEPRECATION")
            w.navigationBarColor = com.example.michi.ui.theme.NAV_BAR_COLOR.toArgb()
        }
    }
    DisposableEffect(Unit) {
        val window = (navView.context as? android.app.Activity)?.window
        onDispose {
            AmbientMusicController.stopPreview()
            if (!com.example.michi.ui.theme.ThemeState.navBarTransparent) window?.let { w ->
                @Suppress("DEPRECATION")
                w.navigationBarColor = com.example.michi.ui.theme.NAV_BAR_COLOR.toArgb()
                androidx.core.view.WindowCompat.getInsetsController(w, navView).isAppearanceLightNavigationBars = true   // the app's bar is light in both modes
            }
        }
    }
    // Pitch and speed go to the player at every move of the slider; the engine glides to each new value
    // by itself, so there is nothing to wait for.
    LaunchedEffect(loop.pitch, loop.speed, selectedUri) {
        val uri = selectedUri ?: return@LaunchedEffect
        AmbientMusicController.setPitchSpeed(uri, loop.pitch, loop.speed)
    }
    // Volume, pitch and speed are applied live; moving the loop points or the crossfade pauses the music.
    // Only for edits of one track: choosing another track also changes these values and must not stop it.
    var loopSeen by remember { mutableStateOf<Pair<android.net.Uri?, Triple<Long, Long, Long>>?>(null) }
    LaunchedEffect(selectedUri, loop.startMs, loop.endMs, loop.crossfadeMs) {
        val now = selectedUri to Triple(loop.startMs, loop.endMs, loop.crossfadeMs)
        val before = loopSeen
        loopSeen = now
        if (before != null && before.first == now.first && before.second != now.second && AmbientMusicController.isPlaying) AmbientMusicController.stop()
    }
    var exportRepeatCountText by remember(selectedUri) { mutableStateOf("1") }
    val duration = selectedTrack?.durationMs?.coerceAtLeast(1L) ?: 1L
    val minimumLoopLength = minOf(500L, duration)
    val normalizedStart = loop.startMs.coerceIn(0L, (duration - minimumLoopLength).coerceAtLeast(0L))
    val normalizedEnd = (if (loop.endMs == Long.MAX_VALUE) duration else loop.endMs)
        .coerceIn(normalizedStart + minimumLoopLength, duration)
    val rangeStart = normalizedStart.toFloat() / 1000f
    val rangeEnd = normalizedEnd.toFloat() / 1000f
    var range by remember(selectedUri, duration, loop.startMs, loop.endMs) {
        mutableStateOf(rangeStart..rangeEnd)
    }
    // Zoom of the loop editor's spectrum (and of the range slider under it): the visible part of the track, in ms.
    var viewStart by remember(selectedUri, duration) { mutableFloatStateOf(0f) }
    var viewEnd by remember(selectedUri, duration) { mutableFloatStateOf(duration.toFloat()) }
    // Where the editor's "Preview" starts; null = at the beginning of the loop.
    var previewFrom by remember(selectedUri) { mutableStateOf<Long?>(null) }
    fun setView(a: Float, b: Float) {
        val minSpan = minOf(1500f, duration.toFloat())
        val span = (b - a).coerceIn(minSpan, duration.toFloat())
        val start = a.coerceIn(0f, duration - span)
        viewStart = start; viewEnd = start + span
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/wav")) { destination ->
        val track = selectedTrack
        if (destination != null && track == null) {   // the screen was rebuilt meanwhile: no empty file is left behind
            runCatching { android.provider.DocumentsContract.deleteDocument(context.contentResolver, destination) }
            exportMessage = "Export failed: ${track?.title ?: "unknown error"}"
        }
        if (destination != null && track != null) scope.launch {
            exportBusy = true
            exportMessage = null
            runCatching {
                MusicAudioExporter.exportLoop(context, track.uri, destination, normalizedStart, normalizedEnd,
                    (exportFadeIn * 1000f).toLong(), (exportFadeOut * 1000f).toLong(), loop.trackVolume, (exportRepeatCountText.toIntOrNull() ?: 1).coerceIn(1, 50),
                    loop.crossfadeMs, loop.pitch, loop.speed, loop.reverb)
            }.onSuccess { exportMessage = "Loop saved." }
                .onFailure { exportMessage = "Export failed: ${it.message ?: "unknown error"}" }
            exportBusy = false
        }
    }
    Column(
        modifier = Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0A1728), Color(0xFF102B49), Color(0xFF163B5C))))
            .navigationBarsPadding()
    ) {
        AppTopBar(
            onHomeClick = onHomeClick,
            onSettingsClick = onSettingsClick,
            onSearchClick = onSearchClick
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .weight(1f)
                .verticalScroll(screenScroll)
                .padding(start = 18.dp, top = 18.dp, end = 18.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            if (editingTrack && selectedTrack != null) {
                MusicPanel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.IconButton(onClick = { editingTrack = false }) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = com.example.michi.translate.UiText.of("Back"), tint = Color.White)
                        }
                        androidx.compose.material3.Text(selectedTrack.title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.weight(1f))
                    }
                if (selectedTrack != null) {
                    MusicSectionHeading("Track volume (0–${(volumeMax * 100).roundToInt()}%)")
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FlatSlider(
                            value = loop.trackVolume.coerceIn(0f, volumeMax),
                            onValueChange = { raw ->
                                val it = Math.round(raw * 100f) / 100f   // 1% steps
                                loop = loop.copy(trackVolume = it)
                                prefs.setLoopSettings(selectedTrack.uri, loop)
                                AmbientMusicController.setTrackVolume(selectedTrack.uri, it)
                            },
                            valueRange = 0f..volumeMax,
                            modifier = Modifier.weight(1f)
                        )
                        Text("${(loop.trackVolume * 100).roundToInt()}%", modifier = Modifier.width(64.dp).clickable { valueEdit = "volume" }.padding(vertical = 8.dp), color = Color.White)
                        ResetButton {
                            loop = loop.copy(trackVolume = 1f); prefs.setLoopSettings(selectedTrack.uri, loop)
                            AmbientMusicController.setTrackVolume(selectedTrack.uri, 1f)
                        }
                    }
                    MusicSectionHeading("Pitch (${String.format(Locale.ROOT, "%.2f", pitchMin)}–${pitchMax.toInt()}×)")
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FlatSlider(
                            value = loop.pitch.coerceIn(pitchMin, pitchMax),
                            onValueChange = {
                                loop = loop.copy(pitch = (Math.round(it * 100f) / 100f).coerceAtLeast(pitchMin)); prefs.setLoopSettings(selectedTrack.uri, loop)
                            },
                            valueRange = pitchMin..pitchMax, modifier = Modifier.weight(1f)
                        )
                        Text("${String.format(Locale.ROOT, "%.2f", loop.pitch)}×", modifier = Modifier.width(64.dp).clickable { valueEdit = "pitch" }.padding(vertical = 8.dp), color = Color.White)
                        ResetButton { loop = loop.copy(pitch = 1f); prefs.setLoopSettings(selectedTrack.uri, loop) }
                    }
                    MusicSectionHeading("Speed (${String.format(Locale.ROOT, "%.2f", speedMin)}–${speedMax.toInt()}×)")
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FlatSlider(
                            value = loop.speed.coerceIn(speedMin, speedMax),
                            onValueChange = {
                                loop = loop.copy(speed = (Math.round(it * 100f) / 100f).coerceAtLeast(speedMin)); prefs.setLoopSettings(selectedTrack.uri, loop)
                            },
                            valueRange = speedMin..speedMax, modifier = Modifier.weight(1f)
                        )
                        Text("${String.format(Locale.ROOT, "%.2f", loop.speed)}×", modifier = Modifier.width(64.dp).clickable { valueEdit = "speed" }.padding(vertical = 8.dp), color = Color.White)
                        ResetButton { loop = loop.copy(speed = 1f); prefs.setLoopSettings(selectedTrack.uri, loop) }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f)) {
                            Text("Allow long ranges", color = Color.White)
                        }
                        com.example.michi.ui.components.MichiSwitch(checked = longRanges, onCheckedChange = { on ->
                            longRanges = on; prefs.setLongRanges(on)
                            if (!on) {
                                loop = loop.copy(
                                    pitch = loop.pitch.coerceIn(MusicPreferences.MIN_RATE, MusicPreferences.SHORT_MAX_PITCH),
                                    speed = loop.speed.coerceIn(MusicPreferences.SHORT_MIN_SPEED, MusicPreferences.SHORT_MAX_SPEED),
                                    trackVolume = loop.trackVolume.coerceIn(0f, MusicPreferences.SHORT_MAX_TRACK_VOLUME)
                                )
                                prefs.setLoopSettings(selectedTrack.uri, loop)
                                AmbientMusicController.setTrackVolume(selectedTrack.uri, loop.trackVolume)
                            }
                        })
                    }
                    MusicSectionHeading("Reverb")
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FlatSlider(
                            value = loop.reverb.coerceIn(0f, 1f),
                            onValueChange = {
                                val v = Math.round(it * 100f) / 100f
                                loop = loop.copy(reverb = v); prefs.setLoopSettings(selectedTrack.uri, loop)
                                AmbientMusicController.setReverb(selectedTrack.uri, v)
                            },
                            valueRange = 0f..1f, modifier = Modifier.weight(1f)
                        )
                        Text("${(loop.reverb * 100).roundToInt()}%", modifier = Modifier.width(64.dp), color = Color.White)
                        ResetButton { loop = loop.copy(reverb = 0f); prefs.setLoopSettings(selectedTrack.uri, loop); AmbientMusicController.setReverb(selectedTrack.uri, 0f) }
                    }
                    OutlinedButton(onClick = {
                        loop = loop.copy(trackVolume = 1f, pitch = 1f, speed = 1f, reverb = 0f)
                        AmbientMusicController.setReverb(selectedTrack.uri, 0f)
                        prefs.setLoopSettings(selectedTrack.uri, loop)
                        AmbientMusicController.setTrackVolume(selectedTrack.uri, 1f)
                    }, modifier = Modifier.fillMaxWidth()) { Text("Reset volume, pitch, speed and reverb") }
                    valueEdit?.let { which ->
                        var text by remember(which) {
                            mutableStateOf(
                                when (which) {
                                    "volume" -> (loop.trackVolume * 100f).let { if (it % 1f == 0f) it.toInt().toString() else String.format(Locale.ROOT, "%.1f", it) }
                                    "pitch" -> String.format(Locale.ROOT, "%.2f", loop.pitch)
                                    else -> String.format(Locale.ROOT, "%.2f", loop.speed)
                                }
                            )
                        }
                        val range = when (which) { "volume" -> "0 to ${(volumeMax * 100).roundToInt()}"; "pitch" -> "$pitchMin to $pitchMax"; else -> "$speedMin to $speedMax" }
                        AlertDialog(
                            containerColor = Color(0xFF183653), titleContentColor = Color.White, textContentColor = Color(0xFFDCEBFF),
                            onDismissRequest = { valueEdit = null },
                            title = { Text(when (which) { "volume" -> "Track volume (%)"; "pitch" -> "Pitch (×)"; else -> "Speed (×)" }) },
                            text = {
                                Column {
                                    OutlinedTextField(
                                        value = text, onValueChange = { text = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(7) },
                                        singleLine = true, label = { Text("Exact value") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done)
                                    )
                                    Text("Allowed: $range. Your device may not play the extremes.", style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                                }
                            },
                            confirmButton = {
                                TextButton(onClick = {
                                    val number = text.replace(',', '.').toFloatOrNull()
                                    if (number != null) {
                                        when (which) {
                                            "volume" -> {
                                                val v = (number / 100f).coerceIn(0f, volumeMax)
                                                loop = loop.copy(trackVolume = v); prefs.setLoopSettings(selectedTrack.uri, loop)
                                                AmbientMusicController.setTrackVolume(selectedTrack.uri, v)
                                            }
                                            "pitch" -> { loop = loop.copy(pitch = number.coerceIn(pitchMin, pitchMax)); prefs.setLoopSettings(selectedTrack.uri, loop) }
                                            else -> { loop = loop.copy(speed = number.coerceIn(speedMin, speedMax)); prefs.setLoopSettings(selectedTrack.uri, loop) }
                                        }
                                    }
                                    valueEdit = null
                                }) { Text("Set") }
                            },
                            dismissButton = { TextButton(onClick = { valueEdit = null }) { Text("Cancel") } }
                        )
                    }
                    HorizontalDivider(color = Color(0xFF7090B2).copy(alpha = 0.28f), thickness = 1.dp)
                    MusicSectionHeading("Loop editor")
                    Text("Select the loop-in and loop-out points. The selected segment repeats; the overlap crossfades the end into the next iteration.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    if (waveform.isNotEmpty()) {
                        Column(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF0E2238)).padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            WaveformTimeline(
                                peaks = waveform,
                                durationMs = duration,
                                viewStartMs = viewStart,
                                viewEndMs = viewEnd,
                                loopStartMs = normalizedStart,
                                loopEndMs = normalizedEnd,
                                previewFromMs = previewFrom,
                                playheadMs = if (AmbientMusicController.isLoopPreviewing) AmbientMusicController.loopPreviewPositionMs else null,
                                onView = { a, b -> setView(a, b) },
                                onTap = { ms -> previewFrom = ms.coerceIn(0L, (normalizedEnd - 100L).coerceAtLeast(0L)) },
                                onDoubleTap = { previewFrom = null },
                                modifier = Modifier.fillMaxWidth().height(104.dp)
                            )
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                val zoomed = viewEnd - viewStart < duration - 1f
                                Text(
                                    // Zoom is by hand only: pinch, and drag with one finger once zoomed in.
                                    if (zoomed) "${formatTime(viewStart.toLong())} – ${formatTime(viewEnd.toLong())} · pinch out to see more" else "Pinch to zoom in, then drag to move",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f)
                                )
                            }
                            if (waveformLoading) {
                                Text(
                                    "Analyzing waveform · ${(waveformState.progress * 100).toInt()}%",
                                    color = Color.White,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    } else if (waveformLoading) {
                        Text(
                            "Analyzing audio waveform · ${(waveformState.progress * 100).toInt()}%",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else {
                        Text("Waveform unavailable for this audio format.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                    FlatRangeSlider(
                        value = range,
                        onValueChange = { newRange ->
                            val minLength = minOf(500L, duration)
                            val maxStart = (duration - minLength).coerceAtLeast(0L)
                            val safeStart = (newRange.start * 1000f).toLong().coerceIn(0L, maxStart)
                            val safeEnd = (newRange.endInclusive * 1000f).toLong()
                                .coerceIn(safeStart + minLength, duration)
                            range = safeStart / 1000f..(safeEnd / 1000f)
                            loop = loop.copy(startMs = safeStart, endMs = safeEnd)
                            prefs.setLoopSettings(selectedTrack.uri, loop)
                        },
                        valueRange = (viewStart / 1000f)..(viewEnd / 1000f).coerceAtLeast(viewStart / 1000f + 0.5f)
                    )
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            NudgeButton("−", normalizedStart >= 50L, { val next = (normalizedStart - 50L).coerceAtLeast(0L); loop = loop.copy(startMs = next); range = next / 1000f..range.endInclusive; prefs.setLoopSettings(selectedTrack.uri, loop) })
                            Text("In ${formatTime(normalizedStart)}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                            NudgeButton("+", normalizedStart + 50L <= normalizedEnd - minimumLoopLength, { val next = (normalizedStart + 50L).coerceAtMost(normalizedEnd - minimumLoopLength); loop = loop.copy(startMs = next); range = next / 1000f..range.endInclusive; prefs.setLoopSettings(selectedTrack.uri, loop) })
                        }
                        androidx.compose.material3.IconButton(
                            onClick = {
                                if (AmbientMusicController.isLoopPreviewing) AmbientMusicController.stopPreview()
                                else {
                                    previewUri = null
                                    val from = (previewFrom ?: normalizedStart).coerceIn(0L, (normalizedEnd - 50L).coerceAtLeast(0L))
                                    AmbientMusicController.previewLoop(context, selectedTrack.uri, from, normalizedEnd, loop.trackVolume, loop.pitch, loop.speed, loop.reverb)
                                }
                            },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                if (AmbientMusicController.isLoopPreviewing) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                contentDescription = if (AmbientMusicController.isLoopPreviewing) com.example.michi.translate.UiText.of("Stop preview") else com.example.michi.translate.UiText.of("Preview the loop"), tint = Color.White
                            )
                        }
                        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                            NudgeButton("−", normalizedEnd - 50L >= normalizedStart + minimumLoopLength, { val next = (normalizedEnd - 50L).coerceAtLeast(normalizedStart + minimumLoopLength); loop = loop.copy(endMs = next); range = range.start..(next / 1000f); prefs.setLoopSettings(selectedTrack.uri, loop) })
                            Text("Out ${formatTime(normalizedEnd)}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                            NudgeButton("+", normalizedEnd + 50L <= duration, { val next = (normalizedEnd + 50L).coerceAtMost(duration); loop = loop.copy(endMs = next); range = range.start..(next / 1000f); prefs.setLoopSettings(selectedTrack.uri, loop) })
                        }
                    }
                    Text(
                        "Crossfade: ${String.format(Locale.ROOT, "%.1f", loop.crossfadeMs / 1000f)} s",
                        color = Color.White
                    )
                    FlatSlider(
                        value = loop.crossfadeMs.coerceIn(0L, 10_000L).toFloat(),
                        onValueChange = {
                            loop = loop.copy(crossfadeMs = it.toLong().coerceIn(0L, 10_000L))
                            prefs.setLoopSettings(selectedTrack.uri, loop)
                            AmbientMusicController.updateCrossfade(loop.crossfadeMs)
                        },
                        valueRange = 0f..10_000f,
                    )
                    Text("Preview context: ${loop.previewContextSeconds} s", color = Color.White)
                    FlatSlider(
                        value = loop.previewContextSeconds.coerceIn(0, 10).toFloat(),
                        onValueChange = {
                            loop = loop.copy(previewContextSeconds = it.roundToInt().coerceIn(0, 10))
                            prefs.setLoopSettings(selectedTrack.uri, loop)
                        },
                        valueRange = 0f..10f,
                    )
                    if (waveform.isNotEmpty()) {
                        Column(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF0E2238)).padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            CrossfadeWaveformPreview(
                                peaks = waveform,
                                trackDurationMs = duration,
                                loopStartMs = normalizedStart,
                                loopEndMs = normalizedEnd,
                                crossfadeMs = loop.crossfadeMs,
                                previewContextSeconds = loop.previewContextSeconds,
                                progress = AmbientMusicController.previewProgress,
                                modifier = Modifier.fillMaxWidth().height(112.dp)
                            )
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Outgoing loop tail", color = Color.White, style = MaterialTheme.typography.labelSmall)
                                Text("Incoming loop beginning", color = Color.White, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(onClick = {
                            if (AmbientMusicController.isCrossfadePreviewing) {
                                AmbientMusicController.stopPreview()
                            } else {
                                AmbientMusicController.stopPreview()
                                previewUri = null
                                AmbientMusicController.previewCrossfade(context, selectedTrack.uri, normalizedStart, normalizedEnd, loop.crossfadeMs, loop.previewContextSeconds, loop.pitch, loop.speed, loop.reverb)
                            }
                        }, enabled = normalizedEnd > normalizedStart) {
                            Text(if (AmbientMusicController.isCrossfadePreviewing) "Cancel" else "Preview crossfade")
                        }
                    }
                }
                if (selectedTrack != null) {
                    HorizontalDivider(color = Color(0xFF7090B2).copy(alpha = 0.28f), thickness = 1.dp)
                    Button(onClick = {
                        exportName = "mloop_${selectedTrack.title}"
                        exportDialog = true
                    }, modifier = Modifier.fillMaxWidth()) { Text("Save loop to device…") }
                }
                if (exportMessage != null) Text(exportMessage!!, color = if (exportMessage!!.startsWith("Export failed")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                if (exportDialog && selectedTrack != null) {
                    AlertDialog(
                        containerColor = Color(0xFF183653), titleContentColor = Color.White, textContentColor = Color(0xFFDCEBFF),
                        onDismissRequest = { if (!exportBusy) exportDialog = false },
                        title = { Text("Export loop") },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = exportName, onValueChange = { exportName = it }, singleLine = true, label = { Text("File name") }, modifier = Modifier.fillMaxWidth())
                                Text("Uses the loop-in and loop-out points set in the editor.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                                OutlinedTextField(
                                    value = exportRepeatCountText,
                                    onValueChange = { exportRepeatCountText = it.filter(Char::isDigit).take(2) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                                    label = { Text("Number of loops (1–50)") },
                                    supportingText = { Text("Enter a value from 1 to 50.") },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text("Fade in: ${String.format(Locale.ROOT, "%.1f", exportFadeIn)} s")
                                FlatSlider(value = exportFadeIn, onValueChange = { exportFadeIn = it }, valueRange = 0f..10f, modifier = Modifier.fillMaxWidth())
                                Text("Fade out: ${String.format(Locale.ROOT, "%.1f", exportFadeOut)} s")
                                FlatSlider(value = exportFadeOut, onValueChange = { exportFadeOut = it }, valueRange = 0f..10f, modifier = Modifier.fillMaxWidth())
                                if (exportBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
                            }
                        },
                        confirmButton = { TextButton(enabled = !exportBusy && exportName.isNotBlank() && (exportRepeatCountText.toIntOrNull() ?: 0) in 1..50, onClick = {
                            val safeName = exportName.trim().replace(Regex("[/\\:*?\"<>|]"), "_").ifBlank { "mloop_${selectedTrack.title}" }
                            exportDialog = false
                            exportLauncher.launch(if (safeName.endsWith(".wav", true)) safeName else "$safeName.wav")
                        }) { Text("Choose save location") } },
                        dismissButton = { TextButton(enabled = !exportBusy, onClick = { exportDialog = false }) { Text("Cancel") } }
                    )
                }
                }
            } else {
            MusicPanel {
            MusicSectionHeading("Audio interaction")
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                listOf(
                    MusicPreferences.FOCUS_MIX to "Mix with other apps",
                    MusicPreferences.FOCUS_EXCLUSIVE to "Pause for other audio"
                ).forEach { (key, label) ->
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            focusMode = key
                            prefs.setFocusMode(key)
                            AmbientMusicController.applyFocusMode(context, key)   // the music keeps playing
                        }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = focusMode == key, onClick = {
                            focusMode = key
                            prefs.setFocusMode(key)
                            AmbientMusicController.applyFocusMode(context, key)   // the music keeps playing
                        })
                        Column(Modifier.weight(1f)) {
                            Text(label, color = Color.White)
                            if (key == MusicPreferences.FOCUS_EXCLUSIVE) {
                                Text("Pauses for other apps using audio.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
            var keepAlive by remember { mutableStateOf(prefs.keepAlive()) }
            Row(
                Modifier.fillMaxWidth().clickable {
                    keepAlive = !keepAlive; prefs.setKeepAlive(keepAlive)
                    AmbientMusicController.applyBackgroundMode(context)   // the music keeps playing
                }.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                com.example.michi.ui.components.MichiSwitch(checked = keepAlive, onCheckedChange = {
                    keepAlive = it; prefs.setKeepAlive(it)
                    AmbientMusicController.applyBackgroundMode(context)
                })
                // Short: the title says what it does, one line says what it costs.
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Text("Keep playing forever", color = Color.White)
                    Text("Needed for the music to keep playing in the background. When off, it stops after a few minutes.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
            }

            }

            MusicPanel {
            MusicSectionHeading("Music source")
            // Four compact choices in a 2 x 2 grid instead of a tall list.
            val shortLabel = mapOf(
                MusicPlaybackMode.DAY_NIGHT to "Day / night", MusicPlaybackMode.DAY to "Day only",
                MusicPlaybackMode.NIGHT to "Night only", MusicPlaybackMode.CUSTOM to "My music"
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MusicPlaybackMode.entries.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { option ->
                            val on = mode == option
                            Box(
                                Modifier.weight(1f).height(40.dp)
                                    .background(if (on) Color(0xFF3D7BC4) else Color.White.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
                                    .clip(RoundedCornerShape(10.dp))
                                    .combinedClickable(
                                        onLongClick = when (option) {
                                            MusicPlaybackMode.DAY -> ({ periodPick = true })
                                            MusicPlaybackMode.NIGHT -> ({ periodPick = false })
                                            else -> null
                                        }
                                    ) {
                                        val changed = mode != option
                                        mode = option
                                        prefs.setMode(option)
                                        if (changed) AmbientMusicController.switchSource(context)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(shortLabel[option] ?: option.label, color = Color.White,
                                    fontWeight = if (on) androidx.compose.ui.text.font.FontWeight.SemiBold else null, maxLines = 1)
                            }
                        }
                    }
                }
                if (mode == MusicPlaybackMode.DAY_NIGHT) {
                    Text("Day 06:00–19:00, night 19:00–06:00", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
                if (mode != MusicPlaybackMode.CUSTOM) {
                    Text("Hold Day only or Night only to use your own music.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    listOf("Day music" to dayUri, "Night music" to nightUri).forEach { (label, uri) ->
                        if (uri != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                            val title = tracks.firstOrNull { it.uri == uri }?.title
                            if (title != null) androidx.compose.material3.Text(title, color = Color.White, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                        }
                    }
                }
            }

            }

            MusicPanel {
            MusicSectionHeading("Overall music volume")
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                FlatSlider(value = volume, onValueChange = { raw ->
                    val it = (raw * 100f).roundToInt() / 100f         // whole percents only
                    volume = it
                    prefs.setVolume(it)
                    AmbientMusicController.setOutputVolume(it)
                }, valueRange = 0f..MusicPreferences.MAX_OVERALL_VOLUME, modifier = Modifier.weight(1f))
                Text("${(volume * 100).roundToInt()}%", modifier = Modifier.width(64.dp).clickable { overallVolumeEdit = true }.padding(vertical = 8.dp), color = Color.White)
                ResetButton {
                    volume = MusicPreferences.DEFAULT_OVERALL_VOLUME
                    prefs.setVolume(volume)
                    AmbientMusicController.setOutputVolume(volume)
                }
            }
            if (overallVolumeEdit) {
                var text by remember { mutableStateOf((volume * 100f).roundToInt().toString()) }
                AlertDialog(
                    containerColor = Color(0xFF183653), titleContentColor = Color.White, textContentColor = Color(0xFFDCEBFF),
                    onDismissRequest = { overallVolumeEdit = false },
                    title = { Text("Overall volume (%)") },
                    text = {
                        Column {
                            OutlinedTextField(
                                value = text, onValueChange = { text = it.filter { c -> c.isDigit() }.take(3) },
                                singleLine = true, label = { Text("Exact value") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done)
                            )
                            Text("Allowed: 0 to ${(MusicPreferences.MAX_OVERALL_VOLUME * 100).roundToInt()}.", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            text.toIntOrNull()?.let { number ->
                                volume = (number / 100f).coerceIn(0f, MusicPreferences.MAX_OVERALL_VOLUME)
                                prefs.setVolume(volume)
                                AmbientMusicController.setOutputVolume(volume)
                            }
                            overallVolumeEdit = false
                        }) { Text("Set") }
                    },
                    dismissButton = { TextButton(onClick = { overallVolumeEdit = false }) { Text("Cancel") } }
                )
            }

            }

            periodPick?.let { day ->
                var query by remember(day) { mutableStateOf("") }
                val current = if (day) dayUri else nightUri
                fun choose(uri: android.net.Uri?) {
                    prefs.setPeriodUri(day, uri)
                    if (uri != null) prefs.recordRecentSelection(uri)
                    if (day) dayUri = uri else nightUri = uri
                    periodPick = null
                    AmbientMusicController.stopPreview()
                    AmbientMusicController.switchSource(context)
                }
                AlertDialog(
                    containerColor = Color(0xFF183653), titleContentColor = Color.White, textContentColor = Color(0xFFDCEBFF),
                    onDismissRequest = { periodPick = null },
                    title = { Text(if (day) "Day music" else "Night music") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth().clickable { choose(null) }, verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(selected = current == null, onClick = { choose(null) })
                                Text("Built-in sound", color = Color.White)
                            }
                            if (!permissionGranted) {
                                Text("Allow audio access to scan device audio files, sorted from newest to oldest.")
                                Button(onClick = {
                                    permissionLauncher.launch(if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
                                        else Manifest.permission.READ_EXTERNAL_STORAGE)
                                }) { Text("Allow audio access") }
                            } else {
                                OutlinedTextField(value = query, onValueChange = { query = it }, singleLine = true,
                                    label = { Text("Search music") }, modifier = Modifier.fillMaxWidth())
                                val found = tracks.filter { it.title.contains(query.trim(), ignoreCase = true) }
                                    .sortedByDescending { it.dateAddedSeconds }
                                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 300.dp)) {
                                    items(found, key = { it.uri.toString() }) { track ->
                                        Row(Modifier.fillMaxWidth().clickable { choose(track.uri) }, verticalAlignment = Alignment.CenterVertically) {
                                            RadioButton(selected = current == track.uri, onClick = { choose(track.uri) })
                                            androidx.compose.material3.Text(track.title, color = Color.White, maxLines = 1)
                                        }
                                    }
                                    if (found.isEmpty()) item { Text("No matching audio files.", modifier = Modifier.padding(12.dp)) }
                                }
                            }
                        }
                    },
                    confirmButton = { TextButton(onClick = { periodPick = null }) { Text("Cancel") } }
                )
            }

            if (mode == MusicPlaybackMode.CUSTOM) MusicPanel {
            run {
                MusicSectionHeading("Your audio files")
                if (!permissionGranted) {
                    Text("Allow audio access to scan device audio files, sorted from newest to oldest.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(onClick = {
                        val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
                            else Manifest.permission.READ_EXTERNAL_STORAGE
                        permissionLauncher.launch(permission)
                    }) { Text("Allow audio access") }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            when {
                                scanning -> "Scanning audio library… ${tracks.size} found"
                                scanError != null -> scanError!!
                                else -> "${tracks.size} audio files"
                            },
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                        TextButton(onClick = {
                            scanning = true
                            scope.launch {
                                runCatching { MusicLibraryRepository.refresh(context) }
                                    .onFailure { scanError = it.message }
                                scanning = false
                            }
                        }) { Text("Refresh") }
                    }
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Search music") },
                        placeholder = { Text("Search by title or filename") }
                    )
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        // Three equal chips so the row never overflows: tap again to flip direction.
                        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(selected = sortMode == "newest" || sortMode == "oldest", modifier = Modifier.weight(1f),
                                onClick = { sortMode = if (sortMode == "newest") "oldest" else "newest" },
                                label = { Text(if (sortMode == "oldest") "Oldest" else "Newest", maxLines = 1) })
                            FilterChip(selected = sortMode == "name_asc" || sortMode == "name_desc", modifier = Modifier.weight(1f),
                                onClick = { sortMode = if (sortMode == "name_asc") "name_desc" else "name_asc" },
                                label = { Text(if (sortMode == "name_desc") "Z–A" else "A–Z", maxLines = 1) })
                            FilterChip(selected = sortMode == "used", modifier = Modifier.weight(1f),
                                onClick = { sortMode = "used" },
                                label = { Text("Used", maxLines = 1) })
                        }
                        Spacer(Modifier.width(8.dp))
                        Text("${visibleTracks.size}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        // In "Used" order the picked track jumps to the top: follow it.
                        LaunchedEffect(selectedUri, recentSelections.firstOrNull(), sortMode) {
                            if (sortMode == "used") {
                                val index = visibleTracks.indexOfFirst { it.uri == selectedUri }
                                if (index >= 0) trackListState.animateScrollToItem(index)
                            }
                        }
                        LazyColumn(
                            state = trackListState,
                            modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp).padding(4.dp).nestedScroll(remember { object : NestedScrollConnection {
                                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset = Offset(0f, available.y)
                                override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity = available
                            } }),
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            items(visibleTracks, key = { it.uri.toString() }) { track ->
                                AudioTrackRow(
                                    track = track,
                                    selected = selectedUri == track.uri,
                                    onSelect = {
                                        if (AmbientMusicController.isPreviewing) AmbientMusicController.stopPreview()
                                        previewUri = null
                                        selectedUri = track.uri
                                        prefs.setSelectedUri(track.uri)
                                        prefs.recordRecentSelection(track.uri)
                                        recentSelections = prefs.recentSelections()
                                        mode = MusicPlaybackMode.CUSTOM
                                        prefs.setMode(mode)
                                        AmbientMusicController.switchSource(context)
                                    },
                                    onRemoveFromUsed = if (sortMode == "used") ({
                                        prefs.removeRecentSelection(track.uri)
                                        recentSelections = prefs.recentSelections()
                                    }) else null,
                                    previewing = previewUri == track.uri && AmbientMusicController.isPreviewing,
                                    onPreview = {
                                        if (previewUri == track.uri && AmbientMusicController.isPreviewing) {
                                            AmbientMusicController.stopPreview()
                                            previewUri = null
                                        } else {
                                            AmbientMusicController.stopPreview()
                                            previewUri = track.uri
                                            AmbientMusicController.previewTrack(context, track.uri)
                                        }
                                    }
                                )
                            }
                            if (visibleTracks.isEmpty()) item {
                                Text("No matching audio files.", modifier = Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                if (selectedTrack != null) {
                    HorizontalDivider(color = Color(0xFF7090B2).copy(alpha = 0.28f), thickness = 1.dp)
                    MusicSectionHeading("Selected track")
                    androidx.compose.material3.Text(selectedTrack.title, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Volume ${(loop.trackVolume * 100).toInt()}% · Pitch ${String.format(Locale.ROOT, "%.2f", loop.pitch)}× · Speed ${String.format(Locale.ROOT, "%.2f", loop.speed)}× · Loop ${formatTime(normalizedStart)}–${formatTime(normalizedEnd)}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall
                    )
                    Button(onClick = { editingTrack = true }, modifier = Modifier.fillMaxWidth()) { Text("Edit this track…") }
                }
                HorizontalDivider(color = Color(0xFF7090B2).copy(alpha = 0.28f), thickness = 1.dp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Enable daily schedule", color = Color.White)
                        Text("Assign tracks to time slots throughout the day.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                    com.example.michi.ui.components.MichiSwitch(checked = scheduleEnabled, onCheckedChange = {
                        scheduleEnabled = it
                        prefs.setScheduleEnabled(it)
                        AmbientMusicController.switchSource(context)
                    })
                }
                if (scheduleEnabled) {
                    DailyMusicScheduleEditor(
                        tracks = tracks,
                        recentSelectionUris = recentSelections,
                        prefs = prefs,
                        selectedUri = selectedUri
                    )
                }
            }

            }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DailyMusicScheduleEditor(
    tracks: List<DeviceAudioTrack>,
    recentSelectionUris: List<String>,
    prefs: MusicPreferences,
    selectedUri: android.net.Uri?
) {
    val scheduleTracks = remember(tracks, recentSelectionUris) {
        val byUri = tracks.associateBy { it.uri.toString() }
        recentSelectionUris.mapNotNull { byUri[it] }
    }
    val context = LocalContext.current
    var slots by remember { mutableStateOf(prefs.scheduleSlots()) }
    var error by remember { mutableStateOf<String?>(null) }
    val saveScheduleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { destination ->
        if (destination != null) {
            runCatching {
                val json = JSONObject().put("format", "michi_music_schedule").put("version", 1)
                    .put("slots", JSONArray().also { array ->
                        slots.forEach { slot ->
                            array.put(JSONObject().put("startMinute", slot.startMinute)
                                .put("endMinute", slot.endMinute).put("uri", slot.uri))
                        }
                    }).toString(2)
                context.contentResolver.openOutputStream(destination)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                    ?: error("Could not open the selected file for writing.")
            }.onSuccess { error = "Schedule exported to file." }
                .onFailure { error = "Could not save schedule: ${it.message ?: "unknown error"}" }
        }
    }
    val loadScheduleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { source ->
        if (source != null) {
            runCatching {
                val jsonText = context.contentResolver.openInputStream(source)?.bufferedReader()?.use { it.readText() }
                    ?: error("Could not open the selected schedule file.")
                val root = JSONObject(jsonText)
                require(root.optString("format") == "michi_music_schedule") { "This is not a Michi music schedule file." }
                require(root.optInt("version") == 1) { "Unsupported schedule file version." }
                val array = root.getJSONArray("slots")
                val imported = buildList {
                    for (i in 0 until array.length()) {
                        val item = array.getJSONObject(i)
                        add(MusicScheduleSlot(item.getInt("startMinute"), item.getInt("endMinute"), item.getString("uri")))
                    }
                }
                require(isValidMusicSchedule(imported, tracks)) {
                    "The schedule has gaps, invalid times, or tracks that are not available in this music library."
                }
                imported
            }.onSuccess { imported ->
                slots = imported.sortedBy { it.startMinute }
                prefs.setScheduleSlots(slots)
                error = "Schedule loaded."
            }.onFailure { error = "Could not load schedule: ${it.message ?: "unknown error"}" }
        }
    }
    fun persist(next: List<MusicScheduleSlot>) {
        slots = next.sortedBy { it.startMinute }
        val valid = slots.isNotEmpty() && slots.first().startMinute == 0 && slots.last().endMinute == 1440 &&
            slots.all { slot -> slot.uri.isNotBlank() && tracks.any { it.uri.toString() == slot.uri } && slot.endMinute > slot.startMinute } &&
            slots.zipWithNext().all { (a, b) -> a.endMinute == b.startMinute }
        if (valid) {
            prefs.setScheduleSlots(slots)
            AmbientMusicController.switchSource(context)
            error = null
        } else error = "Fill the full day from 00:00 to 24:00 with adjacent, non-overlapping slots."
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        MusicSectionHeading("Daily schedule")
        Text("Start playback with the music control; it follows these time slots until stopped. Each track uses its saved loop and crossfade settings.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (slots.isEmpty() && tracks.isNotEmpty()) {
            Button(onClick = {
                val uri = selectedUri?.toString() ?: tracks.first().uri.toString()
                persist(listOf(MusicScheduleSlot(0, 1440, uri)))
            }) { Text("Create full-day schedule") }
        }
        slots.forEachIndexed { index, slot ->
            var expanded by remember(slot.uri, index) { mutableStateOf(false) }
            var startText by remember(slot.startMinute) { mutableStateOf(minuteToClock(slot.startMinute)) }
            var endText by remember(slot.endMinute) { mutableStateOf(minuteToClock(slot.endMinute)) }
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1B3552))) {
                Column(Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = startText, onValueChange = { raw ->
                                startText = raw
                                val value = parseClock(raw) ?: return@OutlinedTextField
                                val next = slots.toMutableList()
                                next[index] = slot.copy(startMinute = value)
                                persist(next)
                            }, modifier = Modifier.weight(1f), singleLine = true, label = { Text("From") }
                        )
                        Text("–", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
                        OutlinedTextField(
                            value = endText, onValueChange = { raw ->
                                endText = raw
                                val value = parseClock(raw) ?: return@OutlinedTextField
                                val next = slots.toMutableList()
                                next[index] = slot.copy(endMinute = value)
                                persist(next)
                            }, modifier = Modifier.weight(1f), singleLine = true, label = { Text("To") }
                        )
                    }
                    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
                        OutlinedTextField(
                            value = scheduleTracks.firstOrNull { it.uri.toString() == slot.uri }?.title
                                ?: if (scheduleTracks.isEmpty()) "Select tracks in My music first" else "Select music",
                            onValueChange = {}, readOnly = true,
                            enabled = scheduleTracks.isNotEmpty(),
                            modifier = Modifier.menuAnchor().fillMaxWidth(),
                            label = { Text("Music · previously selected") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) }
                        )
                        ExposedDropdownMenu(expanded = expanded && scheduleTracks.isNotEmpty(), onDismissRequest = { expanded = false }) {
                            scheduleTracks.forEach { track ->
                                DropdownMenuItem(text = { androidx.compose.material3.Text(track.title, maxLines = 1) }, onClick = {
                                    val next = slots.toMutableList(); next[index] = slot.copy(uri = track.uri.toString()); persist(next); expanded = false
                                })
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                        TextButton(enabled = slot.endMinute - slot.startMinute >= 2, onClick = {
                            val midpoint = slot.startMinute + (slot.endMinute - slot.startMinute) / 2
                            val next = slots.toMutableList()
                            next[index] = slot.copy(endMinute = midpoint)
                            next.add(index + 1, MusicScheduleSlot(midpoint, slot.endMinute, slot.uri))
                            persist(next)
                        }) { Text("Split") }
                        TextButton(enabled = slots.size > 1, onClick = {
                            val next = slots.toMutableList()
                            if (index > 0) next[index - 1] = next[index - 1].copy(endMinute = slot.endMinute)
                            else next[1] = next[1].copy(startMinute = 0)
                            next.removeAt(index); persist(next)
                        }) { Text("Remove") }
                    }
                }
            }
        }
        if (error != null) Text(error!!, color = Color.White, style = MaterialTheme.typography.bodySmall)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    if (isValidMusicSchedule(slots, tracks)) {
                        prefs.setScheduleSlots(slots)
                        error = null
                        saveScheduleLauncher.launch("michi_music_schedule.json")
                    } else persist(slots)
                },
                enabled = isValidMusicSchedule(slots, tracks),
                modifier = Modifier.weight(1f)
            ) { Text("Save schedule") }
            OutlinedButton(
                onClick = { loadScheduleLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                modifier = Modifier.weight(1f)
            ) { Text("Load schedule") }
        }
    }
}

@Composable
private fun MusicPanel(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF12263D).copy(alpha = 0.94f))
            .border(1.dp, Color(0xFF547596).copy(alpha = 0.34f), RoundedCornerShape(20.dp))
            .padding(horizontal = 15.dp, vertical = 15.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content
    )
}

@Composable
private fun MusicSectionHeading(title: String) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold
        )
        Box(
            Modifier.fillMaxWidth().height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.75f),
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                            Color.Transparent
                        )
                    )
                )
        )
    }
}

private fun isValidMusicSchedule(slots: List<MusicScheduleSlot>, tracks: List<DeviceAudioTrack>): Boolean =
    slots.isNotEmpty() &&
        slots.first().startMinute == 0 &&
        slots.last().endMinute == 1440 &&
        slots.all { slot ->
            slot.startMinute in 0..1439 && slot.endMinute in 1..1440 &&
                slot.uri.isNotBlank() && tracks.any { it.uri.toString() == slot.uri } &&
                slot.endMinute > slot.startMinute
        } &&
        slots.sortedBy { it.startMinute }.zipWithNext().all { (a, b) -> a.endMinute == b.startMinute }

private fun minuteToClock(value: Int): String = if (value == 1440) "24:00" else "%02d:%02d".format(value / 60, value % 60)
private fun parseClock(value: String): Int? {
    val match = Regex("^(\\d{1,2}):(\\d{2})$").matchEntire(value.trim()) ?: return null
    val h = match.groupValues[1].toIntOrNull() ?: return null
    val m = match.groupValues[2].toIntOrNull() ?: return null
    if (m !in 0..59 || h !in 0..24 || (h == 24 && m != 0)) return null
    return h * 60 + m
}


@Composable
private fun FlatSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val colors = MaterialTheme.colorScheme
    val safeValue = value.coerceIn(valueRange.start, valueRange.endInclusive)
    val fraction = ((safeValue - valueRange.start) /
        (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)).coerceIn(0f, 1f)
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(36.dp)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(safeValue, valueRange, 0)
                setProgress { target ->
                    latestOnValueChange(target.coerceIn(valueRange.start, valueRange.endInclusive))
                    true
                }
            }
            .pointerInput(enabled, valueRange) {
                if (!enabled) return@pointerInput
                val inset = 9.dp.toPx()
                val usable = (size.width - inset * 2f).coerceAtLeast(1f)
                fun updateValue(x: Float) {
                    val f = ((x - inset) / usable).coerceIn(0f, 1f)
                    latestOnValueChange(valueRange.start + f * (valueRange.endInclusive - valueRange.start))
                }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    updateValue(down.position.x)
                    down.consume()
                    do {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        if (change.pressed) {
                            updateValue(change.position.x)
                            change.consume()
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
    ) {
        val inset = 9.dp.toPx()
        val trackY = size.height / 2f
        val trackEnd = size.width - inset
        val thumbX = inset + (trackEnd - inset) * fraction
        val thickness = 4.dp.toPx()
        drawLine(colors.outlineVariant, Offset(inset, trackY), Offset(trackEnd, trackY), thickness, cap = androidx.compose.ui.graphics.StrokeCap.Butt)
        drawLine(colors.primary, Offset(inset, trackY), Offset(thumbX, trackY), thickness, cap = androidx.compose.ui.graphics.StrokeCap.Butt)
        drawRoundRect(
            color = colors.primary,
            topLeft = Offset(thumbX - 3.dp.toPx(), trackY - 10.dp.toPx()),
            size = androidx.compose.ui.geometry.Size(6.dp.toPx(), 20.dp.toPx()),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.dp.toPx())
        )
    }
}

@Composable
private fun FlatRangeSlider(
    value: ClosedFloatingPointRange<Float>,
    onValueChange: (ClosedFloatingPointRange<Float>) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val latestValue by rememberUpdatedState(value)
    val colors = MaterialTheme.colorScheme
    val min = valueRange.start
    val max = valueRange.endInclusive
    val span = (max - min).coerceAtLeast(0.0001f)
    val startFraction = ((latestValue.start - min) / span).coerceIn(0f, 1f)
    val endFraction = ((latestValue.endInclusive - min) / span).coerceIn(0f, 1f)
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(36.dp)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(latestValue.start.coerceIn(min, max), valueRange, 0)
            }
            .pointerInput(enabled, valueRange) {
                if (!enabled) return@pointerInput
                var movingStart = true
                val inset = 9.dp.toPx()
                val usable = (size.width - inset * 2f).coerceAtLeast(1f)
                fun update(x: Float) {
                    val current = latestValue
                    val f = ((x - inset) / usable).coerceIn(0f, 1f)
                    val next = min + f * span
                    if (movingStart) latestOnValueChange(next.coerceAtMost(current.endInclusive)..current.endInclusive)
                    else latestOnValueChange(current.start..next.coerceAtLeast(current.start))
                }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val current = latestValue
                    val sx = inset + usable * ((current.start - min) / span).coerceIn(0f, 1f)
                    val ex = inset + usable * ((current.endInclusive - min) / span).coerceIn(0f, 1f)
                    movingStart = kotlin.math.abs(down.position.x - sx) <= kotlin.math.abs(down.position.x - ex)
                    update(down.position.x)
                    down.consume()
                    do {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        if (change.pressed) {
                            update(change.position.x)
                            change.consume()
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
    ) {
        val inset = 9.dp.toPx()
        val trackY = size.height / 2f
        val trackEnd = size.width - inset
        val startX = inset + (trackEnd - inset) * startFraction
        val endX = inset + (trackEnd - inset) * endFraction
        val thickness = 4.dp.toPx()
        drawLine(colors.outlineVariant, Offset(inset, trackY), Offset(trackEnd, trackY), thickness, cap = androidx.compose.ui.graphics.StrokeCap.Butt)
        drawLine(colors.primary, Offset(startX, trackY), Offset(endX, trackY), thickness, cap = androidx.compose.ui.graphics.StrokeCap.Butt)
        listOf(startX, endX).forEach { x ->
            drawRoundRect(
                color = colors.primary,
                topLeft = Offset(x - 3.dp.toPx(), trackY - 10.dp.toPx()),
                size = androidx.compose.ui.geometry.Size(6.dp.toPx(), 20.dp.toPx()),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.dp.toPx())
            )
        }
    }
}

@Composable
private fun NudgeButton(label: String, enabled: Boolean, onStep: () -> Unit) {
    val latestStep by rememberUpdatedState(onStep)

    TextButton(
        enabled = enabled,
        onClick = {},
        modifier = Modifier.pointerInput(enabled) {
            if (!enabled) return@pointerInput

            coroutineScope {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    latestStep()

                    val repeatJob = launch {
                        delay(50)
                        while (true) {
                            latestStep()
                            delay(50)
                        }
                    }

                    waitForUpOrCancellation()
                    repeatJob.cancel()
                }
            }
        },
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
    ) {
        Text(label)
    }
}

@Composable
private fun AudioTrackRow(
    track: DeviceAudioTrack,
    selected: Boolean,
    previewing: Boolean,
    onSelect: () -> Unit,
    onPreview: () -> Unit,
    onRemoveFromUsed: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent, RoundedCornerShape(10.dp))
            .clickable(onClick = onSelect)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            androidx.compose.material3.Text(track.title, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
            Text(formatTime(track.durationMs), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        TextButton(onClick = onPreview) { Text(if (previewing) "Cancel" else "Preview") }
        if (onRemoveFromUsed != null) TextButton(onClick = onRemoveFromUsed) { Text("✕") }
        RadioButton(selected = selected, onClick = onSelect)
    }
}

@Composable
private fun WaveformTimeline(
    peaks: List<Float>,
    durationMs: Long,
    viewStartMs: Float,
    viewEndMs: Float,
    loopStartMs: Long,
    loopEndMs: Long,
    previewFromMs: Long?,
    playheadMs: Long?,
    onView: (Float, Float) -> Unit,
    onTap: (Long) -> Unit,
    onDoubleTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val latestView by rememberUpdatedState(viewStartMs to viewEndMs)
    val latestOnView by rememberUpdatedState(onView)
    val latestOnTap by rememberUpdatedState(onTap)
    val latestOnDouble by rememberUpdatedState(onDoubleTap)
    Canvas(
        modifier.clip(RoundedCornerShape(10.dp)).background(Color(0xFF0E2238))
            .pointerInput(durationMs) {
                detectTapGestures(
                    onTap = { p ->
                        val (a, b) = latestView
                        latestOnTap((a + p.x / size.width * (b - a)).toLong())
                    },
                    onDoubleTap = { latestOnDouble() }
                )
            }
            // Pinch to zoom around the fingers; one finger drags the view once zoomed in. A full view leaves vertical scrolling alone.
            .pointerInput(durationMs) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var engaged = false
                    var travel = Offset.Zero
                    do {
                        val event = awaitPointerEvent()
                        val down = event.changes.count { it.pressed }
                        val (a, b) = latestView
                        val zoomed = b - a < durationMs - 1f
                        val pan = event.calculatePan()
                        val zoom = event.calculateZoom()
                        if (!engaged) {
                            travel += pan
                            engaged = down >= 2 || (zoomed && kotlin.math.abs(travel.x) > viewConfiguration.touchSlop && kotlin.math.abs(travel.x) > kotlin.math.abs(travel.y))
                        }
                        if (engaged && down >= 1) {
                            val span = b - a
                            val newSpan = (span / zoom).coerceIn(minOf(1500f, durationMs.toFloat()), durationMs.toFloat())
                            val cx = event.calculateCentroid().let { if (it.x.isNaN()) size.width / 2f else it.x }
                            val anchorMs = a + cx / size.width * span
                            val newStart = anchorMs - cx / size.width * newSpan - pan.x / size.width * newSpan
                            latestOnView(newStart, newStart + newSpan)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
    ) {
        if (peaks.isEmpty() || durationMs <= 0L) return@Canvas
        val span = (viewEndMs - viewStartMs).coerceAtLeast(1f)
        fun xOf(ms: Float) = (ms - viewStartMs) / span * size.width
        val centerY = size.height / 2f
        val selectedStart = xOf(loopStartMs.toFloat())
        val selectedEnd = xOf(loopEndMs.toFloat())
        val count = (size.width / 2f).toInt().coerceAtLeast(1)
        for (index in 0 until count) {
            val x = (index + 0.5f) * size.width / count
            val from = (viewStartMs + index.toFloat() / count * span) / durationMs * peaks.size
            val to = (viewStartMs + (index + 1f) / count * span) / durationMs * peaks.size
            val i0 = from.toInt().coerceIn(0, peaks.lastIndex)
            val i1 = kotlin.math.ceil(to).toInt().coerceIn(i0 + 1, peaks.size)
            var peak = 0f
            for (k in i0 until i1) if (peaks[k] > peak) peak = peaks[k]
            val halfHeight = peak.coerceIn(0.015f, 1f) * size.height * 0.46f
            val selected = x >= selectedStart && x <= selectedEnd
            val color = if (selected) Color(0xFF8ABEFF) else Color(0xFF66829F).copy(alpha = 0.68f)
            drawLine(color, Offset(x, centerY - halfHeight), Offset(x, centerY + halfHeight), strokeWidth = (size.width / count * 0.72f).coerceAtLeast(1f))
        }
        if (selectedStart in 0f..size.width) drawLine(Color(0xFFB9A4F4), Offset(selectedStart, 0f), Offset(selectedStart, size.height), strokeWidth = 2.dp.toPx())
        if (selectedEnd in 0f..size.width) drawLine(Color(0xFFB9A4F4), Offset(selectedEnd, 0f), Offset(selectedEnd, size.height), strokeWidth = 2.dp.toPx())
        previewFromMs?.let { ms ->
            val x = xOf(ms.toFloat())
            if (x in 0f..size.width) {
                drawLine(Color(0xFFFFC857), Offset(x, 0f), Offset(x, size.height), strokeWidth = 2.dp.toPx())
                val tri = androidx.compose.ui.graphics.Path().apply { moveTo(x, 0f); lineTo(x + 9.dp.toPx(), 0f); lineTo(x, 9.dp.toPx()); close() }
                drawPath(tri, Color(0xFFFFC857))
            }
        }
        playheadMs?.let { ms ->
            val x = xOf(ms.toFloat())
            if (x in 0f..size.width) drawLine(Color.White, Offset(x, 0f), Offset(x, size.height), strokeWidth = 2.dp.toPx())
        }
    }
}

@Composable
private fun CrossfadeWaveformPreview(
    peaks: List<Float>,
    trackDurationMs: Long,
    loopStartMs: Long,
    loopEndMs: Long,
    crossfadeMs: Long,
    previewContextSeconds: Int,
    progress: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier.clip(RoundedCornerShape(10.dp)).background(Color(0xFF0E2238))) {
        if (peaks.isEmpty() || trackDurationMs <= 0L) return@Canvas
        val fade = crossfadeMs.coerceAtLeast(0L).coerceAtMost((loopEndMs - loopStartMs) / 2L)
        val fadeStart = loopEndMs - fade
        val contextMs = previewContextSeconds.coerceIn(0, 30) * 1_000L
        val outgoingStart = (fadeStart - contextMs).coerceAtLeast(loopStartMs)
        val preRoll = fadeStart - outgoingStart
        val total = (preRoll + fade + contextMs).coerceAtLeast(1L)
        val centerY = size.height / 2f
        val count = (size.width / 2f).toInt().coerceAtLeast(1)
        for (index in 0 until count) {
            val x = (index + 0.5f) * size.width / count
            val elapsed = (index.toFloat() / (count - 1).coerceAtLeast(1) * total).toLong()
            val outgoingTime = outgoingStart + elapsed
            if (outgoingTime <= loopEndMs) {
                val source = ((outgoingTime.toDouble() / trackDurationMs) * peaks.size).toInt().coerceIn(0, peaks.lastIndex)
                val amplitude = peaks[source].coerceIn(0.015f, 1f) * size.height * 0.43f
                drawLine(Color(0xFF8ABEFF).copy(alpha = 0.78f), Offset(x, centerY - amplitude), Offset(x, centerY + amplitude), strokeWidth = (size.width / count * 0.72f).coerceAtLeast(1f))
            }
            if (elapsed >= preRoll) {
                val incomingTime = loopStartMs + (elapsed - preRoll)
                if (incomingTime <= loopStartMs + fade + contextMs) {
                    val source = ((incomingTime.toDouble() / trackDurationMs) * peaks.size).toInt().coerceIn(0, peaks.lastIndex)
                    val amplitude = peaks[source].coerceIn(0.015f, 1f) * size.height * 0.43f
                    drawLine(Color(0xFFB9A4F4).copy(alpha = 0.72f), Offset(x, centerY - amplitude), Offset(x, centerY + amplitude), strokeWidth = (size.width / count * 0.72f).coerceAtLeast(1f))
                }
            }
        }
        if (AmbientMusicController.isCrossfadePreviewing) {
            val playheadX = size.width * progress.coerceIn(0f, 1f)
            drawLine(Color.White, Offset(playheadX, 0f), Offset(playheadX, size.height), strokeWidth = 2.dp.toPx())
        }
    }
}

private fun formatTime(ms: Long): String {
    val seconds = (ms.coerceAtLeast(0L) / 1000L)
    return "%d:%02d".format(seconds / 60L, seconds % 60L)
}


/** A small reset-to-default icon placed after a slider's value. */
@Composable
private fun ResetButton(onClick: () -> Unit) {
    androidx.compose.material3.IconButton(onClick = onClick, modifier = Modifier.size(36.dp)) {
        androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Default.Refresh, contentDescription = com.example.michi.translate.UiText.of("Reset"), tint = Color(0xFFB9D3F0))
    }
}
