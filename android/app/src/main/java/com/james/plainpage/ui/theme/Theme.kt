package com.james.plainpage.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColors = lightColorScheme(
    primary = Palette.Accent,
    onPrimary = Color.White,
    primaryContainer = Palette.AccentSoft,
    onPrimaryContainer = Palette.AccentOnSoft,
    secondary = Palette.TextSecondary,
    onSecondary = Color.White,
    secondaryContainer = Palette.SurfaceAlt,
    onSecondaryContainer = Palette.Text,
    tertiary = Palette.Highlight,
    onTertiary = Palette.Text,
    tertiaryContainer = Palette.HighlightSoft,
    onTertiaryContainer = Palette.Text,
    background = Palette.Canvas,
    onBackground = Palette.Text,
    surface = Palette.Surface,
    onSurface = Palette.Text,
    surfaceVariant = Palette.SurfaceAlt,
    onSurfaceVariant = Palette.TextSecondary,
    surfaceTint = Color.Transparent,
    surfaceBright = Palette.Surface,
    surfaceDim = Palette.SurfaceSunken,
    surfaceContainerLowest = Palette.Surface,
    surfaceContainerLow = Palette.Surface,
    surfaceContainer = Palette.Surface,
    surfaceContainerHigh = Palette.Surface,
    surfaceContainerHighest = Palette.SurfaceAlt,
    outline = Palette.StrokeStrong,
    outlineVariant = Palette.Stroke,
    error = Palette.Danger,
    onError = Color.White,
    errorContainer = Palette.DangerSoft,
    onErrorContainer = Palette.Danger,
    inverseSurface = Color(0xFF262A35),
    inverseOnSurface = Color(0xFFF4F1EA),
    inversePrimary = Palette.AccentDark,
    scrim = Color(0xFF0B0D12),
)

private val DarkColors = darkColorScheme(
    primary = Palette.AccentDark,
    onPrimary = Color(0xFF14204F),
    primaryContainer = Palette.AccentSoftDark,
    onPrimaryContainer = Palette.AccentOnSoftDark,
    secondary = Palette.TextSecondaryDark,
    onSecondary = Palette.CanvasDark,
    secondaryContainer = Palette.SurfaceAltDark,
    onSecondaryContainer = Palette.TextDark,
    tertiary = Palette.HighlightDark,
    onTertiary = Color(0xFF2A2109),
    tertiaryContainer = Palette.HighlightSoftDark,
    onTertiaryContainer = Palette.TextDark,
    background = Palette.CanvasDark,
    onBackground = Palette.TextDark,
    surface = Palette.SurfaceDark,
    onSurface = Palette.TextDark,
    surfaceVariant = Palette.SurfaceAltDark,
    onSurfaceVariant = Palette.TextSecondaryDark,
    surfaceTint = Color.Transparent,
    surfaceBright = Palette.SurfaceHighDark,
    surfaceDim = Palette.SurfaceSunkenDark,
    // Tone steps instead of shadows: the higher the surface, the lighter it is.
    surfaceContainerLowest = Palette.SurfaceSunkenDark,
    surfaceContainerLow = Palette.SurfaceDark,
    surfaceContainer = Palette.SurfaceDark,
    surfaceContainerHigh = Palette.SurfaceAltDark,
    surfaceContainerHighest = Palette.SurfaceHighDark,
    outline = Palette.StrokeStrongDark,
    outlineVariant = Palette.StrokeDark,
    error = Palette.DangerDark,
    onError = Color(0xFF3A100B),
    errorContainer = Palette.DangerSoftDark,
    onErrorContainer = Palette.DangerDark,
    inverseSurface = Palette.TextDark,
    inverseOnSurface = Palette.CanvasDark,
    inversePrimary = Palette.Accent,
    scrim = Color.Black,
)

/** Soft, paper-like corners: 10dp controls, 16dp cards, 20dp large cards, 28dp sheets. */
private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Immutable
data class ExtraColors(
    val success: Color,
    val successSoft: Color,
    val danger: Color,
    val dangerSoft: Color,
    val highlight: Color,
    val highlightSoft: Color,
    /** The page "paper" colour used behind thumbnails. */
    val paper: Color,
    val isDark: Boolean,
)

private val LightExtra = ExtraColors(
    Palette.Success, Palette.SuccessSoft, Palette.Danger, Palette.DangerSoft,
    Palette.Highlight, Palette.HighlightSoft, Palette.SurfaceAlt, false,
)
private val DarkExtra = ExtraColors(
    Palette.SuccessDark, Palette.SuccessSoftDark, Palette.DangerDark, Palette.DangerSoftDark,
    Palette.HighlightDark, Palette.HighlightSoftDark, Palette.SurfaceAltDark, true,
)

val LocalExtraColors = staticCompositionLocalOf { LightExtra }

@Composable
fun PlainpageTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    // Dynamic colour is deliberately off so the brand keeps one recognisable look.
    CompositionLocalProvider(LocalExtraColors provides if (darkTheme) DarkExtra else LightExtra) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = Typography,
            shapes = AppShapes,
            content = content,
        )
    }
}
