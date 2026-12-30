// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.screens.settings

import android.util.Base64
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MailOutline
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.QuestionMark
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Surface
import androidx.compose.ui.platform.LocalConfiguration
import com.example.michi.music.MusicPreferences
import android.content.Context
import android.net.Uri
import android.speech.tts.TextToSpeech
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Save
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.outlined.Info
import com.example.michi.translate.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import com.example.michi.translate.Text
import com.example.michi.translate.TextButton
import androidx.compose.material3.Slider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.layout.heightIn
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.graphics.Bitmap
import com.example.michi.data.repository.configureMichiTts
import com.example.michi.data.repository.PREF_VOICE_NAME
import com.example.michi.data.repository.japaneseVoiceOptions
import com.example.michi.data.repository.safeSpeakMichiTts
import com.example.michi.data.repository.ProfileRepository
import com.example.michi.data.repository.WordRepository
import com.example.michi.ui.components.AppTopBar
import com.example.michi.ui.components.ProfileImageCropDialog
import com.example.michi.ui.theme.AppColors
import com.example.michi.ui.screens.read.readerBackground
import org.json.JSONObject
import java.io.File

private const val TTS_PREFS = "michi_tts"
private const val TTS_STYLE_KEY = "style"
private val DangerRed = androidx.compose.ui.graphics.Color(0xFFD32F2F)


internal data class BookmarkDesign(val name: String, val bitmap: android.graphics.Bitmap)

private fun loadBookmarkDesigns(context: Context): List<BookmarkDesign> {
    fun sortDesigns(items: List<BookmarkDesign>) = items.sortedWith(
        compareBy<BookmarkDesign>(
            { Regex("""\d+$""").find(it.name.substringBeforeLast('.'))?.value?.toIntOrNull() ?: Int.MAX_VALUE },
            { it.name.lowercase() }
        )
    )

    val assetFiles = runCatching { context.assets.list("bookmarks").orEmpty().toList() }
        .getOrDefault(emptyList())
        .filter { it.contains("bookmark", ignoreCase = true) && it.endsWith(".png", ignoreCase = true) }
    val assetDesigns = assetFiles.mapNotNull { filename ->
        runCatching {
            val bitmap = context.assets.open("bookmarks/$filename").use { android.graphics.BitmapFactory.decodeStream(it) }
            bitmap?.let { BookmarkDesign(filename, it) }
        }.getOrNull()
    }
    if (assetDesigns.isNotEmpty()) return sortDesigns(assetDesigns)

    // Also support PNGs placed directly in assets/ for older project layouts.
    val rootFiles = runCatching { context.assets.list("").orEmpty().toList() }.getOrDefault(emptyList())
        .filter { it.contains("bookmark", ignoreCase = true) && it.endsWith(".png", ignoreCase = true) }
    val rootDesigns = rootFiles.mapNotNull { filename ->
        runCatching {
            val bitmap = context.assets.open(filename).use { android.graphics.BitmapFactory.decodeStream(it) }
            bitmap?.let { BookmarkDesign(filename, it) }
        }.getOrNull()
    }
    if (rootDesigns.isNotEmpty()) return sortDesigns(rootDesigns)

    // Fallback for projects that still keep bookmark PNGs in drawable-nodpi.
    val drawableFields = com.example.michi.R.drawable::class.java.fields
        .filter { java.lang.reflect.Modifier.isStatic(it.modifiers) && it.name.contains("bookmark", ignoreCase = true) }
    return sortDesigns(drawableFields.mapNotNull { field ->
        runCatching {
            val bitmap = android.graphics.BitmapFactory.decodeResource(context.resources, field.getInt(null))
            bitmap?.let { BookmarkDesign(field.name, it) }
        }.getOrNull()
    })
}

private data class TtsOption(val key: String, val title: String)
private val ttsOptions = listOf(
    TtsOption("default", "Default"),
    TtsOption("cute", "Cute"),
    TtsOption("old", "Old"),
    TtsOption("lofi", "Lo-fi"),
    TtsOption("french", "French")
)

