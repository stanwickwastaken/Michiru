package com.example.michi.ui.screens.read

import kotlinx.coroutines.flow.first
import com.example.michi.ui.tutorial.tutorialTarget
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.animation.core.VectorConverter
import com.example.michi.translate.translated
import com.example.michi.ui.components.EntryInformationDialog

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import android.speech.tts.UtteranceProgressListener
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.speech.tts.TextToSpeech
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.material3.Surface
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import com.example.michi.translate.Text
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.core.animateFloat
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.toSize
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.michi.data.model.MichiWord
import com.example.michi.data.model.MichiWordKind
import com.example.michi.data.repository.ReadingSentence
import com.example.michi.data.repository.ReadingStory
import com.example.michi.data.repository.StoryAnnotation
import com.example.michi.data.repository.StoryRepository
import com.example.michi.MichiApp
import com.example.michi.data.repository.JapaneseReadingAnalyzer
import com.example.michi.data.repository.StorySpEntry
import com.example.michi.data.repository.WordRepository
import com.example.michi.data.repository.configureMichiTts
import com.example.michi.data.repository.safeSpeakMichiTts
import com.example.michi.ui.screens.review.ReviewSentenceAnalysisScreen
import com.example.michi.ui.theme.AppColors
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

private enum class ReadPage { LIBRARY, SECTION, STORY_READER, SENTENCE_ANALYSIS }

@Composable
fun ReadScreen(wordRepository: WordRepository, isCurrentScreen: Boolean = true) {
    val context = LocalContext.current
    val storyRepository = remember(context) { (context.applicationContext as MichiApp).storyRepository }
    val libraryRepository = remember(context) { com.example.michi.data.repository.LibraryRepository(context) }
    val stories by storyRepository.storiesInMemory.collectAsState()
    val isLoadingStoryIndex by storyRepository.isLoadingStories.collectAsState()
    val storyPrefs = remember(context) { context.getSharedPreferences("michi_story_progress", Context.MODE_PRIVATE) }
    var readStoryIds by remember { mutableStateOf(storyPrefs.getStringSet("read", emptySet())?.toSet().orEmpty()) }
    var currentlyReadingIds by remember { mutableStateOf(storyPrefs.getStringSet("currently_reading", emptySet())?.toSet().orEmpty()) }
    var page by rememberSaveable { mutableStateOf(ReadPage.LIBRARY) }
    // Persist the story identity across navigation away from ReadScreen. The NavHost
    // may dispose this destination's composition while Settings or Search is visible.
    var selectedStoryId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedSectionId by rememberSaveable { mutableStateOf<String?>(null) }
    var userStories by remember { mutableStateOf(libraryRepository.userStories()) }
    var importOpen by remember { mutableStateOf(false) }
    val libraryListState = androidx.compose.foundation.lazy.rememberLazyListState()
    val shelfBounds = remember { HashMap<String, androidx.compose.ui.layout.LayoutCoordinates>() }
    var readerOrigin by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    var shelfVisible by remember { mutableStateOf(true) }   // false once an open book fills the page: the shelves under it are not drawn
    // "Mark book as read" at the end of a story: the book is shown, closes by itself and goes back to its shelf.
    var closeBook by remember { mutableStateOf(false) }
    var fromLibrary by remember { mutableStateOf(false) }   // the book was just picked on the shelf: it opens on its own
    var sort by remember {
        mutableStateOf(runCatching { LibrarySort.valueOf(storyPrefs.getString("library_sort", "SHELF") ?: "SHELF") }.getOrDefault(LibrarySort.SHELF))
    }
    // The level filter is kept across restarts; the search only while the app runs.
    var levelFilter by remember { mutableStateOf(storyPrefs.getInt("library_level_filter", -1).takeIf { it in 0..4 }) }
    var searching by remember { mutableStateOf(LibrarySearch.open) }
    var query by remember { mutableStateOf(LibrarySearch.query) }
    val userReading = remember(userStories) { userStories.associate { it.id to com.example.michi.data.repository.LibraryRepository.toReadingStory(it) } }
    val storyMap = remember(stories) { stories.associateBy { it.id } }
    fun lookup(id: String): ReadingStory? = storyMap[id] ?: userReading[id] ?: storyRepository.getStory(id)
    // The shelves and the pages of a book do not wait for the stories to be parsed: they use the cards of the library index.
    val stubs = remember(libraryRepository) { libraryRepository.sections.flatMap { it.cards }.associate { it.id to com.example.michi.data.repository.LibraryRepository.stub(it) } }
    // One stable function: the shelves and the book are not rebuilt each time this screen changes for another reason.
    val libLookup: (String) -> ReadingStory? = remember(userReading, stubs) { { id -> stubs[id] ?: userReading[id] } }   // cards only: no story is parsed for the shelves and the pages of a book
    val sections = remember(userStories) {
        libraryRepository.sections + if (userStories.isNotEmpty()) listOf(libraryRepository.mineSection(userStories)) else emptyList()
    }
    val selectedSection = sections.firstOrNull { it.id == selectedSectionId }
    // A story that is not parsed yet is read off the UI thread.
    var parsedStory by remember { mutableStateOf<Pair<String, ReadingStory?>?>(null) }
    val selectedStory = selectedStoryId?.let { id ->
        storyMap[id] ?: userReading[id] ?: storyRepository.cachedStory(id) ?: parsedStory?.takeIf { it.first == id }?.second
    }
    val isParsingStory = selectedStoryId != null && selectedStory == null && parsedStory?.first != selectedStoryId
    LaunchedEffect(selectedStoryId, isLoadingStoryIndex) {
        val id = selectedStoryId ?: return@LaunchedEffect
        if (!isLoadingStoryIndex && selectedStory == null) {
            parsedStory = id to withContext(Dispatchers.IO) { storyRepository.getStory(id) }
        }
    }
    // The parts of the open book are parsed ahead, so a tap on a page opens at once.
    LaunchedEffect(selectedSectionId, isLoadingStoryIndex) {
        val ids = selectedSection?.storyIds ?: return@LaunchedEffect
        if (page != ReadPage.SECTION || isLoadingStoryIndex) return@LaunchedEffect
        val centre = (2 * storyPrefs.getInt("book_page_$selectedSectionId", 0) - 2).coerceIn(0, maxOf(0, ids.size - 1))
        delay(700)   // after the book has flown in and opened
        // Every part of the book, the ones near your page first: opening any of them is then instant.
        withContext(Dispatchers.IO) {
            ids.withIndex().sortedBy { kotlin.math.abs(it.index - centre) }.take(30).forEach { storyRepository.getStory(it.value) }
        }
    }
    var selectedSentence by remember { mutableStateOf<ReadingSentence?>(null) }

    LaunchedEffect(storyRepository) {
        runCatching { storyRepository.loadAllStories() }
            .onFailure { android.util.Log.e("ReadScreen", "Story loading failed", it) }
        selectedStoryId = storyPrefs.getString("last_opened_story_id", null)
    }

    // The reader is kept composed beneath Search. Do not consume Android system back
    // while another navigation destination (such as Search) is on top of it.
    BackHandler(enabled = isCurrentScreen && page != ReadPage.LIBRARY) {
        page = when (page) {
            ReadPage.SENTENCE_ANALYSIS -> ReadPage.STORY_READER
            ReadPage.STORY_READER -> if (selectedSection != null) ReadPage.SECTION else ReadPage.LIBRARY
            ReadPage.SECTION -> ReadPage.LIBRARY
            ReadPage.LIBRARY -> ReadPage.LIBRARY
        }
    }

    // Light navigation buttons over the dark library; the theme's choice comes back when leaving it.
    val libraryView = androidx.compose.ui.platform.LocalView.current
    val onLibraryPages = isCurrentScreen && (page == ReadPage.LIBRARY || page == ReadPage.SECTION)
    DisposableEffect(onLibraryPages) {
        val window = (libraryView.context as? android.app.Activity)?.window
        val controller = window?.let { androidx.core.view.WindowCompat.getInsetsController(it, libraryView) }
        val before = controller?.isAppearanceLightNavigationBars
                onDispose { }
    }

    fun openStory(story: ReadingStory) {
        val openedAt = System.currentTimeMillis()
        currentlyReadingIds = currentlyReadingIds + story.id
        readStoryIds = readStoryIds - story.id
        storyPrefs.edit().putLong("opened_${story.id}", openedAt)
            .putString("last_opened_story_id", story.id)
            .putStringSet("currently_reading", currentlyReadingIds)
            .putStringSet("read", readStoryIds).apply()
        fromLibrary = false
        selectedStoryId = story.id
        selectedSection?.let { section ->
            val at = section.storyIds.indexOf(story.id)
            if (at >= 0) storyPrefs.edit().putInt("book_page_${section.id}", 1 + (at + 1) / 2).apply()
        }
        page = ReadPage.STORY_READER
    }

    // "View" on the book's tutorial, in the settings: the first book of the library is opened.
    LaunchedEffect(Unit) {
        if (!com.example.michi.ui.tutorial.Tutorials.openBookForTutorial) return@LaunchedEffect
        com.example.michi.ui.tutorial.Tutorials.openBookForTutorial = false
        androidx.compose.runtime.snapshotFlow { isLoadingStoryIndex }.first { !it }
        val book = sections.firstOrNull { !it.mine && it.storyIds.isNotEmpty() } ?: return@LaunchedEffect
        selectedSectionId = book.id
        fromLibrary = true
        page = ReadPage.SECTION
    }

    // "View" on the reader's tutorial, in the settings: a story is opened so the tips have something to point at.
    LaunchedEffect(Unit) {
        if (!com.example.michi.ui.tutorial.Tutorials.openStoryForTutorial) return@LaunchedEffect
        com.example.michi.ui.tutorial.Tutorials.openStoryForTutorial = false
        androidx.compose.runtime.snapshotFlow { isLoadingStoryIndex }.first { !it }
        val story = withContext(Dispatchers.IO) {
            val id = storyPrefs.getString("last_opened_story_id", null)
                ?: libraryRepository.sections.firstOrNull()?.storyIds?.firstOrNull()
            id?.let { storyRepository.getStory(it) }
        } ?: return@LaunchedEffect
        openStory(story)
    }

    // The shelves and the books need no dictionary: only reading a story (tapping words) waits for it.
    val dictionaryReady by wordRepository.ready.collectAsState()
    if ((page == ReadPage.STORY_READER || page == ReadPage.SENTENCE_ANALYSIS) && !dictionaryReady) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                androidx.compose.material3.CircularProgressIndicator()
                Text("Loading dictionary…", color = AppColors.TextSecondary)
            }
        }
    } else when (page) {
        ReadPage.LIBRARY, ReadPage.SECTION -> {
            // The shelves stay underneath the open book, so the book can fly out of its slot and back into it.
            val bookAnimation = context.getSharedPreferences("michi_story_settings", Context.MODE_PRIVATE).getBoolean("book_animation", true)
            Box(Modifier.fillMaxSize().onGloballyPositioned { readerOrigin = it.positionInRoot() }) {
                if (page == ReadPage.LIBRARY || bookAnimation) Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (page == ReadPage.SECTION && !shelfVisible) 0f else 1f }) {
                run {
                    LibraryPage(
                        sections = sections,
                        story = libLookup,
                        readIds = readStoryIds,
                        lastOpened = { id -> storyPrefs.getLong("opened_$id", 0L) },
                        sort = sort,
                        onSort = { sort = it; storyPrefs.edit().putString("library_sort", it.name).apply() },
                        levelFilter = levelFilter,
                        onLevelFilter = { levelFilter = it; storyPrefs.edit().putInt("library_level_filter", it ?: -1).apply() },
                        searching = searching,
                        onSearching = { searching = it; LibrarySearch.open = it },
                        query = query,
                        onQuery = { query = it; LibrarySearch.query = it },
                        onOpen = { section ->
                            selectedSectionId = section.id
                            fromLibrary = true
                            page = ReadPage.SECTION
                        },
                        onImport = { importOpen = true },
                        lastStory = storyPrefs.getString("last_opened_story_id", null)?.let { libLookup(it) },
                        isStarted = { book ->
                            book.storyIds.any { it in readStoryIds || it in currentlyReadingIds } || storyPrefs.getInt("book_page_${book.id}", 0) > 0
                        },
                        onReset = { book ->
                            val ids = book.storyIds.toSet()
                            readStoryIds = readStoryIds - ids
                            currentlyReadingIds = currentlyReadingIds - ids
                            val edit = storyPrefs.edit().putStringSet("read", readStoryIds).putStringSet("currently_reading", currentlyReadingIds)
                                .remove("book_page_${book.id}")
                            ids.forEach { edit.remove("opened_$it") }
                            if (storyPrefs.getString("last_opened_story_id", null) in ids) edit.remove("last_opened_story_id")
                            edit.apply()
                            val marks = context.getSharedPreferences("michi_story_settings", android.content.Context.MODE_PRIVATE).edit()
                            ids.forEach { marks.remove("bookmark_$it") }
                            marks.apply()
                        },
                        onReadAll = { book ->
                            readStoryIds = readStoryIds + book.storyIds
                            currentlyReadingIds = currentlyReadingIds - book.storyIds.toSet()
                            storyPrefs.edit().putStringSet("read", readStoryIds).putStringSet("currently_reading", currentlyReadingIds).apply()
                        },
                        onResetAll = {
                            readStoryIds = emptySet()
                            currentlyReadingIds = emptySet()
                            val edit = storyPrefs.edit().remove("read").remove("currently_reading").remove("last_opened_story_id")
                            storyPrefs.all.keys.filter { it.startsWith("book_page_") || it.startsWith("opened_") }.forEach { edit.remove(it) }
                            edit.apply()
                            val settings = context.getSharedPreferences("michi_story_settings", Context.MODE_PRIVATE)
                            val marks = settings.edit()
                            settings.all.keys.filter { it.startsWith("bookmark_") && it != "bookmark_style" }.forEach { marks.remove(it) }
                            marks.apply()
                        },
                        onContinue = {
                            storyPrefs.getString("last_opened_story_id", null)?.let { id ->
                                libLookup(id)?.let { story ->
                                    selectedSectionId = sections.firstOrNull { id in it.storyIds }?.id
                                    openStory(story)
                                }
                            }
                        },
                        listState = libraryListState,
                        bounds = shelfBounds,
                        hiddenId = if (page == ReadPage.SECTION) selectedSectionId else null
                    )
                }
                }
                if (page == ReadPage.SECTION) {
                    val section = selectedSection
                    if (section == null) {
                        page = ReadPage.LIBRARY
                    } else {
                        // The same list instance until a story really changes: the book is not recomposed for nothing.
                        val sectionStories = remember(section.id, libLookup) { section.storyIds.mapNotNull { libLookup(it) } }
                        if (!bookAnimation) SimpleSectionPage(
                            section = section,
                            stories = sectionStories,
                            readIds = readStoryIds,
                            readingIds = currentlyReadingIds,
                            label = sectionLevelLabel(section, libLookup),
                            onBack = { page = ReadPage.LIBRARY },
                            onOpenStory = { openStory(it) },
                            onMarkRead = { story ->
                                readStoryIds = readStoryIds + story.id
                                currentlyReadingIds = currentlyReadingIds - story.id
                                storyPrefs.edit().putStringSet("read", readStoryIds).putStringSet("currently_reading", currentlyReadingIds).apply()
                            },
                            onMarkReading = { story ->
                                readStoryIds = readStoryIds - story.id
                                currentlyReadingIds = currentlyReadingIds + story.id
                                storyPrefs.edit().putStringSet("read", readStoryIds).putStringSet("currently_reading", currentlyReadingIds).apply()
                            },
                            onMarkUnread = { story ->
                                readStoryIds = readStoryIds - story.id
                                currentlyReadingIds = currentlyReadingIds - story.id
                                storyPrefs.edit().putStringSet("read", readStoryIds).putStringSet("currently_reading", currentlyReadingIds).apply()
                            },
                            onDelete = if (section.mine) { story ->
                                libraryRepository.deleteUserStory(story.id)
                                userStories = libraryRepository.userStories()
                                if (userStories.isEmpty()) page = ReadPage.LIBRARY
                            } else null
                        ) else SectionPage(
                            section = section,
                            stories = sectionStories,
                            readIds = readStoryIds,
                            readingIds = currentlyReadingIds,
                            label = sectionLevelLabel(section, libLookup),
                            startPage = storyPrefs.getInt("book_page_${section.id}", 0),
                            animateIn = fromLibrary,
                            // Not boundsInRoot(): that one is clipped to the visible list, which would drag a half-hidden cover into view.
                            shelfOf = { shelfBounds[section.id]?.takeIf { it.isAttached }?.let { c -> androidx.compose.ui.geometry.Rect(c.positionInRoot(), c.size.toSize()) } },
                            pageOrigin = readerOrigin,
                            onSettled = { shelfVisible = !it },
                            viewportTopOf = { shelfBounds["__list"]?.takeIf { it.isAttached }?.positionInRoot()?.y },
                            onPage = { storyPrefs.edit().putInt("book_page_${section.id}", it).apply() },
                            backEnabled = isCurrentScreen,
                            closeNow = closeBook,
                            onBack = { closeBook = false; fromLibrary = false; page = ReadPage.LIBRARY },
                            onOpenStory = { openStory(it) },
                            onMarkRead = { story ->
                                readStoryIds = readStoryIds + story.id
                                currentlyReadingIds = currentlyReadingIds - story.id
                                storyPrefs.edit().putStringSet("read", readStoryIds).putStringSet("currently_reading", currentlyReadingIds).apply()
                            },
                            onMarkReading = { story ->
                                readStoryIds = readStoryIds - story.id
                                currentlyReadingIds = currentlyReadingIds + story.id
                                storyPrefs.edit().putStringSet("read", readStoryIds).putStringSet("currently_reading", currentlyReadingIds).apply()
                            },
                            onMarkUnread = { story ->
                                readStoryIds = readStoryIds - story.id
                                currentlyReadingIds = currentlyReadingIds - story.id
                                storyPrefs.edit().putStringSet("read", readStoryIds).putStringSet("currently_reading", currentlyReadingIds).apply()
                            },
                            onDelete = if (section.mine) { story ->
                                libraryRepository.deleteUserStory(story.id)
                                userStories = libraryRepository.userStories()
                                if (userStories.isEmpty()) page = ReadPage.LIBRARY
                            } else null
                        )
                    }
                }
            }
        }
        ReadPage.STORY_READER -> {
            val loaded = selectedStory
            if (loaded == null && (isLoadingStoryIndex || isParsingStory)) {
                Text(
                    text = "Restoring story…",
                    color = AppColors.TextSecondary,
                    modifier = Modifier.padding(24.dp)
                )
            } else if (loaded == null) {
                page = ReadPage.LIBRARY
            } else {
                // Imported text carries no analysis; its sentences are translated from Japanese when the story opens.
                val imported = loaded.sentences.firstOrNull()?.unitType == "imported"
                var translationTick by remember(loaded.id) { androidx.compose.runtime.mutableIntStateOf(0) }
                if (imported) {
                    LaunchedEffect(loaded.id) {
                        val service = com.example.michi.translate.TranslationService
                        if (com.example.michi.data.repository.ImportedTranslations.get("title-${loaded.id}") == null) {
                            // The text itself comes back when it could not be translated (no language pack yet): it is asked again next time.
                            service.translate(loaded.title, "ja").takeIf { it != loaded.title }?.let { com.example.michi.data.repository.ImportedTranslations.put("title-${loaded.id}", it) }
                            translationTick++
                        }
                        for (sentence in loaded.sentences) {
                            if (com.example.michi.data.repository.ImportedTranslations.get(sentence.id) == null) {
                                service.translate(sentence.text, "ja").takeIf { it != sentence.text }?.let { com.example.michi.data.repository.ImportedTranslations.put(sentence.id, it) }
                                translationTick++
                            }
                        }
                    }
                }
                val story = if (!imported) loaded else remember(loaded, translationTick) {
                    loaded.copy(
                        titleTranslationEn = com.example.michi.data.repository.ImportedTranslations.get("title-${loaded.id}"),
                        sentences = loaded.sentences.map { it.copy(translationEn = com.example.michi.data.repository.ImportedTranslations.get(it.id)) }
                    )
                }
                val chain = selectedSection?.storyIds.orEmpty()
                val next = chain.indexOf(story.id).takeIf { it >= 0 }?.let { chain.getOrNull(it + 1) }?.let { libLookup(it) }
                val bookRead = chain.isNotEmpty() && chain.all { it in readStoryIds }
                // A new key per story: the reader starts at the top of each part instead of keeping the scroll of the previous one.
                androidx.compose.runtime.key(story.id) {
                StoryReaderScreen(
                    story = story,
                    storyRepository = storyRepository,
                    wordRepository = wordRepository,
                    isCurrentScreen = isCurrentScreen,
                    onBack = { page = if (selectedSection != null) ReadPage.SECTION else ReadPage.LIBRARY },
                    onSentenceLongPress = { sentence ->
                        if (!imported) {
                            selectedSentence = sentence
                            page = ReadPage.SENTENCE_ANALYSIS
                        }
                    },
                    nextStory = next,
                    onNextStory = {
                        // Finishing a part marks it read and opens the next one of the book, from its start.
                        readStoryIds = readStoryIds + story.id
                        currentlyReadingIds = currentlyReadingIds - story.id
                        storyPrefs.edit().putStringSet("read", readStoryIds).putStringSet("currently_reading", currentlyReadingIds).apply()
                        next?.let {
                            context.getSharedPreferences("michi_story_settings", Context.MODE_PRIVATE).edit()
                                .putInt("scroll_index_${it.id}", 0).putInt("scroll_offset_${it.id}", 0).apply()
                            openStory(it)
                        }
                    },
                    showMarkBookRead = next == null && selectedSection != null && chain.size > 0,
                    bookIsRead = bookRead,
                    onMarkBookRead = {
                        readStoryIds = readStoryIds + chain.toSet()
                        currentlyReadingIds = currentlyReadingIds - chain.toSet()
                        storyPrefs.edit().putStringSet("read", readStoryIds).putStringSet("currently_reading", currentlyReadingIds).apply()
                        fromLibrary = false
                        closeBook = selectedSection != null &&
                            context.getSharedPreferences("michi_story_settings", Context.MODE_PRIVATE).getBoolean("book_animation", true)
                        page = if (closeBook) ReadPage.SECTION else ReadPage.LIBRARY
                    }
                )
                }
            }
        }
        ReadPage.SENTENCE_ANALYSIS -> {
            val story = selectedStory
            val sentence = selectedSentence
            if (story == null && (isLoadingStoryIndex || isParsingStory)) {
                Text(
                    text = "Restoring story…",
                    color = AppColors.TextSecondary,
                    modifier = Modifier.padding(24.dp)
                )
            } else if (story == null || sentence == null) {
                page = if (story == null) ReadPage.LIBRARY else ReadPage.STORY_READER
            } else {
                SentenceAnalysisScreen(
                    story = story,
                    sentence = sentence,
                    wordRepository = wordRepository,
                    onBack = { page = ReadPage.STORY_READER }
                )
            }
        }
    }
    if (importOpen) {
        ImportStoryDialog(
            onDismiss = { importOpen = false },
            onAdd = { title, text ->
                val added = libraryRepository.addUserStory(title, text)
                userStories = libraryRepository.userStories()
                importOpen = false
                selectedSectionId = "mine"
                selectedStoryId = added.id
                page = ReadPage.SECTION
            }
        )
    }
}

