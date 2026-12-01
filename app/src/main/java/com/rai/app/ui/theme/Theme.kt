package com.rai.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.rai.app.data.preferences.ThemePreference

@Composable
fun RaiTheme(
    themePreference: ThemePreference = ThemePreference.SYSTEM_LIGHT,
    content: @Composable () -> Unit
) {
    val backgroundColor = when (themePreference) {
        ThemePreference.SYSTEM_LIGHT -> RaiBackground
        ThemePreference.CRISP_WHITE -> Color(0xFFFFFFFF)
        ThemePreference.SOFT_BLUE -> RaiBackgroundMist
    }

    val colorScheme = lightColorScheme(
        primary = RaiBlue,
        onPrimary = Color.White,
        primaryContainer = RaiBlueSoft,
        onPrimaryContainer = RaiBlue,
        secondary = RaiViolet,
        onSecondary = Color.White,
        secondaryContainer = RaiVioletSoft,
        onSecondaryContainer = RaiViolet,
        tertiary = SignalLowFg,
        background = backgroundColor,
        onBackground = RaiTextPrimary,
        surface = RaiSurface,
        onSurface = RaiTextPrimary,
        surfaceVariant = RaiSurfaceSubtle,
        onSurfaceVariant = RaiTextSecondary,
        outline = RaiBorder,
        error = SignalHighFg,
        onError = Color.White,
        errorContainer = SignalHighBg,
        onErrorContainer = SignalHighFg
    )

    MaterialTheme(
        colorScheme = colorScheme,
        typography = RaiTypography,
        content = content
    )
}
