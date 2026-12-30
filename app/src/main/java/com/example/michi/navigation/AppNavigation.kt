// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import com.example.michi.ui.components.MichiBackdrop
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.size
import androidx.navigation.NavGraphBuilder
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import android.graphics.Bitmap
import com.example.michi.data.model.JlptLevel
import com.example.michi.data.model.LearnCategory
import com.example.michi.data.repository.ProfileRepository
import com.example.michi.data.repository.WordRepository
import com.example.michi.ui.components.AppTopBar
import com.example.michi.ui.components.AmbientMusicController
import com.example.michi.ui.screens.cram.CramReviewScreen
import com.example.michi.ui.screens.cram.CramScreen
import com.example.michi.ui.screens.dashboard.DashboardScreen
import com.example.michi.ui.screens.dashboard.DashboardViewModel
import com.example.michi.ui.screens.dashboard.SearchScreen
import com.example.michi.ui.screens.kana.HayakanaScreen
import com.example.michi.ui.screens.kana.KanaHubScreen
import com.example.michi.ui.screens.kana.KanaPracticeScreen
import com.example.michi.ui.screens.kana.KanaReadingScreen
import com.example.michi.ui.screens.learn.LearnLevelScreen
import com.example.michi.ui.screens.learn.LearnScreen
import com.example.michi.ui.screens.read.ReadScreen
import com.example.michi.ui.screens.review.ReviewScreen
import com.example.michi.ui.screens.settings.SettingsScreen
import com.example.michi.ui.screens.settings.MusicSettingsScreen
import com.example.michi.ui.theme.AppColors

object Routes {
    const val DASHBOARD = "dashboard"
    const val SEARCH = "search"
    const val REVIEW = "review"
    const val LEARN = "learn"
    const val LEARN_LEVEL = "learn/level/{level}/{category}"
    const val CRAM = "cram"
    const val READ = "read"
    const val SETTINGS = "settings"
    const val TTS_SETTINGS = "settings/tts"
    const val FAQ = "settings/faq"
    const val LICENSES = "settings/licenses"
    const val FEEDBACK = "settings/feedback"
    const val STATS = "stats"
    const val TUTORIALS = "settings/tutorials"
    const val UPDATES = "settings/updates"
    const val MUSIC = "music_settings"
    const val CUSTOMIZE = "customize"
    const val KANA = "kana"
    const val KANA_PRACTICE = "kana/practice"
    const val KANA_HAYAKANA = "kana/hayakana"
    const val KANA_READING = "kana/reading"
    const val KANA_LOOKALIKES = "kana/lookalikes"
    const val GRAMMAR = "grammar"
    const val WRITING = "writing"
    const val GRAMMAR_LESSON = "grammar/lesson/{id}"
    const val GRAMMAR_REVIEW = "grammar/review"
    const val EXPRESSION_LESSON = "grammar/expression/{id}"
}

/** The part of the settings that is about the screen the settings were opened from. */
private fun settingsSectionFor(route: String?): String? = when {
    route == null -> null
    route == Routes.DASHBOARD -> "Appearance and language"
    route == Routes.REVIEW || route.startsWith("learn") || route == Routes.CRAM || route.startsWith("grammar") -> "Reviews"
    route == Routes.READ -> "Stories"
    else -> null   // the top of the page
}

/** Pages opened from the settings: their gear goes back to the top of the main settings page. */
private val settingsSubpages = setOf(Routes.TTS_SETTINGS, Routes.CUSTOMIZE, Routes.TUTORIALS, Routes.UPDATES, Routes.FEEDBACK,
    Routes.LICENSES, Routes.FAQ, Routes.STATS)