private const val STORY_BOX_ROOM = "story-box-room"

private data class BookmarkDesign(val name: String, val bitmap: Bitmap)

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
            val bitmap = context.assets.open("bookmarks/$filename").use { BitmapFactory.decodeStream(it) }
            bitmap?.let { BookmarkDesign(filename, it) }
        }.getOrNull()
    }
    if (assetDesigns.isNotEmpty()) return sortDesigns(assetDesigns)

    val rootFiles = runCatching { context.assets.list("").orEmpty().toList() }.getOrDefault(emptyList())
        .filter { it.contains("bookmark", ignoreCase = true) && it.endsWith(".png", ignoreCase = true) }
    val rootDesigns = rootFiles.mapNotNull { filename ->
        runCatching {
            val bitmap = context.assets.open(filename).use { BitmapFactory.decodeStream(it) }
            bitmap?.let { BookmarkDesign(filename, it) }
        }.getOrNull()
    }
    if (rootDesigns.isNotEmpty()) return sortDesigns(rootDesigns)

    val drawableFields = com.example.michi.R.drawable::class.java.fields
        .filter { java.lang.reflect.Modifier.isStatic(it.modifiers) && it.name.contains("bookmark", ignoreCase = true) }
    return sortDesigns(drawableFields.mapNotNull { field ->
        runCatching {
            val bitmap = BitmapFactory.decodeResource(context.resources, field.getInt(null))
            bitmap?.let { BookmarkDesign(field.name, it) }
        }.getOrNull()
    })
}

@Composable
private fun rememberBookmarkPainter(style: Int): Painter {
    val context = LocalContext.current
    val bookmarkDesigns = remember(context) { loadBookmarkDesigns(context) }
    val safeIndex = (style - 1).coerceIn(0, (bookmarkDesigns.size - 1).coerceAtLeast(0))
    val bitmap = bookmarkDesigns.getOrNull(safeIndex)?.bitmap
    return if (bitmap != null) BitmapPainter(bitmap.asImageBitmap())
    else androidx.compose.ui.graphics.painter.ColorPainter(AppColors.HighlightText)
}