@Composable
fun SettingsScreen(
    ttsPage: Boolean = false,            // the text-to-speech settings have a page of their own
    onTtsClick: () -> Unit = {},
    profileRepository: ProfileRepository,
    wordRepository: WordRepository,
    onHomeClick: () -> Unit,
    onSearchClick: () -> Unit,
    onCustomizeClick: () -> Unit = {},
    onFaqClick: () -> Unit = {},
    onFeedbackClick: () -> Unit = {},
    onStatsClick: () -> Unit = {},
    onTutorialsClick: () -> Unit = {},
    onUpdatesClick: () -> Unit = {}
) {
    val context = LocalContext.current
    val profile by profileRepository.profile.collectAsState()
    val ttsPrefs = remember { context.getSharedPreferences(TTS_PREFS, Context.MODE_PRIVATE) }
    val reviewPrefs = remember { context.getSharedPreferences("michi_review_settings", Context.MODE_PRIVATE) }
    val reviewClockPrefs = remember(context) { context.getSharedPreferences("michi_review_clock", Context.MODE_PRIVATE) }
    var reviewLimitText by remember { mutableStateOf(reviewPrefs.getInt("review_limit", 50).toString()) }
    var pendingReviewLimit by remember { mutableStateOf<Int?>(null) }
    fun commitReviewLimit() {
        val current = reviewPrefs.getInt("review_limit", 50).coerceAtLeast(1)
        val requested = reviewLimitText.toIntOrNull()?.coerceAtLeast(1)
        if (requested == null) {
            reviewLimitText = current.toString()
            return
        }
        reviewLimitText = requested.toString()
        if (requested != current) pendingReviewLimit = requested
    }
    fun confirmReviewLimit() {
        val requested = pendingReviewLimit ?: return
        reviewPrefs.edit().putInt("review_limit", requested).apply()
        com.example.michi.ui.tutorial.ReviewLimitTip.changed(context)
        pendingReviewLimit = null
        reviewLimitText = requested.toString()
        wordRepository.refreshReviewClock()
    }
    fun cancelReviewLimitChange() {
        pendingReviewLimit = null
        reviewLimitText = reviewPrefs.getInt("review_limit", 50).coerceAtLeast(1).toString()
    }
    var highlightExampleTargetForm by remember { mutableStateOf(reviewPrefs.getBoolean("highlight_example_target_form", true)) }
    var speakAnswer by remember { mutableStateOf(reviewPrefs.getBoolean("speak_answer", true)) }
    var liveKana by remember { mutableStateOf(reviewPrefs.getBoolean("live_kana_input", true)) }
    var singleReading by remember { mutableStateOf(reviewPrefs.getBoolean("show_single_reading", false)) }
    var highlightJlptOnly by remember { mutableStateOf(reviewPrefs.getBoolean("highlight_jlpt_only", false)) }
    var reviewRelease by remember { mutableStateOf(wordRepository.getReviewRelease()) }
    var reviewFuzz by remember { mutableStateOf(wordRepository.getReviewFuzzPercent()) }
    var showReviewExamples by remember {
        mutableStateOf(reviewPrefs.getBoolean("show_examples_review", reviewPrefs.getBoolean("show_examples", true)))
    }
    var showCramExamples by remember {
        mutableStateOf(reviewPrefs.getBoolean("show_examples_cram", reviewPrefs.getBoolean("show_examples", true)))
    }
    val storySettingsPrefs = remember { context.getSharedPreferences("michi_story_settings", Context.MODE_PRIVATE) }
    var autoReadStoryEntries by remember { mutableStateOf(storySettingsPrefs.getBoolean("auto_read_entries", false)) }
    var useContextGlosses by remember { mutableStateOf(storySettingsPrefs.getBoolean("use_context_glosses", true)) }
    var bookAnimation by remember { mutableStateOf(storySettingsPrefs.getBoolean("book_animation", true)) }
    var readingCursor by remember { mutableStateOf(storySettingsPrefs.getBoolean("reading_cursor", false)) }
    var readerTheme by remember { mutableStateOf(com.example.michi.ui.screens.read.ReaderTheme.of(storySettingsPrefs.getString(com.example.michi.ui.screens.read.ReaderTheme.PREF, null))) }
    val bookmarkDesigns = remember(context) { SettingsFocus.bookmarkDesigns(context) }
    var selectedBookmarkStyle by remember { mutableStateOf(storySettingsPrefs.getInt("bookmark_style", 1).coerceIn(1, bookmarkDesigns.size.coerceAtLeast(1))) }
    var selectedTts by remember { mutableStateOf(ttsPrefs.getString(TTS_STYLE_KEY, "default") ?: "default") }
    var selectedVoice by remember { mutableStateOf(ttsPrefs.getString(PREF_VOICE_NAME, "") ?: "") }
    var speechSpeed by remember { mutableStateOf(ttsPrefs.getFloat("speech_speed", 1.0f).coerceIn(0.25f, 2.0f)) }
    var repeatDelayMs by remember { mutableStateOf(ttsPrefs.getInt("repeat_delay_ms", 0).coerceAtLeast(0)) }
    var repeatDelaySecondsText by remember {
        mutableStateOf(String.format(java.util.Locale.ROOT, "%.2f", repeatDelayMs / 1000.0).trimEnd('0').trimEnd('.'))
    }
    LaunchedEffect(Unit) { ttsPrefs.edit().remove("gender").apply() }
    var pendingBackup by remember { mutableStateOf<JSONObject?>(null) }
    var showImportConfirm by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var showClearFinalConfirm by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val backupScope = rememberCoroutineScope()
    var demoTts by remember { mutableStateOf<TextToSpeech?>(null) }
    // Saving, loading and clearing progress need the dictionary database: those buttons wait for it (the rest of Settings does not).
    val dictionaryReady by wordRepository.ready.collectAsState()
    var usageTimeMs by remember { mutableStateOf(0L) }
    var showProfileSavedPopup by remember { mutableStateOf(false) }
    var showDeleteProfileImageConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(showProfileSavedPopup) {
        if (showProfileSavedPopup) {
            delay(1_000L)
            showProfileSavedPopup = false
        }
    }

    LaunchedEffect(context) {
        // From the statistics (the time counted hour by hour), not from the older separate counter.
        while (true) {
            usageTimeMs = com.example.michi.data.repository.Stats.totalMillis()
            delay(1_000L)
        }
    }

    // The speech engine is started a moment after the page is shown, so opening Settings is not held up by it.
    val engineHolder = remember { arrayOfNulls<TextToSpeech>(1) }
    LaunchedEffect(context) {
        delay(400L)
        engineHolder[0] = TextToSpeech(context) { status ->
            val engine = engineHolder[0]
            if (status == TextToSpeech.SUCCESS && engine != null) {
                demoTts = engine
            }
        }
    }
    DisposableEffect(context) {
        onDispose {
            com.example.michi.data.repository.stopMichiTts(engineHolder[0])
            engineHolder[0]?.shutdown()
            demoTts = null
        }
    }

    var pendingProfileImage by remember { mutableStateOf<Bitmap?>(null) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let {
            pendingProfileImage = decodeProfileImage(context, it)
        }
    }
    // Saves a copy of the current profile picture to a place the user chooses.
    val saveProfileImage = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/jpeg")) { destination ->
        if (destination != null) {
            runCatching {
                val source = profile.profileImageUri?.let { java.io.File(android.net.Uri.parse(it).path.orEmpty()) }
                    ?: error("No profile picture")
                context.contentResolver.openOutputStream(destination)?.use { out -> source.inputStream().use { it.copyTo(out) } }
            }.onSuccess { android.widget.Toast.makeText(context, com.example.michi.translate.UiText.of("Profile picture saved"), android.widget.Toast.LENGTH_SHORT).show() }
                .onFailure { android.widget.Toast.makeText(context, com.example.michi.translate.UiText.of("Could not save the picture"), android.widget.Toast.LENGTH_SHORT).show() }
        }
    }
    // A limit typed but not confirmed: leaving asks about it instead of forgetting it.
    fun leaving(go: () -> Unit) {
        val typed = reviewLimitText.toIntOrNull()?.coerceAtLeast(1)
        if (typed != null && typed != reviewPrefs.getInt("review_limit", 50).coerceAtLeast(1)) commitReviewLimit() else go()
    }
    BackHandler(enabled = pendingReviewLimit == null && reviewLimitText.toIntOrNull()?.coerceAtLeast(1).let { it != null && it != reviewPrefs.getInt("review_limit", 50).coerceAtLeast(1) }) { commitReviewLimit() }
    val saveBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        // The backup is made here, once the place is chosen: a text kept from before the file window opened was lost
        // when Android recreated the screen meanwhile, and an empty file was saved.
        if (uri != null) backupScope.launch {
            runCatching {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    wordRepository.ready.first { it }
                    val text = com.example.michi.data.repository.AppBackup.export(context, wordRepository, profileRepository).toString(2)
                    // "wt": an older, longer file is emptied first.
                    context.contentResolver.openOutputStream(uri, "wt")?.bufferedWriter(Charsets.UTF_8)?.use { it.write(text) }
                        ?: error("Could not open the selected file for writing")
                }
            }.onSuccess { message = "Backup saved" }.onFailure { message = "Could not save backup: ${it.message}" }
        }
    }
    val loadBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) backupScope.launch {
            runCatching { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    ?: error("Could not read the selected file")
                JSONObject(text).also { require(it.optInt("formatVersion", 0) in 1..2) { "Unsupported backup format" } }
            } }.onSuccess { pendingBackup = it; showImportConfirm = true }
                .onFailure { message = "Could not load backup: ${it.message}" }
        }
    }

    pendingProfileImage?.let { bitmap ->
        ProfileImageCropDialog(
            bitmap = bitmap,
            onDismiss = { pendingProfileImage = null },
            onConfirm = { croppedBitmap ->
                val bytes = java.io.ByteArrayOutputStream().use { output ->
                    croppedBitmap.compress(Bitmap.CompressFormat.JPEG, 92, output)
                    output.toByteArray()
                }
                profileRepository.chooseOwnPicture(bytes)
                pendingProfileImage = null
                showProfileSavedPopup = true
            }
        )
    }

    // Opened from a menu (reviews, stories...): the page scrolls to the part of the settings that menu is about.
    val sectionTops = remember { HashMap<String, Int>() }
    // The first section is at the top already: nothing to scroll to.
    val focusSection = remember { SettingsFocus.target.also { SettingsFocus.target = null }?.takeIf { it != "Appearance and language" } }
    // Opened at a section: the page starts at the place that section had last time, so it shows at once. Only the very
    // first time (place unknown) does it stay invisible until it has been laid out and scrolled there.
    val knownTop = remember { focusSection?.let { SettingsFocus.savedTop(context, it) } }
    val settingsScroll = rememberScrollState(knownTop ?: 0)
    var pendingKoi by remember { mutableStateOf<Int?>(null) }   // a koi picked while the user's own picture is set: confirm first
    var revealed by remember { mutableStateOf(focusSection == null || knownTop != null) }
    Column(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
        // The gear leads to the top of the main settings, from a page of theirs as from further down.
        val mainSettings = com.example.michi.navigation.LocalTopBarActions.current?.settings
        AppTopBar(onHomeClick = { leaving(onHomeClick) }, onSettingsClick = {
            if (ttsPage) mainSettings?.invoke() else backupScope.launch { settingsScroll.scrollTo(0) }
        }, onSearchClick = { leaving(onSearchClick) })
        Column(
            modifier = Modifier.fillMaxSize().weight(1f).alpha(if (revealed) 1f else 0f).verticalScroll(settingsScroll).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(if (ttsPage) "Text-to-speech" else "Settings", color = AppColors.TextPrimary, style = androidx.compose.material3.MaterialTheme.typography.headlineSmall, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
            if (!ttsPage) {
            SettingsSection("Appearance and language") {
                Text("Mode, background, theme and button colours, with a live preview of the main menu.", color = AppColors.TextSecondary, fontSize = 13.sp)
                LanguageSettings(onCustomizeClick)
            }
            SettingsSection("Profile") {
            OutlinedTextField(
                value = profile.username,
                onValueChange = profileRepository::updateUsername,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Username") },
                singleLine = true
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = {
                        imagePicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier.weight(1f),
                    colors = softButtonColors(),
                    border = softButtonBorder()
                ) {
                    Text("Choose profile picture")
                }

                IconButton(
                    onClick = { saveProfileImage.launch("michiru_profile.jpg") },
                    enabled = profile.profileImageUri != null,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Download,
                        contentDescription = com.example.michi.translate.UiText.of("Download profile picture"),
                        tint = AppColors.TextSecondary
                    )
                }

                IconButton(
                    onClick = { showDeleteProfileImageConfirm = true },
                    enabled = profile.profileImageUri != null,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = com.example.michi.translate.UiText.of("Delete profile picture"),
                        tint = AppColors.TextSecondary
                    )
                }
            }
            Text("Or pick one of the koi", color = AppColors.TextSecondary, fontSize = 13.sp)
            pendingKoi?.let { koi ->
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { pendingKoi = null },
                    title = { Text("Replace your picture?") },
                    text = { Text("Your current profile picture will be discarded. To use it again later, you would have to pick it from your files again.") },
                    confirmButton = {
                        TextButton(onClick = { profileRepository.setKoiImage(koi); pendingKoi = null; showProfileSavedPopup = true }) { Text("Replace") }
                    },
                    dismissButton = { TextButton(onClick = { pendingKoi = null }) { Text("Keep mine") } }
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                ProfileRepository.SUGGESTED_PICTURES.forEachIndexed { i, res ->
                    androidx.compose.foundation.Image(
                        painter = androidx.compose.ui.res.painterResource(res),
                        contentDescription = when (i) {
                            0 -> com.example.michi.translate.UiText.of("Orange, like the orange koi of the icon")
                            1 -> com.example.michi.translate.UiText.of("Cream, like the cream koi of the icon")
                            else -> com.example.michi.translate.UiText.of("Two koi drawn in ink")
                        },
                        modifier = Modifier.size(72.dp).clip(CircleShape)
                            .clickable {
                                // The user's own picture would be lost (not among the previous ones): ask first.
                                if (profileRepository.wouldLosePicture()) pendingKoi = i
                                else { profileRepository.setKoiImage(i); showProfileSavedPopup = true }
                            }
                    )
                }
            }
            var showPreviousPictures by remember { mutableStateOf(false) }
            if (showPreviousPictures) PreviousPicturesDialog(profileRepository) { showPreviousPictures = false }
            TwoButtons("Previous pictures", { showPreviousPictures = true }, "Statistics", onStatsClick)

            }
            }
            LaunchedEffect(Unit) {
                repeat(2) { androidx.compose.runtime.withFrameNanos { } }
                // Corrects the place if the page changed since last time (it is usually exact already).
                if (focusSection != null) sectionTops[focusSection]?.let { if (settingsScroll.value != it) settingsScroll.scrollTo(it) }
                revealed = true
                // Remember where the sections are for the next visits.
                if (!ttsPage) sectionTops.forEach { (section, top) -> SettingsFocus.saveTop(context, section, top) }
            }
            if (ttsPage) {
            SettingsSection("Text-to-speech") {
            val demoSentence = "こんにちは。今日はいい天気ですね。"
            fun preview() {
                demoTts?.let { engine ->
                    runCatching { configureMichiTts(context, engine) }
                    safeSpeakMichiTts(engine, demoSentence, "michi-voice-demo", context)
                }
            }
            // Voice 1 is the first female voice (also used while none is chosen); female voices come before male ones.
            // Asking the speech engine for its voices is slow: do it once, off the main thread.
            // The voices are shown at once from the copy saved last time (same layout, nothing moves); the engine is asked
            // in the background and the copy is refreshed only if something changed.
            val cachedVoices = remember { readVoiceCache(ttsPrefs) }
            val voiceInfo by androidx.compose.runtime.produceState<VoiceInfo?>(cachedVoices, demoTts) {
                val engine = demoTts ?: return@produceState
                val fresh = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    val extra = japaneseVoiceOptions(engine)
                    val names = extra.map { it.name }
                    VoiceInfo(
                        extra,
                        names.associateWith { com.example.michi.data.repository.describeMichiVoice(engine, it) },
                        com.example.michi.data.repository.dialogueVoiceSet(engine)
                    )
                }
                if (fresh.toJson() != value?.toJson()) { value = fresh; writeVoiceCache(ttsPrefs, fresh) }
            }
            val extraVoices = voiceInfo?.extra ?: emptyList()
            val selectedIndex = when {
                selectedTts == "french" -> -1
                else -> extraVoices.indexOfFirst { it.name == selectedVoice }.coerceAtLeast(0)
            }
            fun chooseVoice(name: String) {
                selectedVoice = name
                if (selectedTts == "french") selectedTts = "default"
                ttsPrefs.edit().putString(PREF_VOICE_NAME, name).putString(TTS_STYLE_KEY, selectedTts).apply()
                preview()
            }
            SettingLabel("Voice", "Tap a voice to hear it.")
            if (demoTts == null && cachedVoices == null) {
                Text("Loading voices…", color = AppColors.TextSecondary, fontSize = 13.sp)
            }
            val cells = extraVoices.mapIndexed { i, v -> "Voice ${i + 1}" to v.name }
            // A small description under each voice: Female 1, Male 2, Neutral 1…
            val descriptions = voiceInfo?.descriptions ?: emptyMap()
            cells.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEachIndexed { j, (label, name) ->
                        val index = cells.indexOf(label to name)
                        VoiceTile(label, subtitle = descriptions[name]?.takeIf { it.isNotBlank() }, selected = selectedIndex == index, modifier = Modifier.weight(1f)) { chooseVoice(name) }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            VoiceTile(
                "French",
                subtitle = "Japanese read by a French voice",
                selected = selectedTts == "french",
                modifier = Modifier.fillMaxWidth()
            ) {
                selectedTts = "french"
                ttsPrefs.edit().putString(TTS_STYLE_KEY, "french").apply()
                preview()
            }

            Spacer(Modifier.height(4.dp))
            SettingLabel("Effect")
            val effects = listOf("default" to "None", "cute" to "Cute", "old" to "Old", "lofi" to "Lo-fi")
            com.example.michi.ui.components.SegmentedTabs(
                options = effects.map { it.second },
                selectedIndex = effects.indexOfFirst { it.first == selectedTts },
                onSelect = { index ->
                    selectedTts = effects[index].first
                    ttsPrefs.edit().putString(TTS_STYLE_KEY, selectedTts).apply()
                    preview()
                }
            )
            Text(
                when (selectedTts) {
                    "cute" -> "Higher pitch, a little faster."
                    "old" -> "Lower pitch, slower."
                    "lofi" -> "Crunchy low-resolution audio."
                    "french" -> "Choosing an effect switches back to the Japanese voice."
                    else -> "The voice as it is."
                },
                color = AppColors.TextSecondary,
                fontSize = 13.sp
            )

            Spacer(Modifier.height(4.dp))
            SettingLabel("Voice speed")
            Text("${"%.2f".format(java.util.Locale.ROOT, speechSpeed)}×", color = AppColors.TextPrimary)
            Slider(
                value = speechSpeed,
                onValueChange = { value ->
                    val stepIndex = kotlin.math.round((value - 0.25f) / 0.05f)
                    speechSpeed = (0.25f + stepIndex * 0.05f).coerceIn(0.25f, 2.0f)
                    ttsPrefs.edit().putFloat("speech_speed", speechSpeed).apply()
                },
                valueRange = 0.25f..2.0f,
                steps = 34,
                onValueChangeFinished = {
                    demoTts?.let { engine ->
                        configureMichiTts(context, engine)
                        safeSpeakMichiTts(engine, "こんにちは。今日はいい天気ですね。", "michi-voice-speed-demo", context)
                    }
                }
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Slower", color = AppColors.TextSecondary)
                Text("Faster", color = AppColors.TextSecondary)
            }

            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Box(Modifier.weight(1f).padding(end = 12.dp)) {
                    SettingLabel("Repeat delay", "Pause between repeats when a sentence loops.")
                }
                OutlinedTextField(
                    value = repeatDelaySecondsText,
                    onValueChange = { raw ->
                        val filtered = buildString {
                            var decimalSeen = false
                            raw.forEach { character ->
                                when {
                                    character.isDigit() -> append(character)
                                    // The decimal key of many keyboards is a comma.
                                    (character == '.' || character == ',') && !decimalSeen -> {
                                        append('.')
                                        decimalSeen = true
                                    }
                                }
                            }
                        }.take(10)
                        repeatDelaySecondsText = filtered
                        filtered.toDoubleOrNull()?.let { seconds ->
                            repeatDelayMs = (seconds * 1000.0).toInt()   // as long as wanted (a number too big becomes the largest there is)
                            ttsPrefs.edit().putInt("repeat_delay_ms", repeatDelayMs).apply()
                        }
                    },
                    modifier = Modifier.width(120.dp),
                    label = { Text("Seconds") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
            }

            var expressive by remember { mutableStateOf(ttsPrefs.getBoolean("expressive", true)) }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text("Expressive intonation", color = AppColors.TextPrimary)
                    Text("Questions, exclamations and the mood of a story's dialogue can be heard in the voice.",
                        color = AppColors.TextSecondary, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                }
                com.example.michi.ui.components.MichiSwitch(checked = expressive, onCheckedChange = {
                    expressive = it; ttsPrefs.edit().putBoolean("expressive", it).apply()
                    // A question and an excited exclamation, so the difference between on and off can be heard.
                    demoTts?.let { engine ->
                        safeSpeakMichiTts(engine, "本当ですか？すごいですね！", "michi-expressive-demo", context,
                            com.example.michi.data.repository.SpeechColor(null, "excited"))
                    }
                })
            }
            var dialogueVoices by remember { mutableStateOf(ttsPrefs.getBoolean("dialogue_voices", false)) }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text("Different voices for dialogue", color = AppColors.TextPrimary)
                    Text("Quoted lines in stories sound male, female or neutral, from the story's speaker data.",
                        color = AppColors.TextSecondary, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                }
                com.example.michi.ui.components.MichiSwitch(checked = dialogueVoices, onCheckedChange = {
                    dialogueVoices = it; ttsPrefs.edit().putBoolean("dialogue_voices", it).apply()
                })
            }
            if (dialogueVoices) {
                val dialogueSet = voiceInfo?.dialogue ?: com.example.michi.data.repository.DialogueVoiceSet(emptyList(), emptyList())
                val sample = "こんにちは。今日はいい天気ですね。"
                fun playSample(role: String) {
                    demoTts?.let { engine ->
                        safeSpeakMichiTts(engine, sample, "michi-dialogue-sample-$role", context,
                            com.example.michi.data.repository.SpeechColor(role, null))
                    }
                }
                @Composable
                fun roleRow(role: String, label: String, options: List<Pair<String, String>>, describe: Boolean = false) {
                    // Unknown speakers keep the narration voice until another one is chosen.
                    val fallback = com.example.michi.data.repository.defaultDialogueVoice(role, options.map { it.second }, selectedVoice)
                        ?: options.firstOrNull()?.second
                    var chosen by remember(role) { mutableStateOf(ttsPrefs.getString("voice_$role", "") ?: "") }
                    Text(label, color = AppColors.TextSecondary, fontSize = 13.sp)
                    options.chunked(2).forEach { rowOptions ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            rowOptions.forEach { (optionLabel, name) ->
                                VoiceTile(optionLabel, subtitle = if (describe) descriptions[name]?.takeIf { it.isNotBlank() } else null, selected = chosen.ifBlank { fallback } == name, modifier = Modifier.weight(1f)) {
                                    chosen = name
                                    ttsPrefs.edit().putString("voice_$role", name).apply()
                                    playSample(role)
                                }
                            }
                            repeat(2 - rowOptions.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                roleRow("male", "Male speakers", dialogueSet.male.map { it.label to it.name })
                roleRow("female", "Female speakers", dialogueSet.female.map { it.label to it.name })
                roleRow("unknown", "Unknown speakers", cells, describe = true)
                Text("Tap a voice to hear it. Narration keeps your normal voice.", color = AppColors.TextSecondary, fontSize = 12.sp)
            }
            var characterEffects by remember { mutableStateOf(ttsPrefs.getBoolean("character_effects", false)) }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text("Character voice effects", color = AppColors.TextPrimary)
                    Text("Each story character gets their own voice colour.",
                        color = AppColors.TextSecondary, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                }
                com.example.michi.ui.components.MichiSwitch(checked = characterEffects, onCheckedChange = {
                    characterEffects = it; ttsPrefs.edit().putBoolean("character_effects", it).apply()
                })
            }

            }
            SettingsSection("What is read aloud") {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Read the word aloud", color = AppColors.TextPrimary)
                    Text("In reviews and cram, the word is read aloud when its answer shows.",
                        color = AppColors.TextSecondary, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                }
                com.example.michi.ui.components.MichiSwitch(checked = speakAnswer, onCheckedChange = {
                    speakAnswer = it
                    reviewPrefs.edit().putBoolean("speak_answer", it).apply()
                })
            }

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Read grammar and expressions aloud", color = AppColors.TextPrimary)
                    Text("In reviews, cram and practice, the sentence or expression is read aloud when its answer shows.",
                        color = AppColors.TextSecondary, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                }
                var speakGrammar by remember { mutableStateOf(com.example.michi.data.repository.readsAnswersAloud(context)) }
                com.example.michi.ui.components.MichiSwitch(checked = speakGrammar, onCheckedChange = {
                    speakGrammar = it
                    reviewPrefs.edit().putBoolean("speak_grammar", it).apply()
                })
            }

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Read tapped words in reviews", color = AppColors.TextPrimary)
                    Text("In reviews and cram, a word tapped in a sentence is read aloud.",
                        color = AppColors.TextSecondary, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                }
                var readTapped by remember { mutableStateOf(reviewPrefs.getBoolean("auto_read_entries", false)) }
                com.example.michi.ui.components.MichiSwitch(checked = readTapped, onCheckedChange = {
                    readTapped = it
                    reviewPrefs.edit().putBoolean("auto_read_entries", it).apply()
                })
            }

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Read tapped words in stories", color = AppColors.TextPrimary)
                    Text("A word tapped in a story is read aloud.", color = AppColors.TextSecondary, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                }
                com.example.michi.ui.components.MichiSwitch(
                    checked = autoReadStoryEntries,
                    onCheckedChange = {
                        autoReadStoryEntries = it
                        storySettingsPrefs.edit().putBoolean("auto_read_entries", it).apply()
                    }
                )
            }
            }
            }
            if (!ttsPage) {
            SettingsSection("Text-to-speech", modifier = Modifier.onGloballyPositioned { sectionTops["Text-to-speech"] = it.positionInParent().y.toInt() }) {
                Text("Voices, speed, effects and expression.", color = AppColors.TextSecondary, fontSize = 13.sp)
                androidx.compose.material3.Button(onClick = onTtsClick, modifier = Modifier.fillMaxWidth(), colors = softButtonColors(), border = softButtonBorder()) { Text("Voice settings") }
            }
            SettingsSection("Reviews", modifier = Modifier.onGloballyPositioned { sectionTops["Reviews"] = it.positionInParent().y.toInt() }) {
            SettingLabel("New reviews arrive")
            com.example.michi.ui.components.SegmentedTabs(
                options = com.example.michi.data.model.ReviewRelease.entries.map { it.label },
                selectedIndex = reviewRelease.ordinal,
                onSelect = { index ->
                    reviewRelease = com.example.michi.data.model.ReviewRelease.entries[index]
                    wordRepository.setReviewRelease(reviewRelease)
                }
            )
            Text(
                when (reviewRelease) {
                    com.example.michi.data.model.ReviewRelease.INSTANT -> "Each review appears as soon as it is due."
                    com.example.michi.data.model.ReviewRelease.HOURLY -> "Due reviews are released together at the start of every hour."
                    com.example.michi.data.model.ReviewRelease.DAILY -> "Due reviews are released together once a day, at midnight. Failed cards and new words stay available right away."
                },
                color = AppColors.TextSecondary,
                style = androidx.compose.material3.MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(4.dp))
            SettingLabel("Spread review times: ±$reviewFuzz %")
            Slider(
                value = reviewFuzz.toFloat(),
                onValueChange = { reviewFuzz = it.toInt() },
                onValueChangeFinished = { wordRepository.setReviewFuzzPercent(reviewFuzz) },
                valueRange = 0f..WordRepository.MAX_REVIEW_FUZZ_PERCENT.toFloat(),
                steps = WordRepository.MAX_REVIEW_FUZZ_PERCENT - 1
            )
            Text(
                "Each new interval is randomly made up to this much shorter or longer, so words learned together do not keep coming back together. 0 % = exact intervals.",
                color = AppColors.TextSecondary,
                style = androidx.compose.material3.MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(4.dp))
            // One limit per review list: vocabulary, grammar lessons, expressions.
            SettingLabel("Maximum accumulated reviews")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Vocab", fontSize = 13.sp, color = AppColors.TextSecondary, maxLines = 1)
                    OutlinedTextField(
                        value = reviewLimitText,
                        onValueChange = { raw ->
                            reviewLimitText = raw.filter(Char::isDigit).take(6)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { if (!it.isFocused) commitReviewLimit() },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { commitReviewLimit() }),
                        singleLine = true
                    )
                }
                ReviewLimitField("Grammar", "grammar_review_limit", reviewPrefs, Modifier.weight(1f))
                ReviewLimitField("Expressions", "expression_review_limit", reviewPrefs, Modifier.weight(1f))
            }
            Text("Default: 50 each. When more are due, the oldest due reviews come first.",
                color = AppColors.TextSecondary, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
            pendingReviewLimit?.let { requestedLimit ->
                AlertDialog(
                    onDismissRequest = ::cancelReviewLimitChange,
                    title = { Text("Change maximum accumulated reviews?") },
                    text = {
                        Text(
                            "Applying $requestedLimit will permanently adjust the review schedule. " +
                                "If you lower the limit, reviews delayed by the cap will not become " +
                                "immediately available if you raise it later. They will become due " +
                                "gradually as the review clock advances."
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = ::confirmReviewLimit) { Text("Confirm") }
                    },
                    dismissButton = {
                        TextButton(onClick = ::cancelReviewLimitChange) { Text("Cancel") }
                    }
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Type romaji as kana", color = AppColors.TextPrimary)
                    Text(
                        "In writing practice, letters you type (ka, shi, kya…) turn into hiragana as you go.",
                        color = AppColors.TextSecondary,
                        style = androidx.compose.material3.MaterialTheme.typography.bodySmall
                    )
                }
                com.example.michi.ui.components.MichiSwitch(
                    checked = liveKana,
                    onCheckedChange = {
                        liveKana = it
                        reviewPrefs.edit().putBoolean("live_kana_input", it).apply()
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Show examples in Review", color = AppColors.TextPrimary)
                    Text(
                        "Display example sentences, translations, furigana controls, and playback during Review.",
                        color = AppColors.TextSecondary,
                        style = androidx.compose.material3.MaterialTheme.typography.bodySmall
                    )
                }
                com.example.michi.ui.components.MichiSwitch(
                    checked = showReviewExamples,
                    onCheckedChange = {
                        showReviewExamples = it
                        reviewPrefs.edit().putBoolean("show_examples_review", it).apply()
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Show examples in Cram", color = AppColors.TextPrimary)
                    Text(
                        "Display example sentences, translations, furigana controls, and playback during Cram.",
                        color = AppColors.TextSecondary,
                        style = androidx.compose.material3.MaterialTheme.typography.bodySmall
                    )
                }
                com.example.michi.ui.components.MichiSwitch(
                    checked = showCramExamples,
                    onCheckedChange = {
                        showCramExamples = it
                        reviewPrefs.edit().putBoolean("show_examples_cram", it).apply()
                    }
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Highlight target forms in examples", color = AppColors.TextPrimary)
                    Text(
                        "Color the target word or expression light red in example sentences.",
                        color = AppColors.TextSecondary,
                        style = androidx.compose.material3.MaterialTheme.typography.bodySmall
                    )
                }
                com.example.michi.ui.components.MichiSwitch(
                    checked = highlightExampleTargetForm,
                    onCheckedChange = {
                        highlightExampleTargetForm = it
                        reviewPrefs.edit().putBoolean("highlight_example_target_form", it).apply()
                    }
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Highlight only N5–N1 words", color = AppColors.TextPrimary)
                    Text(
                        "The green/blue highlight button then skips words that are not in the N5–N1 lists.",
                        color = AppColors.TextSecondary,
                        style = androidx.compose.material3.MaterialTheme.typography.bodySmall
                    )
                }
                com.example.michi.ui.components.MichiSwitch(
                    checked = highlightJlptOnly,
                    onCheckedChange = {
                        highlightJlptOnly = it
                        reviewPrefs.edit().putBoolean("highlight_jlpt_only", it).apply()
                    }
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Show only one reading per entry", color = AppColors.TextPrimary)
                    Text(
                        "Entries with several readings list just the main one in lists and cards.",
                        color = AppColors.TextSecondary,
                        style = androidx.compose.material3.MaterialTheme.typography.bodySmall
                    )
                }
                com.example.michi.ui.components.MichiSwitch(
                    checked = singleReading,
                    onCheckedChange = {
                        singleReading = it
                        reviewPrefs.edit().putBoolean("show_single_reading", it).apply()
                    }
                )
            }


            }
            }
            if (!ttsPage) {
            SettingsSection("Stories", modifier = Modifier.onGloballyPositioned { sectionTops["Stories"] = it.positionInParent().y.toInt() }) {
            Text("Bookmark design", color = AppColors.TextPrimary, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                bookmarkDesigns.forEachIndexed { index, design ->
                    val style = index + 1
                    androidx.compose.foundation.layout.Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(76.dp)
                            .background(
                                color = if (selectedBookmarkStyle == style) AppColors.Highlight
                                else androidx.compose.ui.graphics.Color.Transparent,
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
                            )
                            .border(
                                width = if (selectedBookmarkStyle == style) 2.dp else 1.dp,
                                color = if (selectedBookmarkStyle == style) AppColors.HighlightText
                                else AppColors.CardBorder,
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
                            )
                            .clickable {
                                selectedBookmarkStyle = style
                                storySettingsPrefs.edit().putInt("bookmark_style", style).apply()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = androidx.compose.ui.graphics.painter.BitmapPainter(
                                design.bitmap.asImageBitmap()
                            ),
                            contentDescription = com.example.michi.translate.UiText.of("Bookmark design $style"),
                            modifier = Modifier.width(24.dp).height(60.dp)
                        )
                    }
                }
            }
            var keepWordsWhole by remember { mutableStateOf(storySettingsPrefs.getBoolean("keep_words_whole", true)) }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text("Keep words whole", color = AppColors.TextPrimary)
                    Text("A word that would be cut at the end of a line starts on the next one.",
                        color = AppColors.TextSecondary, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                }
                com.example.michi.ui.components.MichiSwitch(checked = keepWordsWhole, onCheckedChange = {
                    keepWordsWhole = it
                    storySettingsPrefs.edit().putBoolean("keep_words_whole", it).apply()
                    // The parts chosen to be read aloud are places in the text as it is laid out: they no longer fit.
                    storySettingsPrefs.edit().apply { storySettingsPrefs.all.keys.filter { key -> key.startsWith("tts_range_") }.forEach(::remove) }.apply()
                })
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Use contextual reading", color = AppColors.TextPrimary)
                    Text(
                        "When opening a word in Stories, show its story-specific reading and meaning instead of the dictionary gloss when available.",
                        color = AppColors.TextSecondary,
                        style = androidx.compose.material3.MaterialTheme.typography.bodySmall
                    )
                }
                com.example.michi.ui.components.MichiSwitch(
                    checked = useContextGlosses,
                    onCheckedChange = {
                        useContextGlosses = it
                        storySettingsPrefs.edit().putBoolean("use_context_glosses", it).apply()
                    }
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Book animation", color = AppColors.TextPrimary)
                    Text(
                        "Books fly out of the shelf and open in 3D. Off: choosing a book simply lists its parts.",
                        color = AppColors.TextSecondary,
                        style = androidx.compose.material3.MaterialTheme.typography.bodySmall
                    )
                }
                com.example.michi.ui.components.MichiSwitch(
                    checked = bookAnimation,
                    onCheckedChange = {
                        bookAnimation = it
                        storySettingsPrefs.edit().putBoolean("book_animation", it).apply()
                    }
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Reading cursor", color = AppColors.TextPrimary)
                    Text("A soft blue highlight glides over the character being read aloud and swells a little with the voice. Each sentence is prepared just before it is read, so there can be a short pause between sentences.", color = AppColors.TextSecondary, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                }
                com.example.michi.ui.components.MichiSwitch(
                    checked = readingCursor,
                    onCheckedChange = {
                        readingCursor = it
                        storySettingsPrefs.edit().putBoolean("reading_cursor", it).apply()
                    }
                )
            }

            Column(Modifier.fillMaxWidth()) {
                Text("Reading theme", color = AppColors.TextPrimary)
                Text(
                    "The scenery behind a story while you read it.",
                    color = AppColors.TextSecondary,
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall
                )
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    com.example.michi.ui.screens.read.ReaderTheme.values().forEach { t ->
                        val chosen = t == readerTheme
                        Column(
                            Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp)).clickable {
                                readerTheme = t
                                storySettingsPrefs.edit().putString(com.example.michi.ui.screens.read.ReaderTheme.PREF, t.key).apply()
                            }.border(if (chosen) 2.dp else 1.dp, if (chosen) AppColors.Accent else AppColors.TextSecondary.copy(alpha = 0.4f), androidx.compose.foundation.shape.RoundedCornerShape(10.dp)).padding(6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                Modifier.size(width = 72.dp, height = 96.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(6.dp))
                                    .readerBackground(t)
                            )
                            Text(t.label, color = if (chosen) AppColors.TextPrimary else AppColors.TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
            }

            }
            SettingsSection("Your data") {
                Text(
                    "Saves everything you can change: word progress, XP and profile picture, every setting (voice, reviews, stories, kana), " +
                        "story progress, and your music choices with their settings.",
                    color = AppColors.TextSecondary,
                    fontSize = 13.sp
                )
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingTile(if (dictionaryReady) "Save data to file" else "Save data to file (dictionary loading…)", Icons.Default.Save, enabled = dictionaryReady) { saveBackup.launch("michi_backup.json") }
                    SettingTile("Load data from file", Icons.Default.FolderOpen, enabled = dictionaryReady) { loadBackup.launch(arrayOf("application/json", "text/json", "*/*")) }
                }
                Button(
                    onClick = { showClearConfirm = true }, enabled = dictionaryReady, modifier = Modifier.fillMaxWidth(),
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = DangerRed, contentColor = androidx.compose.ui.graphics.Color.White)
                ) { Text("Clear all data") }
            }
            SettingsSection("Help") {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingTile("Tutorials", Icons.Default.School, onClick = onTutorialsClick)
                    SettingTile("FAQ", Icons.Default.QuestionMark, onClick = onFaqClick)
                    SettingTile("Send feedback", Icons.Default.ChatBubbleOutline, onClick = onFeedbackClick)
                }
            }
            SettingsSection("About Michiru") {
                // Opens a web page in the browser.
                fun openPage(link: String) {
                    runCatching {
                        context.startActivity(
                            android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(link))
                                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (com.example.michi.update.UpdateFeature.available) {
                        SettingTile("Updates", Icons.Default.SystemUpdate, onClick = onUpdatesClick)
                    }
                    SettingTile("Subscribe to newsletter", Icons.Default.MailOutline) { openPage("https://stanwickpadidly.substack.com") }
                    SettingTile("Support me on Ko-fi", Icons.Default.Favorite, pink = true) { openPage("https://ko-fi.com/stanwickpadidly") }
                }
            }
            }
            if (!ttsPage) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Usage time: ${usageTimeMs / 3_600_000L} h ${(usageTimeMs / 60_000L) % 60L} min",
                color = AppColors.TextSecondary,
                style = androidx.compose.material3.MaterialTheme.typography.bodyMedium
            )
            }
            message?.let { Text(it, color = AppColors.TextSecondary) }
        }
    }

    if (showImportConfirm) {
        val backup = pendingBackup
        AlertDialog(
            onDismissRequest = { showImportConfirm = false; pendingBackup = null },
            title = { Text("Load saved data?") },
            text = { Text("This replaces everything in the app with ${backup?.optString("username", "unknown user") ?: "unknown user"}'s saved data (progress, profile, all settings and music choices). The app restarts afterwards. Continue?") },
            confirmButton = {
                TextButton(onClick = {
                    if (pendingBackup?.optInt("formatVersion") == com.example.michi.data.repository.AppBackup.FORMAT_VERSION) {
                        runCatching {
                            com.example.michi.data.repository.AppBackup.restore(context, requireNotNull(pendingBackup), wordRepository, profileRepository)
                        }.onSuccess {
                            com.example.michi.data.repository.AppBackup.restartApp(context)
                        }.onFailure { message = "Could not load backup: ${it.message}" }
                        showImportConfirm = false
                        pendingBackup = null
                        return@TextButton
                    }
                    runCatching {
                        val data = requireNotNull(pendingBackup)
                        wordRepository.importProgress(
                            data.optJSONArray("learnedWords") ?: org.json.JSONArray(),
                            replaceExisting = true
                        )
                        val image = if (data.isNull("profileImageBase64")) null else Base64.decode(data.getString("profileImageBase64"), Base64.DEFAULT)
                        profileRepository.setProfileImageBytes(image)
                        profileRepository.restoreBackup(
                            username = data.optString("username", "username"),
                            level = data.optInt("level", 1),
                            currentXp = data.optInt("currentXp", 0),
                            totalXp = data.optInt("totalXp", 0)
                        )
                        selectedTts = data.optString("ttsStyle", "default").takeIf { style -> ttsOptions.any { it.key == style } } ?: "default"
                        selectedVoice = data.optString("ttsVoice", "")
                        ttsPrefs.edit().putString(PREF_VOICE_NAME, selectedVoice).apply()
                        // Same range as the speed slider (0.25–2×).
                        speechSpeed = data.optDouble("ttsSpeed", 1.0).toFloat().coerceIn(0.25f, 2.0f)
                        repeatDelayMs = data.optInt("ttsRepeatDelayMs", 0).coerceAtLeast(0)
                        repeatDelaySecondsText = String.format(java.util.Locale.ROOT, "%.2f", repeatDelayMs / 1000.0).trimEnd('0').trimEnd('.')
                        com.example.michi.data.model.ReviewRelease.entries
                            .firstOrNull { it.name == data.optString("reviewRelease") }
                            ?.let { reviewRelease = it; wordRepository.setReviewRelease(it) }
                        if (data.has("reviewFuzzPercent")) {
                            reviewFuzz = data.optInt("reviewFuzzPercent", 10).coerceIn(0, WordRepository.MAX_REVIEW_FUZZ_PERCENT)
                            wordRepository.setReviewFuzzPercent(reviewFuzz)
                        }
                        reviewLimitText = data.optInt("reviewLimit", 50).coerceAtLeast(1).toString()
                        highlightExampleTargetForm = data.optBoolean("highlightExampleTargetForm", true)
                        reviewPrefs.edit()
                            .putInt("review_limit", reviewLimitText.toInt())
                            .putBoolean("highlight_example_target_form", highlightExampleTargetForm)
                            .apply()
                        val clockEditor = reviewClockPrefs.edit()
                            .putLong("clock_offset_ms", data.optLong("reviewClockOffsetMs", 0L).coerceAtLeast(0L))
                        if (data.has("reviewClockFrozenAt") && !data.isNull("reviewClockFrozenAt")) {
                            clockEditor.putLong("clock_frozen_at", data.optLong("reviewClockFrozenAt", -1L))
                        } else {
                            clockEditor.remove("clock_frozen_at")
                        }
                        clockEditor.apply()
                        wordRepository.refreshReviewClock()
                        autoReadStoryEntries = data.optBoolean("autoReadStoryEntries", false)
                        useContextGlosses = data.optBoolean("useContextGlosses", true)
                        data.optJSONObject("musicSettings")?.let {
                            MusicPreferences(context).restoreBackup(it)
                        }
                        storySettingsPrefs.edit()
                            .putBoolean("auto_read_entries", autoReadStoryEntries)
                            .putBoolean("use_context_glosses", useContextGlosses)
                            .putInt("bookmark_style", data.optInt("bookmarkStyle", 1).coerceIn(1, bookmarkDesigns.size.coerceAtLeast(1)))
                            .apply()
                        selectedBookmarkStyle = data.optInt("bookmarkStyle", 1).coerceIn(1, bookmarkDesigns.size.coerceAtLeast(1))
                        ttsPrefs.edit().putString(TTS_STYLE_KEY, selectedTts).putFloat("speech_speed", speechSpeed).putInt("repeat_delay_ms", repeatDelayMs).remove("gender").apply()
                        val storyPrefs = context.getSharedPreferences("michi_story_progress", Context.MODE_PRIVATE)
                        val storyEditor = storyPrefs.edit().clear()
                        val readIds = data.optJSONArray("readStoryIds")?.let { array -> (0 until array.length()).mapNotNull { array.optString(it).takeIf { it.isNotBlank() } }.toSet() } ?: emptySet()
                        val readingIds = data.optJSONArray("currentlyReadingStoryIds")?.let { array -> (0 until array.length()).mapNotNull { array.optString(it).takeIf { it.isNotBlank() } }.toSet() } ?: emptySet()
                        storyEditor.putStringSet("read", readIds).putStringSet("currently_reading", readingIds)
                        val opened = data.optJSONObject("storyOpenedAt")
                        if (opened != null) {
                            val keys = opened.keys()
                            while (keys.hasNext()) {
                                val key = keys.next()
                                storyEditor.putLong("opened_$key", opened.optLong(key))
                            }
                        }
                        storyEditor.apply()
                    }.onSuccess { message = "Backup loaded" }.onFailure { message = "Could not load backup: ${it.message}" }
                    showImportConfirm = false
                    pendingBackup = null
                }) { Text("Load backup") }
            },
            dismissButton = { TextButton(onClick = { showImportConfirm = false; pendingBackup = null }) { Text("Cancel") } }
        )
    }

    if (showDeleteProfileImageConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteProfileImageConfirm = false },
            title = { Text("Delete profile picture?") },
            text = { Text("This will remove your current profile picture from your profile card.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        profileRepository.setProfileImageBytes(null)
                        showDeleteProfileImageConfirm = false
                    }
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteProfileImageConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Clear all data?") },
            text = { Text("This resets learned-word progress, story statuses, XP, username, profile picture and every setting. Your dictionary files remain installed. This cannot be undone unless you have a backup.") },
            confirmButton = {
                TextButton(onClick = { showClearConfirm = false; showClearFinalConfirm = true }) { Text("Continue", color = DangerRed) }
            },
            dismissButton = { TextButton(onClick = { showClearConfirm = false }) { Text("Cancel") } }
        )
    }
    if (showClearFinalConfirm) {
        AlertDialog(
            onDismissRequest = { showClearFinalConfirm = false },
            title = { Text("Are you really sure?") },
            text = { Text("Everything will be erased now and the app will restart.") },
            confirmButton = {
                TextButton(onClick = {
                    showClearFinalConfirm = false
                    wordRepository.clearAllProgress()
                    profileRepository.resetAll()
                    MusicPreferences(context).reset()
                    com.example.michi.data.repository.AppBackup.clearPreferences(context)
                    com.example.michi.ui.theme.JapaneseFont.removeAll(context)
                    com.example.michi.data.repository.AppBackup.restartApp(context)
                }) { Text("Erase everything", color = DangerRed) }
            },
            dismissButton = { TextButton(onClick = { showClearFinalConfirm = false }) { Text("Cancel") } }
        )
    }
    // Drawn inside the screen, not as a window of its own: a separate window lying over the keyboard makes Android
    // refuse the key presses under it, and some phones then offer to close the app.
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(
            visible = showProfileSavedPopup,
            modifier = Modifier.padding(bottom = (LocalConfiguration.current.screenHeightDp * 0.25f).dp),
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Surface(
                color = androidx.compose.ui.graphics.Color(0xFF323232),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
                shadowElevation = 4.dp
            ) {
                Text(
                    text = "Profile picture saved",
                    color = androidx.compose.ui.graphics.Color.White,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        }
    }
}

