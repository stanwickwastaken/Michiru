// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.theme

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/** Every colour the screens use. [AppColors] reads the active one, so a theme change recolours the app. */
data class AppPalette(
    val dark: Boolean,
    val background: Color,
    val header: Color,
    val accent: Color,            // primary colour for buttons, switches and highlights on the page
    val cardBackground: Color,
    val cardBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val progressBackground: Color,
    val buttonBackground: Color,
    val selectedFill: Color,
    val beginner: Color,
    val advanced: Color,
    val seasoned: Color,
    val expert: Color,
    val master: Color,
    val ghosted: Color,
    val unlearned: Color,
    val mastered: Color,
    val tiles: List<Pair<Color, Color>>, // review, cram, vocab, grammar, read, kana: fill, accent
    val tileSolids: List<Color>,         // solid menu-button colours: the six hues above, then plum for Write
    val reviewEmpty: Color,
    val backdropTop: Color,
    val backdropBottom: Color,
    val backdropWave: Color,
    val backdropSun: Color,
    // Reading pages: warm paper in light mode, a dim slate in dark mode.
    val paper: Color,
    val paperAlt: Color,
    val surface2: Color,
    val ink: Color,
    val inkSoft: Color,
    val hint: Color,
    val highlight: Color,
    val highlightText: Color,
    val linkBlue: Color,
    val inReviewGreen: Color
)

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

class AppTheme(val id: String, val label: String, val primary: Color, private val light: Seeds, private val dark: Seeds) {
    class Seeds(val backdropTop: Color, val backdropBottom: Color, val wave: Color, val sun: Color)

    fun palette(isDark: Boolean): AppPalette = if (isDark) buildDark(this, dark) else buildLight(this, light)
}

private fun c(hex: Long) = Color(hex)
private val White = Color.White
private val Black = Color.Black

// Menu tile hues (same set in every theme): sakura, fuji, wakatake, seiji, sora, yamabuki.
private val tileHues = listOf(
    c(0xFFD9485F), c(0xFF7357C4), c(0xFF2F9467), c(0xFF208C86), c(0xFF3473C4), c(0xFFC98A12)
)
// Seventh menu colour (Write): ume, a plum.
private val tileUme = c(0xFFB04A94)
private val tileLightFill = listOf(
    c(0xFFF7D5D9), c(0xFFE3DCF4), c(0xFFD3EBD9), c(0xFFD3ECE9), c(0xFFD3E5F4), c(0xFFF8E7C6)
)

private fun buildLight(theme: AppTheme, s: AppTheme.Seeds) = AppPalette(
    dark = false,
    background = c(0xFFE5E7EB),
    header = theme.primary,
    accent = theme.primary,
    cardBackground = White,
    cardBorder = c(0xFFD1D5DB),
    textPrimary = c(0xFF2E3338),
    textSecondary = c(0xFF5C6570),
    progressBackground = c(0xFFD1D5DB),
    buttonBackground = c(0xFFF2F3F5),
    selectedFill = lerp(White, theme.primary, 0.16f),
    beginner = c(0xFF082630),
    advanced = c(0xFF163456),
    seasoned = c(0xFF55386E),
    expert = c(0xFF9C3A51),
    master = c(0xFFC64A4A),
    ghosted = c(0xFFD8CBE8),
    unlearned = c(0xFFD1D5D9),
    mastered = c(0xFFE0B84C),
    tiles = tileLightFill.zip(tileHues),
    tileSolids = (tileHues + tileUme).map { lerp(it, Black, 0.04f) },
    reviewEmpty = c(0xFFD8DADD),
    backdropTop = s.backdropTop,
    backdropBottom = s.backdropBottom,
    backdropWave = s.wave,
    backdropSun = s.sun,
    paper = c(0xFFFFF9E8),
    paperAlt = c(0xFFFFF4D6),
    surface2 = c(0xFFFAFAFA),
    ink = c(0xFF202124),
    inkSoft = c(0xFF424242),
    hint = c(0xFF858585),
    highlight = c(0xFFDDF2FA),
    highlightText = c(0xFF267FA0),
    linkBlue = c(0xFF4389DD),
    inReviewGreen = c(0xFF26965B)
)