@Composable
private fun StoryReaderScreen(
    story: ReadingStory,
    storyRepository: StoryRepository,
    wordRepository: WordRepository,
    isCurrentScreen: Boolean,
    onBack: () -> Unit,
    onSentenceLongPress: (ReadingSentence) -> Unit,
    nextStory: ReadingStory? = null,
    onNextStory: () -> Unit = {},
    showMarkBookRead: Boolean = false,
    bookIsRead: Boolean = false,
    onMarkBookRead: () -> Unit = {}
) {
    val context = LocalContext.current
    val bookmarkDesigns = remember(context) { loadBookmarkDesigns(context) }
    val storySettingsPrefs = remember(context) {
        context.getSharedPreferences("michi_story_settings", Context.MODE_PRIVATE)
    }
    var storyFontSize by remember(context) {
        mutableStateOf(storySettingsPrefs.getInt("font_size", 19).coerceIn(13, 34))
    }
    val savedStoryScroll = remember(story.id) {
        storySettingsPrefs.getInt("scroll_index_${story.id}", 0) to storySettingsPrefs.getInt("scroll_offset_${story.id}", 0)
    }
    val storyListState = rememberLazyListState(
        initialFirstVisibleItemIndex = savedStoryScroll.first.coerceAtLeast(0),
        initialFirstVisibleItemScrollOffset = savedStoryScroll.second.coerceAtLeast(0)
    )
    LaunchedEffect(story.id, storyListState) {
        androidx.compose.runtime.snapshotFlow { storyListState.firstVisibleItemIndex to storyListState.firstVisibleItemScrollOffset }
            .debounce(250)
            .collect { (index, offset) ->
                storySettingsPrefs.edit().putInt("scroll_index_${story.id}", index)
                    .putInt("scroll_offset_${story.id}", offset).apply()
            }
    }
    // Left through "Next" at the end: the finished part opens from its top if read again.
    val leftForNext = remember(story.id) { booleanArrayOf(false) }
    DisposableEffect(story.id, storyListState) {
        onDispose {
            val done = leftForNext[0]
            storySettingsPrefs.edit()
                .putInt("scroll_index_${story.id}", if (done) 0 else storyListState.firstVisibleItemIndex)
                .putInt("scroll_offset_${story.id}", if (done) 0 else storyListState.firstVisibleItemScrollOffset)
                .apply()
        }
    }
    var fontMenuExpanded by remember { mutableStateOf(false) }
    // On unless turned off: the blue and green word colours are part of how the reader teaches.
    var highlightJlpt by remember { mutableStateOf(storySettingsPrefs.getBoolean("highlight_jlpt", true)) }
    val keepWordsWhole = remember(story.id) { storySettingsPrefs.getBoolean("keep_words_whole", true) }
    var useContextGlosses by remember(context) {
        mutableStateOf(storySettingsPrefs.getBoolean("use_context_glosses", true))
    }
    var bookmarkPosition by remember(story.id) {
        mutableStateOf(storySettingsPrefs.getString("bookmark_${story.id}", null))
    }
    var bookmarkStyle by remember(story.id) {
        mutableStateOf(storySettingsPrefs.getInt("bookmark_style", 1).coerceIn(1, bookmarkDesigns.size.coerceAtLeast(1)))
    }
    LaunchedEffect(isCurrentScreen) {
        if (isCurrentScreen) {
            bookmarkStyle = storySettingsPrefs.getInt("bookmark_style", 1).coerceIn(1, bookmarkDesigns.size.coerceAtLeast(1))
            useContextGlosses = storySettingsPrefs.getBoolean("use_context_glosses", true)
        }
    }
    var bookmarkIconOriginInRoot by remember(story.id) { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    var bookmarkIconCoordinates by remember(story.id) { mutableStateOf<LayoutCoordinates?>(null) }
    var bookmarkToolbarCoordinates by remember(story.id) { mutableStateOf<LayoutCoordinates?>(null) }
    var readerRootCoordinates by remember(story.id) { mutableStateOf<LayoutCoordinates?>(null) }
    var storyBoxCoordinates by remember(story.id) { mutableStateOf<LayoutCoordinates?>(null) }
    // The floating bookmark's top-left is stored in the outer reader Box's local coordinates.
    // Toolbar, story and overlay positions are all converted into this same coordinate space.
    var bookmarkDragTopLeftRoot by remember(story.id) { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    var bookmarkDragActive by remember(story.id) { mutableStateOf(false) }
    // Distance left to travel from the drop point to the marker's line.
    val bookmarkSettle = remember(story.id) {
        androidx.compose.animation.core.Animatable(androidx.compose.ui.geometry.Offset.Zero, androidx.compose.ui.geometry.Offset.VectorConverter)
    }
    val bookmarkScope = androidx.compose.runtime.rememberCoroutineScope()
    var ttsEngine by remember { mutableStateOf<TextToSpeech?>(null) }
    var storyReadPlaying by remember(story.id) { mutableStateOf(false) }
    val savedRange = remember(story.id) {
        storySettingsPrefs.getString("tts_range_${story.id}", null)
            ?.split(":")?.takeIf { it.size == 2 }
            ?.mapNotNull { it.toIntOrNull() }?.takeIf { it.size == 2 }
    }
    // Restore range-selection mode whenever this story is re-entered with a saved range.
    var rangeSelectionMode by remember(story.id) { mutableStateOf(false) }
    var rangeSelectionStart by remember(story.id) { mutableStateOf<Int?>(null) }
    var rangeSelectionEnd by remember(story.id) { mutableStateOf<Int?>(null) }
    LaunchedEffect(story.id) {
        rangeSelectionStart = savedRange?.get(0)
        rangeSelectionEnd = savedRange?.get(1)
    }
    var playingUtteranceId by remember(story.id) { mutableStateOf<String?>(null) }
    // Who speaks each sentence (from the story's dialogue data), used when voices differ for dialogue.
    val speechColors = remember(story.id) { HashMap<String, com.example.michi.data.repository.SpeechColor?>() }
    var loopRequest by remember(story.id) { mutableStateOf<Pair<String, String>?>(null) }
    // A sentence read by several voices (quote + narration): its parts, each with its own speaker colour.
    fun partsOf(sentence: ReadingSentence): List<Pair<String, com.example.michi.data.repository.SpeechColor?>>? =
        sentence.speechParts.takeIf { it.size > 1 }?.map { part ->
            normalizeStoryText(part.text).text to (if (part.speaker != null || part.gender != null)
                com.example.michi.data.repository.SpeechColor(part.gender, part.tone, part.speaker, story.categoryName ?: story.title) else null)
        }?.filter { it.first.isNotBlank() }
    val loopParts = remember(story.id) { HashMap<String, List<Pair<String, com.example.michi.data.repository.SpeechColor?>>>() }
    var completedUtteranceId by remember(story.id) { mutableStateOf<String?>(null) }
    // "Read all" with dialogue voices: one sentence at a time, each with the speaker's voice.
    var sequence by remember(story.id) { mutableStateOf<List<Pair<String, com.example.michi.data.repository.SpeechColor?>>?>(null) }
    var sequenceBase by remember(story.id) { mutableStateOf("") }
    // The reading cursor: speech is played by the app itself while it is on, so that its sound can be followed.
    val cursorResolver = remember(story.id) { arrayOfNulls<(String, String) -> com.example.michi.data.repository.SpeechCursor.Mapper?>(1) }
    val sequenceSentenceIds = remember(story.id) { ArrayList<String>() }
    fun speakStory(text: String, id: String, color: com.example.michi.data.repository.SpeechColor?): Boolean {
        var own = false
        if (storySettingsPrefs.getBoolean("reading_cursor", false)) {
            cursorResolver[0]?.invoke(id, text)?.let { com.example.michi.data.repository.SpeechCursor.prepare(id, it); own = true }
        }
        return safeSpeakMichiTts(ttsEngine, text, id, context, color, ownPlayback = own)
    }
    LaunchedEffect(loopRequest) {
        val request = loopRequest ?: return@LaunchedEffect
        val delayMs = context.getSharedPreferences("michi_tts", Context.MODE_PRIVATE)
            .getInt("repeat_delay_ms", 0).coerceAtLeast(0).toLong()
        while (loopRequest == request) {
            completedUtteranceId = null
            val parts = loopParts[request.second]
            if (parts != null) {
                var ok = true
                for ((i, item) in parts.withIndex()) {
                    if (loopRequest != request) break
                    val id = "${request.second}#$i"
                    completedUtteranceId = null
                    if (!speakStory(item.first, id, item.second)) { ok = false; break }
                    while (loopRequest == request && completedUtteranceId != id) delay(50L)
                }
                if (!ok) { loopRequest = null; break }
            } else {
                val started = speakStory(request.first, request.second, speechColors[request.second])
                if (!started) {
                    loopRequest = null
                    break
                }
                while (loopRequest == request && completedUtteranceId != request.second) {
                    delay(50L)
                }
            }
            if (loopRequest == request) delay(delayMs)
        }
    }
    LaunchedEffect(sequence) {
        val items = sequence ?: return@LaunchedEffect
        for ((index, item) in items.withIndex()) {
            if (sequence !== items) return@LaunchedEffect
            val id = "$sequenceBase#$index"
            completedUtteranceId = null
            if (!speakStory(item.first, id, item.second)) break
            while (sequence === items && completedUtteranceId != id) delay(50L)
        }
        if (sequence === items) {
            sequence = null
            playingUtteranceId = null
            storyReadPlaying = false
        }
    }
    fun toggleStorySpeech(text: String, utteranceId: String) {
        // Reading the whole story switches voice with the speaker when dialogue voices are on.
        val dialogueVoices = context.getSharedPreferences("michi_tts", Context.MODE_PRIVATE).getBoolean("dialogue_voices", false)
        if (sequence != null) {
            sequence = null; loopRequest = null; com.example.michi.data.repository.stopMichiTts(ttsEngine)
            playingUtteranceId = null; storyReadPlaying = false
            return
        }
        val characterEffects = context.getSharedPreferences("michi_tts", Context.MODE_PRIVATE).getBoolean("character_effects", false)
        val cursorOn = storySettingsPrefs.getBoolean("reading_cursor", false)
        // A voice refuses more than about 4,000 characters at once: a long text is read sentence by sentence too.
        if ((dialogueVoices || characterEffects || cursorOn || text.length > 3_500) && utteranceId == "story-all-${story.id}") {
            loopRequest = null
            com.example.michi.data.repository.stopMichiTts(ttsEngine)
            sequenceBase = utteranceId
            playingUtteranceId = utteranceId
            storyReadPlaying = true
            val built = story.sentences.flatMap { sentence ->
                (partsOf(sentence) ?: listOf(normalizeStoryText(sentence.text).text to sentence.dialogue?.takeIf { it.isDialogue }
                    ?.let { com.example.michi.data.repository.SpeechColor(it.gender, it.tone, it.speaker, story.categoryName ?: story.title) }))
                    .map { it to sentence.id }
            }.filter { it.first.first.isNotBlank() }
            sequenceSentenceIds.clear(); sequenceSentenceIds.addAll(built.map { it.second })
            sequence = built.map { it.first }
            return
        }
        // A loop remains active between utterances, when playingUtteranceId is null.
        // A normal tap on its control must stop the loop rather than start a one-off utterance.
        if (loopRequest?.second == utteranceId) {
            loopRequest = null
            com.example.michi.data.repository.stopMichiTts(ttsEngine)
            playingUtteranceId = null
            storyReadPlaying = false
            return
        }
        if (playingUtteranceId == utteranceId) {
            loopRequest = null
            com.example.michi.data.repository.stopMichiTts(ttsEngine)
            playingUtteranceId = null
            storyReadPlaying = false
        } else {
            loopRequest = null
            com.example.michi.data.repository.stopMichiTts(ttsEngine)
            playingUtteranceId = utteranceId
            storyReadPlaying = utteranceId == "story-all-${story.id}" || utteranceId == "story-range-${story.id}"
            val started = speakStory(text, utteranceId, speechColors[utteranceId])
            if (!started) {
                playingUtteranceId = null
                storyReadPlaying = false
            }
        }
    }
    DisposableEffect(context, story.id) {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                engine?.let { tts -> configureMichiTts(context, tts) }
            }
        }
        engine?.let { com.example.michi.data.repository.setMichiTtsListener(it, object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                if (utteranceId != null) {
                    val base = utteranceId.substringBefore('#')
                    playingUtteranceId = base
                    storyReadPlaying = base == "story-all-${story.id}" || base == "story-range-${story.id}"
                }
            }
            override fun onDone(utteranceId: String?) {
                completedUtteranceId = utteranceId
                // Between the sentences of a sequence the story is still being read.
                if (utteranceId?.contains('#') == true) return
                if (playingUtteranceId == utteranceId) playingUtteranceId = null
                if (utteranceId == "story-all-${story.id}" || utteranceId == "story-range-${story.id}") storyReadPlaying = false
            }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                if (loopRequest?.second == utteranceId) loopRequest = null
                completedUtteranceId = utteranceId
                if (playingUtteranceId == utteranceId) playingUtteranceId = null
                if (utteranceId == "story-all-${story.id}" || utteranceId == "story-range-${story.id}") storyReadPlaying = false
            }
        }) }
        ttsEngine = engine
        onDispose {
            com.example.michi.data.repository.stopMichiTts(engine)
            storyReadPlaying = false
            engine?.shutdown()
            ttsEngine = null
        }
    }

    var showKana by remember(story.id) { mutableStateOf(false) }
    var selectedWord by remember(story.id) { mutableStateOf<SelectedStoryWord?>(null) }
    var selectedMeaning by remember(story.id) { mutableStateOf<SelectedStoryMeaning?>(null) }
    var showStoryEntryInfo by remember(story.id) { mutableStateOf(false) }
    var storyInfoWordId by remember(story.id) { mutableStateOf<String?>(null) }
    var showTitleMeaning by remember(story.id) { mutableStateOf(false) }
    var textLayout by remember(story.id) { mutableStateOf<TextLayoutResult?>(null) }
    var textLayoutSnapshot by remember(story.id) { mutableStateOf<String?>(null) }
    var titleTextLayout by remember(story.id) { mutableStateOf<TextLayoutResult?>(null) }
    var titleTextOriginInRoot by remember(story.id) { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    // Position of the actual text content inside the overlay Box. TextLayoutResult
    // coordinates are local to this content, while popup/furigana offsets are Box-local.
    var textOriginInRoot by remember(story.id) { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    var storyBoxOriginInRoot by remember(story.id) { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    var readerRootOriginInRoot by remember(story.id) { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    var furiganaCanvasOriginInRoot by remember(story.id) { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    var popupOffsetPx by remember(story.id) { mutableStateOf(0) }
    // Room at the very end, only as much as the open box needs to be seen whole when it reaches below the last item.
    // Once the box is closed only the part already scrolled into stays, so that nothing jumps; it goes as one scrolls back.
    var endRoomPx by remember(story.id) { mutableIntStateOf(0) }
    var boxHeightPx by remember(story.id) { mutableIntStateOf(0) }
    var storyBoxHeightPx by remember(story.id) { mutableIntStateOf(0) }
    var afterStoryPx by remember(story.id) { mutableIntStateOf(0) }   // height of the "Next" item
    LaunchedEffect(story.id, storyListState) {
        androidx.compose.runtime.snapshotFlow {
            val info = storyListState.layoutInfo
            val room = info.visibleItemsInfo.firstOrNull { it.key == STORY_BOX_ROOM }
            val onScreen = if (room == null) 0 else (info.viewportEndOffset - info.afterContentPadding - room.offset).coerceAtLeast(0)
            val needed = if (selectedWord == null && selectedMeaning == null) 0
                else popupOffsetPx.coerceAtLeast(0) + boxHeightPx - storyBoxHeightPx - afterStoryPx
            maxOf(needed, minOf(endRoomPx, onScreen), 0)
        }.collect { endRoomPx = it }
    }
    val density = LocalDensity.current
    val furiganaTextMeasurer = rememberTextMeasurer()
    val words = wordRepository.words.value

    // Furigana is tokenized from the complete normalized sentence, independently of
    // dictionary annotations. This ensures unannotated kanji still receive readings.
    val furiganaTokens by produceState<Map<String, List<JapaneseReadingAnalyzer.TokenReading>>>(
        initialValue = emptyMap(), key1 = story.id
    ) {
        value = withContext(Dispatchers.Default) {
            story.sentences.associate { sentence ->
                sentence.id to JapaneseReadingAnalyzer.tokenize(normalizeStoryText(sentence.text).text)
            }
        }
    }

    val readingByAnnotation by produceState<Map<String, String>>(
        initialValue = emptyMap(), key1 = story.id, key2 = words, key3 = storyRepository
    ) {
        value = withContext(Dispatchers.Default) {
            buildMap<String, String> {
                story.sentences.forEach { sentence ->
                    val analyzerTokens = JapaneseReadingAnalyzer.tokenize(sentence.text)
                    val annotationRanges = resolveAnnotationRanges(sentence.text, sentence.annotations)
                    sentence.annotations.forEachIndexed { index, annotation ->
                        // Furigana is useful for kanji-bearing words; putting readings over kana-only
                        // words creates clutter and can make the text look misaligned.
                        if (annotation.surface.none(::isKanjiCharacter)) return@forEachIndexed
                        val range = annotationRanges[index] ?: return@forEachIndexed
                        // Kuromoji reads the complete sentence contextually. Prefer it over stored
                        // annotation/dictionary readings, which are often wrong for homographs.
                        val analyzerReading = if (annotation.surface.any(::isKanjiCharacter)) {
                            JapaneseReadingAnalyzer.readingForRange(sentence.text, range.first, range.second, analyzerTokens)
                        } else null
                        val word = annotation.entryId?.let { entryId -> wordRepository.getWordById(entryId) }
                        val sp = storyRepository.findSpEntry(story, sentence, annotation)
                        val exactSpReading = sp?.reading?.takeIf {
                            (sp.surface ?: sp.text) == annotation.surface && it != "よみふめい"
                        }
                        val exactWordReading = word?.reading?.takeIf {
                            val headword = word.text
                            headword == annotation.surface || headword == annotation.lemma || headword == annotation.matchedText
                        }
                        val reading = analyzerReading ?: exactWordReading ?: exactSpReading
                        ?: annotation.reading?.takeIf { it.isNotBlank() }
                        if (!reading.isNullOrBlank()) put("${sentence.id}|$index", reading)
                    }
                }
            }
        }
    }

    val orangeRange = remember(rangeSelectionStart, rangeSelectionEnd) {
        val rangeStart = rangeSelectionStart
        val rangeEnd = rangeSelectionEnd ?: rangeStart
        if (rangeStart != null && rangeEnd != null)
            minOf(rangeStart, rangeEnd) to maxOf(rangeStart, rangeEnd) else null
    }
    // A picked word or an opened translation is shown on the reader theme's own soft colour (light blue on plain paper).
    val selectionColor = ReaderTheme.of(storySettingsPrefs.getString(ReaderTheme.PREF, null)).selectionColor()
    val targetText = remember(story.id, showKana, selectedWord, selectedMeaning, readingByAnnotation.keys, highlightJlpt, bookmarkPosition, words, orangeRange, selectionColor) {
        buildStoryText(story, showKana, selectedWord, selectedMeaning, readingByAnnotation.keys, highlightJlpt, bookmarkPosition, wordRepository, orangeRange, keepWordsWhole, selectionColor)
    }
    // Where the reading cursor goes for a spoken text: the characters of what is shown, spread over the spoken text.
    cursorResolver[0] = resolver@{ id, spoken ->
        val base = id.substringBefore('#')
        val index = id.substringAfter('#', "").toIntOrNull()
        val sentenceTags = targetText.getStringAnnotations("sentenceText", 0, targetText.length)
        fun rangeOf(sentenceId: String?) = sentenceTags.firstOrNull { it.item == sentenceId }?.let { it.start until it.end }
        fun over(pieces: List<Pair<Int, IntRange>>): com.example.michi.data.repository.SpeechCursor.Mapper {
            val visible = pieces.map { (_, r) -> r.filter { i -> i < targetText.length && targetText[i] != WORD_JOINER } }
            val total = pieces.sumOf { it.first }.coerceAtLeast(1)
            return com.example.michi.data.repository.SpeechCursor.Mapper(0) { fraction ->
                var at = fraction * total
                var chosen = visible.indexOfFirst { it.isNotEmpty() }.coerceAtLeast(0)
                var k = 0f
                for ((n, piece) in pieces.withIndex()) {
                    if (visible[n].isEmpty()) continue
                    chosen = n
                    if (at < piece.first || n == pieces.lastIndex) { k = (at / piece.first.coerceAtLeast(1)).coerceIn(0f, 0.999f); break }
                    at -= piece.first
                }
                val list = visible.getOrNull(chosen).orEmpty()
                if (list.isEmpty()) 0 else list[(k * list.size).toInt().coerceIn(0, list.lastIndex)]
            }
        }
        when {
            base == "story-title-${story.id}" ->
                com.example.michi.data.repository.SpeechCursor.Mapper(1) { f -> (f * story.title.length).toInt().coerceIn(0, (story.title.length - 1).coerceAtLeast(0)) }
            base == "story-all-${story.id}" && index != null ->
                rangeOf(sequenceSentenceIds.getOrNull(index))?.let { over(listOf(spoken.length to it)) }
            base == "story-all-${story.id}" ->
                over(story.sentences.mapNotNull { s -> rangeOf(s.id)?.let { (normalizeStoryText(s.text).text.length + 1) to it } })
            base == "story-range-${story.id}" -> {
                val a = rangeSelectionStart; val b = rangeSelectionEnd
                if (a == null || b == null) null else {
                    val lo = minOf(a, b); val hi = maxOf(a, b)
                    over(sentenceTags.filter { it.end > lo && it.start < hi }.map { tag ->
                        val r = maxOf(lo, tag.start) until minOf(hi + 1, tag.end)
                        r.count { i -> targetText[i] != WORD_JOINER } to r
                    })
                }
            }
            else -> rangeOf(base)?.let { over(listOf(spoken.length to it)) }
        }
    }
    // The cursor itself: a soft rounded block that glides to the character being spoken, grows a little with the voice, fades in and out.
    val cursorAnim = remember(story.id) { ReadingCursorAnim() }
    var cursorTick by remember(story.id) { mutableLongStateOf(0L) }
    LaunchedEffect(story.id) {
        var last = 0L
        while (true) {
            val frame = if (storySettingsPrefs.getBoolean("reading_cursor", false)) com.example.michi.data.repository.SpeechCursor.frame(System.nanoTime()) else null
            if (frame == null && cursorAnim.alpha < 0.01f && cursorAnim.ghostAlpha < 0.01f) { cursorAnim.alpha = 0f; last = 0L; delay(60L); continue }
            val now = androidx.compose.runtime.withFrameNanos { it }
            val dt = if (last == 0L) 0.016f else ((now - last) / 1e9f).coerceIn(0.001f, 0.1f)
            last = now
            if (frame != null) {
                val layout = (if (frame.surface == 1) titleTextLayout else textLayout?.takeIf { textLayoutSnapshot == targetText.text })
                if (layout != null && layout.layoutInput.text.isNotEmpty()) {
                    val box = layout.getBoundingBox(frame.index.coerceIn(0, layout.layoutInput.text.length - 1))
                    val c = box.center
                    val line = layout.getLineForOffset(frame.index.coerceIn(0, layout.layoutInput.text.length - 1))
                    if (cursorAnim.alpha >= 0.02f && cursorAnim.surface == frame.surface && line != cursorAnim.line) {
                        // A new line: no glide across the text. The highlight fades out where it is and fades in on the new line.
                        cursorAnim.ghostX = cursorAnim.x; cursorAnim.ghostY = cursorAnim.y
                        cursorAnim.ghostWidth = cursorAnim.boxWidth; cursorAnim.ghostHeight = cursorAnim.boxHeight
                        cursorAnim.ghostAlpha = cursorAnim.alpha; cursorAnim.ghostSurface = cursorAnim.surface
                        // It may still be trailing behind the voice: it keeps gliding to the line's last character while it fades.
                        cursorAnim.ghostVx = cursorAnim.vx; cursorAnim.ghostVy = cursorAnim.vy
                        cursorAnim.ghostTargetX = cursorAnim.targetX; cursorAnim.ghostTargetY = cursorAnim.targetY
                        cursorAnim.alpha = 0f
                    }
                    cursorAnim.line = line
                    cursorAnim.targetX = c.x; cursorAnim.targetY = c.y
                    if (cursorAnim.alpha < 0.02f || cursorAnim.surface != frame.surface) {
                        cursorAnim.x = c.x; cursorAnim.y = c.y; cursorAnim.vx = 0f; cursorAnim.vy = 0f
                        cursorAnim.boxWidth = box.width; cursorAnim.boxHeight = box.height
                    }
                    // A critically damped spring: from rest it speeds up, then slows down as it nears the character,
                    // without overshooting. Small steps keep it stable when a frame comes late.
                    val omega = 11f
                    var left = dt
                    while (left > 0f) {
                        val h = minOf(left, 0.008f)
                        cursorAnim.vx += (omega * omega * (c.x - cursorAnim.x) - 2f * omega * cursorAnim.vx) * h
                        cursorAnim.vy += (omega * omega * (c.y - cursorAnim.y) - 2f * omega * cursorAnim.vy) * h
                        cursorAnim.x += cursorAnim.vx * h
                        cursorAnim.y += cursorAnim.vy * h
                        left -= h
                    }
                    val size = 1f - kotlin.math.exp(-dt * 14f)
                    cursorAnim.boxWidth += (box.width - cursorAnim.boxWidth) * size
                    cursorAnim.boxHeight += (box.height - cursorAnim.boxHeight) * size
                    cursorAnim.surface = frame.surface
                }
                cursorAnim.level += (frame.level - cursorAnim.level) * (1f - kotlin.math.exp(-dt * 16f))
            }
            val target = if (frame != null) 1f else 0f
            cursorAnim.alpha += (target - cursorAnim.alpha) * (1f - kotlin.math.exp(-dt * (if (target > cursorAnim.alpha) 7f else 4.5f)))
            if (cursorAnim.ghostAlpha > 0f) {
                val omega = 11f
                var left = dt
                while (left > 0f) {
                    val h = minOf(left, 0.008f)
                    cursorAnim.ghostVx += (omega * omega * (cursorAnim.ghostTargetX - cursorAnim.ghostX) - 2f * omega * cursorAnim.ghostVx) * h
                    cursorAnim.ghostVy += (omega * omega * (cursorAnim.ghostTargetY - cursorAnim.ghostY) - 2f * omega * cursorAnim.ghostVy) * h
                    cursorAnim.ghostX += cursorAnim.ghostVx * h
                    cursorAnim.ghostY += cursorAnim.ghostVy * h
                    left -= h
                }
            }
            cursorAnim.ghostAlpha *= kotlin.math.exp(-dt * 4.5f)   // about half a second: a visible fade, not a cut
            if (cursorAnim.ghostAlpha < 0.01f) cursorAnim.ghostAlpha = 0f
            cursorTick++
        }
    }
    // Snapshot the delegated state before entering remember: delegated properties cannot
    // be smart-cast reliably inside the calculation lambda.
    val currentBookmarkPosition = bookmarkPosition
    val bookmarkAnchor = remember(currentBookmarkPosition, targetText, textLayout, story.id) {
        val layout = textLayout
        if (currentBookmarkPosition == null || layout == null || targetText.isEmpty()) {
            null
        } else if (currentBookmarkPosition.startsWith("@line|")) {
            // A text offset (which line, also after the text reflows) and the horizontal place it was dropped at.
            val saved = currentBookmarkPosition.split("|")
            val offset = saved.getOrNull(1)?.toIntOrNull()?.let { shownOffset(layout.layoutInput.text, it) }
            val across = saved.getOrNull(2)?.toFloatOrNull()
            val length = layout.layoutInput.text.length
            if (offset == null || across == null || length == 0) null else {
                val line = layout.getLineForOffset(offset.coerceIn(0, length - 1))
                androidx.compose.ui.geometry.Offset(across * layout.size.width, (layout.getLineTop(line) + layout.getLineBottom(line)) / 2f)
            }
        } else if (currentBookmarkPosition.startsWith("@offset|")) {
            // Store the exact text-layout offset selected by the drop, rather than snapping
            // to a sentence's translation control.
            val savedOffset = currentBookmarkPosition.substringAfter("|").toIntOrNull()
                ?.let { shownOffset(targetText, it) }
                ?.coerceIn(0, targetText.length - 1)
            savedOffset?.let { offset ->
                layout.getBoundingBox(offset).let { bounds ->
                    androidx.compose.ui.geometry.Offset(
                        (bounds.left + bounds.right) / 2f,
                        (bounds.top + bounds.bottom) / 2f
                    )
                }
            }
        } else {
            // Support older saved bookmarks that used sentence IDs and translate-button gaps.
            val savedSentenceId = currentBookmarkPosition.substringBefore("|")
            val translateTag = targetText.getStringAnnotations("control", 0, targetText.length)
                .firstOrNull { it.item == "meaning|$savedSentenceId" }
            translateTag?.let { tag ->
                layout.getBoundingBox(tag.start).let { bounds ->
                    val gap = with(density) { 5.dp.toPx() }
                    androidx.compose.ui.geometry.Offset(
                        bounds.right + gap,
                        (bounds.top + bounds.bottom) / 2f
                    )
                }
            }
        }
    }

    fun finishBookmarkDrop(rootCenter: androidx.compose.ui.geometry.Offset) {
        // Detect the actual toolbar bookmark placeholder in root coordinates.
        // The story content scrolls, so comparing against its Y position fails once
        // the reader has been scrolled.
        val homeBounds = bookmarkToolbarCoordinates
            ?.takeIf { it.isAttached }
            ?.boundsInRoot()
            ?: bookmarkIconCoordinates?.takeIf { it.isAttached }?.boundsInRoot()
        val homeTarget = homeBounds?.let { bounds ->
            val tolerance = with(density) { 14.dp.toPx() }
            rootCenter.x >= bounds.left - tolerance &&
                rootCenter.x <= bounds.right + tolerance &&
                rootCenter.y >= bounds.top - tolerance &&
                rootCenter.y <= bounds.bottom + tolerance
        } == true
        if (homeTarget) {
            bookmarkPosition = null
            storySettingsPrefs.edit().remove("bookmark_${story.id}").apply()
            bookmarkDragActive = false
            return
        }

        // The marker stays where it was dropped horizontally; vertically it slides to the middle of the nearest line of text.
        val layout = textLayout
        if (layout != null && layout.size.width > 0) {
            val drop = rootCenter - textOriginInRoot
            val shown = layout.layoutInput.text.text
            fun middle(line: Int) = (layout.getLineTop(line) + layout.getLineBottom(line)) / 2f
            val line = (0 until layout.lineCount)
                .filter { shown.substring(layout.getLineStart(it), layout.getLineEnd(it)).isNotBlank() }
                .minByOrNull { kotlin.math.abs(middle(it) - drop.y) }
            if (line != null) {
                val y = middle(line)
                val margin = with(density) { 5.dp.toPx() }     // the page margins: the icon stays on screen
                val x = drop.x.coerceIn(-margin, layout.size.width + margin)
                val first = layout.getLineStart(line)
                val offset = layout.getOffsetForPosition(androidx.compose.ui.geometry.Offset(x, y))
                    .coerceIn(first, (layout.getLineEnd(line) - 1).coerceAtLeast(first))
                val newBookmarkPosition = "@line|${plainOffset(shown, offset)}|${x / layout.size.width}"
                // Undispatched: the offset back to the drop point is in place before the next frame is drawn.
                bookmarkScope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                    bookmarkSettle.snapTo(androidx.compose.ui.geometry.Offset(drop.x - x, drop.y - y))
                    bookmarkSettle.animateTo(
                        androidx.compose.ui.geometry.Offset.Zero,
                        androidx.compose.animation.core.tween(260, easing = androidx.compose.animation.core.FastOutSlowInEasing)
                    )
                }
                bookmarkPosition = newBookmarkPosition
                storySettingsPrefs.edit().putString("bookmark_${story.id}", newBookmarkPosition).apply()
            }
        }
        bookmarkDragActive = false
    }

    val inlineContent = remember(story.id, showKana, selectedWord, selectedMeaning, readingByAnnotation, targetText, playingUtteranceId, loopRequest, orangeRange) {
        buildMap<String, InlineTextContent> {
            story.sentences.forEach { sentence ->
                val playId = playControlId(sentence.id)
                val playRange = targetText.getStringAnnotations("control", 0, targetText.length)
                    .firstOrNull { it.item == "play|${sentence.id}" }
                val playHighlighted = orangeRange != null && playRange != null &&
                    playRange.start <= orangeRange.second && playRange.end > orangeRange.first
                put(playId, InlineTextContent(
                    // A little wider than the button, which keeps to the left: a small gap before the sentence.
                    Placeholder(width = 26.sp, height = (storyFontSize * 54f / 23f).sp, placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter)
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize().background(
                            if (playHighlighted) TTS_ZONE_COLOR else Color.Transparent
                        ).then(if (sentence.id == story.sentences.firstOrNull()?.id) Modifier.tutorialTarget("reader.play") else Modifier),
                        contentAlignment = Alignment.CenterStart
                    ) {
                    ExactTouch { StoryInlineControl(kind = when {
                        loopRequest?.second == sentence.id -> "loop"
                        playingUtteranceId == sentence.id -> "pause"
                        else -> "play"
                    }, color = AppColors.Hint, onClick = {
                        selectedWord = null
                        selectedMeaning = null
                        showTitleMeaning = false
                        speechColors[sentence.id] = sentence.dialogue?.takeIf { it.isDialogue }
                            ?.let { com.example.michi.data.repository.SpeechColor(it.gender, it.tone, it.speaker, story.categoryName ?: story.title) }
                        val parts = partsOf(sentence)
                        if (parts != null && sequence == null && playingUtteranceId != sentence.id && loopRequest?.second != sentence.id) {
                            // One sentence, several voices (quote and narration): read its parts one after the other.
                            loopRequest = null
                            com.example.michi.data.repository.stopMichiTts(ttsEngine)
                            sequenceBase = sentence.id
                            playingUtteranceId = sentence.id
                            storyReadPlaying = false
                            sequence = parts
                        } else toggleStorySpeech(normalizeStoryText(sentence.text).text, sentence.id)
                    }, onDoubleClick = {
                        val text = normalizeStoryText(sentence.text).text
                        speechColors[sentence.id] = sentence.dialogue?.takeIf { it.isDialogue }
                            ?.let { com.example.michi.data.repository.SpeechColor(it.gender, it.tone, it.speaker, story.categoryName ?: story.title) }
                        partsOf(sentence)?.let { loopParts[sentence.id] = it } ?: loopParts.remove(sentence.id)
                        loopRequest = text to sentence.id
                    }) }
                    }
                })
                val meaningId = meaningControlId(sentence.id)
                val meaningRange = targetText.getStringAnnotations("control", 0, targetText.length)
                    .firstOrNull { it.item == "meaning|${sentence.id}" }
                val meaningHighlighted = orangeRange != null && meaningRange != null &&
                    meaningRange.start <= orangeRange.second && meaningRange.end > orangeRange.first
                put(meaningId, InlineTextContent(
                    Placeholder(width = 22.sp, height = (storyFontSize * 54f / 23f).sp, placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter)
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize().background(
                            if (meaningHighlighted) TTS_ZONE_COLOR else Color.Transparent
                        ).then(if (sentence.id == story.sentences.firstOrNull()?.id) Modifier.tutorialTarget("reader.translate") else Modifier),
                        contentAlignment = Alignment.Center
                    ) {
                    ExactTouch { StoryInlineControl(
                        kind = "meaning",
                        // In a voice zone the zone colour shows through, as behind the text and the play button.
                        backgroundColor = if (meaningHighlighted) Color.Transparent else null,
                        onClick = {
                        if (sentence.translationEn.isNullOrBlank()) {
                            selectedWord = null
                            selectedMeaning = null
                        } else if (selectedMeaning?.sentence?.id == sentence.id && selectedWord == null) {
                            selectedMeaning = null
                        } else {
                            val range = targetText.getStringAnnotations("control", 0, targetText.length).firstOrNull { it.item == "meaning|${sentence.id}" }
                            val bounds = range?.let { textLayout?.getBoundingBox(it.start) }
                            popupOffsetPx = (textOriginInRoot.y - storyBoxOriginInRoot.y).toInt() + (bounds?.bottom?.toInt() ?: 0) + with(density) { 8.dp.roundToPx() }
                            selectedWord = null
                            selectedMeaning = SelectedStoryMeaning(sentence, range?.start ?: 0)
                            showTitleMeaning = false
                        }
                    }) }
                    }
                })
            }

        }
    }

    val themeContext = LocalContext.current
    val readerTheme = remember { ReaderTheme.of(themeContext.getSharedPreferences("michi_story_settings", Context.MODE_PRIVATE).getString(ReaderTheme.PREF, null)) }
    androidx.compose.runtime.CompositionLocalProvider(LocalReaderTheme provides readerTheme) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned {
                readerRootOriginInRoot = it.positionInRoot()
                readerRootCoordinates = it
            }
    ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val up = waitForUpOrCancellation(pass = PointerEventPass.Final)
                    // Child controls and annotated words consume their own taps. A tap on
                    // otherwise empty screen space dismisses the active information card.
                    if (up != null && !up.isConsumed) {
                        selectedWord = null
                        selectedMeaning = null
                        showTitleMeaning = false
                    }
                }
            }
            .readerBackground(readerTheme)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp)
                .onGloballyPositioned { bookmarkToolbarCoordinates = it },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "◀",
                fontSize = 13.sp,
                color = AppColors.TextSecondary,
                modifier = Modifier.clickable(onClick = onBack).padding(end = 9.dp)
            )
            Text(
                "Stories",
                fontSize = 17.sp,
                color = AppColors.TextSecondary,
                modifier = Modifier.clickable(onClick = onBack)
            )
            Spacer(Modifier.weight(1f))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .tutorialTarget("reader.colors")
                        .size(24.dp)
                        .border(
                            width = 1.5.dp,
                            color = AppColors.Hint,
                            shape = androidx.compose.foundation.shape.CircleShape
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            highlightJlpt = !highlightJlpt
                            storySettingsPrefs.edit().putBoolean("highlight_jlpt", highlightJlpt).apply()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (highlightJlpt) {
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .background(Color(0xFF36C6CF), androidx.compose.foundation.shape.CircleShape)
                        )
                    }
                }
                Box(modifier = Modifier.size(34.dp).tutorialTarget("reader.tts"), contentAlignment = Alignment.Center) {
                    StoryInlineControl(
                        kind = when {
                            // Waiting for the two markers of a TTS zone: a breathing circle instead of play.
                            rangeSelectionMode && !(rangeSelectionStart != null && rangeSelectionEnd != null) -> "loading"
                            loopRequest?.second == "story-range-${story.id}" || loopRequest?.second == "story-all-${story.id}" -> "loop"
                            storyReadPlaying -> "pause"
                            else -> "play"
                        }, controlSize = 22.dp, glyphSize = 18.dp,
                        color = if (rangeSelectionMode || (rangeSelectionStart != null && rangeSelectionEnd != null) || loopRequest?.second == "story-range-${story.id}" || loopRequest?.second == "story-all-${story.id}") Color(0xFFFF9800) else AppColors.Hint,
                        onClick = onClick@{
                            if (rangeSelectionMode && !(rangeSelectionStart != null && rangeSelectionEnd != null)) {
                                // Tapped again before placing the markers: back to the ordinary, idle button.
                                rangeSelectionMode = false
                                rangeSelectionStart = null
                                rangeSelectionEnd = null
                                return@onClick
                            }
                            com.example.michi.ui.tutorial.HoldHint.STORY_VOICE.buttonUsed(context)
                            val selectedRange = if (rangeSelectionStart != null && rangeSelectionEnd != null)
                                minOf(rangeSelectionStart!!, rangeSelectionEnd!!) to maxOf(rangeSelectionStart!!, rangeSelectionEnd!!)
                            else null
                            val selectedText = selectedRange?.let { (start, end) ->
                                targetText.getStringAnnotations("sentenceText", 0, targetText.length)
                                    .filter { it.end > start && it.start < end }
                                    .joinToString("") { tag ->
                                        targetText.text.substring(maxOf(start, tag.start), minOf(end + 1, tag.end)).replace(WORD_JOINER.toString(), "")
                                    }
                            }
                            toggleStorySpeech(selectedText?.takeIf { it.isNotBlank() } ?: story.sentences.joinToString("。") { it.text },
                                if (selectedText != null) "story-range-${story.id}" else "story-all-${story.id}")
                        },
                        onDoubleClick = {
                            val selectedRange = if (rangeSelectionStart != null && rangeSelectionEnd != null)
                                minOf(rangeSelectionStart!!, rangeSelectionEnd!!) to maxOf(rangeSelectionStart!!, rangeSelectionEnd!!)
                            else null
                            val text = selectedRange?.let { (start, end) ->
                                targetText.getStringAnnotations("sentenceText", 0, targetText.length)
                                    .filter { it.end > start && it.start < end }
                                    .joinToString("") { tag -> targetText.text.substring(maxOf(start, tag.start), minOf(end + 1, tag.end)).replace(WORD_JOINER.toString(), "") }
                            }?.takeIf { it.isNotBlank() } ?: story.sentences.joinToString("。") { it.text }
                            loopRequest = text to if (selectedRange != null) "story-range-${story.id}" else "story-all-${story.id}"
                        },
                        onLongClick = {
                            com.example.michi.ui.tutorial.HoldHint.STORY_VOICE.markSeen(context)
                            // A completed range is the active story-reading mode. Long-press
                            // again clears it and restores whole-story playback as the default.
                            val hasCompletedRange = rangeSelectionStart != null && rangeSelectionEnd != null
                            rangeSelectionMode = if (hasCompletedRange) false else !rangeSelectionMode
                            rangeSelectionStart = null
                            rangeSelectionEnd = null
                            storySettingsPrefs.edit().remove("tts_range_${story.id}").apply()
                            loopRequest = null
                            com.example.michi.data.repository.stopMichiTts(ttsEngine)
                            playingUtteranceId = null
                            storyReadPlaying = false
                            selectedWord = null
                            selectedMeaning = null
                            showTitleMeaning = false
                        }
                    )
                }
                Box {
                    Text(
                        text = "Aa ${storyFontSize}", fontSize = 14.sp, color = AppColors.TextPrimary,
                        modifier = Modifier
                            .background(if (fontMenuExpanded) AppColors.Highlight else Color.Transparent, RoundedCornerShape(6.dp))
                            .clickable { fontMenuExpanded = true }
                            .padding(horizontal = 10.dp, vertical = 9.dp)
                    )
                    DropdownMenu(expanded = fontMenuExpanded, onDismissRequest = { fontMenuExpanded = false }) {
                        listOf("Extra small" to 13, "Small" to 16, "Default" to 19, "Large" to 23, "Extra large" to 27, "Very large" to 31).forEach { (label, size) ->
                            DropdownMenuItem(
                                text = { Text("$label · ${size}sp") },
                                onClick = {
                                    storyFontSize = size
                                    storySettingsPrefs.edit().putInt("font_size", size).apply()
                                    fontMenuExpanded = false
                                }
                            )
                        }
                    }
                }
                Text(
                    text = if (showKana) "あ 文" else "あ", fontSize = 19.sp,
                    color = if (showKana) AppColors.HighlightText else AppColors.TextPrimary,
                    modifier = Modifier
                        .background(if (showKana) AppColors.Highlight else Color.Transparent, RoundedCornerShape(6.dp))
                        .clickable { selectedWord = null; selectedMeaning = null; showTitleMeaning = false; showKana = !showKana }
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                )
                Box(
                    modifier = Modifier
                        .size(width = 30.dp, height = 62.dp)
                        .tutorialTarget("reader.bookmark")
                        .onGloballyPositioned {
                            bookmarkIconOriginInRoot = it.positionInRoot()
                            bookmarkIconCoordinates = it
                        }
                        .clickable(enabled = bookmarkPosition != null) {
                            bookmarkPosition = null
                            storySettingsPrefs.edit().remove("bookmark_${story.id}").apply()
                            bookmarkDragActive = false
                        }
                        .pointerInput(story.id, targetText, textLayout, bookmarkStyle) {
                            val bookmarkInset = androidx.compose.ui.geometry.Offset(
                                with(density) { 6.dp.toPx() }, with(density) { 8.5.dp.toPx() }
                            )
                            detectDragGestures(
                                onDragStart = {
                                    if (bookmarkPosition == null) {
                                        val root = readerRootCoordinates
                                        val icon = bookmarkIconCoordinates
                                        val slotTopLeftInReader = if (root != null && icon != null) {
                                            root.localPositionOf(icon, androidx.compose.ui.geometry.Offset.Zero)
                                        } else bookmarkIconOriginInRoot - readerRootOriginInRoot
                                        bookmarkDragTopLeftRoot = slotTopLeftInReader + bookmarkInset
                                        bookmarkDragActive = true
                                    }
                                },
                                onDrag = { change, dragAmount ->
                                    if (bookmarkDragActive && bookmarkPosition == null) {
                                        change.consume()
                                        bookmarkDragTopLeftRoot += dragAmount
                                    }
                                },
                                onDragEnd = {
                                    if (bookmarkDragActive && bookmarkPosition == null) {
                                        val centerInReader = bookmarkDragTopLeftRoot + androidx.compose.ui.geometry.Offset(
                                            with(density) { 9.dp.toPx() }, with(density) { 22.5.dp.toPx() }
                                        )
                                        val centerInRoot = readerRootCoordinates?.localToRoot(centerInReader)
                                            ?: (centerInReader + readerRootOriginInRoot)
                                        finishBookmarkDrop(centerInRoot)
                                    }
                                },
                                onDragCancel = { if (bookmarkPosition == null) bookmarkDragActive = false }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = rememberBookmarkPainter(bookmarkStyle), contentDescription = null,
                        colorFilter = ColorFilter.colorMatrix(
                            androidx.compose.ui.graphics.ColorMatrix().apply { setToSaturation(0f) }
                        ),
                        modifier = Modifier.size(width = 18.dp, height = 45.dp)
                    )
                    if (bookmarkPosition == null && !bookmarkDragActive) {
                        Image(
                            painter = rememberBookmarkPainter(bookmarkStyle),
                            contentDescription = com.example.michi.translate.UiText.of("Drag bookmark into story"),
                            modifier = Modifier.size(width = 18.dp, height = 45.dp)
                        )
                    }
                }
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                state = storyListState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = com.example.michi.ui.components.BOX_ROOM),   // room for the box of a word in the last lines
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                item(key = "story-title-${story.id}") {
                    Column(
                        modifier = Modifier.fillMaxWidth()
                            .padding(readerTheme.titleOuterPadding())
                            .readerTitleDecor(readerTheme)
                            .padding(readerTheme.titleInnerPadding())
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
                                StoryInlineControl(
                                    kind = when {
                                        loopRequest?.second == "story-title-${story.id}" -> "loop"
                                        playingUtteranceId == "story-title-${story.id}" -> "pause"
                                        else -> "play"
                                    },
                                    color = readerTheme.titleHint() ?: AppColors.Hint,
                                    onClick = {
                                        selectedWord = null
                                        selectedMeaning = null
                                        toggleStorySpeech(story.title, "story-title-${story.id}")
                                    },
                                    onDoubleClick = {
                                        loopRequest = story.title to "story-title-${story.id}"
                                    }
                                )
                            }
                            val titleAnnotatedText = remember(story.id, highlightJlpt, words, selectedWord) {
                                buildTitleAnnotatedString(story, highlightJlpt, wordRepository, selectedWord, onDark = readerTheme.titleInk() != null, selection = readerTheme.titleSelectionColor())
                            }
                            Box(Modifier.weight(1f)) { com.example.michi.ui.components.QuickHold { Text(
                                text = titleAnnotatedText,
                                fontSize = 24.sp, lineHeight = 32.sp, color = readerTheme.titleInk() ?: AppColors.Ink,
                                modifier = Modifier.fillMaxWidth()
                                    .onGloballyPositioned { titleTextOriginInRoot = it.positionInRoot() }
                                    .pointerInput(story.id, titleAnnotatedText, titleTextLayout, selectedWord) {
                                        detectTapGestures(
                                            onLongPress = {
                                                val titleSentence = ReadingSentence(
                                                    id = "${story.id}-title",
                                                    text = story.title,
                                                    translationEn = story.titleTranslationEn,
                                                    annotations = story.titleAnnotations,
                                                    advancedAnalysis = story.titleAnalysis
                                                )
                                                selectedWord = null
                                                selectedMeaning = null
                                                showTitleMeaning = false
                                                onSentenceLongPress(titleSentence)
                                            },
                                            onTap = { point ->
                                                val layout = titleTextLayout ?: return@detectTapGestures
                                                if (titleAnnotatedText.isEmpty()) return@detectTapGestures
                                                val offset = layout.getOffsetForPosition(point)
                                                // Hit-test the actual glyph bounds first. getOffsetForPosition()
                                                // rounds to the nearest character and can drift into the
                                                // adjacent token when tapping a word's edge.
                                                val tag = titleAnnotatedText.getStringAnnotations("title_word", 0, titleAnnotatedText.length)
                                                    .firstOrNull { candidate ->
                                                        (candidate.start until candidate.end).any { charOffset ->
                                                            val bounds = layout.getBoundingBox(charOffset)
                                                            bounds.contains(point)
                                                        }
                                                    }
                                                    ?: titleAnnotatedText.getStringAnnotations("title_word", 0, titleAnnotatedText.length)
                                                        .firstOrNull { offset >= it.start && offset < it.end }
                                                    ?: run {
                                                        selectedWord = null
                                                        return@detectTapGestures
                                                    }
                                                val tokenIndex = tag.item.toIntOrNull() ?: return@detectTapGestures
                                                val annotation = story.titleAnnotations.getOrNull(tokenIndex) ?: return@detectTapGestures
                                                val titleSentence = ReadingSentence(
                                                    id = "${story.id}-title",
                                                    text = story.title,
                                                    translationEn = story.titleTranslationEn,
                                                    annotations = story.titleAnnotations,
                                                    advancedAnalysis = story.titleAnalysis
                                                )
                                                if (selectedWord?.sentence?.id == titleSentence.id && selectedWord?.annotation == annotation) {
                                                    selectedWord = null
                                                } else {
                                                    // getOffsetForPosition() may return text.length when the tap
                                                    // lands at the trailing edge of the title. Bounding boxes
                                                    // require a character index in 0 until text.length.
                                                    val safeOffset = offset.coerceIn(0, titleAnnotatedText.length - 1)
                                                    val bounds = layout.getBoundingBox(safeOffset)
                                                    popupOffsetPx = (titleTextOriginInRoot.y - storyBoxOriginInRoot.y).toInt() +
                                                        bounds.bottom.toInt() + with(density) { 8.dp.roundToPx() }
                                                    selectedWord = SelectedStoryWord(titleSentence, annotation, tag.start, tag.end)
                                                    if (storySettingsPrefs.getBoolean("auto_read_entries", false)) {
                                                        safeSpeakMichiTts(ttsEngine, com.example.michi.data.repository.SpokenForm.of(annotation), "story-entry-${titleSentence.id}", context)
                                                    }
                                                }
                                                selectedMeaning = null
                                                showTitleMeaning = false
                                            }
                                        )
                                    }
                                    .background(if (showTitleMeaning) readerTheme.titleSelectionColor() else Color.Transparent)
                                    .drawBehind { cursorTick; drawReadingCursor(cursorAnim, 1) },
                                onTextLayout = { titleTextLayout = it }
                            ) } }
                            Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
                                StoryInlineControl(kind = "meaning", onClick = {
                                    selectedWord = null; selectedMeaning = null
                                    showTitleMeaning = !showTitleMeaning
                                })
                            }
                        }
                    }
                }
                item(key = "story-text-${story.id}") {
                    val popupOpen = selectedWord != null || selectedMeaning != null
                    Box(
                        // The tapped-word box may reach below the text: this item is drawn above the "Next part" one,
                        // which stays in place; the room to scroll to the whole box is at the very end of the list.
                        modifier = Modifier.zIndex(if (popupOpen) 1f else 0f).fillMaxWidth().onGloballyPositioned { coordinates ->
                            storyBoxOriginInRoot = coordinates.positionInRoot()
                            storyBoxCoordinates = coordinates
                            storyBoxHeightPx = coordinates.size.height
                        }
                    ) {
                        // Draw the placed bookmark silhouette before the text so Japanese glyphs
                        // remain readable; hide it during dragging to avoid an old-position shadow.
                        val bookmarkWidthPx = with(density) { 18.dp.toPx() }
                        val bookmarkHeightPx = with(density) { 45.dp.toPx() }
                        val bookmarkTopLeftInStoryBox = bookmarkAnchor?.let { anchor ->
                            androidx.compose.ui.geometry.Offset(
                                textOriginInRoot.x - storyBoxOriginInRoot.x + anchor.x - bookmarkWidthPx / 2f,
                                textOriginInRoot.y - storyBoxOriginInRoot.y + anchor.y - bookmarkHeightPx / 2f
                            )
                        }
                        if (!bookmarkDragActive && bookmarkPosition != null && bookmarkTopLeftInStoryBox != null) {
                            Box(
                                modifier = Modifier
                                    .offset {
                                        IntOffset(
                                            (bookmarkTopLeftInStoryBox.x + bookmarkSettle.value.x).toInt(),
                                            (bookmarkTopLeftInStoryBox.y + bookmarkSettle.value.y).toInt()
                                        )
                                    }
                                    .size(width = 18.dp, height = 45.dp)
                            ) {
                                Image(
                                    painter = rememberBookmarkPainter(bookmarkStyle),
                                    contentDescription = null,
                                    colorFilter = ColorFilter.tint(AppColors.Ink, BlendMode.SrcIn),
                                    modifier = Modifier.offset(x = 2.dp, y = 2.dp).fillMaxSize()
                                )
                            }
                        }
                        com.example.michi.ui.tutorial.TutorialPlace("reader")
                        com.example.michi.ui.tutorial.SentencePage(story.id)
                        // The tutorial points at the first sentence (its lines, across the text's width), not the whole story.
                        var storyTextCoords by remember { mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates?>(null) }
                        LaunchedEffect(textLayout, storyTextCoords, targetText) {
                            val layout = textLayout ?: return@LaunchedEffect
                            val coords = storyTextCoords?.takeIf { it.isAttached } ?: return@LaunchedEffect
                            val tag = targetText.getStringAnnotations("sentenceText", 0, targetText.length).firstOrNull() ?: return@LaunchedEffect
                            if (tag.end > layout.layoutInput.text.length) return@LaunchedEffect
                            val first = layout.getLineForOffset(tag.start)
                            val last = layout.getLineForOffset((tag.end - 1).coerceAtLeast(tag.start))
                            val origin = coords.localToWindow(androidx.compose.ui.geometry.Offset.Zero)
                            com.example.michi.ui.tutorial.Tutorials.targets["reader.sentence"] = androidx.compose.ui.geometry.Rect(
                                origin.x, origin.y + layout.getLineTop(first), origin.x + coords.size.width, origin.y + layout.getLineBottom(last)
                            )
                        }
                        DisposableEffect(Unit) { onDispose { com.example.michi.ui.tutorial.Tutorials.targets.remove("reader.sentence") } }
                        com.example.michi.ui.components.QuickHold { Text(
                            text = targetText,
                            inlineContent = inlineContent,
                            modifier = Modifier
                                .fillMaxWidth()
                                // Always reserve the furigana overlay band, so toggling readings
                                // never moves the Japanese text itself.
                                .padding(top = 26.dp)
                                .onGloballyPositioned { coordinates -> textOriginInRoot = coordinates.positionInRoot(); storyTextCoords = coordinates }
                                .drawBehind { cursorTick; drawReadingCursor(cursorAnim, 0) }
                                .pointerInput(targetText, selectedWord, selectedMeaning, story.id, rangeSelectionMode) {
                                    detectTapGestures(
                                        onLongPress = { point ->
                                            val layout = textLayout?.takeIf { textLayoutSnapshot == targetText.text }
                                            if (layout != null) {
                                                val offset = layout.getOffsetForPosition(point)
                                                val sentenceTag = targetText.getStringAnnotations("sentenceText", 0, targetText.length)
                                                    .firstOrNull { offset >= it.start && offset < it.end }
                                                val sentence = sentenceTag?.let { tag -> story.sentences.firstOrNull { it.id == tag.item } }
                                                if (sentence != null) {
                                                    selectedWord = null
                                                    selectedMeaning = null
                                                    showTitleMeaning = false
                                                    onSentenceLongPress(sentence)
                                                }
                                            }
                                        },
                                        onTap = { point ->
                                            val layout = textLayout?.takeIf { textLayoutSnapshot == targetText.text }
                                                ?: return@detectTapGestures
                                            if (rangeSelectionMode) {
                                                val offset = layout.getOffsetForPosition(point).coerceIn(0, (targetText.length - 1).coerceAtLeast(0))
                                                val sentenceTag = targetText.getStringAnnotations("sentenceText", 0, targetText.length)
                                                    .firstOrNull { offset >= it.start && offset < it.end } ?: return@detectTapGestures
                                                val charOffset = offset.coerceIn(sentenceTag.start, sentenceTag.end - 1)
                                                if (rangeSelectionStart == null || rangeSelectionEnd != null) {
                                                    rangeSelectionStart = charOffset
                                                    rangeSelectionEnd = null
                                                    storySettingsPrefs.edit().remove("tts_range_${story.id}").apply()
                                                } else {
                                                    rangeSelectionEnd = charOffset
                                                    val a = minOf(rangeSelectionStart!!, charOffset)
                                                    val b = maxOf(rangeSelectionStart!!, charOffset)
                                                    storySettingsPrefs.edit().putString("tts_range_${story.id}", "$a:$b").apply()
                                                    // The range is complete: leave selection mode so normal
                                                    // word/element taps work immediately while the orange
                                                    // highlight remains saved for this story.
                                                    rangeSelectionMode = false
                                                }
                                                selectedWord = null
                                                selectedMeaning = null
                                                showTitleMeaning = false
                                                return@detectTapGestures
                                            }
                                            // Resolve the tapped word from the actual glyph bounds rather than
                                            // getOffsetForPosition(), which can assign a tap on a glyph's right
                                            // edge to the following character/word. This is especially important
                                            // for adjacent annotations and one-character entries.
                                            val wordTags = targetText.getStringAnnotations("word", 0, targetText.length)
                                            val verticalTolerance = with(density) { 4.dp.toPx() }
                                            val horizontalTolerance = with(density) { 3.dp.toPx() }
                                            // The glyph under the finger. If it belongs to no element but directly follows one, the tap
                                            // belongs to that element (it used to jump to the NEXT element near an element's edge).
                                            val glyphUnderFinger = run {
                                                val near = layout.getOffsetForPosition(point)
                                                listOf(near, near - 1).firstOrNull { it in 0 until targetText.length && layout.getBoundingBox(it).contains(point) }
                                            }
                                            val ownerOfGlyph = glyphUnderFinger?.let { g ->
                                                wordTags.firstOrNull { g >= it.start && g < it.end } ?: wordTags.lastOrNull { it.end == g }
                                            }
                                            val annotationTag = ownerOfGlyph ?: wordTags
                                                .asSequence()
                                                .filter { tag ->
                                                    (tag.start until tag.end).any { charOffset ->
                                                        val bounds = layout.getBoundingBox(charOffset)
                                                        point.y >= bounds.top - verticalTolerance &&
                                                                point.y <= bounds.bottom + verticalTolerance
                                                    }
                                                }
                                                .mapNotNull { tag ->
                                                    val nearestDistance = (tag.start until tag.end)
                                                        .map { charOffset ->
                                                            val bounds = layout.getBoundingBox(charOffset)
                                                            if (point.y < bounds.top - verticalTolerance ||
                                                                point.y > bounds.bottom + verticalTolerance) {
                                                                Float.POSITIVE_INFINITY
                                                            } else {
                                                                when {
                                                                    point.x < bounds.left -> bounds.left - point.x
                                                                    point.x > bounds.right -> point.x - bounds.right
                                                                    else -> 0f
                                                                }
                                                            }
                                                        }
                                                        .minOrNull() ?: Float.POSITIVE_INFINITY
                                                    if (nearestDistance <= horizontalTolerance) tag to nearestDistance else null
                                                }
                                                // Annotation ranges are in text order, so ties at a shared glyph
                                                // boundary resolve to the earlier entry rather than jumping right.
                                                .minByOrNull { it.second }
                                                ?.first
                                            if (annotationTag == null) {
                                                selectedWord = null
                                                selectedMeaning = null
                                                showTitleMeaning = false
                                                return@detectTapGestures
                                            }
                                            val data = parseWordTag(annotationTag.item, story) ?: return@detectTapGestures
                                            if (!annotationCanBeInteractive(data.annotation)) {
                                                selectedWord = null
                                                selectedMeaning = null
                                                showTitleMeaning = false
                                                return@detectTapGestures
                                            }
                                            val regular = data.annotation.entryId?.let { id -> wordRepository.getWordById(id) }
                                            val sp = if (regular == null) storyRepository.findSpEntry(story, data.sentence, data.annotation) else null
                                            if (regular == null && sp == null && !annotationHasUsableDictionaryFallback(data.annotation)) {
                                                selectedWord = null
                                                selectedMeaning = null
                                                showTitleMeaning = false
                                                return@detectTapGestures
                                            }
                                            if (selectedWord?.sentence?.id == data.sentence.id && selectedWord?.annotation == data.annotation && selectedMeaning == null) {
                                                selectedWord = null
                                            } else {
                                                val targetOffset = (annotationTag.end - 1).coerceAtLeast(annotationTag.start)
                                                val bounds = layout.getBoundingBox(targetOffset)
                                                popupOffsetPx = (textOriginInRoot.y - storyBoxOriginInRoot.y).toInt() + bounds.bottom.toInt() + with(density) { 8.dp.roundToPx() }
                                                selectedWord = data.copy(globalStart = annotationTag.start, globalEnd = annotationTag.end)
                                                if (storySettingsPrefs.getBoolean("auto_read_entries", false)) {
                                                    safeSpeakMichiTts(ttsEngine, com.example.michi.data.repository.SpokenForm.of(data.annotation), "story-entry-${story.id}-${data.sentence.id}", context)
                                                }
                                                selectedMeaning = null
                                                showTitleMeaning = false
                                            }
                                        }
                                    )
                                },
                            onTextLayout = { layout: androidx.compose.ui.text.TextLayoutResult ->
                                textLayout = layout
                                textLayoutSnapshot = targetText.text
                            },
                            style = TextStyle(color = AppColors.Ink, fontSize = storyFontSize.sp, lineHeight = (storyFontSize * 54f / 23f).sp, fontFamily = com.example.michi.ui.theme.JapaneseFont.family)
                        ) }
                        if (showKana) {
                            val layout = textLayout
                            if (layout != null) {
                                // Draw furigana on a single Canvas in the same Box as the story Text.
                                // TextLayoutResult bounds are local to the Text content, so only the
                                // Text's reserved top padding is added to Y. Using sibling Text
                                // composables with Modifier.offset introduced line-dependent drift.
                                androidx.compose.foundation.Canvas(
                                    modifier = Modifier.matchParentSize()
                                        .onGloballyPositioned { coordinates ->
                                            furiganaCanvasOriginInRoot = coordinates.positionInRoot()
                                        }
                                ) {
                                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                        textSize = with(density) { (storyFontSize * 10f / 23f).sp.toPx() }
                                        color = android.graphics.Color.rgb(54, 126, 156)
                                        typeface = com.example.michi.ui.theme.JapaneseFont.typeface()
                                        textAlign = Paint.Align.LEFT
                                    }
                                    val mainTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                        textSize = with(density) { storyFontSize.sp.toPx() }
                                        typeface = com.example.michi.ui.theme.JapaneseFont.typeface()
                                    }
                                    // TextLayoutResult positions are local to the actual text layout,
                                    // while Canvas coordinates are local to the overlay. Convert between
                                    // those coordinate spaces using root positions, not positionInParent().
                                    val textOriginX = textOriginInRoot.x - furiganaCanvasOriginInRoot.x
                                    val textOriginY = textOriginInRoot.y - furiganaCanvasOriginInRoot.y
                                    val mainFontMetrics = mainTextPaint.fontMetrics
                                    val mainFontHeight = mainFontMetrics.descent - mainFontMetrics.ascent
                                    // Keep the first visual line at its earlier position while retaining
                                    // the corrected lower position for subsequent lines.
                                    story.sentences.forEach sentenceLoop@ { sentence ->
                                        val sentenceTag = targetText.getStringAnnotations("sentenceText", 0, targetText.length)
                                            .firstOrNull { it.item == sentence.id } ?: return@sentenceLoop
                                        val tokens = furiganaTokens[sentence.id].orEmpty()
                                        // Tokens count the sentence's own characters; the shown text may also hold invisible
                                        // joiners (words kept whole): where each character really is.
                                        val shownAt = (sentenceTag.start until minOf(sentenceTag.end, layout.layoutInput.text.length))
                                            .filter { targetText[it] != WORD_JOINER }
                                        val normalized = normalizeStoryText(sentence.text)
                                        val sourceRanges = resolveAnnotationRanges(sentence.text, sentence.annotations)
                                        tokens.forEach tokenLoop@ { token ->
                                            if (token.surface.none(::isKanjiCharacter)) return@tokenLoop
                                            if (token.start < 0 || token.end > shownAt.size || token.end <= token.start) return@tokenLoop

                                            // Prefer a stored reading only when a resolved annotation exactly
                                            // matches this token. Otherwise use Kuromoji's contextual reading.
                                            val exactAnnotationIndex = sentence.annotations.indices.firstOrNull { index ->
                                                val sourceRange = sourceRanges[index] ?: return@firstOrNull false
                                                val displayStart = normalized.originalToDisplay[sourceRange.first.coerceIn(0, sentence.text.length)]
                                                val displayEnd = normalized.originalToDisplay[sourceRange.second.coerceIn(0, sentence.text.length)]
                                                displayStart == token.start && displayEnd == token.end &&
                                                        sentence.annotations[index].surface == token.surface
                                            }
                                            val reading = token.reading?.takeIf { it.isNotBlank() }
                                                ?: exactAnnotationIndex?.let { readingByAnnotation["${sentence.id}|$it"] }
                                                ?: sentence.annotations.indices.firstNotNullOfOrNull { index ->
                                                    val sourceRange = sourceRanges[index] ?: return@firstNotNullOfOrNull null
                                                    val displayStart = normalized.originalToDisplay[sourceRange.first.coerceIn(0, sentence.text.length)]
                                                    val displayEnd = normalized.originalToDisplay[sourceRange.second.coerceIn(0, sentence.text.length)]
                                                    if (displayStart < token.end && displayEnd > token.start)
                                                        readingByAnnotation["${sentence.id}|$index"] else null
                                                }
                                            if (reading.isNullOrBlank()) return@tokenLoop

                                            val offsets = shownAt.subList(token.start, token.end)
                                            val kanjiOffsets = offsets.filter { offset ->
                                                isKanjiCharacter(targetText[offset])
                                            }
                                            if (kanjiOffsets.isEmpty()) return@tokenLoop
                                            // For a token wrapping across lines, place the reading over the
                                            // line containing the most kanji instead of dropping it entirely.
                                            val lineNumber = kanjiOffsets.groupBy(layout::getLineForOffset)
                                                .maxByOrNull { it.value.size }?.key ?: return@tokenLoop
                                            // Center over the token's visible characters on that line (including
                                            // okurigana), while using kanji positions to choose the line.
                                            val lineOffsets = offsets.filter { layout.getLineForOffset(it) == lineNumber }
                                            val boxes = lineOffsets.map(layout::getBoundingBox)
                                            val left = boxes.minOf { it.left }
                                            val right = boxes.maxOf { it.right }
                                            // Keep the same baseline correction on every visual line. The old
                                            // second-line adjustment introduced a constant downward drift.
                                            val readingDownshiftPx = with(density) { 2.dp.toPx() }
                                            val lineTop = layout.getLineTop(lineNumber)
                                            val lineBottom = layout.getLineBottom(lineNumber)
                                            val glyphTop = lineTop + ((lineBottom - lineTop) - mainFontHeight) / 2f
                                            val readingWidth = paint.measureText(reading)
                                            val x = textOriginX + (left + right) / 2f - readingWidth / 2f
                                            val baseline = textOriginY + glyphTop + readingDownshiftPx - paint.fontMetrics.descent
                                            drawContext.canvas.nativeCanvas.drawText(reading, x, baseline, paint)
                                        }
                                    }
                                }
                            }
                        }
                        if (selectedWord != null || selectedMeaning != null) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .offset { IntOffset(0, popupOffsetPx.coerceAtLeast(0)) }
                                    .onGloballyPositioned { boxHeightPx = it.size.height }
                                    .background(AppColors.CardBackground)
                            ) {
                                if (selectedMeaning != null) {
                                    val target = selectedMeaning!!
                                    MeaningInformationCard(target.sentence.translationEn.orEmpty(), raw = target.sentence.unitType == "imported")
                                } else {
                                    val target = selectedWord!!
                                    val regularWord = target.annotation.entryId?.let { id -> wordRepository.getWordById(id) }
                                    val spEntry = if (regularWord == null) storyRepository.findSpEntry(story, target.sentence, target.annotation) else null
                                    val entryUtteranceId = "story-entry-${story.id}-${target.sentence.id}"
                                    EntryInformationCard(
                                        target.annotation, regularWord, spEntry, wordRepository,
                                        useContextGlosses = useContextGlosses,
                                        isPlaying = playingUtteranceId == entryUtteranceId,
                                        isLooping = loopRequest?.second == entryUtteranceId,
                                        onPlay = { pronunciation ->
                                            toggleStorySpeech(pronunciation, entryUtteranceId)
                                        },
                                        onDoublePlay = { pronunciation ->
                                            loopRequest = pronunciation to entryUtteranceId
                                        },
                                        onOpenDetails = {
                                            storyInfoWordId = regularWord?.id
                                            showStoryEntryInfo = true
                                        }
                                    )
                                }
                            }
                        }
                        if (showStoryEntryInfo && storyInfoWordId != null) {
                            val infoWord = wordRepository.getWordById(storyInfoWordId!!)
                            if (infoWord != null) {
                                EntryInformationDialog(
                                    word = infoWord,
                                    onDismiss = { showStoryEntryInfo = false },
                                    onSrsChange = { wordRepository.setSrs(infoWord.id, it) },
                                    onToggleGhost = { wordRepository.toggleGhosted(infoWord.id) }
                                )
                            }
                        }
                        // Draw the placed icon in the same story-box coordinate space as its
                        // silhouette. This prevents the visible bookmark drifting away from
                        // the saved word because of root/parent offsets.
                        if (bookmarkPosition != null && bookmarkTopLeftInStoryBox != null) {
                            Box(
                                modifier = Modifier
                                    .offset {
                                        IntOffset(
                                            (bookmarkTopLeftInStoryBox.x + bookmarkSettle.value.x).toInt(),
                                            (bookmarkTopLeftInStoryBox.y + bookmarkSettle.value.y).toInt()
                                        )
                                    }
                                    .size(width = 18.dp, height = 45.dp)
                                    .zIndex(1000f)
                                    // Keep this pointer target composed while dragging. Removing it
                                    // at drag start cancels pointerInput and makes subsequent grabs glitch.
                                    .graphicsLayer { alpha = if (bookmarkDragActive) 0f else 1f }
                                    .pointerInput(story.id, bookmarkPosition, bookmarkStyle, targetText, textLayout) {
                                        // This pointerInput is attached to the 18x45 dp bookmark
                                        // itself, so local drag deltas can be applied directly to
                                        // the overlay's reader-local top-left position.
                                        detectDragGestures(
                                            onDragStart = { local ->
                                                val root = readerRootCoordinates
                                                val storyCoordinates = storyBoxCoordinates
                                                val placedTopLeftInReader = if (root != null && storyCoordinates != null) {
                                                    root.localPositionOf(storyCoordinates, bookmarkTopLeftInStoryBox + bookmarkSettle.value)
                                                } else {
                                                    storyBoxOriginInRoot - readerRootOriginInRoot + bookmarkTopLeftInStoryBox + bookmarkSettle.value
                                                }
                                                bookmarkDragTopLeftRoot = placedTopLeftInReader
                                                bookmarkDragActive = true
                                            },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                bookmarkDragTopLeftRoot += dragAmount
                                            },
                                            onDragEnd = {
                                                val centerInReader = bookmarkDragTopLeftRoot + androidx.compose.ui.geometry.Offset(
                                                    with(density) { 9.dp.toPx() },
                                                    with(density) { 22.5.dp.toPx() }
                                                )
                                                val centerInRoot = readerRootCoordinates?.localToRoot(centerInReader)
                                                    ?: (centerInReader + readerRootOriginInRoot)
                                                finishBookmarkDrop(centerInRoot)
                                            },
                                            onDragCancel = { bookmarkDragActive = false }
                                        )
                                    }
                            ) {
                                Image(
                                    painter = rememberBookmarkPainter(bookmarkStyle),
                                    contentDescription = com.example.michi.translate.UiText.of("Placed bookmark"),
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }
                if (nextStory == null && showMarkBookRead) {
                    item(key = "story-book-end-${story.id}") {
                        Column(Modifier.fillMaxWidth().onGloballyPositioned { afterStoryPx = it.size.height }.padding(top = 18.dp, bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("— end of the book —", color = AppColors.TextSecondary, fontSize = 13.sp)
                            androidx.compose.material3.Button(onClick = onMarkBookRead, enabled = !bookIsRead, modifier = Modifier.padding(top = 8.dp)) {
                                Text(if (bookIsRead) "Book read ✓" else "Mark book as read")
                            }
                        }
                    }
                }
                if (nextStory != null) {
                    item(key = "story-next-${story.id}") {
                        Column(Modifier.fillMaxWidth().onGloballyPositioned { afterStoryPx = it.size.height }.padding(top = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("— end of this part —", color = AppColors.TextSecondary, fontSize = 13.sp)
                            androidx.compose.material3.Button(onClick = { leftForNext[0] = true; onNextStory() }, modifier = Modifier.padding(top = 8.dp)) {
                                // "Next · Part 2: Title": a middle dot, not a colon, since the title has a colon of its own.
                                val nextTitle = nextStory.titleTranslationEn?.takeIf { it.isNotBlank() } ?: nextStory.title
                                androidx.compose.material3.Text(com.example.michi.translate.translated("Next") + " · " + com.example.michi.translate.translated(nextTitle))
                            }
                        }
                    }
                }
                if (endRoomPx > 0) {
                    item(key = STORY_BOX_ROOM) { Spacer(Modifier.height(with(density) { endRoomPx.toDp() })) }
                }
            }
            if (showTitleMeaning) {
                MeaningInformationCard(
                    meaning = story.titleTranslationEn ?: "No title translation is available in this story's data.",
                    raw = story.sentences.firstOrNull()?.unitType == "imported",
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 54.dp, start = 16.dp, end = 16.dp)
                )
            }
        }
    } // Close the scrolling/content Column so the drag overlay is positioned in the outer reader Box.
        // The drag state is already in the outer reader Box's local coordinates.
        // Do not subtract the root origin again: that caused the floating icon to drift vertically.
        val floatingBookmarkTopLeft = if (bookmarkDragActive) bookmarkDragTopLeftRoot else null

        if (bookmarkDragActive && floatingBookmarkTopLeft != null) {
            Box(
                modifier = Modifier
                    .offset { IntOffset(floatingBookmarkTopLeft.x.toInt(), floatingBookmarkTopLeft.y.toInt()) }
                    .size(width = 18.dp, height = 45.dp)
                    .zIndex(10000f)
            ) {
                Image(
                    painter = rememberBookmarkPainter(bookmarkStyle),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(AppColors.Ink, BlendMode.SrcIn),
                    modifier = Modifier.offset(x = 2.dp, y = 2.dp).fillMaxSize()
                )
                Image(
                    painter = rememberBookmarkPainter(bookmarkStyle),
                    contentDescription = com.example.michi.translate.UiText.of("Bookmark being dragged"),
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

    }
    }
}