private fun decodeProfileImage(context: Context, uri: Uri): Bitmap? {
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        var sample = 1
        while (bounds.outWidth / sample > 2048 || bounds.outHeight / sample > 2048) {
            sample *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        }
    }.getOrNull()

}

/** Compact selectable voice tile used in the 2×2 voice grid. */
@Composable
private fun VoiceTile(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    selected: Boolean,
    onSelect: () -> Unit
) {
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .height(if (subtitle == null) 48.dp else 56.dp)
            .clip(shape)
            .background(if (selected) AppColors.SelectedFill else AppColors.ButtonBackground)
            .border(if (selected) 1.5.dp else 1.dp, if (selected) AppColors.Accent else AppColors.CardBorder, shape)
            .selectable(selected = selected, onClick = onSelect, role = Role.RadioButton)
            .padding(horizontal = 12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .border(1.5.dp, if (selected) AppColors.Header else AppColors.TextSecondary, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (selected) Box(Modifier.size(9.dp).background(AppColors.Header, CircleShape))
        }
        Spacer(Modifier.width(10.dp))
        Column {
            Text(title, color = AppColors.TextPrimary, fontWeight = if (selected) androidx.compose.ui.text.font.FontWeight.SemiBold else androidx.compose.ui.text.font.FontWeight.Normal)
            if (subtitle != null) Text(subtitle, color = AppColors.TextSecondary, fontSize = 12.sp)
        }
    }
}