private fun buildDark(theme: AppTheme, s: AppTheme.Seeds): AppPalette {
    // A mid-dark grey rather than near-black, with a faint tint of the theme colour.
    val base = c(0xFF2A2D34)
    val card = lerp(c(0xFF383C45), theme.primary, 0.06f)
    val accent = lerp(theme.primary, White, 0.30f)
    return AppPalette(
        dark = true,
        background = lerp(base, theme.primary, 0.04f),
        header = lerp(theme.primary, Black, 0.32f),
        accent = accent,
        cardBackground = card,
        cardBorder = lerp(card, White, 0.14f),
        textPrimary = c(0xFFE8EAF0),
        textSecondary = c(0xFFA7AEBB),
        progressBackground = lerp(card, White, 0.14f),
        buttonBackground = lerp(card, White, 0.07f),
        selectedFill = lerp(card, theme.primary, 0.38f),
        beginner = c(0xFF4BA3BF),
        advanced = c(0xFF5B82E0),
        seasoned = c(0xFFA07AD6),
        expert = c(0xFFE0709A),
        master = c(0xFFF0775F),
        ghosted = c(0xFF5E5470),
        unlearned = lerp(card, White, 0.16f),
        mastered = c(0xFFE0B84C),
        tiles = tileHues.map { hue -> lerp(c(0xFF23262D), hue, 0.34f) to lerp(hue, White, 0.30f) },
        tileSolids = (tileHues + tileUme).map { lerp(it, c(0xFF1E2026), 0.22f) },
        reviewEmpty = lerp(card, White, 0.10f),
        backdropTop = lerp(c(0xFF32353D), theme.primary, 0.09f),
        backdropBottom = lerp(c(0xFF2C2F36), theme.primary, 0.04f),
        backdropWave = lerp(theme.primary, White, 0.35f),
        backdropSun = lerp(s.sun, c(0xFF2C2F36), 0.2f),
        paper = c(0xFF30343E),
        paperAlt = c(0xFF383D49),
        surface2 = c(0xFF343843),
        ink = c(0xFFE8EAF0),
        inkSoft = c(0xFFC4C8D2),
        hint = c(0xFF8E95A3),
        highlight = c(0xFF3A5866),
        highlightText = c(0xFF8FD3E8),
        linkBlue = c(0xFF7DB2F0),
        inReviewGreen = c(0xFF5FCB93)
    )
}

val AppThemes: List<AppTheme> = listOf(
    AppTheme("yuzu", "Yuzu", c(0xFFD98A1C),
        AppTheme.Seeds(c(0xFFF6EDD9), c(0xFFF2E9DD), c(0xFFC9821F), c(0xFFF2A56B)),
        AppTheme.Seeds(c(0xFF272012), c(0xFF1D1A16), c(0xFFE8B25A), c(0xFF8A6035))),
    AppTheme("michiru", "Michiru", c(0xFF5865F2),
        AppTheme.Seeds(c(0xFFE6E9F3), c(0xFFEFEAE3), c(0xFF4A57C8), c(0xFFF2A97C)),
        AppTheme.Seeds(c(0xFF14172A), c(0xFF17181F), c(0xFF8A94F5), c(0xFF8A5A45))),
    AppTheme("sakura", "Sakura", c(0xFFD9578A),
        AppTheme.Seeds(c(0xFFF6E6EC), c(0xFFF4ECE6), c(0xFFC84A7A), c(0xFFF5B98E)),
        AppTheme.Seeds(c(0xFF261520), c(0xFF1C171A), c(0xFFE58AB0), c(0xFF8A5A4A))),
    AppTheme("citrus", "Lemon", c(0xFFEFC91B),
        AppTheme.Seeds(c(0xFFFBF3C6), c(0xFFF7F0D6), c(0xFFB59500), c(0xFFF6D85A)),
        AppTheme.Seeds(c(0xFF262008), c(0xFF1F1D12), c(0xFFEBD650), c(0xFF7A6A1E))),
    AppTheme("umi", "Umi", c(0xFF1F8FA8),
        AppTheme.Seeds(c(0xFFE0EFF3), c(0xFFE9EFEE), c(0xFF1F8FA8), c(0xFFF2B98A)),
        AppTheme.Seeds(c(0xFF0F2229), c(0xFF141B1D), c(0xFF5CC0D8), c(0xFF7A5A45))),
    AppTheme("sumi", "Sumi", c(0xFF4A5260),
        AppTheme.Seeds(c(0xFFE8E9EB), c(0xFFEEEDEA), c(0xFF4A5260), c(0xFFC8B79A)),
        AppTheme.Seeds(c(0xFF16181D), c(0xFF191A1D), c(0xFF9AA3B5), c(0xFF6A5F4C)))
)