@Composable
private fun SentenceAnalysisScreen(
    story: ReadingStory,
    sentence: ReadingSentence,
    wordRepository: WordRepository,
    onBack: () -> Unit
) {
    ReviewSentenceAnalysisScreen(
        sentence = sentence,
        subtitle = story.title,
        wordRepository = wordRepository,
        onBack = onBack,
        isStory = true
    )
}

private data class SelectedStoryWord(
    val sentence: ReadingSentence,
    val annotation: StoryAnnotation,
    val globalStart: Int,
    val globalEnd: Int
)

private data class SelectedStoryMeaning(val sentence: ReadingSentence, val offset: Int)

private fun parseWordTag(value: String, story: ReadingStory): SelectedStoryWord? {
    val parts = value.split('|')
    if (parts.size != 2) return null
    val sentence = story.sentences.firstOrNull { it.id == parts[0] }
        ?: if (parts[0] == "${story.id}-title") ReadingSentence(
            id = "${story.id}-title",
            text = story.title,
            translationEn = story.titleTranslationEn,
            annotations = story.titleAnnotations,
            advancedAnalysis = story.titleAnalysis
        ) else return null
    val index = parts[1].toIntOrNull() ?: return null
    val annotation = sentence.annotations.getOrNull(index) ?: return null
    return SelectedStoryWord(sentence, annotation, -1, -1)
}

