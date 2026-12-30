// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.screens.grammar

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.michi.data.repository.LineScore
import com.example.michi.data.repository.PracticeSentence
import com.example.michi.data.repository.SentencePracticeRepository
import com.example.michi.data.repository.StoryLine
import com.example.michi.data.repository.WordRepository
import com.example.michi.data.repository.WritingStories
import com.example.michi.data.repository.WritingStory
import com.example.michi.translate.Text
import com.example.michi.translate.TranslationService
import com.example.michi.translate.translated
import com.example.michi.ui.components.MichiCard
import com.example.michi.ui.components.SegmentedTabs
import com.example.michi.ui.components.SubScreenHeader
import com.example.michi.ui.theme.AppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val Succeeded = Color(0xFF2E9E5B)
private val Failed = Color(0xFFD14B4B)
private val Levels = listOf("N5", "N4", "N3", "N2", "N1")

/** A story's sentence being written: what the user reads, its score so far, and where the user's own verdict goes. */
internal class StoryJudge(val prompt: String, val score: LineScore, val onJudged: (Boolean) -> Unit)

/** [texts] in the user's language: the hand-written translation, or the English put through the translator. */
@Composable
private fun inOwnLanguage(texts: Map<String, String>): String =
    WritingStories.own(texts)?.let(TranslationService::markOutput) ?: translated(WritingStories.english(texts))

@Composable
internal fun StoryScore(score: LineScore) {
    if (score.lastGood == null) { Text("Not tried yet", fontSize = 14.sp, color = AppColors.TextSecondary); return }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Failed: ${score.failed}", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (score.failed > 0) Failed else AppColors.TextSecondary)
        Text("Succeeded: ${score.succeeded}", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (score.succeeded > 0) Succeeded else AppColors.TextSecondary)
    }
}

/** Stories to write: the list by level, then a story to read in one's own language, whose sentences are written one by one. */
@Composable
internal fun WritingStoriesScreen(wordRepository: WordRepository, practice: SentencePracticeRepository, liveKana: Boolean, onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("michi_sentence_practice", android.content.Context.MODE_PRIVATE) }
    val stories by produceState<List<WritingStory>?>(null) { value = withContext(Dispatchers.IO) { WritingStories.all(context) } }
    var level by remember { mutableStateOf(prefs.getString("write_story_level", "N5") ?: "N5") }
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    var line by rememberSaveable { mutableIntStateOf(-1) }
    var version by remember { mutableIntStateOf(0) }   // a sentence was judged
    val states = com.example.michi.ui.components.kept()
    val listScroll = rememberScrollState()
    val storyScroll = remember(openId) { androidx.compose.foundation.ScrollState(0) }
    val story = stories?.firstOrNull { it.id == openId }

    if (story != null && line in story.lines.indices) {
        val it = story.lines[line]
        val sentence = remember(story.id, line) {
            PracticeSentence("", it.ja, WritingStories.english(it.text), "", vocab = it.vocab, accept = it.also, also = it.also)
        }
        val judge = StoryJudge(inOwnLanguage(it.text), WritingStories.score(context, story.id, line)) { good ->
            WritingStories.record(context, story.id, line, good); version++
        }
        WritingSession(listOf(sentence), wordRepository, practice, liveKana, judge) { line = -1; states.forget("writing.") }
        return
    }
    BackHandler { if (openId != null) openId = null else onBack() }
    if (story != null) {
        StoryPage(story, storyScroll, version, onBack = { openId = null }, onLine = { line = it })
        return
    }
    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        SubScreenHeader("Write a story", onBack)
        Column(Modifier.verticalScroll(listScroll).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SegmentedTabs(Levels, Levels.indexOf(level).coerceAtLeast(0), { level = Levels[it]; prefs.edit().putString("write_story_level", level).apply() })
            Text("Read the story, then tap a sentence to write it in Japanese.", fontSize = 14.sp, color = AppColors.TextSecondary)
            stories.orEmpty().filter { it.level == level }.forEachIndexed { i, s ->
                val good = remember(s.id, version) { s.lines.indices.count { WritingStories.score(context, s.id, it).lastGood == true } }
                MichiCard(Modifier.fillMaxWidth(), onClick = { openId = s.id }, padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            androidx.compose.material3.Text("${i + 1}.  ${inOwnLanguage(s.title)}", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = AppColors.TextPrimary)
                            androidx.compose.material3.Text(inOwnLanguage(s.about), fontSize = 13.sp, color = AppColors.TextSecondary, modifier = Modifier.padding(top = 2.dp))
                        }
                        androidx.compose.material3.Text("$good/${s.lines.size}", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 12.dp),
                            color = if (good == s.lines.size) Succeeded else AppColors.TextSecondary)
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** The whole story in the user's language. Tapping a sentence opens it; its colour tells how the last try went. */
@Composable
private fun StoryPage(story: WritingStory, scroll: androidx.compose.foundation.ScrollState, version: Int, onBack: () -> Unit, onLine: (Int) -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        SubScreenHeader("Write a story", onBack)
        Column(Modifier.verticalScroll(scroll).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            MichiCard(Modifier.fillMaxWidth(), padding = 18.dp) {
                androidx.compose.material3.Text(inOwnLanguage(story.title), fontSize = 23.sp, fontWeight = FontWeight.Bold, color = AppColors.TextPrimary)
                val paragraphs = remember(story) {
                    ArrayList<ArrayList<Pair<Int, StoryLine>>>().also { all ->
                        story.lines.forEachIndexed { i, l -> if (i == 0 || l.startsParagraph) all += arrayListOf(i to l) else all.last() += i to l }
                    }
                }
                paragraphs.forEach { paragraph ->
                    val shown = paragraph.map { (i, l) -> Triple(i, inOwnLanguage(l.text), remember(version, story.id, i) { WritingStories.score(context, story.id, i).lastGood }) }
                    val gap = if (TranslationService.targetCode in setOf("zh", "ja", "th")) "" else " "
                    val text = buildAnnotatedString {
                        shown.forEachIndexed { n, (i, sentence, good) ->
                            if (n > 0) append(gap)
                            pushStringAnnotation("line", i.toString())
                            withStyle(SpanStyle(color = when (good) { true -> Succeeded; false -> Failed; null -> AppColors.TextPrimary })) { append(sentence) }
                            pop()
                        }
                    }
                    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
                    androidx.compose.material3.Text(
                        text, fontSize = 18.sp, lineHeight = 30.sp, onTextLayout = { layout = it },
                        modifier = Modifier.fillMaxWidth().padding(top = 14.dp).pointerInput(text) {
                            detectTapGestures { point ->
                                val at = layout?.getOffsetForPosition(point) ?: return@detectTapGestures
                                text.getStringAnnotations("line", at, at).firstOrNull()?.item?.toIntOrNull()?.let(onLine)
                            }
                        }
                    )
                }
            }
            Text("Tap a sentence to write it in Japanese.", fontSize = 13.sp, color = AppColors.TextSecondary)
            Spacer(Modifier.height(24.dp))
        }
    }
}
