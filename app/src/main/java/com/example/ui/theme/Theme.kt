package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val ClipPromptDarkColorScheme = darkColorScheme(
    primary = CinemaAmber,
    onPrimary = StudioObsidian,
    primaryContainer = CinemaAmberDark,
    onPrimaryContainer = CinemaAmberSoft,
    secondary = ElectricCyan,
    onSecondary = StudioObsidian,
    secondaryContainer = ElectricCyanDark,
    onSecondaryContainer = ElectricCyan,
    tertiary = StudioEmerald,
    onTertiary = StudioObsidian,
    tertiaryContainer = StudioEmeraldDark,
    onTertiaryContainer = StudioEmerald,
    background = StudioObsidian,
    onBackground = ChalkWhite,
    surface = StudioSurface,
    onSurface = ChalkWhite,
    surfaceVariant = StudioSurfaceElevated,
    onSurfaceVariant = SlateMist,
    surfaceContainerLowest = StudioObsidian,
    surfaceContainerLow = StudioSurface,
    surfaceContainer = StudioSurfaceElevated,
    surfaceContainerHigh = StudioSurfaceBright,
    surfaceContainerHighest = StudioOutline,
    outline = StudioOutline,
    outlineVariant = StudioOutlineSubtle,
    error = StudioCoral,
    onError = StudioObsidian,
    errorContainer = StudioCoralDark,
    onErrorContainer = StudioCoral
)

private val ClipPromptShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ClipPromptTheme(
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = false
            insetsController.isAppearanceLightNavigationBars = false
        }
    }

    MaterialTheme(
        colorScheme = ClipPromptDarkColorScheme,
        typography = ClipPromptTypography,
        shapes = ClipPromptShapes,
        content = content
    )
}