private fun playControlId(sentenceId: String) = "play_control_$sentenceId"
private fun meaningControlId(sentenceId: String) = "meaning_control_$sentenceId"

/**
 * For a button inside running text: it answers only where it is. (Android otherwise widens a small button's touch
 * area to 48 dp, which covered the first character of the sentence.)
 */
@Composable
private fun ExactTouch(content: @Composable () -> Unit) {
    val base = androidx.compose.ui.platform.LocalViewConfiguration.current
    val exact = remember(base) {
        object : androidx.compose.ui.platform.ViewConfiguration by base {
            override val minimumTouchTargetSize: androidx.compose.ui.unit.DpSize get() = androidx.compose.ui.unit.DpSize.Zero
        }
    }
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalViewConfiguration provides exact, content = content)
}

@Composable
internal fun StoryInlineControl(
    kind: String,
    onClick: () -> Unit,
    controlSize: Dp = 22.dp,
    glyphSize: Dp = 18.dp,
    color: Color = AppColors.Hint,
    backgroundColor: Color? = null,
    onLongClick: (() -> Unit)? = null,
    onDoubleClick: (() -> Unit)? = null
) {
    Box(
        modifier = Modifier
            .size(width = controlSize, height = controlSize)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
                onDoubleClick = onDoubleClick
            ),
        contentAlignment = Alignment.Center
    ) {
        if (kind == "meaning") {
            LocalReaderTheme.current.TranslationButton(glyphSize, backgroundColor ?: AppColors.Surface2, color)
        } else if (kind == "loading") {
            // Waiting for the zone's two markers: an empty circle that slowly shrinks and grows back (not a spinner,
            // which reads as "loading").
            val scale by androidx.compose.animation.core.rememberInfiniteTransition(label = "wait").animateFloat(
                1f, 0.62f, androidx.compose.animation.core.infiniteRepeatable(
                    androidx.compose.animation.core.tween(750, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                    androidx.compose.animation.core.RepeatMode.Reverse
                ), label = "breathe"
            )
            androidx.compose.foundation.Canvas(Modifier.size(glyphSize)) {
                val stroke = (1.9f * (glyphSize.value / 18f)).dp.toPx()
                drawCircle(color, radius = (size.width * 0.46f - stroke / 2f) * scale, style = Stroke(width = stroke))
            }
        } else androidx.compose.foundation.Canvas(Modifier.size(glyphSize)) {
            val c = color
            val stroke = (1.7f * (glyphSize.value / 18f)).dp.toPx()
            val w = size.width
            val h = size.height
            if (kind == "play" || kind == "pause") {
                drawCircle(color = c, radius = w * 0.46f, style = Stroke(width = stroke))
                drawCircle(color = c.copy(alpha = 0.13f), radius = w * 0.37f)
                if (kind == "pause") {
                    drawRect(color = c, topLeft = androidx.compose.ui.geometry.Offset(w * 0.34f, h * 0.28f), size = androidx.compose.ui.geometry.Size(w * 0.11f, h * 0.44f))
                    drawRect(color = c, topLeft = androidx.compose.ui.geometry.Offset(w * 0.55f, h * 0.28f), size = androidx.compose.ui.geometry.Size(w * 0.11f, h * 0.44f))
                } else {
                    val path = Path().apply {
                        moveTo(w * 0.40f, h * 0.27f)
                        lineTo(w * 0.40f, h * 0.73f)
                        lineTo(w * 0.72f, h * 0.50f)
                        close()
                    }
                    drawPath(path, color = c)
                }
            } else {
                // Two curved arrows forming a cycle, similar to a refresh/translation control.
                drawArc(color = c, startAngle = 205f, sweepAngle = 135f, useCenter = false,
                    topLeft = androidx.compose.ui.geometry.Offset(w * 0.13f, h * 0.13f),
                    size = androidx.compose.ui.geometry.Size(w * 0.74f, h * 0.74f), style = Stroke(width = stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round))
                drawArc(color = c, startAngle = 25f, sweepAngle = 135f, useCenter = false,
                    topLeft = androidx.compose.ui.geometry.Offset(w * 0.13f, h * 0.13f),
                    size = androidx.compose.ui.geometry.Size(w * 0.74f, h * 0.74f), style = Stroke(width = stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round))
                val a = Path().apply { moveTo(w * 0.17f, h * 0.24f); lineTo(w * 0.17f, h * 0.04f); lineTo(w * 0.36f, h * 0.15f); close() }
                val b = Path().apply { moveTo(w * 0.83f, h * 0.76f); lineTo(w * 0.83f, h * 0.96f); lineTo(w * 0.64f, h * 0.85f); close() }
                drawPath(a, color = c); drawPath(b, color = c)
            }
        }
    }
}

