package com.example.michi.ui.screens.kana

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.produceState
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.example.michi.translate.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import com.example.michi.translate.Text
import com.example.michi.translate.translatedMeaning
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.michi.data.kana.KanaText
import com.example.michi.data.repository.KanjiLookalikeRepository
import com.example.michi.data.repository.KanjiLookalikeRepository.Box as ListBox
import com.example.michi.data.repository.LookalikeKanji
import com.example.michi.ui.components.MichiCard
import com.example.michi.ui.components.SegmentedTabs
import com.example.michi.ui.components.SubScreenHeader
import com.example.michi.ui.theme.AppColors

private val HitGreen = Color(0xFF2E9E5B)
private val MissRed = Color(0xFFB74645)

/** In the order they are shown; null is the whole dataset. */
private val SOURCES = listOf(ListBox.ENCOUNTERED, ListBox.STRUGGLING, ListBox.KNOWN, null)

private fun sourceLabel(b: ListBox?) = b?.label ?: "All"

/** The four sources as boxes: how many kanji on top, the name small underneath. */
@Composable
private fun SourceBoxes(counts: Map<ListBox?, Int>, selected: ListBox?, onSelect: (ListBox?) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        SOURCES.forEach { box ->
            val on = box == selected
            Column(
                Modifier.weight(1f)
                    .background(if (on) AppColors.Header else AppColors.CardBackground, RoundedCornerShape(12.dp))
                    .border(1.dp, AppColors.CardBorder, RoundedCornerShape(12.dp))
                    .clickable { onSelect(box) }
                    .padding(vertical = 8.dp, horizontal = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("${counts[box] ?: 0}", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = if (on) Color.White else AppColors.TextPrimary)
                Text(sourceLabel(box), fontSize = 11.sp, color = if (on) Color.White else AppColors.TextSecondary, textAlign = TextAlign.Center, maxLines = 1)
            }
        }
    }
}

/**
 * Tell look-alike kanji apart. A prompt (meaning and reading) is shown with the whole group; the user taps
 * the matching kanji and sees at once if it was right. Right answers go straight to Known, misses to
 * Struggling. Practice can draw from the whole dataset or from one saved list.
 */
@Composable
fun KanjiLookalikeScreen(repository: KanjiLookalikeRepository, onBack: () -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    var version by remember { mutableIntStateOf(0) }   // bumps after every change so counts and lists refresh
    // Prepared at app start: shown at once; the review list is checked again in the background (new kanji added since).
    val ready by produceState(repository.loaded, repository) {
        if (!value) { withContext(Dispatchers.Default) { repository.preload() }; value = true }
        else { withContext(Dispatchers.Default) { repository.syncEncountered() }; version++ }
    }
    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        SubScreenHeader("Look-alike kanji", onBack)
        Column(Modifier.padding(horizontal = 16.dp)) {
            SegmentedTabs(listOf("Practice", "My lists"), tab, { tab = it })
        }
        Spacer(Modifier.height(10.dp))
        if (!ready) {
            Text("Loading…", color = AppColors.TextSecondary, modifier = Modifier.padding(16.dp))
        } else if (tab == 0) Practice(repository, version) { version++ } else Lists(repository, version) { version++ }
    }
}

