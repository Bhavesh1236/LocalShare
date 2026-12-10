package com.myshare.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.myshare.app.model.ThemeMode

val MyShareColors = staticCompositionLocalOf { MyShareLightPalette }

object MyShareThemeTokens {
    val colors: MyShareColorPalette
        @Composable get() = MyShareColors.current
}

@Composable
fun MyShareTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val palette = if (isDark) MyShareDarkPalette else MyShareLightPalette

    val m3Scheme = if (isDark) {
        darkColorScheme(
            primary = palette.primaryBtn,
            onPrimary = palette.primaryBtnFg,
            secondary = palette.secondaryBtn,
            onSecondary = palette.text,
            background = palette.bg,
            onBackground = palette.text,
            surface = palette.surface,
            onSurface = palette.text,
            surfaceVariant = palette.deviceCard,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.border,
            error = palette.error,
            onError = Color(0xFFFFFFFF)
        )
    } else {
        lightColorScheme(
            primary = palette.primaryBtn,
            onPrimary = palette.primaryBtnFg,
            secondary = palette.secondaryBtn,
            onSecondary = palette.text,
            background = palette.bg,
            onBackground = palette.text,
            surface = palette.surface,
            onSurface = palette.text,
            surfaceVariant = palette.deviceCard,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.border,
            error = palette.error,
            onError = Color(0xFFFFFFFF)
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                @Suppress("DEPRECATION")
                window.statusBarColor = palette.bg.toArgb()
                @Suppress("DEPRECATION")
                window.navigationBarColor = palette.navBg.toArgb()
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !isDark
                controller.isAppearanceLightNavigationBars = !isDark
            }
        }
    }

    CompositionLocalProvider(MyShareColors provides palette) {
        MaterialTheme(
            colorScheme = m3Scheme,
            typography = MyShareTypography,
            content = content
        )
    }
}

