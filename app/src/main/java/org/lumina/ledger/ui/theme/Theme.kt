package org.lumina.ledger.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import org.lumina.ledger.data.preferences.AppThemeMode

private val SlateDarkColorScheme = darkColorScheme(
    primary = LuminaSlatePrimary,
    onPrimary = Color(0xFF00354E),
    primaryContainer = LuminaSlatePrimaryContainer,
    onPrimaryContainer = LuminaSlateOnPrimaryContainer,
    background = LuminaSlateBackground,
    surface = LuminaSlateSurface,
    surfaceVariant = LuminaSlateSurfaceVariant,
    onBackground = LuminaSlateOnSurface,
    onSurface = LuminaSlateOnSurface,
    onSurfaceVariant = LuminaSlateOnSurfaceVariant,
    outline = LuminaSlateOutline,
    outlineVariant = LuminaSlateOutlineVariant
)

private val AmoledDarkColorScheme = darkColorScheme(
    primary = LuminaAmoledPrimary,
    onPrimary = Color(0xFF00354E),
    primaryContainer = LuminaAmoledPrimaryContainer,
    onPrimaryContainer = LuminaAmoledOnPrimaryContainer,
    background = LuminaAmoledBackground,
    surface = LuminaAmoledSurface,
    surfaceVariant = LuminaAmoledSurfaceVariant,
    onBackground = LuminaAmoledOnSurface,
    onSurface = LuminaAmoledOnSurface,
    onSurfaceVariant = LuminaAmoledOnSurfaceVariant,
    outline = LuminaAmoledOutline,
    outlineVariant = LuminaAmoledOutlineVariant
)

private val LightColorScheme = lightColorScheme(
    primary = LuminaPrimary,
    onPrimary = LuminaOnPrimary,
    primaryContainer = LuminaPrimaryContainer,
    onPrimaryContainer = LuminaOnPrimaryContainer,
    background = LuminaLightBackground,
    surface = LuminaLightSurface,
    surfaceVariant = LuminaLightSurfaceVariant,
    onBackground = LuminaLightOnSurface,
    onSurface = LuminaLightOnSurface,
    onSurfaceVariant = LuminaLightOnSurfaceVariant,
    outline = LuminaLightOutline,
    outlineVariant = LuminaLightOutlineVariant
)

@Composable
fun LuminaTheme(
    themeMode: AppThemeMode = AppThemeMode.SLATE,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val isDark = when (themeMode) {
        AppThemeMode.SYSTEM -> systemDark
        AppThemeMode.SLATE -> true
        AppThemeMode.AMOLED -> true
        AppThemeMode.LIGHT -> false
    }

    val colorScheme = when {
        themeMode == AppThemeMode.AMOLED -> AmoledDarkColorScheme
        themeMode == AppThemeMode.SLATE -> SlateDarkColorScheme
        themeMode == AppThemeMode.LIGHT -> LightColorScheme
        systemDark -> SlateDarkColorScheme
        else -> LightColorScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.setDecorFitsSystemWindows(window, false)
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !isDark
            insetsController.isAppearanceLightNavigationBars = !isDark
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
