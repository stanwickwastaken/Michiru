package com.example.michi.ui.screens.dashboard

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.ui.Alignment
import com.example.michi.translate.Text
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.geometry.Rect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import android.graphics.Bitmap
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import com.example.michi.ui.components.AppTopBar
import com.example.michi.ui.components.DashboardActionButton
import com.example.michi.ui.components.JlptProgressCard
import com.example.michi.ui.components.ProfileCard
import com.example.michi.ui.tutorial.tutorialTarget
import androidx.compose.foundation.layout.Box
import com.example.michi.ui.theme.AppColors
import com.example.michi.ui.theme.AppDimensions

private val DashboardBackground =
    Color.Transparent

@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel,
    dictionaryReady: Boolean = true,
    onSettingsClick: () -> Unit,
    onReviewClick: () -> Unit,
    onLearnClick: () -> Unit,
    onCramClick: () -> Unit,
    onReadClick: () -> Unit,
    onKanaClick: () -> Unit,
    onGrammarClick: () -> Unit,
    onWriteClick: () -> Unit = {},
    onLookalikeClick: () -> Unit = {},
    onShareCardClick: (Bitmap) -> Unit,
    onHomeClick: () -> Unit,
    onSearchClick: () -> Unit
) {
    val data by viewModel.dashboardData.collectAsState()
    val context = LocalContext.current
    var hoursStudied by remember { mutableStateOf(0L) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        var dueRefreshJob: Job? = null
        fun startDueRefresh() {
            viewModel.refreshTimeDependentData()
            if (dueRefreshJob?.isActive != true) {
                dueRefreshJob = lifecycleOwner.lifecycleScope.launch {
                    while (true) {
                        delay(60_000L)
                        viewModel.refreshTimeDependentData()
                    }
                }
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> startDueRefresh()
                Lifecycle.Event.ON_PAUSE -> {
                    dueRefreshJob?.cancel()
                    dueRefreshJob = null
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            startDueRefresh()
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            dueRefreshJob?.cancel()
        }
    }

    LaunchedEffect(context) {
        // From the statistics (the time counted hour by hour), not from the older separate counter.
        while (true) {
            // Integer division intentionally rounds down (e.g. 11h59m -> 11).
            hoursStudied = com.example.michi.data.repository.Stats.totalMillis() / 3_600_000L
            delay(60_000L)
        }
    }

    val rootView = LocalView.current
    var shareAreaBounds by remember { mutableStateOf<Rect?>(null) }

    val hasReviewsDue =
        data.reviewsDue > 0
    // While the dictionary loads, the tile shows the number of reviews due that was saved last time.
    val duePrefs = remember { context.getSharedPreferences("michi_dashboard_cache", android.content.Context.MODE_PRIVATE) }
    val lastDue = remember { if (duePrefs.contains("reviews_due")) duePrefs.getInt("reviews_due", 0) else null }
    androidx.compose.runtime.LaunchedEffect(data.reviewsDue, dictionaryReady) {
        if (dictionaryReady) duePrefs.edit().putInt("reviews_due", data.reviewsDue).apply()
        if (dictionaryReady) com.example.michi.ui.tutorial.ReviewLimitTip.menuShown(context, data.reviewsDue)
    }

    Scaffold(
        containerColor =
            DashboardBackground,

        topBar = {
            AppTopBar(
                onHomeClick = {},
                onSettingsClick = onSettingsClick,
                onSearchClick = onSearchClick
            )
        }
    ) { paddingValues ->

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    DashboardBackground
                )
                .padding(paddingValues)
                .verticalScroll(
                    rememberScrollState()
                )
                .padding(
                    start = AppDimensions.ScreenPadding,
                    end = AppDimensions.ScreenPadding,
                    // As much room above the profile card as on its sides.
                    top = AppDimensions.ScreenPadding,
                    bottom = 10.dp
                )
        ) {
            // Only the profile card is shared, not the progress bars below it.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { coordinates ->
                        shareAreaBounds = coordinates.boundsInRoot()
                    }
            ) {
                val cardLayer = androidx.compose.ui.graphics.rememberGraphicsLayer()
                var sharing by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                val cardColor = AppColors.CardBackground
                // The shared picture is the same on every phone: the card drawn by itself at a fixed width (320 dp), density (3x,
                // so 960 px wide) and text size, whatever the screen, its density or the phone's font-size setting.
                val shareDensity = androidx.compose.ui.unit.Density(3f, 1f)
                val cornerPx = with(shareDensity) { 14.dp.toPx() }
                androidx.compose.runtime.LaunchedEffect(sharing) {
                    if (!sharing) return@LaunchedEffect
                    // A few frames so that the hidden copy has been laid out and drawn.
                    repeat(3) { androidx.compose.runtime.withFrameNanos { } }
                    runCatching {
                        com.example.michi.ui.components.solidCardPicture(cardLayer.toImageBitmap(), cardColor, cornerPx)
                    }.getOrNull()?.let(onShareCardClick)
                    sharing = false
                }
                ProfileCard(
                    profile = data.profile,
                    hoursStudied = hoursStudied,
                    onShareClick = { sharing = true }
                )
                // The copy that is shared: drawn far off screen, only while a picture is being made.
                if (sharing) {
                    Box(Modifier.size(0.dp).wrapContentSize(align = Alignment.TopStart, unbounded = true).offset(x = (-6000).dp)) {
                        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides shareDensity) {
                            Box(Modifier.requiredWidth(320.dp)) {
                                ProfileCard(
                                    profile = data.profile,
                                    hoursStudied = hoursStudied,
                                    onShareClick = {},
                                    captureLayer = cardLayer,
                                    hideShareIcon = true
                                )
                            }
                        }
                    }
                }
            }

            Spacer(
                modifier = Modifier.height(12.dp)
            )

            com.example.michi.ui.tutorial.TutorialPlace("home")
            Box(Modifier.tutorialTarget("home.progress")) { ProgressPager(vocab = data.progress, grammar = data.grammarProgress) }

            Spacer(
                modifier = Modifier.height(12.dp)
            )

            // Six study menus in a 3 x 2 grid of equal tiles.
            val tiles = listOf(
                DashboardTile("Review", if (!dictionaryReady) (lastDue?.let { if (it > 0) "$it due" else "No review due" } ?: "Loading…") else if (hasReviewsDue) "${data.reviewsDue} due" else "No review due",
                    AppColors.ReviewDue, AppColors.ReviewAccent, "復", onReviewClick, AppColors.TileSolid(0)),
                DashboardTile("Vocab", "New words", AppColors.LearnCram, AppColors.LearnAccent, "学", onLearnClick, AppColors.TileSolid(2)),
                DashboardTile("Grammar", "Lessons", AppColors.Grammar, AppColors.GrammarAccent, "文", onGrammarClick, AppColors.TileSolid(3)),
                DashboardTile("Read", "Stories", AppColors.Read, AppColors.ReadAccent, "読", onReadClick, AppColors.TileSolid(4)),
                DashboardTile("Write", "Sentences", AppColors.ReviewDue, AppColors.ReviewAccent, "書", onWriteClick, AppColors.TileSolid(6)),
                DashboardTile("Kana", "Practice", AppColors.Kana, AppColors.KanaAccent, "あ", onKanaClick, AppColors.TileSolid(5)),
                DashboardTile("Cram", "Quick study", AppColors.Cram, AppColors.CramAccent, "暗", onCramClick, AppColors.TileSolid(1))
            )
            // Tiles grow or shrink with the screen height so the menu fits on small and tall
            // phones alike; it simply scrolls if a very small screen still cannot hold it.
            val tileHeight = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.078f)
                .coerceIn(56f, 80f).dp
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Review takes the whole first row; the other tiles follow two by two.
                (listOf(tiles.take(1)) + tiles.drop(1).chunked(2)).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        pair.forEach { tile ->
                            com.example.michi.translate.Squeezing { DashboardActionButton(
                                modifier = Modifier.weight(1f).then(when (tile.title) {
                                    "Review" -> Modifier.tutorialTarget("home.review")
                                    "Kana" -> Modifier.tutorialTarget("home.kana")
                                    else -> Modifier
                                }),
                                title = tile.title,
                                actionText = tile.subtitle,
                                onClick = tile.onClick,
                                backgroundColor = tile.background,
                                accentColor = tile.accent,
                                solidColor = tile.solid,
                                tileIndex = tiles.indexOf(tile),
                                glyph = tile.glyph,
                                highlightAction = tile.title == "Review" && hasReviewsDue,
                                minHeight = tileHeight
                            ) }
                        }
                    }
                }
            }

        }
    }
}

