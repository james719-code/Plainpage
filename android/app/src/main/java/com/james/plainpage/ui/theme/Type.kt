package com.james.plainpage.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * The brand's display face, used for headings only. It is the phone's built-in serif, so the app
 * ships no font file and never needs the internet to fetch one.
 */
val DisplayFamily: FontFamily = FontFamily.Serif

private val body = TextStyle(fontFamily = FontFamily.Default, letterSpacing = 0.sp)
private val display = TextStyle(fontFamily = DisplayFamily, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.01).em)

val Typography = Typography(
    displaySmall = display.copy(fontSize = 34.sp, lineHeight = 40.sp),
    headlineLarge = display.copy(fontSize = 30.sp, lineHeight = 36.sp),
    headlineMedium = display.copy(fontSize = 26.sp, lineHeight = 32.sp),
    headlineSmall = display.copy(fontSize = 22.sp, lineHeight = 28.sp),
    titleLarge = body.copy(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = body.copy(fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = body.copy(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = body.copy(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = body.copy(fontSize = 15.sp, lineHeight = 22.sp),
    bodySmall = body.copy(fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = body.copy(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = body.copy(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
    labelSmall = body.copy(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
)
