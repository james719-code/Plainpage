package com.james.plainpage.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Plainpage "paper & ink" palette: warm paper surfaces, a deep ink-blue accent and a marker
 * yellow kept for "found it" moments. Text pairs are chosen to pass WCAG AA (4.5:1).
 */
object Palette {
    // Light: paper
    val Canvas = Color(0xFFFAF8F4)
    val Surface = Color(0xFFFFFFFF)
    val SurfaceAlt = Color(0xFFF3F0EA)
    val SurfaceSunken = Color(0xFFEDE9E1)
    val Stroke = Color(0xFFE6E1D8)
    val StrokeStrong = Color(0xFFC9C2B6)
    val Text = Color(0xFF1C2230)
    val TextSecondary = Color(0xFF5B6170)
    val Accent = Color(0xFF2747C7)
    val AccentSoft = Color(0xFFE7EBFB)
    val AccentOnSoft = Color(0xFF14246B)
    val Highlight = Color(0xFFF2C14E)
    val HighlightSoft = Color(0xFFFBEBC2)
    val Danger = Color(0xFFB3261E)
    val DangerSoft = Color(0xFFFBE4E2)
    val Success = Color(0xFF1F7A4D)
    val SuccessSoft = Color(0xFFDDF1E6)

    // Dark: "ink at night". Warm graphite (not black, not blue-grey) so dark mode keeps the
    // paper feel; raised surfaces are lighter, accents are desaturated so they don't glare,
    // text is warm off-white. Every text pair is 6.7:1 or better.
    val CanvasDark = Color(0xFF151412)
    val SurfaceDark = Color(0xFF1E1D1A)
    val SurfaceAltDark = Color(0xFF282622)
    val SurfaceHighDark = Color(0xFF322F2A)
    val SurfaceSunkenDark = Color(0xFF100F0D)
    val StrokeDark = Color(0xFF34312C)
    val StrokeStrongDark = Color(0xFF4D4942)
    val TextDark = Color(0xFFEDE8DF)
    val TextSecondaryDark = Color(0xFFB3AC9F)
    val AccentDark = Color(0xFFA9B7EE)
    val AccentSoftDark = Color(0xFF2A2F45)
    val AccentOnSoftDark = Color(0xFFDCE2FA)
    val HighlightDark = Color(0xFFE9C36A)
    val HighlightSoftDark = Color(0xFF3D3420)
    val DangerDark = Color(0xFFF2B8B0)
    val DangerSoftDark = Color(0xFF42241F)
    val SuccessDark = Color(0xFF8FD1A8)
    val SuccessSoftDark = Color(0xFF1F3328)

    // Scanner surfaces are always dark, whatever the theme.
    val Scanner = Color(0xFF0E0F12)
    val ScannerBar = Color(0xFF16181D)
    val ScannerChip = Color(0x1FFFFFFF)
    /** Live outline while looking for a steady page. */
    val ScanAccent = Color(0xFF7C9CFF)
    /** Live outline once the page is steady and auto-capture will fire. */
    val ScanSteady = Color(0xFF4ADE80)
    /** Torch-on tint. */
    val Torch = Color(0xFFF5CD6B)
}
