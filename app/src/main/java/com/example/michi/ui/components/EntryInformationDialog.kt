package com.example.michi.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import com.example.michi.translate.translated
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import com.example.michi.translate.Text
import com.example.michi.translate.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.selection.SelectionContainer
import com.example.michi.data.model.MichiWord
import com.example.michi.data.model.WordReadingMeaning

/**
 * Shared dictionary entry dialog. All entry-information launch points use this same
 * scrollable layout and preserve the reading-to-meaning grouping from the dictionary DB.
 */
@Composable
fun EntryInformationDialog(
    word: MichiWord,
    onDismiss: () -> Unit,
    onSrsChange: (Int) -> Unit,
    onToggleGhost: () -> Unit
) {
    // The entry as it is now: after Ghost / the SRS picker the buttons show the new state at once, wherever the dialog was opened from.
    var shown by androidx.compose.runtime.remember(word) { androidx.compose.runtime.mutableStateOf(word) }
    val liveRepository = (androidx.compose.ui.platform.LocalContext.current.applicationContext as com.example.michi.MichiApp).wordRepository
    fun refresh() { liveRepository.getWordById(shown.id)?.let { shown = it } }
    val single = singleReadingSetting()
    val first = shown
    val groups = first.readingMeanings.let { if (single) it.take(1) else it }.ifEmpty {
        if (!first.reading.isNullOrBlank()) {
            listOf(
                WordReadingMeaning(
                    first.reading,
                    first.meaningEn.orEmpty()
                        .split(Regex("""\s*[;；]\s*"""))
                        .map(String::trim)
                        .filter(String::isNotBlank)
                )
            )
        } else emptyList()
    }

    val context = androidx.compose.ui.platform.LocalContext.current
    val examples = androidx.compose.runtime.remember(shown.id) {
        runCatching {
            (context.applicationContext as com.example.michi.MichiApp).wordRepository.getExampleSentences(shown.id)
        }.getOrNull().orEmpty()
    }
    var showExamples by androidx.compose.runtime.remember(shown.id) { androidx.compose.runtime.mutableStateOf(false) }
    var analysisSentence by androidx.compose.runtime.remember(shown.id) { androidx.compose.runtime.mutableStateOf<com.example.michi.data.repository.ReadingSentence?>(null) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current

    // For the button beside each reading.
    var voice by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<android.speech.tts.TextToSpeech?>(null) }
    androidx.compose.runtime.DisposableEffect(Unit) {
        var engine: android.speech.tts.TextToSpeech? = null
        engine = android.speech.tts.TextToSpeech(context) { status ->
            if (status == android.speech.tts.TextToSpeech.SUCCESS) engine?.let {
                runCatching { com.example.michi.data.repository.configureMichiTts(context, it) }
                voice = it
            }
        }
        onDispose { engine?.stop(); engine?.shutdown(); voice = null }
    }
    @androidx.compose.runtime.Composable
    fun ReadingLine(label: String, reading: String) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, fontWeight = FontWeight.SemiBold)
            androidx.compose.material3.Icon(
                androidx.compose.material.icons.Icons.AutoMirrored.Filled.VolumeUp,
                com.example.michi.translate.UiText.of("Play"),
                tint = com.example.michi.ui.theme.AppColors.TextSecondary,
                modifier = Modifier.padding(start = 6.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .clickable { com.example.michi.data.repository.safeSpeakMichiTts(voice, reading, "entry-${shown.id}-${reading.hashCode()}", context) }
                    .padding(4.dp).size(16.dp)
            )
        }
    }
    // What looks like this word or its kanji, shown in the same box.
    val similar by androidx.compose.runtime.produceState(emptyList<Pair<com.example.michi.data.repository.LookalikeKanji, List<com.example.michi.data.repository.LookalikeKanji>>>(), shown.text) {
        val app = context.applicationContext as com.example.michi.MichiApp
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { app.kanjiLookalikeRepository.similarTo(shown.text) }.getOrDefault(emptyList())
        }
    }
    var showSimilar by androidx.compose.runtime.remember(shown.id) { androidx.compose.runtime.mutableStateOf(false) }
    var pickingLevel by androidx.compose.runtime.remember(shown.id) { androidx.compose.runtime.mutableStateOf(false) }
    // One window for both the entry and the sentence analysis: opening a second dialog window on top of the
    // first one blinked for a few frames, while changing what one window shows is immediate.
    androidx.compose.ui.window.Dialog(
        onDismissRequest = { if (analysisSentence != null) analysisSentence = null else if (showSimilar) showSimilar = false else onDismiss() },
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        val selected = analysisSentence
        if (selected != null) {
            Column(Modifier.fillMaxSize().background(com.example.michi.ui.theme.AppColors.Paper)) {
                // The usual top bar (home, search, music, settings), closing this popup first.
                val actions = com.example.michi.navigation.LocalTopBarActions.current
                if (actions != null) AppTopBar(
                    onHomeClick = { analysisSentence = null; onDismiss(); actions.home() },
                    onSettingsClick = { analysisSentence = null; onDismiss(); actions.settings() },
                    onSearchClick = { analysisSentence = null; onDismiss(); actions.search() }
                )
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    com.example.michi.ui.screens.review.ReviewSentenceAnalysisScreen(
                        sentence = selected,
                        subtitle = shown.text,
                        wordRepository = (context.applicationContext as com.example.michi.MichiApp).wordRepository,
                        onBack = { analysisSentence = null }
                    )
                }
            }
        } else Box(
            // A tap beside the card closes it.
            Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { onDismiss() } }.safeDrawingPadding().padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth().pointerInput(Unit) { detectTapGestures { } },
                shape = AlertDialogDefaults.shape,
                color = AlertDialogDefaults.containerColor,
                tonalElevation = AlertDialogDefaults.TonalElevation
            ) {
                Column(Modifier.padding(24.dp)) {
                    ProvideTextStyle(MaterialTheme.typography.headlineSmall) {
                        Text(if (showSimilar) "Similar kanji" else "Entry information", color = AlertDialogDefaults.titleContentColor)
                    }
                    Spacer(Modifier.height(16.dp))
                    Box(Modifier.weight(1f, fill = false)) {
                        CompositionLocalProvider(LocalContentColor provides AlertDialogDefaults.textContentColor) {
                            ProvideTextStyle(MaterialTheme.typography.bodyMedium) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                  if (showSimilar) SimilarKanji(similar) else {
                                  SelectionContainer {
                                      Column(
                                          modifier = Modifier.fillMaxWidth(),
                                          verticalArrangement = Arrangement.spacedBy(7.dp)
                                      ) {
                                          Text(
                                              "${shown.text}  ·  ${shown.jlptLevel?.name ?: "SP / unclassified"}",
                                              fontWeight = FontWeight.SemiBold
                                          )
                                          if (groups.isEmpty()) {
                                              Text("Reading: —")
                                              Text("Meaning: ${com.example.michi.translate.translatedMeaning(shown.meaningEn, shown.id).ifBlank { "—" }}")
                                          } else {
                                              groups.forEachIndexed { index, group ->
                                                  Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                      ReadingLine(if (groups.size > 1) "Reading ${index + 1}: ${group.reading}"
                                                          else "Reading: ${group.reading}", group.reading)
                                                      if (group.meanings.isEmpty()) {
                                                          Text("Meaning: —")
                                                      } else {
                                                          group.meanings.forEach { meaning ->
                                                              Text("• ${com.example.michi.translate.translatedMeaning(meaning, shown.id)}")
                                                          }
                                                      }
                                                  }
                                              }
                                          }
                                          // Only when some meaning above comes from Google: the bundled ones need no credit.
                                          if ((if (groups.isEmpty()) listOfNotNull(shown.meaningEn) else groups.flatMap { it.meanings })
                                                  .any { it.isNotBlank() && com.example.michi.translate.MeaningText.lookup(shown.id, it) == null }
                                          ) com.example.michi.translate.GoogleTranslateCredit()
                                          Text("Type: ${shown.kind}")
                                          Text("SRS level: ${shown.srs}")
                                          Text("Review status: ${if (shown.inReview) "in review" else "not in review"}")
                                          Text("Classification: ${shown.jlptLevel?.name ?: "SP / unclassified"}")
                                      }
                                  }
                                  if (similar.isNotEmpty()) TextButton(onClick = { showSimilar = true }) { Text("Similar kanji ▸") }
                                  // Outside the selection container so that holding a sentence opens its analysis instead of selecting text.
                                  if (examples.isNotEmpty()) {
                                      Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                          TextButton(onClick = { showExamples = !showExamples }) {
                                              Text(if (showExamples) "Hide examples ▴" else "Show ${examples.size} example sentence${if (examples.size > 1) "s" else ""} ▾")
                                          }
                                          if (showExamples) {
                                              com.example.michi.translate.GoogleTranslateCredit()   // the sentences' translations
                                              Text(
                                                  "Hold a sentence to see its analysis",
                                                  color = com.example.michi.ui.theme.AppColors.TextSecondary,
                                                  fontSize = androidx.compose.ui.unit.TextUnit(12f, androidx.compose.ui.unit.TextUnitType.Sp)
                                              )
                                              // A shorter hold than the system default (0.5 s).
                                              val base = androidx.compose.ui.platform.LocalViewConfiguration.current
                                              val quick = androidx.compose.runtime.remember(base) {
                                                  object : androidx.compose.ui.platform.ViewConfiguration by base {
                                                      override val longPressTimeoutMillis: Long get() = 250L
                                                  }
                                              }
                                              androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalViewConfiguration provides quick) {
                                                  examples.forEach { example ->
                                                      Column(
                                                          modifier = Modifier
                                                              .fillMaxWidth()
                                                              .pointerInput(example.sentenceJa) {
                                                                  detectTapGestures(onLongPress = {
                                                                      haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                                                      val repo = (context.applicationContext as com.example.michi.MichiApp).wordRepository
                                                                      analysisSentence = repo.getExampleSentenceAnalysis(shown.id, example.sentenceJa)
                                                                          ?: com.example.michi.data.repository.ReadingSentence(
                                                                              id = "entry-example-${shown.id}-${example.sentenceJa.hashCode()}",
                                                                              text = example.sentenceJa,
                                                                              translationEn = example.sentenceEn,
                                                                              annotations = emptyList()
                                                                          )
                                                                  })
                                                              },
                                                          verticalArrangement = Arrangement.spacedBy(1.dp)
                                                      ) {
                                                          Text(example.sentenceJa, fontWeight = FontWeight.Medium)
                                                          Text(
                                                              translated(example.sentenceEn),
                                                              color = com.example.michi.ui.theme.AppColors.TextSecondary,
                                                              fontSize = androidx.compose.ui.unit.TextUnit(13f, androidx.compose.ui.unit.TextUnitType.Sp)
                                                          )
                                                      }
                                                  }
                                              }
                                          }
                                      }
                                  }
                                  }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                        if (showSimilar) TextButton(onClick = { showSimilar = false }) { Text("Back") }
                        else Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            TextButton(onClick = { pickingLevel = true }) { Text("SRS level") }
                            TextButton(onClick = { onToggleGhost(); refresh() }) {
                                Text(if (shown.rawReviewLevel.name == "GHOSTED") "Unghost" else "Ghost")
                            }
                            TextButton(onClick = onDismiss) { Text("Close") }
                        }
                    }
                }
            }
        }
    }

    if (pickingLevel) {
        val repository = (context.applicationContext as com.example.michi.MichiApp).wordRepository
        SrsPickerDialog(shown.text, shown.srs, repository::delayText,
            onPick = { onSrsChange(it); refresh(); pickingLevel = false }, onDismiss = { pickingLevel = false })
    }
}