/** Android 7: the buttons of the navigation bar are always white, so the bar under them has to be dark, never light or transparent over a light page. */
val WHITE_NAV_BUTTONS_ONLY: Boolean = android.os.Build.VERSION.SDK_INT < 26
internal val DARK_NAV_BAR = Color(0xFF35322E)

/** The chosen theme and light/dark mode; reads are snapshot-aware, so screens recompose on change. */
object ThemeState {
    private const val PREFS = "michi_theme"
    private var prefs: android.content.SharedPreferences? = null

    var themeId by mutableStateOf("yuzu")
        private set
    var mode by mutableStateOf(ThemeMode.SYSTEM)
        private set
    /** The system's navigation bar lets the app show through (its buttons stay visible) instead of being a strip of its own. */
    val navBarTransparent: Boolean get() = navBarChoice && (!WHITE_NAV_BUTTONS_ONLY || isDark)
    private var navBarChoice by mutableStateOf(true)
    var systemDark by mutableStateOf(false)
    /** Background of the main menu: waves, asanoha, shippo, mountains, petals or plain. */
    var menuBackdrop by mutableStateOf("plain")
        private set
    /** Look of the main-menu buttons: solid, wash, badge, gradient, mono or outline. */
    var buttonStyle by mutableStateOf("badge")
        private set
    /** Look of the vocab / grammar progress bars: soft, sharp, blend, wash or pills. */
    var progressStyle by mutableStateOf("soft")
        private set

    val isDark: Boolean
        get() = when (mode) {
            ThemeMode.SYSTEM -> systemDark
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
        }

    private val cache = HashMap<String, AppPalette>()

    val palette: AppPalette
        get() {
            val dark = isDark
            val id = themeId
            return cache.getOrPut("$id/$dark") {
                (AppThemes.firstOrNull { it.id == id } ?: AppThemes.first()).palette(dark)
            }
        }

    val theme: AppTheme get() = AppThemes.firstOrNull { it.id == themeId } ?: AppThemes.first()

    fun load(context: Context) {
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        themeId = (p.getString("theme", "yuzu") ?: "yuzu").let { if (it == "matcha") "citrus" else it }   // Matcha became Citrus
        mode = runCatching { ThemeMode.valueOf(p.getString("mode", "SYSTEM") ?: "SYSTEM") }.getOrDefault(ThemeMode.SYSTEM)
        navBarChoice = p.getBoolean("nav_bar_transparent", true)
        menuBackdrop = p.getString("menu_backdrop", "plain") ?: "plain"
        buttonStyle = p.getString("button_style", "badge") ?: "badge"
        progressStyle = p.getString("progress_style", "soft") ?: "soft"
        systemDark = (context.resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
    }

    fun selectTheme(id: String) {
        themeId = id
        prefs?.edit()?.putString("theme", id)?.apply()
    }

    fun selectNavBarTransparent(on: Boolean) {
        navBarChoice = on
        prefs?.edit()?.putBoolean("nav_bar_transparent", on)?.apply()
    }

    fun selectMenuBackdrop(id: String) {
        menuBackdrop = id
        prefs?.edit()?.putString("menu_backdrop", id)?.apply()
    }

    fun selectButtonStyle(id: String) {
        buttonStyle = id
        prefs?.edit()?.putString("button_style", id)?.apply()
    }

    fun selectProgressStyle(id: String) {
        progressStyle = id
        prefs?.edit()?.putString("progress_style", id)?.apply()
    }

    fun selectMode(m: ThemeMode) {
        mode = m
        prefs?.edit()?.putString("mode", m.name)?.apply()
    }
}