private data class DashboardTile(
    val title: String,
    val subtitle: String,
    val background: Color,
    val accent: Color,
    val glyph: String,
    val onClick: () -> Unit,
    val solid: Color
)


/** N5-N1 progress bars: swipe sideways between vocabulary and grammar lessons. */
@androidx.compose.runtime.Composable
private fun ProgressPager(
    vocab: Map<String, com.example.michi.data.repository.JlptProgress>,
    grammar: Map<String, com.example.michi.data.repository.JlptProgress>
) {
    val pagerState = androidx.compose.foundation.pager.rememberPagerState { 2 }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = if (pagerState.currentPage == 0) "Vocabulary" else "Grammar lessons",
            fontSize = 12.sp,
            fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
            color = com.example.michi.ui.theme.AppColors.TextSecondary
        )
        Spacer(Modifier.height(6.dp))
        androidx.compose.foundation.pager.HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxWidth()
        ) { page ->
            if (page == 0) {
                JlptProgressCard(progress = vocab)
            } else {
                JlptProgressCard(progress = grammar)
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(2) { index ->
                Box(
                    Modifier
                        .size(6.dp)
                        .background(
                            if (index == pagerState.currentPage) com.example.michi.ui.theme.AppColors.TextSecondary
                            else com.example.michi.ui.theme.AppColors.TextSecondary.copy(alpha = 0.3f),
                            androidx.compose.foundation.shape.CircleShape
                        )
                )
            }
        }
    }
}