/** A story annotation can supply its own dictionary card when its source entry ID
 * (for example, a JMdict ID) is not present in Michi's separate learning dictionary.
 * Exclude explicitly flagged review cases so whitespace and known bad matches do not
 * become misleading clickable entries. */
/** True only for lexical items that should behave as word-level tap targets. */
private fun annotationCanBeInteractive(annotation: StoryAnnotation): Boolean {
    if (annotation.needsReview) return false
    val surface = annotation.surface
    if (surface.isBlank() || surface.all { it.isWhitespace() }) return false

    val pos = annotation.pos.orEmpty()
    val hasContextGloss = !annotation.contextId.isNullOrBlank() &&
        !annotation.contextualMeaningEn.isNullOrBlank()
    // Structural tokens remain non-interactive. Particles/auxiliaries may be tapped
    // when the story supplies an occurrence-specific gloss for that exact token.
    if (pos.startsWith("補助記号") || pos.startsWith("空白") ||
        ((pos.startsWith("助詞") || pos.startsWith("助動詞") ||
            annotation.kind.equals("grammar", ignoreCase = true) ||
            annotation.matchedKind.equals("grammar", ignoreCase = true)) && !hasContextGloss)) return false

    // Defensive filter for punctuation/quote-only surfaces even if POS is missing.
    if (surface.all { ch ->
            ch.isWhitespace() || ch in "、。，．・：；？！!?.,;:'\"「」『』（）()［］[]【】〈〉《》〔〕…—―〜～　"
        }) return false
    return true
}

