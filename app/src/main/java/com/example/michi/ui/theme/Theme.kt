// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

/** The navigation bar colour: the light-mode cream, in dark mode too (the bars look the same in both modes). */
val NAV_BAR_COLOR: Color
    get() = if (WHITE_NAV_BUTTONS_ONLY) DARK_NAV_BAR else Color(0xFFEFEADE)

@Composable
fun MichiTheme(content: @Composable () -> Unit) {
    // Follow the system's dark setting whenever the mode is "System".
    val systemDark = isSystemInDarkTheme()
    SideEffect { ThemeState.systemDark = systemDark }
    ThemeState.systemDark = systemDark

    val p = ThemeState.palette
    // The navigation bar is one opaque cream colour on every screen (also drawn here, as newer Android ignores the window's bar colour),
    // or transparent when chosen in the settings.
    val transparentBar = ThemeState.navBarTransparent
    val view = androidx.compose.ui.platform.LocalView.current
    SideEffect {
        val window = (view.context as? android.app.Activity)?.window
        if (window != null) {
            @Suppress("DEPRECATION")
            window.navigationBarColor = if (transparentBar) android.graphics.Color.TRANSPARENT else NAV_BAR_COLOR.toArgb()
            if (android.os.Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
            window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(p.backdropBottom.toArgb()))
            // The cream bar is light in both modes: dark buttons. A transparent one follows what is under it.
            androidx.core.view.WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !transparentBar || !p.dark
        }
    }
    val colorScheme = if (p.dark) {
        darkColorScheme(
            primary = p.accent,
            onPrimary = Color(0xFF101218),
            primaryContainer = p.selectedFill,
            onPrimaryContainer = p.textPrimary,
            secondary = p.accent,
            secondaryContainer = p.selectedFill,
            onSecondaryContainer = p.textPrimary,
            tertiary = p.accent,
            surfaceVariant = p.buttonBackground,
            onSurfaceVariant = p.textSecondary,
            outline = p.cardBorder,
            background = p.background,
            surface = p.cardBackground,
            onBackground = p.textPrimary,
            onSurface = p.textPrimary
        )
    } else {
        lightColorScheme(
            primary = p.header,
            onPrimary = Color.White,
            primaryContainer = p.selectedFill,
            onPrimaryContainer = p.textPrimary,
            secondary = p.header,
            secondaryContainer = p.selectedFill,
            tertiary = Pink40,
            surfaceVariant = p.buttonBackground,
            outline = p.cardBorder,
            background = p.background,
            surface = p.background,
            onBackground = p.textPrimary,
            onSurface = p.textPrimary
        )
    }

    MaterialTheme(
        colorScheme = colorScheme,
        // With a chosen Japanese font every text style carries it; Latin letters stay in the normal font.
        typography = JapaneseFont.family?.let { Typography.withFamily(it) } ?: Typography
    ) {
        // Text outside a Surface defaults to black; make it follow the theme so it stays readable.
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides p.textPrimary
        ) {
            androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize()) {
                content()
                if (!transparentBar) androidx.compose.foundation.layout.Box(
                    androidx.compose.ui.Modifier.align(androidx.compose.ui.Alignment.BottomCenter).fillMaxWidth()
                        .windowInsetsBottomHeight(androidx.compose.foundation.layout.WindowInsets.navigationBars)
                        .background(NAV_BAR_COLOR)
                )
            }
        }
    }
}