@Composable
private fun Practice(repository: KanjiLookalikeRepository, version: Int, onAnswered: () -> Unit) {
    var source by remember { mutableStateOf(SOURCES.first()) }   // starts with the kanji the user has met
    var seed by remember { mutableIntStateOf(0) }
    var picked by remember { mutableStateOf<String?>(null) }
    val counts = remember(version) { repository.counts() }

    val item = remember(source, seed) {
        repository.itemsIn(source).randomOrNull()
    }
    // The list was empty and has been filled since (kanji newly added to the reviews).
    LaunchedEffect(version) { if (item == null) seed++ }
    val choices = remember(item) { item?.second?.shuffled().orEmpty() }

    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SourceBoxes(counts, source) { source = it; picked = null; seed++ }
        if (item == null) {
            MichiCard(Modifier.fillMaxWidth()) {
                Text(
                    if (source == null) "No kanji groups available yet."
                    else "Nothing in your ${sourceLabel(source)} list yet. Pick another source above.",
                    color = AppColors.TextSecondary
                )
            }
            return@Column
        }
        val target = item.first
        MichiCard(Modifier.fillMaxWidth()) {
            Text("Tap the kanji that matches", color = AppColors.TextSecondary, fontSize = 13.sp)
            Spacer(Modifier.height(6.dp))
            Text(translatedMeaning(target.meaning, target.id).ifBlank { "—" }, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = AppColors.TextPrimary)
            if (target.reading.isNotBlank()) Text(target.reading, fontSize = 17.sp, color = AppColors.TextSecondary)
        }
        val answered = picked != null
        choices.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max)) {
                row.forEach { k ->
                    val isTarget = k.text == target.text
                    val chosenWrong = answered && picked == k.text && !isTarget
                    val showGreen = answered && isTarget
                    val color = if (showGreen) HitGreen else if (chosenWrong) MissRed else AppColors.CardBorder
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(
                                if (showGreen) Color(0x332E9E5B) else if (chosenWrong) Color(0x33B74645) else AppColors.CardBackground,
                                RoundedCornerShape(14.dp)
                            )
                            .border(BorderStroke(if (showGreen || chosenWrong) 3.dp else 1.dp, color), RoundedCornerShape(14.dp))
                            .clickable(enabled = !answered) {
                                picked = k.text
                                repository.record(target.text, isTarget)
                                onAnswered()
                            }
                            .padding(vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(k.text, fontSize = fitted(48, k.text), maxLines = 1, softWrap = false, color = AppColors.TextPrimary)
                        if (answered) {
                            Text(k.reading, fontSize = 11.sp, lineHeight = 13.sp, color = AppColors.TextSecondary, textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 4.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(translatedMeaning(k.meaning, k.id), fontSize = 11.sp, lineHeight = 13.sp, color = AppColors.TextSecondary, textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 4.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        if (answered) {
            Button(onClick = { picked = null; seed++ }, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Header, contentColor = Color.White)) {
                Text("Continue", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

/** The text size for [text] in the place of a single kanji shown at [size]: smaller when a kana ending follows. */
private fun fitted(size: Int, text: String) = when (text.length) {
    1 -> size
    2 -> size * 0.78f
    3 -> size * 0.6f
    else -> size * 0.48f
}.let { it.toFloat().sp }

/** Found by the kanji itself, its reading (kana or romaji) or its English meaning. */
private fun LookalikeKanji.matches(query: String): Boolean {
    val q = query.trim().lowercase()
    if (q.isEmpty() || q in text || text.take(1) in q) return true
    return meaning.lowercase().contains(q) || KanaText.toRomaji(reading).lowercase().contains(KanaText.toRomaji(q))
}

@Composable
private fun Lists(repository: KanjiLookalikeRepository, version: Int, onChanged: () -> Unit) {
    var open by remember { mutableStateOf(SOURCES.first()) }
    var detail by remember { mutableStateOf<Pair<LookalikeKanji, List<LookalikeKanji>>?>(null) }
    val counts = remember(version) { repository.counts() }
    // Built off the main thread; the list itself is lazy so only visible rows are composed.
    val items by produceState<List<Pair<LookalikeKanji, List<LookalikeKanji>>>?>(null, open, version) {
        value = withContext(Dispatchers.Default) { repository.itemsIn(open) }
    }
    var query by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SourceBoxes(counts, open) { open = it }
        OutlinedTextField(
            value = query, onValueChange = { query = it }, singleLine = true,
            placeholder = { Text("Search", color = AppColors.TextSecondary) },
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = AppColors.TextPrimary, unfocusedTextColor = AppColors.TextPrimary,
                focusedBorderColor = AppColors.Accent, unfocusedBorderColor = AppColors.CardBorder, cursorColor = AppColors.Accent
            ),
            modifier = Modifier.fillMaxWidth()
        )
        val list = remember(items, query) { items?.filter { (kanji, _) -> kanji.matches(query) } }
        when {
            list == null -> Text("Loading…", color = AppColors.TextSecondary, modifier = Modifier.padding(8.dp))
            list.isEmpty() -> Text(if (query.isBlank()) "Nothing here yet." else "No words found", color = AppColors.TextSecondary, modifier = Modifier.padding(8.dp))
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                items(list.chunked(2), key = { it.first().first.text }) { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max)) {
                        pair.forEach { entry ->
                            val (kanji, group) = entry
                            MichiCard(Modifier.weight(1f).fillMaxHeight(), padding = 8.dp, onClick = { detail = entry }) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text(kanji.text, fontSize = fitted(40, kanji.text), maxLines = 1, softWrap = false, color = AppColors.TextPrimary)
                                    Spacer(Modifier.width(8.dp))
                                    Text(group.filter { it.text != kanji.text }.joinToString(if (kanji.text.length > 1) "  " else " ") { it.text },
                                        fontSize = 20.sp, color = AppColors.TextSecondary, textAlign = TextAlign.End,
                                        modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text(translatedMeaning(kanji.meaning, kanji.id), fontSize = 12.sp, lineHeight = 15.sp, color = AppColors.TextPrimary,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(kanji.reading, fontSize = 11.sp, lineHeight = 14.sp, color = AppColors.TextSecondary,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
    detail?.let { (kanji, group) ->
        val current = repository.box(kanji.text)
        Dialog(onDismissRequest = { detail = null }) {
            Column(
                Modifier.fillMaxWidth().background(AppColors.CardBackground, RoundedCornerShape(18.dp)).padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(kanji.text, fontSize = fitted(56, kanji.text), maxLines = 1, softWrap = false, color = AppColors.TextPrimary)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(kanji.reading, fontSize = 15.sp, color = AppColors.TextSecondary)
                        Text(translatedMeaning(kanji.meaning, kanji.id), fontSize = 14.sp, color = AppColors.TextPrimary)
                        Text("In: ${sourceLabel(current)}", fontSize = 12.sp, color = AppColors.TextSecondary)
                    }
                }
                Text("Looks like", fontSize = 13.sp, color = AppColors.TextSecondary)
                group.filter { it.text != kanji.text }.forEach { o ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(o.text, fontSize = fitted(32, o.text), color = AppColors.TextPrimary, maxLines = 1, softWrap = false, modifier = Modifier.widthIn(min = 48.dp).padding(end = 12.dp))
                        Column {
                            Text(o.reading, fontSize = 12.sp, color = AppColors.TextSecondary)
                            Text(translatedMeaning(o.meaning, o.id), fontSize = 13.sp, color = AppColors.TextPrimary)
                        }
                    }
                }
                Text("Move to", fontSize = 13.sp, color = AppColors.TextSecondary, modifier = Modifier.padding(top = 6.dp))
                ListBox.values().filter { it != current }.forEach { b ->
                    Button(onClick = { repository.move(kanji.text, b); detail = null; onChanged() },
                        modifier = Modifier.fillMaxWidth().height(46.dp), shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AppColors.Header, contentColor = Color.White)) {
                        Text(b.label, fontSize = 15.sp)
                    }
                }
            }
        }
    }
}
