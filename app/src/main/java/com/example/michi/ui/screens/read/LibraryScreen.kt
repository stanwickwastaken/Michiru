// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.screens.read

import com.example.michi.ui.tutorial.tutorialTarget
import androidx.compose.foundation.gestures.drag
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.geometry.Rect
import androidx.compose.foundation.layout.requiredSize
import kotlinx.coroutines.launch
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.michi.data.repository.LibrarySection
import com.example.michi.data.repository.ReadingStory
import com.example.michi.translate.Text
import com.example.michi.translate.translated
import com.example.michi.translate.TextButton
import androidx.compose.material3.Text as PlainText

/** The library look: warm dark wood, brass and paper, whatever the app theme is. */
internal object LibraryLook {
    val WoodTop = Color(0xFF2C1B11)
    val WoodBottom = Color(0xFF170D07)
    val PlankTop = Color(0xFF8A5E39)
    val PlankFace = Color(0xFF5E3D24)
    val Gold = Color(0xFFE9CB86)
    val Cream = Color(0xFFF4E9D2)
    val CreamDim = Color(0xFFD8C8A6)
    val Ink = Color(0xFF2B2118)
    val Paper = Color(0xFFF3E8D0)
}

internal enum class LibrarySort(val label: String) {
    SHELF("Original order"), LAST_READ("Last read first"), TITLE("A to Z"), PROGRESS("Unfinished first"), PAGES_DESC("Most pages first"), PAGES_ASC("Fewest pages first")
}

/** The shelf search, kept while the app runs so that leaving the library and coming back does not clear it. */
internal object LibrarySearch {
    var open = false
    var query = ""
}

/** 0 = N5 ... 4 = N1, 5 = unknown. */
internal fun levelRank(level: String?): Int = when (level?.lowercase()?.removePrefix("up_to_")) {
    "n5" -> 0
    "n4" -> 1
    "n3" -> 2
    "n2" -> 3
    "n1" -> 4
    else -> 5
}

internal fun levelName(rank: Int): String = when (rank) { 0 -> "N5"; 1 -> "N4"; 2 -> "N3"; 3 -> "N2"; 4 -> "N1"; else -> "" }

/** "Up to N4": the hardest level among the stories of a section. */
internal fun sectionLevelLabel(section: LibrarySection, story: (String) -> ReadingStory?): String {
    if (section.mine) return "Your text"
    levelRank(section.level).takeIf { it < 5 }?.let { return "Up to ${levelName(it)}" }
    val top = section.storyIds.mapNotNull { story(it)?.learningLevel }.map(::levelRank).filter { it < 5 }.maxOrNull() ?: return ""
    return "Up to ${levelName(top)}"
}

private fun sectionRank(section: LibrarySection, story: (String) -> ReadingStory?): Int =
    levelRank(section.level).takeIf { it < 5 } ?: section.storyIds.mapNotNull { story(it)?.learningLevel }.map(::levelRank).filter { it < 5 }.maxOrNull() ?: 5

/**
 * Lets a page paint under the (transparent) navigation bar: the host pads the page above the bar, so the page
 * measures itself taller by the bar's height and its background (wood, book colour) continues underneath.
 */
@Composable
internal fun Modifier.extendIntoNavigationBar(): Modifier {
    val extra = WindowInsets.navigationBars.getBottom(LocalDensity.current)
    return this.layout { measurable, constraints ->
        val placeable = measurable.measure(constraints.copy(minHeight = constraints.maxHeight + extra, maxHeight = constraints.maxHeight + extra))
        layout(placeable.width, constraints.maxHeight) { placeable.place(0, 0) }
    }
}

/** Wood panelling behind the whole library, with faint grain. */
internal fun Modifier.woodBackground(): Modifier = this.drawBehind {
    drawRect(Brush.verticalGradient(listOf(LibraryLook.WoodTop, LibraryLook.WoodBottom)))
    val grain = Color(0xFFFFFFFF).copy(alpha = 0.025f)
    var y = 0f
    var i = 0
    while (y < size.height) {
        drawLine(grain, Offset(0f, y), Offset(size.width, y + (if (i % 2 == 0) 3f else -3f)), strokeWidth = 1.2f)
        y += 22f + (i % 3) * 9f
        i++
    }
    // A soft light from the top, like a reading lamp.
    drawRect(Brush.radialGradient(listOf(LibraryLook.Gold.copy(alpha = 0.10f), Color.Transparent), center = Offset(size.width * 0.5f, 0f), radius = size.width * 0.9f))
}