private fun annotationHasUsableDictionaryFallback(annotation: StoryAnnotation): Boolean =
    annotationCanBeInteractive(annotation) &&
        (!annotation.entryId.isNullOrBlank() || !annotation.contextId.isNullOrBlank()) &&
        (!annotation.meaningEn.isNullOrBlank() || !annotation.contextualMeaningEn.isNullOrBlank())

private fun buildTitleAnnotatedString(
    story: ReadingStory,
    highlightJlpt: Boolean,
    wordRepository: WordRepository,
    selectedWord: SelectedStoryWord?,
    onDark: Boolean = false,
    selection: Color = AppColors.Highlight
) = buildAnnotatedString {
    val title = story.title
    val tokens = story.titleAnnotations.withIndex()
        .filter { (_, annotation) ->
            annotation.start >= 0 && annotation.end > annotation.start &&
                annotation.end <= title.length && title.substring(annotation.start, annotation.end) == annotation.surface &&
                annotation.surface.any(Char::isLetterOrDigit)   // spaces, brackets and other marks are not words to tap
        }
        .sortedBy { it.value.start }
    var cursor = 0
    tokens.forEach { (tokenIndex, annotation) ->
        if (annotation.start < cursor) return@forEach
        append(title.substring(cursor, annotation.start))
        val regularWord = annotation.entryId?.let(wordRepository::getWordById)
        val level = regularWord?.jlptLevel?.name ?: annotation.matchedLevel
            ?: if (annotation.kind.equals("vocab", true) || annotation.matchedKind.equals("vocab", true)) "SP" else null
        val isName = regularWord?.kind == MichiWordKind.NAME ||
            annotation.kind.equals("name", true) || annotation.matchedKind.equals("name", true)
        val shouldHighlight = !isName && highlightJlpt && annotation.contextVocab == true &&
            level in wordRepository.highlightLevels()
        val isSelected = selectedWord?.sentence?.id == "${story.id}-title" && selectedWord.annotation == annotation
        val color = when {
            isSelected -> AppColors.HighlightText
            // On a dark title box (forest) the same colours, lightened so they stay readable.
            shouldHighlight && wordRepository.isEntryInReview(annotation.entryId, annotation.spProposal?.id, annotation.spProposal?.text ?: annotation.matchedText ?: annotation.lemma) -> if (onDark) Color(0xFFB9EFA2) else AppColors.InReviewGreen
            shouldHighlight -> if (onDark) Color(0xFFAFD8FF) else AppColors.LinkBlue
            else -> if (onDark) Color(0xFFF2F8E6) else AppColors.Ink
        }
        val start = length
        withStyle(SpanStyle(color = color, background = if (isSelected) selection else Color.Transparent)) { append(title.substring(annotation.start, annotation.end)) }
        addStringAnnotation("title_word", tokenIndex.toString(), start, length)
        cursor = annotation.end
    }
    append(title.substring(cursor))
}

private fun buildStoryText(
    story: ReadingStory,
    showKana: Boolean,
    selectedWord: SelectedStoryWord?,
    selectedMeaning: SelectedStoryMeaning?,
    readableAnnotations: Set<String>,
    highlightJlpt: Boolean,
    bookmarkPosition: String?,
    wordRepository: WordRepository,
    orangeRange: Pair<Int, Int>? = null,
    keepWordsWhole: Boolean = true,         // a word is never cut at the end of a line: it moves to the next one
    selection: Color = AppColors.Highlight
) = buildAnnotatedString {
    // Keep sentence text spans locally: AnnotatedString.Builder does not expose
    // getStringAnnotations while the annotated string is still being built.
    story.sentences.forEachIndexed { sentenceIndex, sentence ->
        val previousSentence = story.sentences.getOrNull(sentenceIndex - 1)
        if (sentenceIndex > 0 &&
            sentence.paragraphId != null &&
            previousSentence?.paragraphId != null &&
            sentence.paragraphId != previousSentence.paragraphId
        ) {
            append("\n\n")
        }
        val normalized = normalizeStoryText(sentence.text)
        val displayText = normalized.text
        val toRenderedOffset = IntArray(displayText.length + 1) { it }
        val sentenceSelectedForMeaning = selectedMeaning?.sentence?.id == sentence.id
        appendInlineContent(playControlId(sentence.id), "▶")
        addStringAnnotation("control", "play|${sentence.id}", length - 1, length)

        if (sentenceSelectedForMeaning) pushStyle(SpanStyle(background = selection))
        val sentenceTextStart = length
        var cursor = 0
        val sourceRanges = resolveAnnotationRanges(sentence.text, sentence.annotations)
        val annotations = sentence.annotations.withIndex()
            .mapNotNull { (index, annotation) ->
                val sourceRange = sourceRanges[index] ?: return@mapNotNull null
                val normalizedStart = normalized.originalToDisplay[sourceRange.first.coerceIn(0, sentence.text.length)]
                val normalizedEnd = normalized.originalToDisplay[sourceRange.second.coerceIn(0, sentence.text.length)]
                val start = toRenderedOffset[normalizedStart]
                val end = toRenderedOffset[normalizedEnd]
                if (start < 0 || end <= start || end > displayText.length) null
                else Triple(index, annotation, start to end)
            }
            .sortedWith(compareBy<Triple<Int, StoryAnnotation, Pair<Int, Int>>> { it.third.first }
                .thenByDescending { annotationPriority(it.second) }
                .thenBy { it.third.second - it.third.first })

        annotations.forEach { (index, annotation, range) ->
            val start = range.first
            val end = range.second
            if (start < cursor || start >= displayText.length) return@forEach
            append(displayText.substring(cursor, start))
            val key = "${sentence.id}|$index"
            val entryId = annotation.entryId
            val regularWord = entryId?.let(wordRepository::getWordById)
            val wordStart = length
            val chosen = selectedWord?.sentence?.id == sentence.id && selectedWord.annotation == annotation
            val effectiveLevel = regularWord?.jlptLevel?.name ?: annotation.matchedLevel
                ?: if (annotation.kind.equals("vocab", true) || annotation.matchedKind.equals("vocab", true)) "SP" else null
            val allowedHighlightLevel = effectiveLevel in wordRepository.highlightLevels()
            val isName = regularWord?.kind == MichiWordKind.NAME ||
                annotation.kind.equals("name", true) || annotation.matchedKind.equals("name", true)
            val jlptHighlight = !isName && highlightJlpt && annotation.contextVocab == true && allowedHighlightLevel
            val style = when {
                chosen -> SpanStyle(color = AppColors.HighlightText, background = selection)
                jlptHighlight && wordRepository.isEntryInReview(entryId, annotation.spProposal?.id, annotation.spProposal?.text ?: annotation.matchedText ?: annotation.lemma) -> SpanStyle(color = AppColors.InReviewGreen)
                jlptHighlight -> SpanStyle(color = AppColors.LinkBlue)
                else -> SpanStyle()
            }
            val surface = displayText.substring(start, end)
            withStyle(style) { append(if (keepWordsWhole) unbreakable(surface) else surface) }
            addStringAnnotation("word", key, wordStart, length)
            cursor = end
        }
        append(displayText.substring(cursor))
        if (length > sentenceTextStart) {
            addStringAnnotation("sentenceText", sentence.id, sentenceTextStart, length)
        }
        if (sentenceSelectedForMeaning) pop()
        val meaningStart = length
        appendInlineContent(meaningControlId(sentence.id), "↻")
        addStringAnnotation("control", "meaning|${sentence.id}", meaningStart, length)
        val nextSentence = story.sentences.getOrNull(sentenceIndex + 1)
        val startsNewParagraph = nextSentence != null &&
            sentence.paragraphId != null && nextSentence.paragraphId != null &&
            sentence.paragraphId != nextSentence.paragraphId
        if (nextSentence != null && !startsNewParagraph) append("　")
    }
    orangeRange?.let { (start, end) ->
        // The selected TTS zone spans the complete annotated string, including
        // inline play/translation controls and inter-sentence spacing.
        val safeStart = start.coerceIn(0, length)
        val safeEnd = (end + 1).coerceIn(safeStart, length)
        if (safeEnd > safeStart) {
            addStyle(SpanStyle(background = TTS_ZONE_COLOR), safeStart, safeEnd)
        }
    }
}

/** The selected TTS zone: a light, see-through orange that blends into every reading theme. */
private val TTS_ZONE_COLOR = Color(0xFFFFB74D).copy(alpha = 0.32f)

