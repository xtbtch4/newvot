package com.example.ui.theme

import android.app.Activity
import android.graphics.drawable.ColorDrawable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.data.model.ThemeMode

private val NewTubeDarkColorScheme = darkColorScheme(
    primary = NewTubeRed,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF3D0C17),
    onPrimaryContainer = Color.White,
    secondary = VotCyanDark,
    onSecondary = Color(0xFF051318),
    secondaryContainer = VotCyanContainerDark,
    onSecondaryContainer = VotCyanDark,
    tertiary = StatusSuccess,
    onTertiary = Color.Black,
    background = NtDarkBackground,
    onBackground = NtDarkOnSurface,
    surface = NtDarkSurface,
    onSurface = NtDarkOnSurface,
    surfaceVariant = NtDarkCard,
    onSurfaceVariant = NtDarkOnSurfaceSecondary,
    surfaceContainerLowest = NtDarkBackground,
    surfaceContainerLow = NtDarkSurface,
    surfaceContainer = NtDarkCard,
    surfaceContainerHigh = NtDarkCardHigh,
    surfaceContainerHighest = NtDarkPill,
    outline = NtDarkDivider,
    outlineVariant = Color(0x14FFFFFF),
    error = StatusError,
    onError = Color.Black
)

private val NewTubePureBlackColorScheme = NewTubeDarkColorScheme.copy(
    background = Color(0xFF000000),
    surface = Color(0xFF000000),
    surfaceVariant = Color(0xFF0A0A0A),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF000000),
    surfaceContainer = Color(0xFF0A0A0A),
    surfaceContainerHigh = Color(0xFF161616),
    surfaceContainerHighest = Color(0xFF1F1F1F),
    outline = Color(0xFF242424),
    outlineVariant = Color(0xFF1A1A1A)
)

private val NewTubeLightColorScheme = lightColorScheme(
    primary = NewTubeRed,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE5EB),
    onPrimaryContainer = Color(0xFF4A0010),
    secondary = VotCyanLight,
    onSecondary = Color.White,
    secondaryContainer = VotCyanContainerLight,
    onSecondaryContainer = Color(0xFF003B45),
    tertiary = Color(0xFF0A8F5C),
    onTertiary = Color.White,
    background = NtLightBackground,
    onBackground = NtLightOnSurface,
    surface = NtLightSurface,
    onSurface = NtLightOnSurface,
    surfaceVariant = NtLightCard,
    onSurfaceVariant = NtLightOnSurfaceSecondary,
    surfaceContainerLowest = NtLightBackground,
    surfaceContainerLow = NtLightCard,
    surfaceContainer = NtLightCard,
    surfaceContainerHigh = NtLightCardHigh,
    surfaceContainerHighest = NtLightCardHigh,
    outline = NtLightDivider,
    outlineVariant = Color(0x0D000000),
    error = Color(0xFFD32F2F),
    onError = Color.White
)

private val NewTubeShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun NewTubeVotTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useLight = when (themeMode) {
        ThemeMode.LIGHT -> true
        ThemeMode.DARK, ThemeMode.PURE_BLACK -> false
        ThemeMode.SYSTEM -> !systemDark
    }
    val scheme = when (themeMode) {
        ThemeMode.LIGHT -> NewTubeLightColorScheme
        ThemeMode.PURE_BLACK -> NewTubePureBlackColorScheme
        ThemeMode.DARK -> NewTubeDarkColorScheme
        ThemeMode.SYSTEM -> if (systemDark) NewTubeDarkColorScheme else NewTubeLightColorScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                window.setBackgroundDrawable(ColorDrawable(scheme.background.toArgb()))
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = useLight
                    isAppearanceLightNavigationBars = useLight
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = scheme,
        typography = AppTypography,
        shapes = NewTubeShapes,
        content = content
    )
}