private fun openSettings(navController: androidx.navigation.NavController) {
    // Always the main settings, scrolled to the section about the current screen if there is one.
    val route = navController.currentBackStackEntry?.destination?.route
    com.example.michi.ui.screens.settings.SettingsFocus.target = settingsSectionFor(route)
    navController.navigate(Routes.SETTINGS) {
        // A new settings page, at its top, replaces the one the subpage was opened from (which would come back as it was left).
        if (route in settingsSubpages) popUpTo(Routes.SETTINGS) { inclusive = true }
        // The music menu is not kept behind: "back" goes to the page it was opened from.
        if (navController.currentBackStackEntry?.destination?.route == Routes.MUSIC) popUpTo(Routes.MUSIC) { inclusive = true }
        launchSingleTop = true
    }
}

/** What the top bar's buttons do; provided to every screen (also the loading screen and full-screen popups). */
class TopBarActions(val home: () -> Unit, val settings: () -> Unit, val search: () -> Unit)
val LocalTopBarActions = androidx.compose.runtime.staticCompositionLocalOf<TopBarActions?> { null }

/** A route whose content needs the word list: shows a spinner until the dictionary has loaded. */
private fun NavGraphBuilder.gatedComposable(
    route: String,
    ready: State<Boolean>,
    arguments: List<androidx.navigation.NamedNavArgument> = emptyList(),
    needsDictionary: Boolean = true,
    menu: Boolean = false,
    solidNavBar: Boolean = true,
    navBarColor: androidx.compose.ui.graphics.Color? = null,
    pageColor: androidx.compose.ui.graphics.Color? = null,
    content: @Composable (androidx.navigation.NavBackStackEntry) -> Unit
) {
    composable(route, arguments = arguments) { entry ->
        // Every screen paints its own backdrop, so while two screens briefly coexist during a
        // switch the new one fully covers the old one instead of showing through it.
        Box(Modifier.fillMaxSize()) {
            // A screen with its own colours covers the theme backdrop, down to the margin above the navigation bar.
            if (pageColor != null) Box(Modifier.fillMaxSize().background(pageColor)) else MichiBackdrop(menu = menu)
            // Pages end right at the navigation bar: a margin there would make the bar look taller in light mode, where the
            // two colours blend.
            Box(Modifier.fillMaxSize().navigationBarsPadding()) {
                if (!needsDictionary || ready.value) content(entry) else DictionaryLoading()
            }
            // The navigation bar area is the plain page colour (not the theme's tinted backdrop); stories paint their own.
            if (solidNavBar && !com.example.michi.ui.theme.ThemeState.navBarTransparent) {
                val barHeight = androidx.compose.foundation.layout.WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                Box(Modifier.align(androidx.compose.ui.Alignment.BottomCenter).fillMaxWidth().height(barHeight)
                    .background(navBarColor ?: com.example.michi.ui.theme.AppColors.NavBarArea))
            }
        }
    }
}

@Composable
private fun DictionaryLoading() {
    val actions = LocalTopBarActions.current
    androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) {
        if (actions != null) com.example.michi.ui.components.AppTopBar(onHomeClick = actions.home, onSettingsClick = actions.settings, onSearchClick = actions.search)
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = androidx.compose.ui.Alignment.Center) {
        androidx.compose.foundation.layout.Column(
            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)
        ) {
            androidx.compose.material3.CircularProgressIndicator()
            com.example.michi.translate.Text("Loading dictionary…", color = com.example.michi.ui.theme.AppColors.TextSecondary)
        }
        }
    }
}