/** Bold label (with optional hint) for a setting inside a section card. */
@Composable
private fun SettingLabel(title: String, hint: String? = null) {
    Column {
        Text(title, color = AppColors.TextPrimary, fontSize = 16.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
        if (hint != null) Text(hint, color = AppColors.TextSecondary, fontSize = 13.sp)
    }
}

/** The Japanese voices the speech engine offered last time, kept so the settings can show them without waiting for it. */
private class VoiceInfo(
    val extra: List<com.example.michi.data.repository.MichiVoiceOption>,
    val descriptions: Map<String, String>,
    val dialogue: com.example.michi.data.repository.DialogueVoiceSet
) {
    fun toJson(): String {
        fun opts(list: List<com.example.michi.data.repository.MichiVoiceOption>) =
            org.json.JSONArray(list.map { org.json.JSONObject().put("name", it.name).put("label", it.label) })
        return org.json.JSONObject().put("extra", opts(extra)).put("male", opts(dialogue.male)).put("female", opts(dialogue.female))
            .put("desc", org.json.JSONObject(descriptions)).toString()
    }
}

private fun readVoiceCache(prefs: android.content.SharedPreferences): VoiceInfo? = runCatching {
    val json = org.json.JSONObject(prefs.getString("voice_cache", null) ?: return null)
    fun opts(key: String) = json.getJSONArray(key).let { a ->
        List(a.length()) { i -> a.getJSONObject(i).let { com.example.michi.data.repository.MichiVoiceOption(it.getString("name"), it.getString("label"), "", true) } }
    }
    val desc = json.getJSONObject("desc")
    VoiceInfo(opts("extra"), desc.keys().asSequence().associateWith { desc.getString(it) },
        com.example.michi.data.repository.DialogueVoiceSet(opts("male"), opts("female")))
}.getOrNull()

private fun writeVoiceCache(prefs: android.content.SharedPreferences, info: VoiceInfo) {
    prefs.edit().putString("voice_cache", info.toJson()).apply()
}

/** Which part of the settings to show first: set by the menu the settings were opened from (null = the top). */
object SettingsFocus {
    var target: String? = null

    // Where each section sits on the page (pixels from the top), remembered between visits and app starts, so the
    // page opens already scrolled to its section instead of hiding until it has been laid out and scrolled.
    private const val LAYOUT_PREFS = "settings_layout_cache"   // not "michi_": layout, not user data (left out of backups)
    fun savedTop(context: Context, section: String): Int? =
        context.getSharedPreferences(LAYOUT_PREFS, Context.MODE_PRIVATE).getInt(section, -1).takeIf { it >= 0 }
    fun saveTop(context: Context, section: String, top: Int) {
        val prefs = context.getSharedPreferences(LAYOUT_PREFS, Context.MODE_PRIVATE)
        if (prefs.getInt(section, -1) != top) prefs.edit().putInt(section, top).apply()
    }

    // The bookmark pictures, decoded once per app start (in the background at start-up), not at every visit.
    @Volatile private var designs: List<BookmarkDesign>? = null
    internal fun bookmarkDesigns(context: Context): List<BookmarkDesign> =
        designs ?: synchronized(this) { designs ?: loadBookmarkDesigns(context.applicationContext).also { designs = it } }
    fun preload(context: Context) { bookmarkDesigns(context) }
}

/** A button with its picture above its name; the ones of a line share its width and height. */
@Composable
private fun androidx.compose.foundation.layout.RowScope.SettingTile(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    enabled: Boolean = true,
    pink: Boolean = false,
    onClick: () -> Unit
) {
    androidx.compose.material3.Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.weight(1f).fillMaxHeight(),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
        colors = if (pink) androidx.compose.material3.ButtonDefaults.buttonColors(
            containerColor = androidx.compose.ui.graphics.Color(0xFFF7A8C4), contentColor = androidx.compose.ui.graphics.Color(0xFF4A1830)
        ) else softButtonColors(),
        border = if (pink) null else softButtonBorder(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 12.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp))
            Text(label, fontSize = 13.sp, lineHeight = 16.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

@Composable
internal fun SettingsSection(title: String, cardAlpha: Float = 1f, modifier: Modifier = Modifier, translateTitle: Boolean = true, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(modifier = modifier.fillMaxWidth()) {
        val titleModifier = Modifier.padding(start = 4.dp, bottom = 8.dp, top = 6.dp)
        val titleStyle = androidx.compose.material3.LocalTextStyle.current.copy(
            color = if (com.example.michi.ui.theme.ThemeState.isDark) AppColors.Accent else AppColors.Header,
            fontSize = 13.sp,
            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            letterSpacing = 1.sp
        )
        if (translateTitle) Text(title.uppercase(), titleModifier, style = titleStyle)
        else androidx.compose.material3.Text(title.uppercase(), titleModifier, style = titleStyle)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                .background(AppColors.CardBackground.copy(alpha = cardAlpha))
                .border(1.dp, AppColors.CardBorder, androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
    }
}


/** Light / dark mode and the colour theme; changes apply to the whole app at once. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun AppearanceSettings() {
    val modes = com.example.michi.ui.theme.ThemeMode.values()
    Text("Mode", color = AppColors.TextSecondary, fontSize = 13.sp)
    com.example.michi.ui.components.SegmentedTabs(
        options = modes.map { it.label },
        selectedIndex = modes.indexOf(com.example.michi.ui.theme.ThemeState.mode),
        onSelect = { com.example.michi.ui.theme.ThemeState.selectMode(modes[it]) }
    )
    // Android 7 in light mode: its white buttons need the dark bar.
    if (!com.example.michi.ui.theme.WHITE_NAV_BUTTONS_ONLY || com.example.michi.ui.theme.ThemeState.isDark) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f).padding(end = 10.dp)) {
            Text("Hide the navigation bar", color = AppColors.TextPrimary)
            Text("The bar at the bottom becomes transparent. Its buttons stay visible.",
                color = AppColors.TextSecondary, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
        }
        com.example.michi.ui.components.MichiSwitch(
            checked = com.example.michi.ui.theme.ThemeState.navBarTransparent,
            onCheckedChange = { com.example.michi.ui.theme.ThemeState.selectNavBarTransparent(it) }
        )
    }
    val tileShape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
    Text("Theme", color = AppColors.TextSecondary, fontSize = 13.sp)
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
    com.example.michi.ui.theme.AppThemes.chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { theme ->
                val selected = theme.id == com.example.michi.ui.theme.ThemeState.themeId
                val preview = theme.palette(com.example.michi.ui.theme.ThemeState.isDark)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(shape)
                        .background(preview.backdropTop)
                        .border(if (selected) 2.5.dp else 1.dp, if (selected) theme.primary else AppColors.CardBorder, shape)
                        .clickable { com.example.michi.ui.theme.ThemeState.selectTheme(theme.id) }
                        .padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(Modifier.size(18.dp).background(theme.primary, androidx.compose.foundation.shape.CircleShape))
                    Text(
                        theme.label,
                        fontSize = 13.sp,
                        fontWeight = if (selected) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Normal,
                        color = preview.textPrimary
                    )
                }
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    Text("Background", color = AppColors.TextSecondary, fontSize = 13.sp)
    // Blocks like the themes below, each showing what the background looks like (Plain first).
    com.example.michi.ui.components.MenuBackdropStyles.chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { (id, label) ->
                val selected = com.example.michi.ui.theme.ThemeState.menuBackdrop == id
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(tileShape)
                        .border(if (selected) 2.5.dp else 1.dp, if (selected) AppColors.Accent else AppColors.CardBorder, tileShape)
                        .clickable { com.example.michi.ui.theme.ThemeState.selectMenuBackdrop(id) },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(Modifier.fillMaxWidth().height(64.dp)) {
                        com.example.michi.ui.components.MichiBackdrop(styleOverride = id)
                    }
                    Text(
                        label,
                        modifier = Modifier.fillMaxWidth().background(AppColors.CardBackground).padding(vertical = 6.dp),
                        fontSize = 13.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        fontWeight = if (selected) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Normal,
                        color = AppColors.TextPrimary
                    )
                }
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    Text("Progress bars", color = AppColors.TextSecondary, fontSize = 13.sp)
    // The same sample bar drawn in each style, so the ways the colours meet can be compared.
    val sampleBar = com.example.michi.data.repository.JlptProgress(total = 100, beginner = 22, advanced = 18, expert = 14, master = 10)
    com.example.michi.ui.components.ProgressBarStyles.chunked(2).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { (id, label) ->
                val selected = com.example.michi.ui.theme.ThemeState.progressStyle == id
                val barShape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(barShape)
                        .border(if (selected) 2.5.dp else 1.dp, if (selected) AppColors.Accent else AppColors.CardBorder, barShape)
                        .clickable { com.example.michi.ui.theme.ThemeState.selectProgressStyle(id) }
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val segments = listOf("master" to sampleBar.master, "expert" to sampleBar.expert, "advanced" to sampleBar.advanced, "beginner" to sampleBar.beginner, "unlearned" to sampleBar.unlearned)
                    com.example.michi.ui.components.ProgressBar(segments, sampleBar.total, id, Modifier.fillMaxWidth())
                    Text(
                        label, fontSize = 13.sp, color = AppColors.TextPrimary,
                        fontWeight = if (selected) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Normal
                    )
                }
            }
            repeat(2 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    Text("Button colours", color = AppColors.TextSecondary, fontSize = 13.sp)
    // Each block is a button drawn in the style it stands for (no sample menu inside it).
    val styleNotes = mapOf("solid" to "Full", "wash" to "Pastel", "badge" to "Card", "gradient" to "Shaded", "mono" to "Theme", "outline" to "Edges")
    val glyphs = listOf("復", "暗", "学", "文", "読", "あ")
    val fills = listOf(AppColors.ReviewDue, AppColors.Cram, AppColors.LearnCram, AppColors.Grammar, AppColors.Read, AppColors.Kana)
    val accents = listOf(AppColors.ReviewAccent, AppColors.CramAccent, AppColors.LearnAccent, AppColors.GrammarAccent, AppColors.ReadAccent, AppColors.KanaAccent)
    val styles = com.example.michi.ui.components.MenuButtonStyles
    styles.chunked(2).forEachIndexed { rowIndex, row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEachIndexed { col, (id, label) ->
                val i = 0   // every preview uses the first colour, so the styles can be compared
                val selected = com.example.michi.ui.theme.ThemeState.buttonStyle == id
                Box(
                    Modifier.weight(1f)
                        // The frame is always there; when chosen it is a solid plate behind the button, so the size never changes.
                        .background(if (selected) AppColors.TextPrimary else androidx.compose.ui.graphics.Color.Transparent, androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
                        .border(3.dp, if (selected) AppColors.TextPrimary else androidx.compose.ui.graphics.Color.Transparent, androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
                        .padding(4.dp)
                ) {
                    com.example.michi.ui.components.DashboardActionButton(
                        title = label, actionText = styleNotes[id] ?: "", onClick = { com.example.michi.ui.theme.ThemeState.selectButtonStyle(id) },
                        backgroundColor = fills[i], accentColor = accents[i], glyph = glyphs[i],
                        solidColor = AppColors.TileSolid(i), tileIndex = i, styleOverride = id, minHeight = 56.dp
                    )
                }
            }
            repeat(2 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}


/** Two actions side by side, the same width. */
@Composable
private fun TwoButtons(first: String, onFirst: () -> Unit, second: String, onSecond: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(first to onFirst, second to onSecond).forEach { (label, action) ->
            androidx.compose.material3.Button(
                onClick = action, modifier = Modifier.weight(1f), colors = softButtonColors(), border = softButtonBorder(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 8.dp)
            ) { Text(label, maxLines = 1) }
        }
    }
}

/**
 * Which language word meanings and example translations are shown in (machine translated from English). Its button shares
 * the row of the one that opens the look of the app.
 */
@Composable
private fun LanguageSettings(onCustomizeClick: () -> Unit) {
    val service = com.example.michi.translate.TranslationService
    val current = com.example.michi.translate.Languages.byCode(service.targetCode)
    var picking by remember { mutableStateOf(false) }
    var confirming by remember { mutableStateOf<com.example.michi.translate.AppLanguage?>(null) }
    var query by remember { mutableStateOf("") }
    TwoButtons("Customize", onCustomizeClick, "Change language…") { query = ""; picking = true }
    com.example.michi.translate.GoogleTranslateCredit()
    when (service.packState) {
        com.example.michi.translate.TranslationService.PackState.Downloading -> {
            val progress = service.packProgress
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Downloading the language pack…", color = AppColors.TextSecondary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                if (progress != null) androidx.compose.material3.Text("${(progress * 100).toInt()} %", color = AppColors.TextSecondary, fontSize = 13.sp)
            }
            // Until the download manager knows the size, a moving bar; then the real progress.
            if (progress == null) androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 4.dp), color = AppColors.Accent)
            else androidx.compose.material3.LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), color = AppColors.Accent)
        }
        com.example.michi.translate.TranslationService.PackState.Failed -> {
            Text("Could not download the language pack. Check your connection and try again.", color = AppColors.TextSecondary, fontSize = 13.sp)
            androidx.compose.material3.Button(onClick = { service.startPrefetch() }, modifier = Modifier.fillMaxWidth(), colors = softButtonColors(), border = softButtonBorder()) { Text("Try again") }
        }
        // Only once the packs are on the phone: the background pass cannot translate anything before.
        else -> service.prefetchProgress?.let { (done, total) ->
            if (total == 0) Text("Translating ahead in the background…", color = AppColors.TextSecondary, fontSize = 13.sp)
            else Text("Translating ahead in the background: $done / $total", color = AppColors.TextSecondary, fontSize = 13.sp)
        }
    }

    if (picking) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { picking = false },
            title = { Text("Language") },
            text = {
                Column {
                    OutlinedTextField(
                        value = query, onValueChange = { query = it }, singleLine = true,
                        modifier = Modifier.fillMaxWidth(), label = { Text("Search a language") }
                    )
                    Spacer(Modifier.height(8.dp))
                    val matches = com.example.michi.translate.Languages.ranked.filter {
                        query.isBlank() || it.name.contains(query.trim(), true) || it.nativeName.contains(query.trim(), true)
                    }
                    androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 380.dp)) {
                        items(matches.size) { i ->
                            val language = matches[i]
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    picking = false
                                    if (language.code == service.targetCode) return@clickable
                                    if (language.code == "en") service.setTarget("en") else confirming = language
                                }.padding(vertical = 12.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Each language in its own language (never translated); the English name is only a small search hint.
                                androidx.compose.material3.Text(language.nativeName, color = AppColors.TextPrimary, modifier = Modifier.weight(1f), fontWeight = if (language.code == service.targetCode) androidx.compose.ui.text.font.FontWeight.Bold else null)
                                if (language.name != language.nativeName) androidx.compose.material3.Text(language.name, color = AppColors.TextSecondary, fontSize = 12.sp)
                            }
                        }
                        if (matches.isEmpty()) item { Text("No language found.", color = AppColors.TextSecondary, modifier = Modifier.padding(8.dp)) }
                    }
                    Text("Sorted from the most to the least spoken in the world.",
                        color = AppColors.TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                }
            },
            confirmButton = { TextButton(onClick = { picking = false }) { Text("Close") } }
        )
    }
    confirming?.let { language ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirming = null },
            title = { Row { Text("Use "); androidx.compose.material3.Text("${language.nativeName}?") } },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Clear but calm: a soft note, not an alarm.
                    val note = androidx.compose.ui.graphics.Color(0xFFB7791F)
                    Row(
                        Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                            .background(note.copy(alpha = 0.12f)).padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Outlined.Info, contentDescription = null,
                            tint = note, modifier = Modifier.padding(top = 1.dp).size(18.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Meanings will be machine-translated", color = AppColors.TextPrimary, fontSize = 14.sp,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                            Text("Some Japanese nuance can get lost. English is best for learning.", color = AppColors.TextSecondary, fontSize = 13.sp, lineHeight = 18.sp)
                        }
                    }
                    Text("One-time download, about 30 MB per pack.", color = AppColors.TextSecondary, fontSize = 12.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    confirming = null
                    service.setTarget(language.code)
                }) { Text("Use "); androidx.compose.material3.Text(language.nativeName) }
            },
            dismissButton = { TextButton(onClick = { confirming = null }) { Text("Keep current") } }
        )
    }
}