/** State of the reading cursor (plain fields: moved every frame, only the drawing is invalidated). */
private class ReadingCursorAnim {
    var x = 0f; var y = 0f; var vx = 0f; var vy = 0f; var alpha = 0f; var level = 0f; var surface = 0
    var boxWidth = 0f; var boxHeight = 0f; var line = -1
    // The highlight left behind on the previous line while it fades out.
    var targetX = 0f; var targetY = 0f
    var ghostVx = 0f; var ghostVy = 0f; var ghostTargetX = 0f; var ghostTargetY = 0f
    var ghostX = 0f; var ghostY = 0f; var ghostWidth = 0f; var ghostHeight = 0f; var ghostAlpha = 0f; var ghostSurface = 0
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawReadingCursor(anim: ReadingCursorAnim, surface: Int) {
    val grow = 1f + 0.45f * anim.level                   // clearly bigger when the voice is louder
    if (anim.ghostSurface == surface && anim.ghostAlpha >= 0.01f) drawCursorGlow(anim.ghostX, anim.ghostY, anim.ghostWidth, anim.ghostHeight, anim.ghostAlpha, 1f)
    if (anim.surface == surface && anim.alpha >= 0.01f) drawCursorGlow(anim.x, anim.y, anim.boxWidth, anim.boxHeight, anim.alpha, grow)
}

/** A soft block over one character: most opaque in the middle, fading out towards its edges, no outline. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCursorGlow(x: Float, y: Float, boxWidth: Float, boxHeight: Float, alpha: Float, grow: Float) {
    // The character's own size (a Japanese character is as tall as it is wide), not the line's, which includes
    // the spacing between lines. With the faded rim, the visible part at rest is about one character.
    val char = minOf(boxWidth.takeIf { it > 1f } ?: boxHeight, boxHeight).coerceAtLeast(12f)
    val h = char * 1.5f * grow
    val w = (boxWidth.coerceAtLeast(char * 0.5f) + 4.dp.toPx()) * 1.3f * (1f + (grow - 1f) * 0.6f)
    val center = androidx.compose.ui.geometry.Offset(x, y)
    val blue = Color(0xFF3D8BFF)
    // Drawn as a square with a round gradient, then squeezed to the character's width: the fade follows the block's shape.
    scale(scaleX = w / h, scaleY = 1f, pivot = center) {
        drawRect(
            androidx.compose.ui.graphics.Brush.radialGradient(
                0f to blue.copy(alpha = 0.20f * alpha),
                0.45f to blue.copy(alpha = 0.15f * alpha),
                1f to blue.copy(alpha = 0f),
                center = center, radius = h * 0.62f
            ),
            topLeft = androidx.compose.ui.geometry.Offset(x - h / 2f, y - h / 2f),
            size = androidx.compose.ui.geometry.Size(h, h)
        )
    }
}

/** Invisible, zero width: no line break is allowed where it stands. */
private const val WORD_JOINER = '\u2060'

private fun unbreakable(word: String): String = buildString {
    word.forEachIndexed { i, c ->
        // Not inside a surrogate pair, which is one character.
        if (i > 0 && !c.isLowSurrogate()) append(WORD_JOINER)
        append(c)
    }
}

/** A position in the shown text counted without the joiners (how page markers are saved), and back. */
private fun plainOffset(shown: CharSequence, offset: Int): Int = offset - (0 until offset.coerceAtMost(shown.length)).count { shown[it] == WORD_JOINER }

private fun shownOffset(shown: CharSequence, plain: Int): Int {
    var seen = 0
    for (i in shown.indices) {
        if (shown[i] == WORD_JOINER) continue
        if (seen == plain) return i
        seen++
    }
    return (shown.length - 1).coerceAtLeast(0)
}

/** Normalized display text plus a mapping from every source UTF-16 boundary to display UTF-16. */
private data class NormalizedStoryText(
    val text: String,
    val originalToDisplay: IntArray
)

/**
 * Aozora source text often uses blank lines and U+3000 indentation for a printed-page layout.
 * The reader is reflowable, so collapse repeated line breaks, strip line indentation, and
 * collapse horizontal whitespace while retaining a single explicit line break where present.
 * The offset map keeps annotation spans tied to the original source.
 */
private fun normalizeStoryText(source: String): NormalizedStoryText {
    val output = StringBuilder(source.length)
    val map = IntArray(source.length + 1)
    var pendingHorizontalSpace = false
    var i = 0
    while (i < source.length) {
        map[i] = output.length
        val ch = source[i]
        when {
            ch == '\r' || ch == '\n' -> {
                pendingHorizontalSpace = false
                if (output.isNotEmpty() && output.last() != '\n') output.append('\n')
                if (ch == '\r' && i + 1 < source.length && source[i + 1] == '\n') {
                    map[i + 1] = output.length
                    i++
                }
                map[i + 1] = output.length
            }
            ch == ' ' || ch == '\t' || ch == '\u3000' || ch == '\u00a0' -> {
                pendingHorizontalSpace = output.isNotEmpty() && output.last() != '\n'
                map[i + 1] = output.length
            }
            else -> {
                if (pendingHorizontalSpace && output.isNotEmpty() && output.last() != '\n') {
                    output.append(' ')
                }
                // A source boundary immediately before this character maps after any normalized
                // separator inserted for the whitespace that preceded it.
                map[i] = output.length
                pendingHorizontalSpace = false
                output.append(ch)
                map[i + 1] = output.length
            }
        }
        i++
    }
    // Do not leave trailing line breaks/spaces from book-page formatting at the end of a sentence.
    while (output.isNotEmpty() && (output.last() == '\n' || output.last() == ' ')) output.setLength(output.length - 1)
    val finalLength = output.length
    for (j in map.indices) if (map[j] > finalLength) map[j] = finalLength
    return NormalizedStoryText(output.toString(), map)
}

/**
 * Resolve all spans together. Valid stored offsets win; invalid spans are recovered in annotation
 * order, bounded by the closest resolved neighbors. This avoids repeatedly selecting the first
 * occurrence when a surface (for example 出, ね, or アルマ) occurs more than once.
 */
internal fun resolveStoryAnnotationRanges(
    text: String,
    annotations: List<StoryAnnotation>
): Map<Int, Pair<Int, Int>> {
    val resolved = mutableMapOf<Int, Pair<Int, Int>>()
    annotations.forEachIndexed { index, annotation ->
        if (annotation.surface.isBlank()) return@forEachIndexed
        if (annotation.start < 0 || annotation.end < 0) return@forEachIndexed
        val start = runCatching { codePointToCharIndex(text, annotation.start) }.getOrNull() ?: return@forEachIndexed
        val end = runCatching { codePointToCharIndex(text, annotation.end) }.getOrNull() ?: return@forEachIndexed
        if (start >= 0 && end > start && end <= text.length && text.substring(start, end) == annotation.surface) {
            resolved[index] = start to end
        }
    }

    annotations.forEachIndexed { index, annotation ->
        if (index in resolved || annotation.surface.isBlank()) return@forEachIndexed
        val previous = resolved.entries.filter { it.key < index }.maxByOrNull { it.key }?.value
        val next = resolved.entries.filter { it.key > index }.minByOrNull { it.key }?.value
        val lowerBound = previous?.second ?: 0
        val upperBound = next?.first ?: text.length
        val candidates = findOccurrences(text, annotation.surface)
        val matchedTextCandidates = annotation.matchedText
            ?.takeIf { it.isNotBlank() && it != annotation.surface }
            ?.let { matchedText -> findOccurrences(text, matchedText) }
            .orEmpty()
        val allCandidates = (candidates + matchedTextCandidates).distinct()
        val inNeighborWindow = allCandidates.filter { (start, end) -> start >= lowerBound && end <= upperBound }
        val nonOverlapping = (if (inNeighborWindow.isNotEmpty()) inNeighborWindow else allCandidates)
            .filter { candidate -> resolved.values.none { existing -> candidate.first < existing.second && candidate.second > existing.first } }
        val best = nonOverlapping.minByOrNull { candidate ->
            val anchor = previous?.second ?: next?.first ?: 0
            kotlin.math.abs(candidate.first - anchor)
        }
        if (best != null) {
            resolved[index] = best
            return@forEachIndexed
        }

        // Orthographic/inflection differences (e.g. modern lemma 騙される vs source 騙されて)
        // can still be anchored safely when a distinctive prefix is found in the expected window.
        val prefixLength = (annotation.surface.length downTo 2).firstNotNullOfOrNull { length ->
            val prefix = annotation.surface.take(length)
            findOccurrences(text, prefix).firstOrNull { occurrence ->
                occurrence.first >= lowerBound && occurrence.second <= upperBound &&
                        resolved.values.none { existing -> occurrence.first < existing.second && occurrence.second > existing.first }
            }
        }
        if (prefixLength != null) resolved[index] = prefixLength
    }
    return resolved
}

private fun resolveAnnotationRanges(text: String, annotations: List<StoryAnnotation>): Map<Int, Pair<Int, Int>> =
    resolveStoryAnnotationRanges(text, annotations)

private fun findOccurrences(text: String, needle: String): List<Pair<Int, Int>> {
    if (needle.isEmpty()) return emptyList()
    val result = mutableListOf<Pair<Int, Int>>()
    var from = 0
    while (from <= text.length - needle.length) {
        val found = text.indexOf(needle, from)
        if (found < 0) break
        result += found to found + needle.length
        from = found + 1
    }
    return result
}

private fun isKanjiCharacter(character: Char): Boolean =
    character.code in 0x3400..0x4DBF || character.code in 0x4E00..0x9FFF || character.code in 0xF900..0xFAFF

private fun annotationPriority(annotation: StoryAnnotation): Int {
    val isVocabulary = annotation.kind.equals("vocab", ignoreCase = true) ||
            annotation.matchedKind.equals("vocab", ignoreCase = true)
    return when {
        isVocabulary && annotation.entryId != null -> 4
        isVocabulary -> 3
        annotation.entryId != null -> 2
        else -> 1
    }
}

private fun codePointToCharIndex(text: String, codePointOffset: Int): Int {
    val count = text.codePointCount(0, text.length)
    return text.offsetByCodePoints(0, codePointOffset.coerceIn(0, count))
}

private fun configureJapaneseVoice(tts: TextToSpeech) {
    tts.language = Locale.JAPAN
    val japaneseVoices = tts.voices?.filter { it.locale.language == "ja" }.orEmpty()
    val femaleVoice = japaneseVoices.firstOrNull { voice ->
        val searchable = buildString {
            append(voice.name)
            append(" ")
            append(voice.features?.joinToString(" ") ?: "")
        }.lowercase()
        searchable.contains("female") || searchable.contains("woman") || searchable.contains("feminine")
    }
    if (femaleVoice != null) tts.voice = femaleVoice else japaneseVoices.firstOrNull()?.let { tts.voice = it }
}

@Composable
private fun MeaningInformationCard(meaning: String, modifier: Modifier = Modifier, raw: Boolean = false) {
    Surface(
        modifier = modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 2.dp),
        color = AppColors.Surface2,
        shape = RoundedCornerShape(3.dp),
        shadowElevation = 5.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, AppColors.CardBorder)
    ) {
        SelectionContainer {
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                Text("MEANING", modifier = Modifier.fillMaxWidth().background(Color(0xFFFF9800)).padding(horizontal = 8.dp, vertical = 5.dp), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text(if (raw) meaning.ifBlank { "Translating…" } else translated(meaning), fontSize = 17.sp, lineHeight = 23.sp, color = AppColors.InkSoft)
                com.example.michi.translate.GoogleTranslateCredit(always = raw)
            }
        }
    }
}

@Composable
internal fun EntryInformationCard(
    annotation: StoryAnnotation,
    regularWord: MichiWord?,
    spEntry: StorySpEntry?,
    wordRepository: WordRepository,
    useContextGlosses: Boolean = false,
    isPlaying: Boolean = false,
    isLooping: Boolean = false,
    onPlay: (String) -> Unit,
    onDoublePlay: (String) -> Unit = onPlay,
    addable: Boolean = true,
    onOpenDetails: () -> Unit = {}
) {
    @Suppress("NAME_SHADOWING") val regularWord = regularWord
        ?: wordRepository.keptVersion(spEntry?.text ?: annotation.matchedText ?: annotation.lemma ?: annotation.surface)
    val headword = regularWord?.text ?: spEntry?.text ?: annotation.matchedText ?: annotation.lemma ?: annotation.surface
    val allReadingGroups = regularWord?.readingMeanings.orEmpty()
    val contextReadingIndex =
        com.example.michi.data.repository.SpokenForm.readingIndex(allReadingGroups.map { it.reading }, annotation.contextualReading, annotation.dictionaryReadingIndex - 1)
    // With "show only one reading" the entry keeps just the reading used in this sentence.
    val readingGroups = if (com.example.michi.ui.components.singleReadingSetting())
        allReadingGroups.drop(contextReadingIndex).take(1) else allReadingGroups
    // The arrow next to the reading steps through the other readings of the entry.
    var readingIndex by remember(regularWord?.id, contextReadingIndex, readingGroups.size) {
        mutableStateOf(if (readingGroups.size == 1) 0 else contextReadingIndex)
    }
    val browsingOtherReading = readingGroups.size > 1 && readingIndex != contextReadingIndex
    val selectedReadingMeaning = readingGroups.getOrNull(readingIndex)
    val dictionaryReading = selectedReadingMeaning?.reading
        ?: regularWord?.reading ?: spEntry?.reading ?: annotation.spProposal?.reading ?: annotation.reading
    val groupedMeaning = selectedReadingMeaning?.meanings.orEmpty().joinToString("; ")
    val dictionaryMeaning = if (selectedReadingMeaning != null) {
        groupedMeaning.ifBlank { "Meaning unavailable" }
    } else {
        regularWord?.meaningEn ?: spEntry?.meaningEn ?: annotation.meaningEn ?: "Meaning unavailable"
    }
    val useContext = useContextGlosses && !browsingOtherReading
    val reading = if (useContext) com.example.michi.data.repository.SpokenForm.readingAsWritten(annotation) ?: annotation.contextualReading?.takeIf { it.isNotBlank() } ?: dictionaryReading else dictionaryReading
    val meaning = if (useContext) annotation.contextualMeaningEn?.takeIf { it.isNotBlank() } ?: dictionaryMeaning else dictionaryMeaning
    // Said as it stands in the sentence; another reading of the entry, picked with the arrow, is said in its dictionary form.
    val ttsReading = if (!browsingOtherReading) com.example.michi.data.repository.SpokenForm.of(annotation)
        else dictionaryReading?.takeIf { it.isNotBlank() } ?: headword
    val kind = when (regularWord?.kind) {
        MichiWordKind.VOCAB -> "Vocabulary"
        MichiWordKind.KANJI -> "Kanji"
        MichiWordKind.GRAMMAR -> "Grammar"
        MichiWordKind.NAME -> "Name"
        null -> (spEntry?.kind ?: annotation.matchedKind ?: annotation.kind).replaceFirstChar { it.uppercase() }
    }
    val level = regularWord?.jlptLevel?.name ?: spEntry?.level ?: annotation.matchedLevel
    ?: if (regularWord?.kind == MichiWordKind.VOCAB || regularWord?.kind == MichiWordKind.KANJI ||
        kind.equals("Vocabulary", true)) "SP" else null
    val isName = regularWord?.kind == MichiWordKind.NAME ||
        annotation.kind.equals("name", true) || annotation.matchedKind.equals("name", true)
    val isContextVocabulary = !isName && annotation.contextVocab == true &&
        level in wordRepository.highlightLevels()
    val contextReviewId = spEntry?.id ?: annotation.entryId
    val reviewEntryId = regularWord?.id ?: contextReviewId
    var isInReview by remember(reviewEntryId, regularWord?.inReview) {
        mutableStateOf(regularWord?.inReview ?: wordRepository.isContextEntryInReview(contextReviewId))
    }
    val canAddToReview = addable && (regularWord != null ||
        (contextReviewId != null && spEntry?.contextualOnly != true && annotation.contextVocab != false))
    var systemMessage by remember { mutableStateOf<Pair<String, Int>?>(null) }
    var systemMessageId by remember { mutableStateOf(0) }
    fun showSystemMessage(message: String) {
        systemMessageId += 1
        systemMessage = message to systemMessageId
    }
    LaunchedEffect(systemMessage?.second) {
        if (systemMessage != null) {
            delay(1_000)
            systemMessage = null
        }
    }

    Box(modifier = Modifier.fillMaxWidth()) {
        Surface(
            // Taps on the box itself are taken here, so they do not dismiss it.
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 2.dp)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { },
            color = AppColors.Surface2,
            shape = RoundedCornerShape(3.dp),
            shadowElevation = 5.dp,
            border = androidx.compose.foundation.BorderStroke(1.dp, AppColors.CardBorder)
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().background(Color(0xFFFF9800)).padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("DICTIONARY ENTRY", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    StoryInlineControl(
                        kind = when {
                            isLooping -> "loop"
                            isPlaying -> "pause"
                            else -> "play"
                        },
                        onClick = { onPlay(ttsReading) },
                        onDoubleClick = { onDoublePlay(ttsReading) },
                        controlSize = 28.dp,
                        glyphSize = 18.dp,
                        color = Color.White
                    )
                    if (canAddToReview) {
                        IconButton(
                            onClick = {
                                val newReviewState = if (regularWord != null) {
                                    wordRepository.toggleReview(regularWord.id)
                                } else {
                                    wordRepository.toggleContextEntryReview(
                                        contextReviewId, spEntry?.text ?: headword,
                                        spEntry?.reading ?: dictionaryReading,
                                        spEntry?.meaningEn ?: dictionaryMeaning
                                    )
                                }
                                if (newReviewState != null) {
                                    isInReview = newReviewState
                                    showSystemMessage(if (newReviewState) "entry added" else "entry removed")
                                } else {
                                    showSystemMessage("Could not update review list")
                                }
                            },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = if (isInReview) Icons.Default.Remove else Icons.Default.Add,
                                contentDescription = if (isInReview) com.example.michi.translate.UiText.of("Remove from review list") else com.example.michi.translate.UiText.of("Add to review list"),
                                tint = Color.White
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Text(level ?: kind, color = Color.White, fontSize = 12.sp)
                }
                Spacer(Modifier.height(8.dp))
                if (!reading.isNullOrBlank() || readingGroups.size > 1) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(reading.orEmpty(), fontSize = 15.sp, color = AppColors.TextSecondary)
                        if (readingGroups.size > 1) {
                            Row(
                                modifier = Modifier
                                    .padding(start = 6.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(AppColors.PaperAlt)
                                    .clickable { readingIndex = (readingIndex + 1) % readingGroups.size }
                                    .padding(start = 6.dp, end = 2.dp, top = 1.dp, bottom = 1.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${readingIndex + 1}/${readingGroups.size}", fontSize = 12.sp, color = Color(0xFFB36B00))
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = com.example.michi.translate.UiText.of("Next reading"),
                                    tint = Color(0xFFB36B00),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
                Text(
                    headword,
                    fontSize = 25.sp,
                    color = AppColors.Ink,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.clickable(enabled = regularWord != null, onClick = onOpenDetails)
                )
                Spacer(Modifier.height(4.dp))
                Text(com.example.michi.translate.translatedMeaning(meaning, regularWord?.id), fontSize = 17.sp, lineHeight = 22.sp, color = AppColors.InkSoft)
            }
        }
        AnimatedVisibility(
            visible = systemMessage != null,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Surface(
                color = Color(0xFF323232),
                shape = RoundedCornerShape(8.dp),
                shadowElevation = 4.dp
            ) {
                Text(
                    text = systemMessage?.first.orEmpty(),
                    color = Color.White,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        }
    }
}