@Composable
fun AppNavigation(
    dashboardViewModel: DashboardViewModel,
    wordRepository: WordRepository,
    profileRepository: ProfileRepository,
    dictionaryReady: Boolean,
    reviewCountReady: Boolean,
    onShareCardClick: (Bitmap) -> Unit
) {
    val dictionaryReadyState = rememberUpdatedState(dictionaryReady)
    val navController = rememberNavController()
    val currentBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = currentBackStackEntry?.destination?.route

    val hintContext = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.LaunchedEffect(com.example.michi.data.repository.CrashReport.opening) {
        if (com.example.michi.data.repository.CrashReport.opening) navController.navigate(Routes.FEEDBACK) { launchSingleTop = true }
    }
    androidx.compose.runtime.LaunchedEffect(currentRoute) {
        com.example.michi.data.repository.CrashReport.page = currentRoute
        if (currentRoute == Routes.MUSIC) com.example.michi.ui.tutorial.HoldHint.MUSIC.markSeen(hintContext)
        if (currentRoute != Routes.LEARN && currentRoute != Routes.LEARN_LEVEL) com.example.michi.ui.screens.learn.UncheckedWords.clear()
    }

    SideEffect {
        AmbientMusicController.menuOpen = currentRoute == Routes.MUSIC
        AmbientMusicController.onOpenSettings = {
            navController.navigate(Routes.MUSIC) { launchSingleTop = true }
        }
    }

    // Kept when Android closes the app in the background, so a session starts again with its words instead of showing as
    // finished. Very long lists are not (what a screen may save is limited).
    var cramQueue by rememberSaveable(stateSaver = androidx.compose.runtime.saveable.Saver<List<String>?, ArrayList<String>>(
        save = { ids -> ids?.takeIf { it.size <= 1_000 }?.let { ArrayList(it) } }, restore = { it }
    )) { mutableStateOf(null) }
    var cramRepetitions by rememberSaveable { mutableIntStateOf(1) }
    var archiveMode by rememberSaveable { mutableStateOf<String?>(null) }   // "ghost" / "master" while looking back over those words
    var grammarReview by rememberSaveable { mutableStateOf("cram" to emptyList<String>()) }
    // The running cram session survives trips to Settings or Search.
    var cramSession by remember { mutableStateOf<com.example.michi.ui.screens.cram.CramSession?>(null) }
    var regularReviewQueue by remember { mutableStateOf<List<String>>(emptyList()) }

    // A tutorial replayed from the settings list has ended: back to that list.
    androidx.compose.runtime.LaunchedEffect(com.example.michi.ui.tutorial.Tutorials.backToList) {
        if (!com.example.michi.ui.tutorial.Tutorials.backToList) return@LaunchedEffect
        com.example.michi.ui.tutorial.Tutorials.backToList = false
        if (!navController.popBackStack(Routes.TUTORIALS, inclusive = false)) navController.navigate(Routes.TUTORIALS) { launchSingleTop = true }
    }

    fun goHome() {
        navController.navigate(Routes.DASHBOARD) {
            popUpTo(Routes.DASHBOARD) {
                inclusive = false
            }
            launchSingleTop = true
        }
    }

    fun goSettings() {
        openSettings(navController)
    }

    // One static background behind every screen; screens themselves are transparent.
    val topBarActions = remember(navController) {
        TopBarActions(
            home = { navController.navigate(Routes.DASHBOARD) { popUpTo(Routes.DASHBOARD) { inclusive = false }; launchSingleTop = true } },
            settings = {
                openSettings(navController)
            },
            search = { navController.navigate(Routes.SEARCH) }
        )
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalTopBarActions provides topBarActions) {
    Box(Modifier.fillMaxSize()) {
    // Before Android 9 the system gives the focus to the first thing that can take it on each new page: a text field, which then
    // opened the keyboard (the username in the settings). This takes it instead.
    if (android.os.Build.VERSION.SDK_INT < 28) Box(Modifier.size(1.dp).focusable())
    NavHost(
        navController = navController,
        startDestination = Routes.DASHBOARD,
        modifier = Modifier,
        // Switch screens instantly: no fade or slide between menus.
        enterTransition = { EnterTransition.None },
        exitTransition = { ExitTransition.None },
        popEnterTransition = { EnterTransition.None },
        popExitTransition = { ExitTransition.None }
    ) {
        gatedComposable(Routes.DASHBOARD, dictionaryReadyState, needsDictionary = false, menu = true) {
            DashboardScreen(
                viewModel = dashboardViewModel,
                onHomeClick = { goHome() },
                onSettingsClick = { goSettings() },
                dictionaryReady = reviewCountReady,
                onReviewClick = {
                    if (!reviewCountReady) return@DashboardScreen
                    regularReviewQueue = wordRepository
                        .getDueWords()
                        .filter {
                            it.inReview &&
                                it.srs in 1 until WordRepository.MAX_SRS &&
                                it.rawReviewLevel != com.example.michi.data.model.VocabularyLevel.GHOSTED
                        }
                        .map { it.id }
                    navController.navigate(Routes.REVIEW)
                },
                onLearnClick = {
                    navController.navigate(Routes.LEARN)
                },
                onCramClick = {
                    navController.navigate(Routes.CRAM)
                },
                onReadClick = {
                    navController.navigate(Routes.READ)
                },
                onKanaClick = {
                    navController.navigate(Routes.KANA)
                },
                onGrammarClick = {
                    navController.navigate(Routes.GRAMMAR)
                },
                onWriteClick = { navController.navigate(Routes.WRITING) },
                onShareCardClick = onShareCardClick,
                onSearchClick = { navController.navigate(Routes.SEARCH) }
            )
        }

        gatedComposable(Routes.STATS, dictionaryReadyState, needsDictionary = false) {
            com.example.michi.ui.screens.dashboard.StatisticsScreen(
                onBack = { if (!navController.popBackStack()) goHome() },
                onHomeClick = { goHome() },
                onSearchClick = { navController.navigate(Routes.SEARCH) }
            )
        }

        gatedComposable(Routes.SEARCH, dictionaryReadyState) {
            SearchScreen(
                wordRepository = wordRepository,
                // The house always returns to the main menu.
                onHomeClick = { goHome() },
                onSettingsClick = { goSettings() },
                onSearchClick = {
                    navController.navigate(Routes.SEARCH) {
                        launchSingleTop = true
                    }
                }
            )
        }

        gatedComposable(Routes.REVIEW, dictionaryReadyState) { backStackEntry ->
            // Scope the session to this specific review back-stack entry. The
            // ViewModel survives while Search and Settings are opened above it.
            val reviewSessionViewModel = remember(backStackEntry) {
                ViewModelProvider(
                    backStackEntry,
                    ViewModelProvider.NewInstanceFactory()
                )[com.example.michi.ui.screens.review.ReviewSessionViewModel::class.java]
            }
            ReviewScreen(
                wordRepository = wordRepository,
                profileRepository = profileRepository,
                onHomeClick = { goHome() },
                onSettingsClick = { goSettings() },
                initialQueueOverride = regularReviewQueue.ifEmpty { null },   // empty after Android closed the app: the due words are read again
                onSearchClick = { navController.navigate(Routes.SEARCH) },
                sessionViewModel = reviewSessionViewModel
            )
        }

        gatedComposable("cram/study", dictionaryReadyState) {
            val session = cramSession ?: com.example.michi.ui.screens.cram.CramSession(cramQueue.orEmpty(), cramRepetitions)
                .also { cramSession = it }

            CramReviewScreen(
                wordRepository = wordRepository,
                session = session,
                onHomeClick = {
                    cramQueue = null
                    cramSession = null
                    goHome()
                },
                onSettingsClick = { goSettings() },
                onSearchClick = { navController.navigate(Routes.SEARCH) },
                archive = archiveMode
            )
        }

        gatedComposable(Routes.LEARN, dictionaryReadyState) {
            LearnScreen(
                wordRepository = wordRepository,
                onHomeClick = { goHome() },
                onSettingsClick = { goSettings() },
                onSearchClick = { navController.navigate(Routes.SEARCH) },
                onWordsAdded = { count ->
                    profileRepository.award(count * com.example.michi.data.repository.XpRules.NEW_WORD_XP)
                },
                onLevelClick = { level, category ->
                    navController.navigate(
                        "learn/level/${level.name}/${category.name}"
                    )
                },
                onLookalikeClick = { navController.navigate(Routes.KANA_LOOKALIKES) },
                onArchiveClick = { mode, ids ->
                    archiveMode = mode
                    cramQueue = ids
                    cramRepetitions = 1
                    cramSession = com.example.michi.ui.screens.cram.CramSession(ids, 1).also { it.answerShown.value = mode == "ghost" }
                    navController.navigate("cram/study")
                }
            )
        }

        gatedComposable(
            route = Routes.LEARN_LEVEL,
            ready = dictionaryReadyState,
            arguments = listOf(
                navArgument("level") {
                    type = NavType.StringType
                },
                navArgument("category") {
                    type = NavType.StringType
                }
            )
        ) { backStackEntry ->
            val levelName =
                backStackEntry.arguments?.getString("level") ?: "N5"
            val categoryName =
                backStackEntry.arguments?.getString("category") ?: "VOCAB"

            val level = JlptLevel.valueOf(levelName)
            val category = LearnCategory.valueOf(categoryName)

            LearnLevelScreen(
                wordRepository = wordRepository,
                level = level,
                category = category,
                onHomeClick = { goHome() },
                onSettingsClick = { goSettings() },
                onSearchClick = { navController.navigate(Routes.SEARCH) }
            )
        }

        gatedComposable(Routes.CRAM, dictionaryReadyState) {
            Column {
                AppTopBar(
                    onHomeClick = { goHome() },
                    onSettingsClick = { goSettings() },
                    onSearchClick = { navController.navigate(Routes.SEARCH) }
                )
                CramScreen(
                    wordRepository = wordRepository,
                    modifier = Modifier.weight(1f),
                    onStartReview = { ids, repetitions ->
                        cramQueue = ids
                        cramRepetitions = repetitions
                        archiveMode = null
                        cramSession = null   // a new run starts fresh
                        navController.navigate("cram/study")
                    }
                )
            }
        }

        gatedComposable(Routes.READ, dictionaryReadyState, needsDictionary = false, solidNavBar = false) {
            Column {
                AppTopBar(
                    onHomeClick = { goHome() },
                    onSettingsClick = { goSettings() },
                    onSearchClick = { navController.navigate(Routes.SEARCH) }
                )
                ReadScreen(
                    wordRepository = wordRepository,
                    isCurrentScreen = currentRoute == Routes.READ
                )
            }
        }

        gatedComposable(Routes.KANA, dictionaryReadyState, needsDictionary = false) {
            Column {
                AppTopBar(
                    onHomeClick = { goHome() },
                    onSettingsClick = { goSettings() },
                    onSearchClick = { navController.navigate(Routes.SEARCH) }
                )
                KanaHubScreen(
                    onBack = { if (!navController.popBackStack()) goHome() },
                    onPractice = { navController.navigate(Routes.KANA_PRACTICE) },
                    onHayakana = { navController.navigate(Routes.KANA_HAYAKANA) },
                    onReading = { navController.navigate(Routes.KANA_READING) },
                    onLookalikes = { navController.navigate(Routes.KANA_LOOKALIKES) }
                )
            }
        }

        gatedComposable(Routes.KANA_PRACTICE, dictionaryReadyState, needsDictionary = false) {
            Column {
                AppTopBar(
                    onHomeClick = { goHome() },
                    onSettingsClick = { goSettings() },
                    onSearchClick = { navController.navigate(Routes.SEARCH) }
                )
                KanaPracticeScreen(
                    profileRepository = profileRepository,
                    onBack = { navController.popBackStack() }
                )
            }
        }

        gatedComposable(Routes.KANA_HAYAKANA, dictionaryReadyState, needsDictionary = false, navBarColor = com.example.michi.ui.screens.kana.HayakanaNavBar, pageColor = com.example.michi.ui.screens.kana.HayakanaBackground) {
            // The game keeps its own dark style below the usual top bar.
            Column {
                AppTopBar(
                    onHomeClick = { goHome() },
                    onSettingsClick = { goSettings() },
                    onSearchClick = { navController.navigate(Routes.SEARCH) }
                )
                Box(Modifier.weight(1f)) {
                    HayakanaScreen(
                        profileRepository = profileRepository,
                        onBack = { navController.popBackStack() }
                    )
                }
            }
        }

        gatedComposable(Routes.KANA_LOOKALIKES, dictionaryReadyState) {
            val context = androidx.compose.ui.platform.LocalContext.current
            val repository = remember(wordRepository) { (context.applicationContext as com.example.michi.MichiApp).kanjiLookalikeRepository }
            Column {
                AppTopBar(
                    onHomeClick = { goHome() },
                    onSettingsClick = { goSettings() },
                    onSearchClick = { navController.navigate(Routes.SEARCH) }
                )
                com.example.michi.ui.screens.kana.KanjiLookalikeScreen(
                    repository = repository,
                    onBack = { navController.popBackStack() }
                )
            }
        }

        gatedComposable(Routes.KANA_READING, dictionaryReadyState) {
            Column {
                AppTopBar(
                    onHomeClick = { goHome() },
                    onSettingsClick = { goSettings() },
                    onSearchClick = { navController.navigate(Routes.SEARCH) }
                )
                KanaReadingScreen(
                    wordRepository = wordRepository,
                    profileRepository = profileRepository,
                    onBack = { navController.popBackStack() }
                )
            }
        }

        gatedComposable(Routes.GRAMMAR, dictionaryReadyState, needsDictionary = false) {
            val context = androidx.compose.ui.platform.LocalContext.current
            val grammarRepository = (context.applicationContext as com.example.michi.MichiApp).grammarRepository
            Column {
                AppTopBar(
                    onHomeClick = { goHome() },
                    onSettingsClick = { goSettings() },
                    onSearchClick = { navController.navigate(Routes.SEARCH) }
                )
                val expressionRepository = remember(context) { com.example.michi.data.repository.ExpressionRepository(context.applicationContext) }
                com.example.michi.ui.screens.grammar.GrammarMenuScreen(
                    grammarRepository = grammarRepository,
                    expressionRepository = expressionRepository,
                    onBack = { if (!navController.popBackStack()) goHome() },
                    onOpen = { id -> navController.navigate("grammar/lesson/$id") },
                    onOpenExpression = { id -> navController.navigate("grammar/expression/$id") },
                    onStartReview = { mode, ids -> grammarReview = mode to ArrayList(ids); navController.navigate(Routes.GRAMMAR_REVIEW) },
                    wordRepository = wordRepository,
                    sentencePractice = remember(context) { com.example.michi.data.repository.SentencePracticeRepository(context.applicationContext) }
                )
            }
        }

        gatedComposable(Routes.WRITING, dictionaryReadyState) {
            val context = androidx.compose.ui.platform.LocalContext.current
            Column {
                AppTopBar(
                    onHomeClick = { goHome() },
                    onSettingsClick = { goSettings() },
                    onSearchClick = { navController.navigate(Routes.SEARCH) }
                )
                com.example.michi.ui.screens.grammar.SentenceWritingScreen(
                    wordRepository,
                    remember(context) { com.example.michi.data.repository.SentencePracticeRepository(context.applicationContext) },
                    onBack = { if (!navController.popBackStack()) goHome() }
                )
            }
        }

        gatedComposable(Routes.GRAMMAR_REVIEW, dictionaryReadyState, needsDictionary = false) {
            val context = androidx.compose.ui.platform.LocalContext.current
            val grammarRepository = (context.applicationContext as com.example.michi.MichiApp).grammarRepository
            Column {
                AppTopBar(
                    onHomeClick = { goHome() },
                    onSettingsClick = { goSettings() },
                    onSearchClick = { navController.navigate(Routes.SEARCH) }
                )
                com.example.michi.ui.screens.grammar.GrammarReviewScreen(
                    repository = grammarRepository,
                    mode = grammarReview.first,
                    ids = grammarReview.second,
                    onBack = { navController.popBackStack() },
                    onOpenLesson = { id -> navController.navigate("grammar/lesson/$id") },
                    onOpenExpression = { id -> navController.navigate("grammar/expression/$id") }
                )
            }
        }

        gatedComposable(
            route = Routes.EXPRESSION_LESSON,
            ready = dictionaryReadyState,
            needsDictionary = false,
            arguments = listOf(navArgument("id") { type = NavType.StringType })
        ) { backStackEntry ->
            val context = androidx.compose.ui.platform.LocalContext.current
            val expressionRepository = remember(context) { com.example.michi.data.repository.ExpressionRepository(context.applicationContext) }
            Column {
                AppTopBar(
                    onHomeClick = { goHome() },
                    onSettingsClick = { goSettings() },
                    onSearchClick = { navController.navigate(Routes.SEARCH) }
                )
                com.example.michi.ui.screens.grammar.ExpressionLessonScreen(
                    repository = expressionRepository,
                    lessonId = backStackEntry.arguments?.getString("id").orEmpty(),
                    onBack = { navController.popBackStack() }
                )
            }
        }

        gatedComposable(
            route = Routes.GRAMMAR_LESSON,
            ready = dictionaryReadyState,
            needsDictionary = false,
            arguments = listOf(navArgument("id") { type = NavType.StringType })
        ) { backStackEntry ->
            val context = androidx.compose.ui.platform.LocalContext.current
            val grammarRepository = (context.applicationContext as com.example.michi.MichiApp).grammarRepository
            Column {
                AppTopBar(
                    onHomeClick = { goHome() },
                    onSettingsClick = { goSettings() },
                    onSearchClick = { navController.navigate(Routes.SEARCH) }
                )
                com.example.michi.ui.screens.grammar.GrammarLessonScreen(
                    grammarRepository = grammarRepository,
                    profileRepository = profileRepository,
                    pointId = backStackEntry.arguments?.getString("id").orEmpty(),
                    onBack = { navController.popBackStack() }
                )
            }
        }

        gatedComposable(Routes.SETTINGS, dictionaryReadyState, needsDictionary = false) {
            SettingsScreen(
                profileRepository = profileRepository,
                wordRepository = wordRepository,
                onHomeClick = { goHome() },
                onSearchClick = { navController.navigate(Routes.SEARCH) },
                onCustomizeClick = { navController.navigate(Routes.CUSTOMIZE) { launchSingleTop = true } },
                onTtsClick = { navController.navigate(Routes.TTS_SETTINGS) { launchSingleTop = true } },
                onFaqClick = { navController.navigate(Routes.FAQ) { launchSingleTop = true } },
                onFeedbackClick = { navController.navigate(Routes.FEEDBACK) { launchSingleTop = true } },
                onStatsClick = { navController.navigate(Routes.STATS) { launchSingleTop = true } },
                onTutorialsClick = { navController.navigate(Routes.TUTORIALS) { launchSingleTop = true } },
                onUpdatesClick = {
                    com.example.michi.update.UpdateFeature.check()   // under way before the page shows
                    navController.navigate(Routes.UPDATES) { launchSingleTop = true }
                }
            )
        }

        gatedComposable(Routes.UPDATES, dictionaryReadyState, needsDictionary = false) {
            Column {
                AppTopBar(
                    onHomeClick = { goHome() },
                    onSettingsClick = { goSettings() },
                    onSearchClick = { navController.navigate(Routes.SEARCH) }
                )
                com.example.michi.update.UpdateFeature.Screen(onBack = { if (!navController.popBackStack()) goHome() })
            }
        }

        gatedComposable(Routes.TUTORIALS, dictionaryReadyState, needsDictionary = false) {
            androidx.compose.runtime.LaunchedEffect(Unit) { com.example.michi.ui.tutorial.Tutorials.backToList = false }
            val context = androidx.compose.ui.platform.LocalContext.current
            val grammarRepository = (context.applicationContext as com.example.michi.MichiApp).grammarRepository
            com.example.michi.ui.tutorial.TutorialsScreen(
                onHomeClick = { goHome() },
                onSearchClick = { navController.navigate(Routes.SEARCH) },
                onBackClick = { if (!navController.popBackStack()) goHome() },
                onView = { id ->
                    // Shown again when its place is reached: the app goes there.
                    com.example.michi.ui.tutorial.Tutorials.requestReplay(id)
                    when (id) {
                        "home" -> goHome()
                        "kana" -> navController.navigate(Routes.KANA_PRACTICE)
                        "vocab" -> navController.navigate(Routes.LEARN)
                        "vocab.list" -> navController.navigate("learn/level/N5/VOCAB")
                        // A one-word cram card (it does not change any review level), answer shown, with example sentences.
                        "review", "analysis" -> {
                            val candidates = wordRepository.words.value.filter { it.inReview }.take(20) +
                                wordRepository.words.value.filter { it.jlptLevel == com.example.michi.data.model.JlptLevel.N5 }.take(20)
                            candidates.firstOrNull { wordRepository.getExampleSentences(it.id).isNotEmpty() }?.let { word ->
                                cramQueue = listOf(word.id); cramRepetitions = 1; archiveMode = null; cramSession = null
                                navController.navigate("cram/study")
                            }
                        }
                        "grammar" -> navController.navigate(Routes.GRAMMAR)
                        "grammar.lesson" -> grammarRepository.points.firstOrNull()?.let { navController.navigate("grammar/lesson/${it.id}") }
                        "library" -> navController.navigate(Routes.READ)
                        "book" -> { com.example.michi.ui.tutorial.Tutorials.openBookForTutorial = true; navController.navigate(Routes.READ) }
                        "reader" -> { com.example.michi.ui.tutorial.Tutorials.openStoryForTutorial = true; navController.navigate(Routes.READ) }
                        "search" -> navController.navigate(Routes.SEARCH)
                        "cram" -> navController.navigate(Routes.CRAM)
                    }
                }
            )
        }

        gatedComposable(Routes.FEEDBACK, dictionaryReadyState, needsDictionary = false) {
            com.example.michi.ui.screens.settings.FeedbackScreen(
                onHomeClick = { goHome() },
                onSearchClick = { navController.navigate(Routes.SEARCH) },
                onBackClick = { if (!navController.popBackStack()) goHome() }
            )
        }

        gatedComposable(Routes.LICENSES, dictionaryReadyState, needsDictionary = false) {
            com.example.michi.ui.screens.settings.LicensesScreen(
                onHomeClick = { goHome() },
                onSearchClick = { navController.navigate(Routes.SEARCH) },
                onBackClick = { if (!navController.popBackStack()) goHome() }
            )
        }

        gatedComposable(Routes.FAQ, dictionaryReadyState, needsDictionary = false) {
            com.example.michi.ui.screens.settings.FaqScreen(
                onHomeClick = { goHome() },
                onLicensesClick = { navController.navigate(Routes.LICENSES) { launchSingleTop = true } },
                onSearchClick = { navController.navigate(Routes.SEARCH) },
                onBackClick = { if (!navController.popBackStack()) goHome() }
            )
        }

        gatedComposable(Routes.TTS_SETTINGS, dictionaryReadyState, needsDictionary = false) {
            SettingsScreen(
                profileRepository = profileRepository,
                wordRepository = wordRepository,
                onHomeClick = { goHome() },
                onSearchClick = { navController.navigate(Routes.SEARCH) },
                onCustomizeClick = {},
                ttsPage = true
            )
        }

        gatedComposable(Routes.CUSTOMIZE, dictionaryReadyState, needsDictionary = false) {
            com.example.michi.ui.screens.settings.CustomizeScreen(
                onHomeClick = { goHome() },
                onSearchClick = { navController.navigate(Routes.SEARCH) },
                onBackClick = { if (!navController.popBackStack()) goHome() }
            )
        }

        // The music window paints its own opaque blue navigation bar.
        gatedComposable(Routes.MUSIC, dictionaryReadyState, needsDictionary = false, solidNavBar = false) {
            MusicSettingsScreen(
                onBackClick = {
                    if (!navController.popBackStack()) goHome()
                },
                onSettingsClick = { goSettings() },
                onHomeClick = { goHome() },
                onSearchClick = { navController.navigate(Routes.SEARCH) }
            )
        }
    }
    }
    }
}