/** Soft, see-through buttons for the settings pages: the theme's accent as a light tint, text in the normal colour. */
@Composable
internal fun softButtonColors() = androidx.compose.material3.ButtonDefaults.buttonColors(
    containerColor = AppColors.Accent.copy(alpha = 0.14f),
    contentColor = AppColors.TextPrimary
)

@Composable
internal fun softButtonBorder() = androidx.compose.foundation.BorderStroke(1.dp, AppColors.Accent.copy(alpha = 0.45f))

/** A review-list limit, saved when the field is left or Done is pressed (at least 1, 50 by default). */
@Composable
private fun ReviewLimitField(label: String, key: String, prefs: android.content.SharedPreferences, modifier: Modifier) {
    var text by remember { mutableStateOf(prefs.getInt(key, 50).toString()) }
    fun commit() {
        val value = text.toIntOrNull()?.coerceAtLeast(1) ?: prefs.getInt(key, 50)
        text = value.toString()
        prefs.edit().putInt(key, value).apply()
    }
    // The name above the box (inside its outline "Expressions" did not fit).
    Column(modifier) {
        Text(label, fontSize = 13.sp, color = AppColors.TextSecondary, maxLines = 1)
        OutlinedTextField(
            value = text,
            onValueChange = { raw -> text = raw.filter(Char::isDigit).take(6) },
            modifier = Modifier.fillMaxWidth().onFocusChanged { if (!it.isFocused) commit() },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { commit() }),
            singleLine = true
        )
    }
}
