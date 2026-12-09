package com.james.plainpage.data

import android.content.Context
import androidx.core.content.edit
import com.james.plainpage.scan.core.FilterType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class PageSize(val label: String) { FIT("Fit to scan"), A4("A4"), LETTER("Letter") }
enum class PdfQuality(val label: String, val detail: String) {
    FULL("Full quality", "Sharpest pages, larger file"),
    SMALL("Smaller file", "Good for email and chat"),
}
enum class ThemeMode(val label: String) { SYSTEM("System default"), LIGHT("Light"), DARK("Dark") }

data class AppSettings(
    val defaultFilter: FilterType = FilterType.ENHANCED,
    val pageSize: PageSize = PageSize.FIT,
    val quality: PdfQuality = PdfQuality.FULL,
    /** Outline the page live in the camera (needed for auto-capture). Off: plain camera, crop found after the shot. */
    val liveDetection: Boolean = true,
    val autoCapture: Boolean = true,
    val autoStraighten: Boolean = true,
    val batchMode: Boolean = false,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    /** The welcome tour has been seen (or skipped). */
    val onboarded: Boolean = false,
    /** The one-time "hold steady" camera tip has been dismissed. */
    val seenCameraTip: Boolean = false,
)

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(read())
    val state: StateFlow<AppSettings> = _state.asStateFlow()

    private fun read() = AppSettings(
        defaultFilter = FilterType.parse(prefs.getString("filter", null)),
        pageSize = enumOr(prefs.getString("pageSize", null), PageSize.FIT),
        quality = enumOr(prefs.getString("quality", null), PdfQuality.FULL),
        liveDetection = prefs.getBoolean("liveDetection", true),
        autoCapture = prefs.getBoolean("autoCapture", true),
        autoStraighten = prefs.getBoolean("autoStraighten", true),
        batchMode = prefs.getBoolean("batch", false),
        theme = enumOr(prefs.getString("theme", null), ThemeMode.SYSTEM),
        onboarded = prefs.getBoolean("onboarded", false),
        seenCameraTip = prefs.getBoolean("seenCameraTip", false),
    )

    fun update(transform: (AppSettings) -> AppSettings) {
        val s = transform(_state.value)
        prefs.edit {
            putString("filter", s.defaultFilter.name); putString("pageSize", s.pageSize.name)
            putString("quality", s.quality.name); putBoolean("autoCapture", s.autoCapture)
            putBoolean("liveDetection", s.liveDetection)
            putBoolean("autoStraighten", s.autoStraighten)
            putBoolean("batch", s.batchMode); putString("theme", s.theme.name)
            putBoolean("onboarded", s.onboarded); putBoolean("seenCameraTip", s.seenCameraTip)
        }
        _state.value = s
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String?, fallback: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: fallback
}