/** The look-alikes of a word, or of each of its kanji: large enough to tell them apart, with reading and meaning. */
@androidx.compose.runtime.Composable
private fun SimilarKanji(groups: List<Pair<com.example.michi.data.repository.LookalikeKanji, List<com.example.michi.data.repository.LookalikeKanji>>>) {
    val colors = com.example.michi.ui.theme.AppColors
    @androidx.compose.runtime.Composable
    fun Line(k: com.example.michi.data.repository.LookalikeKanji, main: Boolean) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
            androidx.compose.material3.Text(k.text, modifier = Modifier.widthIn(min = 64.dp), maxLines = 1,
                fontSize = androidx.compose.ui.unit.TextUnit(if (k.text.length > 2) 24f else 34f, androidx.compose.ui.unit.TextUnitType.Sp),
                fontWeight = FontWeight.Medium, color = if (main) colors.Accent else colors.TextPrimary)
            Column(Modifier.padding(start = 12.dp)) {
                androidx.compose.material3.Text(k.reading, color = colors.TextSecondary, fontSize = androidx.compose.ui.unit.TextUnit(13f, androidx.compose.ui.unit.TextUnitType.Sp))
                Text(com.example.michi.translate.translatedMeaning(k.meaning, k.id), fontSize = androidx.compose.ui.unit.TextUnit(15f, androidx.compose.ui.unit.TextUnitType.Sp))
            }
        }
    }
    groups.forEach { (one, others) ->
        Line(one, main = true)
        others.forEach { Line(it, main = false) }
        Spacer(Modifier.height(8.dp))
    }
}