// ---------------------------------------------------------------------------------------------------------------
// The shelves

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LibraryPage(
    sections: List<LibrarySection>,
    story: (String) -> ReadingStory?,
    readIds: Set<String>,
    lastOpened: (String) -> Long,
    sort: LibrarySort,
    onSort: (LibrarySort) -> Unit,
    levelFilter: Int?,                    // 0 = "up to N5" ... 4 = "up to N1", null = all
    onLevelFilter: (Int?) -> Unit,
    searching: Boolean,
    onSearching: (Boolean) -> Unit,
    query: String,
    onQuery: (String) -> Unit,
    onOpen: (LibrarySection) -> Unit,
    onImport: () -> Unit,
    lastStory: ReadingStory?,             // the story opened last: a button brings you back to it
    onContinue: () -> Unit,
    isStarted: (LibrarySection) -> Boolean,      // some of the book was read or opened
    onReset: (LibrarySection) -> Unit,           // forget the progress of a book
    onReadAll: (LibrarySection) -> Unit,         // mark every part of a book as read
    onResetAll: () -> Unit,                      // forget the progress of every book (asked twice)
    listState: androidx.compose.foundation.lazy.LazyListState,
    bounds: HashMap<String, androidx.compose.ui.layout.LayoutCoordinates>,   // each cover on the shelf (read when needed): the book flies from/to there
    hiddenId: String?                                             // the book that is open right now is not drawn on its shelf
) {
    var sortMenu by remember { mutableStateOf(false) }
    var resetStep by rememberSaveable { mutableStateOf(0) }     // 0 none, 1 first question, 2 second question
    if (resetStep > 0) androidx.compose.material3.AlertDialog(
        onDismissRequest = { resetStep = 0 },
        title = { Text(if (resetStep == 1) "Reset all books?" else "Are you really sure?") },
        text = {
            if (resetStep == 1) Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("Every book goes back to unread: read marks, open pages and page markers are cleared.")
                // A paragraph of its own, so it is not read past.
                Text(
                    "Only a save file can bring your progress back. To make one first: Settings → Your data.",
                    fontWeight = FontWeight.Bold, color = Color(0xFFC0392B)
                )
            } else Text("Do you have your save file? Without it, your reading progress is lost for good.")
        },
        confirmButton = {
            TextButton(onClick = { if (resetStep == 1) resetStep = 2 else { resetStep = 0; onResetAll() } }) {
                Text(if (resetStep == 1) "Continue" else "Reset everything", color = Color(0xFFC0392B))
            }
        },
        dismissButton = { TextButton(onClick = { resetStep = 0 }) { Text("Cancel") } }
    )
    val ordered = remember(sections, sort, readIds, query, levelFilter, searching) {
        var normal = sections.filter { !it.mine }
        levelFilter?.let { wanted -> normal = normal.filter { sectionRank(it, story) == wanted } }
        val q = query.trim()
        if (searching && q.isNotEmpty()) {
            normal = normal.filter { section ->
                section.title.contains(q, true) || section.titleEn.contains(q, true) || section.summary.contains(q, true) ||
                    section.storyIds.any { id -> story(id)?.let { it.title.contains(q, true) || it.titleTranslationEn?.contains(q, true) == true } == true }
            }
        }
        val sorted = when (sort) {
            LibrarySort.SHELF -> normal
            LibrarySort.LAST_READ -> normal.sortedByDescending { s -> s.storyIds.maxOfOrNull(lastOpened) ?: 0L }
            LibrarySort.TITLE -> normal.sortedBy { it.titleEn.lowercase() }
            LibrarySort.PROGRESS -> normal.sortedBy { s -> if (s.storyIds.isNotEmpty() && s.storyIds.all { it in readIds }) 1 else 0 }
            LibrarySort.PAGES_DESC -> normal.sortedByDescending { it.storyIds.size }
            LibrarySort.PAGES_ASC -> normal.sortedBy { it.storyIds.size }
        }
        // Your own books always come first, whatever the sorting (they follow the search, not the level filter).
        sections.filter { it.mine && levelFilter == null && (!searching || q.isEmpty() || it.storyIds.any { id -> story(id)?.title?.contains(q, true) == true }) } + sorted
    }
    Box(Modifier.fillMaxSize()) {
    Box(Modifier.fillMaxSize().extendIntoNavigationBar().woodBackground())
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 4.dp, top = 14.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                PlainText("図書館", color = LibraryLook.Gold, fontSize = 30.sp, fontWeight = FontWeight.Bold, fontFamily = com.example.michi.ui.theme.JapaneseFont.serif)
                Text("The library · choose a book", color = LibraryLook.CreamDim, fontSize = 13.sp, maxLines = 1, softWrap = false)
            }
            androidx.compose.material3.IconButton(onClick = { resetStep = 1 }, modifier = Modifier.size(34.dp)) {
                androidx.compose.material3.Icon(Icons.Filled.RestartAlt, contentDescription = com.example.michi.translate.UiText.of("Reset all books"), tint = LibraryLook.CreamDim)
            }
            androidx.compose.material3.IconButton(onClick = { onSearching(!searching); if (searching) onQuery("") }, modifier = Modifier.size(34.dp)) {
                androidx.compose.material3.Icon(Icons.Filled.Search, contentDescription = com.example.michi.translate.UiText.of("Search a story"), tint = if (searching) LibraryLook.Gold else LibraryLook.CreamDim)
            }
            Box {
                PlainText(translated(sort.label), color = LibraryLook.Gold, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { sortMenu = true }.padding(horizontal = 6.dp, vertical = 9.dp))
                DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                    // "Most pages first" is one entry; choosing it again flips it to "Fewest pages first" and back.
                    LibrarySort.values().filter { it != LibrarySort.PAGES_ASC }.forEach { option ->
                        val isPages = option == LibrarySort.PAGES_DESC
                        val shown = if (isPages && sort == LibrarySort.PAGES_ASC) LibrarySort.PAGES_ASC else option
                        DropdownMenuItem(text = { Text(shown.label) }, onClick = {
                            onSort(when {
                                isPages && sort == LibrarySort.PAGES_DESC -> LibrarySort.PAGES_ASC
                                isPages && sort == LibrarySort.PAGES_ASC -> LibrarySort.PAGES_DESC
                                else -> option
                            })
                            sortMenu = false
                        })
                    }
                }
            }
        }
        if (searching) {
            OutlinedTextField(
                value = query, onValueChange = onQuery, singleLine = true,
                placeholder = { Text("Search a book or a story", color = LibraryLook.CreamDim) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = LibraryLook.Cream, unfocusedTextColor = LibraryLook.Cream,
                    focusedBorderColor = LibraryLook.Gold, unfocusedBorderColor = LibraryLook.Gold.copy(alpha = 0.4f), cursorColor = LibraryLook.Gold
                ),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().onGloballyPositioned { bounds["__list"] = it },
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            // The level filters and the import card scroll away with the shelves instead of staying on screen.
            // Books finished (every part read) out of all on the shelves; it scrolls away with the list.
            item(key = "read-count") {
                val finished = sections.count { book -> book.storyIds.isNotEmpty() && book.storyIds.all { it in readIds } }
                PlainText(translated("$finished / ${sections.size} books read"), color = LibraryLook.Gold.copy(alpha = 0.85f), fontSize = 12.sp,
                    modifier = Modifier.padding(start = 4.dp, bottom = 4.dp))
            }
            item(key = "filters") {
        // "Up to N5" ... "Up to N1": show only the books of that level.
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val chips = listOf<Pair<String, Int?>>("All" to null) + (0..4).map { levelName(it) to it }
            chips.forEach { (label, rank) ->
                val on = levelFilter == rank
                PlainText(
                    translated(label), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                    color = if (on) LibraryLook.Ink else LibraryLook.Cream,
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                        .background(if (on) LibraryLook.Gold else LibraryLook.Cream.copy(alpha = 0.10f))
                        .border(1.dp, LibraryLook.Gold.copy(alpha = if (on) 0f else 0.35f), RoundedCornerShape(14.dp))
                        .clickable { onLevelFilter(rank) }.padding(vertical = 6.dp)
                )
            }
        }
            }
            item(key = "import") {
                Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val card = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(LibraryLook.Cream.copy(alpha = 0.10f))
                        .border(1.dp, LibraryLook.Gold.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                    if (lastStory != null) {
                        Row(card.clickable(onClick = onContinue).padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                            PlainText("▶", color = LibraryLook.Gold, fontSize = 18.sp)
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text("Continue reading", color = LibraryLook.Cream, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                PlainText(translated(lastStory.titleTranslationEn?.takeIf { it.isNotBlank() } ?: lastStory.title), color = LibraryLook.CreamDim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    Row(card.clickable(onClick = onImport).padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                        PlainText("＋", color = LibraryLook.Gold, fontSize = 20.sp)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("Import a story", color = LibraryLook.Cream, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text("Paste Japanese text", color = LibraryLook.CreamDim, fontSize = 11.sp)
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
            if (ordered.isEmpty()) item(key = "none") { Text("No book matches.", color = LibraryLook.CreamDim, modifier = Modifier.padding(8.dp)) }
            item(key = "tutorial") { com.example.michi.ui.tutorial.TutorialPlace("library") }
            items(ordered.chunked(3), key = { row -> row.first().id }) { row ->
                Shelf {
                    row.forEach { section ->
                        Box(Modifier.weight(1f)) {
                            var menu by remember(section.id) { mutableStateOf(false) }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                if (!section.storyIds.all { it in readIds }) {
                                    DropdownMenuItem(text = { Text("Mark as read") }, onClick = { menu = false; onReadAll(section) })
                                }
                                if (isStarted(section)) {
                                    DropdownMenuItem(text = { Text("Reset progress") }, onClick = { menu = false; onReset(section) })
                                }
                            }
                            BookCover(
                                section, story, readIds, onClick = { onOpen(section) },
                                onLongClick = { menu = true },
                                hidden = hiddenId == section.id,
                                modifier = Modifier.onGloballyPositioned { bounds[section.id] = it }
                                    .then(if (section.id == ordered.firstOrNull()?.id) Modifier.tutorialTarget("library.book") else Modifier)
                            )
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
    }
}

/** One row of books standing on a wooden plank. */
@Composable
private fun Shelf(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = 16.dp).drawBehind {
            val plankHeight = 14.dp.toPx()
            val top = size.height - plankHeight
            drawRect(Color.Black.copy(alpha = 0.35f), Offset(0f, top + plankHeight * 0.7f), Size(size.width, plankHeight * 0.9f))   // shadow below
            drawRect(Brush.verticalGradient(listOf(LibraryLook.PlankTop, LibraryLook.PlankFace), startY = top, endY = top + plankHeight), Offset(0f, top), Size(size.width, plankHeight))
            drawRect(Color.White.copy(alpha = 0.18f), Offset(0f, top), Size(size.width, 1.5f))
        }.padding(bottom = 13.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Bottom,
        content = content
    )
}

/** A book: coloured cloth cover with a darker spine, a gold frame, the kanji in the middle and the title below. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookCover(section: LibrarySection, story: (String) -> ReadingStory?, readIds: Set<String>, onClick: () -> Unit, hidden: Boolean = false, modifier: Modifier = Modifier, onLongClick: (() -> Unit)? = null) {
    val base = Color(0xFF000000.toInt() or section.hue.toInt())
    val dark = lerp(base, Color.Black, 0.45f)
    val light = lerp(base, Color.White, 0.14f)
    val shape = RoundedCornerShape(topStart = 3.dp, topEnd = 9.dp, bottomEnd = 9.dp, bottomStart = 3.dp)
    val total = section.storyIds.size
    val done = section.storyIds.count { it in readIds }
    val label = sectionLevelLabel(section, story)
    Box(
        modifier.fillMaxWidth().graphicsLayer { alpha = if (hidden) 0f else 1f }.aspectRatio(PAGE_ASPECT).clip(shape)
            .background(Brush.horizontalGradient(0f to dark, 0.11f to dark, 0.115f to base, 1f to light))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        // Gold frame and spine lines.
        Box(Modifier.fillMaxSize().padding(start = 16.dp, top = 7.dp, end = 7.dp, bottom = 7.dp).border(1.dp, LibraryLook.Gold.copy(alpha = 0.55f), RoundedCornerShape(5.dp)))
        Box(Modifier.padding(start = 9.dp).width(1.dp).fillMaxSize().background(LibraryLook.Gold.copy(alpha = 0.35f)))
        Column(Modifier.fillMaxSize().padding(start = 21.dp, end = 11.dp, top = 12.dp, bottom = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (label.isNotEmpty()) {
                // Stamped in the same gold as the frame: small capitals between two hairlines, like a series title.
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f).height(1.dp).background(LibraryLook.Gold.copy(alpha = 0.45f)))
                    PlainText(
                        translated(label).uppercase(), color = LibraryLook.Gold.copy(alpha = 0.95f), fontSize = 8.sp,
                        fontFamily = com.example.michi.ui.theme.JapaneseFont.serif, fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.2.sp, maxLines = 1, softWrap = false, modifier = Modifier.padding(horizontal = 5.dp)
                    )
                    Box(Modifier.weight(1f).height(1.dp).background(LibraryLook.Gold.copy(alpha = 0.45f)))
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                PlainText(section.glyph, color = LibraryLook.Gold.copy(alpha = 0.85f), fontSize = 34.sp, fontFamily = com.example.michi.ui.theme.JapaneseFont.serif, fontWeight = FontWeight.Bold)
            }
            PlainText(
                translated(section.titleEn), color = LibraryLook.Cream, fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis
            )
            PlainText(
                translated(if (total == 1) "$done / 1 story" else "$done / $total stories"), color = LibraryLook.CreamDim, fontSize = 10.sp,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
        // A ribbon bookmark for every book you have finished.
        if (total > 0 && done == total) {
            Canvas(Modifier.align(Alignment.TopStart).padding(start = 22.dp).size(width = 12.dp, height = 32.dp)) {
                val notch = size.height * 0.82f
                val p = Path().apply {
                    moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width, size.height); lineTo(size.width / 2f, notch); lineTo(0f, size.height); close()
                }
                drawPath(p, Color(0xFFB3302F))
                // A thin gold thread just inside the edges, following the swallow tail.
                val inset = 1.5.dp.toPx()
                val thread = Path().apply {
                    moveTo(inset, 0f); lineTo(inset, size.height - inset * 2.2f)
                    lineTo(size.width / 2f, notch - inset * 1.4f)
                    lineTo(size.width - inset, size.height - inset * 2.2f); lineTo(size.width - inset, 0f)
                }
                drawPath(thread, LibraryLook.Gold, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.8.dp.toPx()))
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------
// Inside a book: a real book standing on the wood. It opens on its own (its cover swings around the spine),
// the first left page is the description, then come the stories two by two. Swipe to turn pages in 3D.

/** Where the book stands: shared with the library, so the chosen cover can fly to exactly this place. */
internal class BookGeometry(val pageW: androidx.compose.ui.unit.Dp, val pageH: androidx.compose.ui.unit.Dp, val top: androidx.compose.ui.unit.Dp)

internal const val PAGE_ASPECT = 0.66f
private val NeutralButton = Color(0xFF6E655A)   // the same warm grey on every book
/** A page that must not be seen but must stay ready: the renderer skips anything below 0.001, so this still keeps its texture warm. */
private const val HIDDEN_ALPHA = 0.004f
internal val BOOK_HEADER = 56.dp
internal val BOOK_CAPTION = 46.dp
internal val BOOK_TITLE = 0.dp           // nothing is shown around the book any more

internal fun bookGeometry(w: androidx.compose.ui.unit.Dp, h: androidx.compose.ui.unit.Dp): BookGeometry {
    val areaH = h - BOOK_HEADER - BOOK_TITLE - 24.dp
    val pageW = minOf((w - 28.dp) / 2, (areaH - BOOK_CAPTION) * 0.88f * PAGE_ASPECT)
    val pageH = pageW / PAGE_ASPECT
    return BookGeometry(pageW, pageH, BOOK_HEADER + BOOK_TITLE + (areaH - (pageH + BOOK_CAPTION)) / 2)
}

@Composable
internal fun SectionPage(
    section: LibrarySection,
    stories: List<ReadingStory>,          // in the section's own, fixed order
    readIds: Set<String>,
    readingIds: Set<String>,
    label: String,
    startPage: Int,                       // 0 = closed book, k = open on the k-th pair of pages
    animateIn: Boolean,                   // coming from the shelf: it flies to the middle and opens on its own
    shelfOf: () -> androidx.compose.ui.geometry.Rect?,   // where this book's cover stands on the shelf (window coordinates)
    pageOrigin: Offset,                   // where this page starts in the window
    viewportTopOf: () -> Float?,          // top of the shelf's visible area (the book flies behind the header above it)
    onSettled: (Boolean) -> Unit,         // true once the book fills the page: the shelves under it need not be drawn any more
    onPage: (Int) -> Unit,
    backEnabled: Boolean,
    onBack: () -> Unit,
    onOpenStory: (ReadingStory) -> Unit,
    onMarkRead: (ReadingStory) -> Unit,
    onMarkReading: (ReadingStory) -> Unit,
    onMarkUnread: (ReadingStory) -> Unit,
    onDelete: ((ReadingStory) -> Unit)? = null,
    closeNow: Boolean = false             // the book closes and returns to its shelf on its own, after a moment to see it
) {
    com.example.michi.ui.tutorial.TutorialPlace("book")
    val base = Color(0xFF000000.toInt() or section.hue.toInt())
    // Pages: 0 the description, 1..n the stories. If the last story fills a right-hand page the next move shows the back of the book
    // at once; if a right-hand page is left, it carries the 終 symbol. The back is one block (a left page, nothing on its right),
    // like the closed front: the book is recentred on it.
    val contentPages = stories.size + 1
    val backIndex = if (contentPages % 2 == 0) contentPages else contentPages + 1      // always even: a left-hand page
    val lastSpreadIdx = backIndex / 2
    val savedSpread = startPage - 1                  // -1 = closed
    var k by remember(section.id) { mutableIntStateOf(if (animateIn) -1 else savedSpread.coerceAtMost(lastSpreadIdx)) }
    var dir by remember(section.id) { mutableIntStateOf(1) }
    var flip by remember(section.id) { mutableFloatStateOf(0f) }
    var busy by remember(section.id) { mutableStateOf(false) }
    // The cover swings alone (coverMode 1: opening onto spread coverSpread, 2: closing over the current spread): no page turns in between.
    var coverMode by remember(section.id) { mutableIntStateOf(0) }
    var coverSpread by remember(section.id) { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    var shelfRaw by remember(section.id) { mutableStateOf(if (animateIn) shelfOf() else null) }   // window coordinates
    val zoom = remember(section.id) { androidx.compose.animation.core.Animatable(if (shelfRaw != null) 0f else 1f) }
    var closing by remember(section.id) { mutableStateOf(false) }
    var clipTop by remember(section.id) { mutableFloatStateOf(viewportTopOf() ?: 0f) }
    fun allowed(d: Int) = if (d > 0) k < lastSpreadIdx else k >= 0
    suspend fun turn(target: Float, ms: Int = 780) {
        busy = true
        val from = flip
        androidx.compose.animation.core.animate(from, target, animationSpec = androidx.compose.animation.core.tween((ms * kotlin.math.abs(target - from)).toInt().coerceAtLeast(ms / 3), easing = androidx.compose.animation.core.FastOutSlowInEasing)) { v, _ -> flip = v }
        if (target >= 1f) {
            when (coverMode) {
                1 -> k = coverSpread
                2 -> k = -1
                else -> k += dir
            }
            coverMode = 0
            if (!closing) onPage(k + 1)
        }
        if (k < 0) dir = 1                  // a closed book is always opened forwards
        flip = 0f
        busy = false
    }
    fun finish(target: Float) { scope.launch { turn(target) } }
    // Leave the book: its cover closes over the current page, and the book shrinks back into its shelf slot, all in one movement.
    // The page you were on is kept: opening the book again brings you back to it.
    fun closeAndReturn() {
        if (closing) return
        closing = true
        scope.launch {
            androidx.compose.runtime.snapshotFlow { busy }.first { !it }      // a page turning (or the book opening) finishes first
            if (k >= 0) onPage(k + 1)                                          // and the page you ended on is the one remembered
            shelfRaw = shelfOf()
            clipTop = viewportTopOf() ?: 0f
            kotlinx.coroutines.coroutineScope {
                // As if all the pages closed at once: the cover comes back over the page you are on.
                launch { if (k >= 0) { coverSpread = k; coverMode = 2; dir = 1; turn(1f, 700) } }
                if (shelfRaw != null) launch { zoom.animateTo(0f, androidx.compose.animation.core.tween(700, easing = androidx.compose.animation.core.FastOutSlowInEasing)) }
            }
            onBack()
        }
    }
    androidx.activity.compose.BackHandler(enabled = backEnabled) { closeAndReturn() }
    // The slider under the book: pages flip by one after the other, very fast, until the chosen part is on show.
    var scrubTarget by remember(section.id) { mutableIntStateOf(-1) }
    LaunchedEffect(section.id) {
        androidx.compose.runtime.snapshotFlow { Triple(scrubTarget, k, busy) }.collect { (target, at, isBusy) ->
            if (target >= 0 && at >= 0 && !isBusy && !closing) {
                if (at == target) scrubTarget = -1
                else { coverMode = 0; dir = if (target > at) 1 else -1; turn(1f, if (kotlin.math.abs(target - at) > 2) 55 else 100) }
            }
        }
    }
    LaunchedEffect(closeNow) {
        if (closeNow) {
            kotlinx.coroutines.delay(450)
            closeAndReturn()
        }
    }
    val close by androidx.compose.runtime.rememberUpdatedState({ closeAndReturn() })
    LaunchedEffect(zoom) { androidx.compose.runtime.snapshotFlow { zoom.value >= 1f }.collect { onSettled(it) } }
    androidx.compose.runtime.DisposableEffect(section.id) { onDispose { onSettled(false) } }
    LaunchedEffect(section.id) {
        if (animateIn) {
            dir = 1
            // Let the pages be composed and rasterised first: motion starting on a heavy frame is what makes it stutter.
            repeat(3) { androidx.compose.runtime.withFrameNanos { } }
            // It flies to the middle, grows and opens straight onto the page you were on, all in one movement.
            coverSpread = savedSpread.coerceIn(0, lastSpreadIdx); coverMode = 1
            kotlinx.coroutines.coroutineScope {
                launch { zoom.animateTo(1f, androidx.compose.animation.core.tween(700, easing = androidx.compose.animation.core.FastOutSlowInEasing)) }
                launch { turn(1f, 760) }
            }
        }
    }

    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        val geo = bookGeometry(maxWidth, maxHeight)
        val density = LocalDensity.current
        val pageWPx = with(density) { geo.pageW.toPx() }
        val maxWidthPx = constraints.maxWidth.toFloat()
        val coverW = (maxWidth - 48.dp) / 3      // the width of a cover on the shelf
        val bookTopPx = with(density) { geo.top.toPx() }
        val bookBottomPx = bookTopPx + pageWPx / PAGE_ASPECT
        // Pages turn with a swipe anywhere at the book's height, also beside the book.
        Box(Modifier.fillMaxSize().pointerInput(k, busy, pageWPx, bookTopPx) {
            var total = 0f
            var onBook = false
            detectHorizontalDragGestures(
                onDragStart = { total = 0f; onBook = it.y in bookTopPx..bookBottomPx; if (onBook) scrubTarget = -1 },
                onHorizontalDrag = { change, dx ->
                    if (onBook && !busy && !closing) {
                        total += dx
                        val d = if (total < 0) 1 else -1
                        if (allowed(d)) { dir = d; flip = (kotlin.math.abs(total) / (pageWPx * 0.8f)).coerceIn(0f, 1f) } else flip = 0f
                        change.consume()
                    }
                },
                onDragEnd = { if (onBook && !busy && flip > 0f) finish(if (flip > 0.35f) 1f else 0f) },
                onDragCancel = { if (onBook && !busy && flip > 0f) finish(0f) }
            )
        }) {
        Box(Modifier.fillMaxSize().extendIntoNavigationBar().graphicsLayer { alpha = zoom.value; compositingStrategy = CompositingStrategy.ModulateAlpha }.woodBackground().pointerInput(bookTopPx, bookBottomPx) {
            // A tap above or below the book puts it back on its shelf, like the back arrow. A swipe does not.
            awaitEachGesture {
                val down = awaitFirstDown()
                val up = waitForUpOrCancellation() ?: return@awaitEachGesture
                val still = (up.position - down.position).getDistance() <= viewConfiguration.touchSlop
                if (still && down.position.y !in bookTopPx..bookBottomPx) close()
            }
        })
        Row(Modifier.fillMaxWidth().height(BOOK_HEADER).graphicsLayer { alpha = zoom.value; compositingStrategy = CompositingStrategy.ModulateAlpha }.padding(start = 6.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.IconButton(onClick = { closeAndReturn() }) {
                androidx.compose.material3.Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = com.example.michi.translate.UiText.of("Back to the library"), tint = LibraryLook.Gold)
            }
        }
        // What each page index shows: -2 nothing, -1 the cover, 0 the description, 1.. the stories, beyond: blank paper.
        val coverScale = geo.pageW / coverW       // the cover is drawn at shelf size and scaled: the pages share its corners
        val spine = 3.dp * coverScale
        val free = 9.dp * coverScale
        val face: @Composable (Int) -> Unit = { i ->
            // Pages are rounded like the cover: small corners at the spine, wide ones on the free edge.
            val shape = if (i % 2 == 0) RoundedCornerShape(topStart = free, bottomStart = free, topEnd = spine, bottomEnd = spine)
                else RoundedCornerShape(topStart = spine, bottomStart = spine, topEnd = free, bottomEnd = free)
            // Offscreen: the page is rasterised once and the turning only moves that texture (no text or gradient is redrawn per frame).
            Box(Modifier.fillMaxSize().clip(shape).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            when {
                i < -1 -> {}
                i == -1 -> {
                    // The same cover as on the shelf, drawn at the shelf's size and scaled up: it never looks different.
                    Box(Modifier.fillMaxSize()) {
                        Box(Modifier.requiredSize(coverW, coverW / PAGE_ASPECT).graphicsLayer {
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                            scaleX = pageWPx / with(density) { coverW.toPx() }; scaleY = scaleX
                        }) { BookCover(section, { id -> stories.firstOrNull { it.id == id } }, readIds, onClick = {}) }
                    }
                }
                i == 0 -> DescriptionPage(section, stories.size, label, base)
                i in 1..stories.size -> {
                    val story = stories[i - 1]
                    val status = when { story.id in readingIds -> "reading"; story.id in readIds -> "read"; else -> "normal" }
                    BookPage(i, stories.size > 1, story, status, base, i % 2 == 0, onOpenStory, onMarkRead, onMarkReading, onMarkUnread, onDelete)
                }
                i == backIndex -> BackCoverPage(base)
                i > backIndex -> {}
                else -> Box(Modifier.fillMaxSize().background(lerp(LibraryLook.Paper, base, 0.10f)), contentAlignment = Alignment.Center) {
                    // The spare right-hand page after the last story carries the symbol.
                    if (i == stories.size + 1) PlainText("終", color = base.copy(alpha = 0.3f), fontSize = 44.sp, fontFamily = com.example.michi.ui.theme.JapaneseFont.serif)
                }
            }
            }
        }
        // Sideways shift that centres a lone cover: the front is a right page (shift left), the back a left page (shift right).
        fun shiftOf(spread: Int) = when { spread < 0 -> -pageWPx / 2f; spread >= lastSpreadIdx -> pageWPx / 2f; else -> 0f }
        val forward = dir > 0 || coverMode != 0
        fun flapAngle() = when (coverMode) { 2 -> (1f - flip) * 180f; else -> flip * 180f }
        val showBack by remember(section.id) { androidx.compose.runtime.derivedStateOf { flapAngle() >= 90f } }
        // The book: two pages side by side, shifted so that the closed cover is centred. While it flies it stays behind the header.
        Box(Modifier.fillMaxSize().drawWithContent {
            val z = zoom.value
            if (z < 1f) clipRect(top = ((clipTop - pageOrigin.y) * (1f - z)).coerceAtLeast(0f)) { this@drawWithContent.drawContent() } else drawContent()
        }) {
        Box(
            Modifier.size(width = geo.pageW * 2, height = geo.pageH)
                .graphicsLayer {
                    // One transform for the whole book: from its place on the shelf (zoom 0) to the middle of the page (zoom 1).
                    val z = zoom.value
                    val r = shelfRaw?.translate(-pageOrigin)
                    val shift = when (coverMode) {
                        1 -> shiftOf(-1) + (shiftOf(coverSpread) - shiftOf(-1)) * flip
                        2 -> shiftOf(coverSpread) + (shiftOf(-1) - shiftOf(coverSpread)) * flip
                        else -> shiftOf(k) + (shiftOf(k + dir) - shiftOf(k)) * flip
                    }
                    val s0 = if (r != null) r.width / pageWPx else 1f
                    val sc = s0 + (1f - s0) * z
                    val finalX = (maxWidthPx - 2f * pageWPx) / 2f
                    val topPx = with(density) { geo.top.toPx() }
                    val ox0 = if (r != null) r.left - s0 * pageWPx / 2f else finalX
                    val oy0 = if (r != null) r.top else topPx
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                    scaleX = sc; scaleY = sc
                    translationX = ox0 + (finalX - ox0) * z + sc * shift
                    translationY = oy0 + (topPx - oy0) * z
                }
        ) {
            val pageModifier = Modifier.size(width = geo.pageW, height = geo.pageH)
            // Underneath: the pages that show once the flap has turned (or stay while the cover swings alone).
            val cm = coverMode
            val cs = coverSpread
            val leftUnder = if (cm != 0) -2 else if (forward) 2 * k else 2 * k - 2
            val rightUnder = if (cm != 0) 2 * cs + 1 else if (forward) 2 * k + 3 else 2 * k + 1
            Box(pageModifier.align(Alignment.CenterStart).graphicsLayer { alpha = if (cm != 0 || forward || flip > 0f) 1f else HIDDEN_ALPHA; compositingStrategy = CompositingStrategy.ModulateAlpha }) { face(leftUnder) }
            Box(pageModifier.align(Alignment.CenterEnd).graphicsLayer {
                alpha = when (cm) { 1 -> if (flip > 0f) 1f else HIDDEN_ALPHA; 2 -> if (flip < 1f) 1f else HIDDEN_ALPHA; else -> if (!forward || flip > 0f) 1f else HIDDEN_ALPHA }
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }) { face(rightUnder) }
            // The page being turned (or the cover): front face, then (past 90 degrees) its back face, mirrored back to readable.
            Box(
                pageModifier.align(if (forward) Alignment.CenterEnd else Alignment.CenterStart)
                    .graphicsLayer {
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(if (forward) 0f else 1f, 0.5f)
                        val angle = flapAngle()
                        rotationY = if (forward) -angle else angle
                        cameraDistance = 18f * density.density
                    }
                    .then(if (k == -1 && cm == 0 && forward && !busy) Modifier.clickable { dir = 1; finish(1f) } else Modifier)
            ) {
                val front = if (cm != 0) -1 else if (forward) 2 * k + 1 else 2 * k
                val back = if (cm != 0) 2 * cs else if (forward) 2 * k + 2 else 2 * k - 1
                // Both faces stay composed and rasterised: showing the back at 90 degrees is only a change of opacity,
                // so no page has to be built in the middle of the turn. The hidden face is also placed underneath:
                // a transparent page still receives taps, and on top it opened the next (or previous) part.
                Box(Modifier.fillMaxSize().onTop { !showBack }.graphicsLayer { alpha = if (showBack) HIDDEN_ALPHA else 1f; compositingStrategy = CompositingStrategy.ModulateAlpha }) { face(front) }
                Box(Modifier.fillMaxSize().onTop { showBack }.graphicsLayer { rotationY = 180f; alpha = if (showBack) 1f else HIDDEN_ALPHA; compositingStrategy = CompositingStrategy.ModulateAlpha }) { face(back) }
                Box(Modifier.fillMaxSize().onTop(2f) { true }.graphicsLayer { alpha = (kotlin.math.sin(Math.toRadians(flapAngle().toDouble())).toFloat() * 0.30f).coerceIn(0f, 0.3f); compositingStrategy = CompositingStrategy.ModulateAlpha }.background(Color.Black))
            }
        }
        }
        // Right below the book: which parts are on the pages, and a slider to run through the whole book. Nothing while the cover page is showing.
        if (k >= 0 || coverMode != 0) Column(
            Modifier.fillMaxWidth().offset(y = geo.top + geo.pageH + 4.dp).height(BOOK_CAPTION - 4.dp).graphicsLayer { alpha = zoom.value; compositingStrategy = CompositingStrategy.ModulateAlpha },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val lastSpread = lastSpreadIdx
            val shown = if (k < 0) savedSpread.coerceIn(0, lastSpread) else k
            // The back of the book: nothing under it.
            if (shown >= lastSpread) return@Column
            val first = (2 * shown).coerceAtLeast(1)
            val last = minOf(2 * shown + 1, stories.size)
            Text(
                when {
                    shown == 0 -> "Part 1 of ${stories.size}"
                    last > first -> "Parts $first–$last of ${stories.size}"
                    else -> "Part $first of ${stories.size}"
                },
                color = LibraryLook.Cream, fontSize = 13.sp, fontWeight = FontWeight.SemiBold
            )
            // The dots are also a bar: slide a finger along them and the pages turn as fast as you go.
            var barW by remember(section.id) { mutableFloatStateOf(1f) }
            val dotCount = lastSpread          // the last spread is the back of the book: it has no dot
            Row(
                horizontalArrangement = Arrangement.spacedBy(9.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 2.dp).height(26.dp)
                    .onSizeChanged { barW = it.width.toFloat().coerceAtLeast(1f) }
                    .pointerInput(lastSpread, dotCount) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            fun pick(x: Float) { if (!closing && k >= 0) scrubTarget = (x / barW * dotCount).toInt().coerceIn(0, dotCount - 1) }
                            pick(down.position.x)
                            drag(down.id) { change -> pick(change.position.x); change.consume() }
                        }
                    }
                    .padding(horizontal = 14.dp)
            ) {
                repeat(dotCount) { i -> Box(Modifier.size(if (i == shown) 8.dp else 5.dp).clip(CircleShape).background(if (i == shown) LibraryLook.Gold else LibraryLook.Cream.copy(alpha = 0.3f))) }
            }
        }
        }
    }
}

/** Draws (and hit-tests) this box above its siblings while [top] is true; read at placement time only, without recomposing. */
private fun Modifier.onTop(level: Float = 1f, top: () -> Boolean): Modifier = this.layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width, placeable.height) { placeable.place(0, 0, zIndex = if (top()) level else 0f) }
}

/** "Book animation" off: no book, just the parts of the book listed on its colour. Light on resources. */
@Composable
internal fun SimpleSectionPage(
    section: LibrarySection,
    stories: List<ReadingStory>,
    readIds: Set<String>,
    readingIds: Set<String>,
    label: String,
    onBack: () -> Unit,
    onOpenStory: (ReadingStory) -> Unit,
    onMarkRead: (ReadingStory) -> Unit,
    onMarkReading: (ReadingStory) -> Unit,
    onMarkUnread: (ReadingStory) -> Unit,
    onDelete: ((ReadingStory) -> Unit)? = null
) {
    val base = Color(0xFF000000.toInt() or section.hue.toInt())
    val accent = lerp(base, Color.Black, 0.25f)
    Column(Modifier.fillMaxSize().extendIntoNavigationBar().background(Brush.verticalGradient(listOf(lerp(base, Color.Black, 0.50f), lerp(base, Color.Black, 0.80f))))) {
        Row(Modifier.fillMaxWidth().height(BOOK_HEADER).padding(start = 6.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.IconButton(onClick = onBack) {
                androidx.compose.material3.Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = com.example.michi.translate.UiText.of("Back to the library"), tint = LibraryLook.Gold)
            }
            Column(Modifier.weight(1f)) {
                PlainText(section.title, color = LibraryLook.Gold, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = com.example.michi.ui.theme.JapaneseFont.serif, maxLines = 1)
                Text(section.titleEn, color = LibraryLook.Cream, fontSize = 13.sp)
            }
            if (label.isNotEmpty()) PlainText(translated(label), color = LibraryLook.Ink, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(LibraryLook.Gold).padding(horizontal = 8.dp, vertical = 3.dp))
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item(key = "about") {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(lerp(LibraryLook.Paper, base, 0.22f)).padding(14.dp)) {
                    Text(section.summary, color = LibraryLook.Ink, fontSize = 14.sp, lineHeight = 20.sp)
                }
            }
            // The level is shown on a part only when the book mixes levels: otherwise it is already in the header.
            val mixedLevels = stories.map { levelRank(it.learningLevel) }.distinct().size > 1
            items(stories.withIndex().toList(), key = { it.value.id }) { (index, story) ->
                val status = when { story.id in readingIds -> "reading"; story.id in readIds -> "read"; else -> "normal" }
                var menu by remember(story.id) { mutableStateOf(false) }
                val paper = lerp(LibraryLook.Paper, base, 0.10f)
                val statusColor = if (status == "read") Color(0xFFC9A227) else Color(0xFF3F86C6)
                Box {
                    Row(
                        Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min).clip(RoundedCornerShape(12.dp)).background(paper)
                            .combinedClickable(onClick = { onOpenStory(story) }, onLongClick = { menu = true })
                    ) {
                        // A strip on the left: the colour of the book, or the reading mark.
                        Box(Modifier.fillMaxHeight().width(7.dp).background(if (status == "normal") accent else statusColor))
                        Row(Modifier.weight(1f).padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (stories.size > 1) PlainText(
                                "${index + 1}", color = accent.copy(alpha = 0.55f), fontSize = 26.sp, fontWeight = FontWeight.Bold,
                                fontFamily = com.example.michi.ui.theme.JapaneseFont.serif, modifier = Modifier.widthIn(min = 28.dp)
                            )
                            Column(Modifier.weight(1f)) {
                                PlainText(translated(story.titleTranslationEn?.takeIf { it.isNotBlank() } ?: story.title), color = accent, fontSize = 17.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold, fontFamily = com.example.michi.ui.theme.JapaneseFont.serif)
                                story.summary?.takeIf { it.isNotBlank() }?.let {
                                    Text(it, color = LibraryLook.Ink.copy(alpha = 0.85f), fontSize = 13.sp, lineHeight = 18.sp, maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                                }
                                if (status != "normal" || mixedLevels) Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (mixedLevels) StoryLevelBadge(story)
                                    if (status != "normal") Text(
                                        if (status == "read") "Read ✓" else com.example.michi.translate.UiText.inContext("Reading", "status"), fontSize = 12.sp, fontWeight = FontWeight.Bold,
                                        color = if (status == "read") LibraryLook.Ink else Color.White,
                                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(if (status == "read") Color(0xFFE6BE3A) else Color(0xFF2F6FA8)).padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        if (status != "normal") DropdownMenuItem(text = { Text("Mark as not reading") }, onClick = { onMarkUnread(story); menu = false })
                        if (status != "reading") DropdownMenuItem(text = { Text("Mark as currently reading") }, onClick = { onMarkReading(story); menu = false })
                        if (status != "read") DropdownMenuItem(text = { Text("Mark as read") }, onClick = { onMarkRead(story); menu = false })
                        if (onDelete != null) DropdownMenuItem(text = { Text("Delete this story") }, onClick = { onDelete(story); menu = false })
                    }
                }
            }
        }
    }
}

/** The back of the book: no text, just the cloth, the gold frame and a small ornament, like the cover seen from behind (spine on its right). */
@Composable
private fun BackCoverPage(base: Color) {
    val dark = lerp(base, Color.Black, 0.40f)
    val light = lerp(base, Color.White, 0.14f)
    Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to light, 0.915f to base, 0.92f to dark, 1f to dark))) {
        Box(Modifier.fillMaxSize().padding(start = 8.dp, top = 8.dp, end = 18.dp, bottom = 8.dp).border(1.dp, LibraryLook.Gold.copy(alpha = 0.55f), RoundedCornerShape(5.dp)))
        Box(Modifier.fillMaxSize().padding(start = 16.dp, top = 16.dp, end = 26.dp, bottom = 16.dp).border(1.dp, LibraryLook.Gold.copy(alpha = 0.25f), RoundedCornerShape(4.dp)))
        Column(Modifier.fillMaxSize().padding(end = 18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Box(Modifier.fillMaxWidth(0.4f).height(1.dp).background(LibraryLook.Gold.copy(alpha = 0.45f)))
            PlainText("❖", color = LibraryLook.Gold.copy(alpha = 0.6f), fontSize = 34.sp, modifier = Modifier.padding(vertical = 10.dp))
            Box(Modifier.fillMaxWidth(0.4f).height(1.dp).background(LibraryLook.Gold.copy(alpha = 0.45f)))
        }
    }
}

/** The first left page of an open book: what the book is about, set apart from the story pages. */
@Composable
private fun DescriptionPage(section: LibrarySection, count: Int, label: String, base: Color) {
    val accent = lerp(base, Color.Black, 0.30f)
    Box(Modifier.fillMaxSize().background(lerp(LibraryLook.Paper, base, 0.22f)).border(1.dp, accent.copy(alpha = 0.35f))) {
        Column(Modifier.fillMaxSize().padding(start = 12.dp, end = 20.dp, top = 12.dp, bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            PlainText(section.title, color = accent, fontSize = 15.sp, fontFamily = com.example.michi.ui.theme.JapaneseFont.serif, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            PlainText(translated(section.titleEn), color = LibraryLook.Ink.copy(alpha = 0.7f), fontSize = 11.sp, textAlign = TextAlign.Center)
            Box(Modifier.padding(vertical = 8.dp).fillMaxWidth(0.6f).height(1.dp).background(accent.copy(alpha = 0.5f)))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                PlainText(translated(section.summary), color = LibraryLook.Ink, fontSize = 12.sp, lineHeight = 17.sp)
            }
            Spacer(Modifier.height(6.dp))
            PlainText(
                translated(listOf(label, if (count == 1) "1 story" else "$count parts").filter { it.isNotEmpty() }.joinToString(" · ")),
                color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold
            )
        }
    }
}

/** The JLPT level of a story (N5 green to N1 red); nothing when unknown. */
@Composable
private fun StoryLevelBadge(story: ReadingStory) {
    val rank = levelRank(story.learningLevel)
    if (rank >= 5) return
    val badge = lerp(Color(0xFFDDF1D5), Color(0xFFFFDADA), rank / 4f)
    PlainText(levelName(rank), color = Color(0xFF202124), fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(5.dp)).background(badge).padding(horizontal = 6.dp, vertical = 2.dp))
}

/** One page of the open book: a story with its sum-up. Tap to read, long-press for the reading marks. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookPage(
    number: Int,
    numbered: Boolean,
    story: ReadingStory,
    status: String,
    base: Color,
    leftPage: Boolean,
    onOpen: (ReadingStory) -> Unit,
    onMarkRead: (ReadingStory) -> Unit,
    onMarkReading: (ReadingStory) -> Unit,
    onMarkUnread: (ReadingStory) -> Unit,
    onDelete: ((ReadingStory) -> Unit)?
) {
    var menu by remember(story.id) { mutableStateOf(false) }
    val paper = lerp(LibraryLook.Paper, base, 0.10f)
    val accent = lerp(base, Color.Black, 0.25f)
    Box(Modifier.fillMaxSize().drawBehind {
        drawRect(paper)
        // The shadow of the fold in the middle of the book.
        val fold = 22.dp.toPx()
        val x = if (leftPage) size.width - fold else 0f
        drawRect(
            Brush.horizontalGradient(if (leftPage) listOf(Color.Transparent, Color.Black.copy(alpha = 0.18f)) else listOf(Color.Black.copy(alpha = 0.18f), Color.Transparent), startX = x, endX = x + fold),
            Offset(x, 0f), Size(fold, size.height)
        )
    }.combinedClickable(onClick = { onOpen(story) }, onLongClick = { menu = true })) {
        Column(Modifier.fillMaxSize().padding(start = if (leftPage) 10.dp else 16.dp, end = if (leftPage) 16.dp else 10.dp, top = 10.dp, bottom = 10.dp)) {
            // Only the English title: the Japanese one is on the story itself.
            PlainText(translated(story.titleTranslationEn?.takeIf { it.isNotBlank() } ?: story.title), color = accent, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, fontFamily = com.example.michi.ui.theme.JapaneseFont.serif)
            Box(Modifier.padding(vertical = 6.dp).fillMaxWidth().height(1.dp).background(accent.copy(alpha = 0.3f)))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Text(story.summary?.takeIf { it.isNotBlank() } ?: "Tap to read.", color = LibraryLook.Ink.copy(alpha = 0.9f), fontSize = 12.5.sp, lineHeight = 17.sp)
            }
            Spacer(Modifier.height(6.dp))
            // The button is centred on the page; the part's number sits on the page's outer side.
            Box(Modifier.fillMaxWidth()) {
                if (numbered) {
                    Box(Modifier.align(if (leftPage) Alignment.CenterStart else Alignment.CenterEnd).size(26.dp).clip(CircleShape).background(accent),
                        contentAlignment = Alignment.Center) {
                        PlainText("$number", color = LibraryLook.Gold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
                // The same room on both sides, so the button stays in the middle.
                Box(Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = 32.dp).clip(RoundedCornerShape(8.dp)).background(NeutralButton).padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center) {
                    PlainText(
                        translated(when (status) { "reading" -> "Resume"; "read" -> "Again ✓"; else -> "Read" }),
                        color = LibraryLook.Cream, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 1
                    )
                }
            }
        }
        if (status == "read") Box(Modifier.align(Alignment.TopEnd).padding(top = 0.dp, end = if (leftPage) 24.dp else 14.dp).size(width = 12.dp, height = 26.dp).background(Color(0xFFB3302F)))
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            if (status != "normal") DropdownMenuItem(text = { Text("Mark as not reading") }, onClick = { onMarkUnread(story); menu = false })
            if (status != "reading") DropdownMenuItem(text = { Text("Mark as currently reading") }, onClick = { onMarkReading(story); menu = false })
            if (status != "read") DropdownMenuItem(text = { Text("Mark as read") }, onClick = { onMarkRead(story); menu = false })
            if (onDelete != null) DropdownMenuItem(text = { Text("Delete this story") }, onClick = { onDelete(story); menu = false })
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------
// Importing your own story

/** A window of its own: write or paste Japanese, and it becomes a story (plain text; the translation comes when you open it). */
@Composable
internal fun ImportStoryDialog(onDismiss: () -> Unit, onAdd: (title: String, text: String) -> Unit) {
    var title by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxSize().woodBackground().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PlainText("＋ 新しい本", color = LibraryLook.Gold, fontSize = 24.sp, fontWeight = FontWeight.Bold, fontFamily = com.example.michi.ui.theme.JapaneseFont.serif)
            Text(
                "Write or paste Japanese. It is kept exactly as you write it: no word analysis. Opening the story translates each sentence into your language.",
                color = LibraryLook.CreamDim, fontSize = 13.sp
            )
            val colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = LibraryLook.Cream, unfocusedTextColor = LibraryLook.Cream,
                focusedBorderColor = LibraryLook.Gold, unfocusedBorderColor = LibraryLook.Gold.copy(alpha = 0.4f),
                focusedLabelColor = LibraryLook.Gold, unfocusedLabelColor = LibraryLook.CreamDim, cursorColor = LibraryLook.Gold
            )
            OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title (optional)") }, singleLine = true, colors = colors, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                value = text, onValueChange = { text = it }, label = { Text("Japanese text") }, colors = colors,
                modifier = Modifier.fillMaxWidth().weight(1f)
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
                TextButton(onClick = onDismiss) { Text("Cancel", color = LibraryLook.CreamDim) }
                androidx.compose.material3.Button(
                    onClick = { onAdd(title, text) }, enabled = text.isNotBlank(),
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = LibraryLook.Gold, contentColor = LibraryLook.Ink)
                ) { Text("Add to my books") }
            }
        }
    }
}
