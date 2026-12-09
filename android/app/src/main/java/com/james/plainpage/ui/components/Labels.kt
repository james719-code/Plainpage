package com.james.plainpage.ui.components

import androidx.annotation.StringRes
import com.james.plainpage.R
import com.james.plainpage.data.PageSize
import com.james.plainpage.data.PdfQuality
import com.james.plainpage.data.ThemeMode
import com.james.plainpage.scan.core.FilterType

/*
 * Translatable names for the settings and filter enums. The enums keep their English labels for
 * logs and tests; the UI shows these instead.
 */

@get:StringRes
val FilterType.labelRes: Int get() = when (this) {
    FilterType.ORIGINAL -> R.string.filter_original
    FilterType.ENHANCED -> R.string.filter_enhanced
    FilterType.BOLD -> R.string.filter_bold
    FilterType.GRAYSCALE -> R.string.filter_grayscale
    FilterType.BLACK_WHITE -> R.string.filter_bw
}

@get:StringRes
val FilterType.detailRes: Int get() = when (this) {
    FilterType.ORIGINAL -> R.string.filter_original_detail
    FilterType.ENHANCED -> R.string.filter_enhanced_detail
    FilterType.BOLD -> R.string.filter_bold_detail
    FilterType.GRAYSCALE -> R.string.filter_grayscale_detail
    FilterType.BLACK_WHITE -> R.string.filter_bw_detail
}

@get:StringRes
val PageSize.labelRes: Int get() = when (this) {
    PageSize.FIT -> R.string.size_fit
    PageSize.A4 -> R.string.size_a4
    PageSize.LETTER -> R.string.size_letter
}

@get:StringRes
val PdfQuality.labelRes: Int get() = when (this) {
    PdfQuality.FULL -> R.string.quality_full
    PdfQuality.SMALL -> R.string.quality_small
}

@get:StringRes
val PdfQuality.detailRes: Int get() = when (this) {
    PdfQuality.FULL -> R.string.quality_full_detail
    PdfQuality.SMALL -> R.string.quality_small_detail
}

@get:StringRes
val ThemeMode.labelRes: Int get() = when (this) {
    ThemeMode.SYSTEM -> R.string.theme_system
    ThemeMode.LIGHT -> R.string.theme_light
    ThemeMode.DARK -> R.string.theme_dark
}
