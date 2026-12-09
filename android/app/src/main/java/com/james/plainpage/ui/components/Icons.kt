package com.james.plainpage.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Thin-line icon set (24dp grid, 1.6 stroke) in an office/outline style. Drawn here so the app does
 * not ship the multi-megabyte extended icon library. Icons are tinted by the Icon composable.
 */
object AppIcons {
    private fun line(name: String, vararg paths: String, width: Float = 1.6f): ImageVector {
        val b = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        for (p in paths) b.addPath(
            pathData = addPathNodes(p),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
        return b.build()
    }

    val Camera = line("camera", "M4 8h3l1.5-2h7L17 8h3a1 1 0 0 1 1 1v9a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V9a1 1 0 0 1 1-1z", "M12 10.5a3.5 3.5 0 1 0 0 7a3.5 3.5 0 1 0 0-7z")
    val Gallery = line("gallery", "M4 5h16a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1z", "M3.5 16l5-5l4 4l3-3l5 5", "M15.5 8.2a1.3 1.3 0 1 0 0.01 0z")
    val Crop = line("crop", "M7 3v14h14", "M3 7h14v14")
    val Rotate = line("rotate", "M19.5 12a7.5 7.5 0 1 1-2.2-5.3", "M19.5 4.5v4h-4")
    val Delete = line("delete", "M4 7h16", "M9.5 7V4.5h5V7", "M6 7l1 12.5a1 1 0 0 0 1 .9h8a1 1 0 0 0 1-.9L18 7", "M10 11v5.5", "M14 11v5.5")
    val Share = line("share", "M12 15V3.5", "M7.5 8L12 3.5L16.5 8", "M5 12.5v6.5a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1v-6.5")
    val Save = line("save", "M12 3.5V15", "M7.5 10.5L12 15l4.5-4.5", "M5 20h14")
    val Document = line("document", "M6.5 3h7.5l5 5v12a1 1 0 0 1-1 1h-11.5a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1z", "M14 3v5h5", "M8.5 13h7", "M8.5 16.5h4.5")
    val Text = line("text", "M5 7V5h14v2", "M12 5v14", "M9 19h6")
    val Back = line("back", "M20 12H4.5", "M10 6l-6 6l6 6")
    val Close = line("close", "M6 6l12 12", "M18 6L6 18")
    val Check = line("check", "M5 12.5l4.5 4.5L19 7.5")
    val Add = line("add", "M12 5v14", "M5 12h14")
    val Search = line("search", "M10.5 4a6.5 6.5 0 1 0 0 13a6.5 6.5 0 1 0 0-13z", "M15.5 15.5L20 20")
    val Settings = line("settings", "M4 6.5h9", "M17 6.5h3", "M15 4.5v4", "M4 12h3", "M11 12h9", "M9 10v4", "M4 17.5h11", "M19 17.5h1", "M17 15.5v4")
    val More = line("more", "M12 5.5h.01", "M12 12h.01", "M12 18.5h.01", width = 2.8f)
    val Flash = line("flash", "M13 3L5.5 13h5.5l-1 8l7.5-10H12l1-8z")
    val FlashOff = line("flash_off", "M13 3l-2.4 3.2", "M8.5 9.1L5.5 13h5.5l-1 8l3.4-4.5", "M15.6 13.4l1.9-2.4H12", "M3.5 3.5l17 17")
    val Auto = line("auto", "M4 8V5a1 1 0 0 1 1-1h3", "M16 4h3a1 1 0 0 1 1 1v3", "M20 16v3a1 1 0 0 1-1 1h-3", "M8 20H5a1 1 0 0 1-1-1v-3", "M12 9a3 3 0 1 0 0 6a3 3 0 1 0 0-6z")
    val Pages = line("pages", "M8.5 3.5h10a1 1 0 0 1 1 1v12.5", "M5.5 6.5h10a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1h-10a1 1 0 0 1-1-1v-12a1 1 0 0 1 1-1z")
    val Copy = line("copy", "M9 9h10a1 1 0 0 1 1 1v9a1 1 0 0 1-1 1H9a1 1 0 0 1-1-1v-9a1 1 0 0 1 1-1z", "M16 9V5a1 1 0 0 0-1-1H5a1 1 0 0 0-1 1v9a1 1 0 0 0 1 1h3")
    val Edit = line("edit", "M4 20h4L19 9l-4-4L4 16v4z", "M13.5 6.5l4 4")
    val Earlier = line("earlier", "M14.5 6l-6 6l6 6")
    val Later = line("later", "M9.5 6l6 6l-6 6")
    val Info = line("info", "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18z", "M12 11v5.5", "M12 7.7h.01")
    val Shield = line("shield", "M12 3l7 3v5c0 4.5-3 8-7 10c-4-2-7-5.5-7-10V6l7-3z", "M9 12l2 2l4-4")
    val Wand = line("wand", "M5 19l9-9", "M12.5 8.5l3 3", "M16 3.5v3", "M14.5 5h3", "M19.5 9v2.5", "M18.2 10.2h2.6")
    val Sort = line("sort", "M7 4.5v15", "M4 16.5l3 3l3-3", "M13.5 6h6.5", "M13.5 12h4.5", "M13.5 18h2.5")
    val FullPage = line("full_page", "M4 9V4h5", "M15 4h5v5", "M20 15v5h-5", "M9 20H4v-5")
    val Batch = line("batch", "M8.5 3.5h10a1 1 0 0 1 1 1v12.5", "M5.5 6.5h10a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1h-10a1 1 0 0 1-1-1v-12a1 1 0 0 1 1-1z", "M10.5 11v6", "M7.5 14h6")
    val Lock = line("lock", "M6 10.5h12a1 1 0 0 1 1 1v8a1 1 0 0 1-1 1H6a1 1 0 0 1-1-1v-8a1 1 0 0 1 1-1z", "M8 10.5V7.5a4 4 0 0 1 8 0v3")
    val Select = line("select", "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18z", "M8 12.2l2.8 2.8L16 9.6")
    val Language = line("language", "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18z", "M3.5 12h17", "M12 3c2.6 2.6 3.8 5.6 3.8 9s-1.2 6.4-3.8 9", "M12 3C9.4 5.6 8.2 8.6 8.2 12s1.2 6.4 3.8 9")
    val Help = line("help", "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18z", "M9.6 9.4a2.5 2.5 0 0 1 4.8.9c0 1.7-2.4 2.1-2.4 3.7", "M12 17h.01")
    val Heart = line("heart", "M12 19.5s-7.5-4.4-7.5-10a4 4 0 0 1 7.5-2a4 4 0 0 1 7.5 2c0 5.6-7.5 10-7.5 10z")
    val Sparkle = line("sparkle", "M12 3.5l1.9 5.1l5.1 1.9l-5.1 1.9L12 17.5l-1.9-5.1L5 10.5l5.1-1.9z", "M18.5 16v4", "M16.5 18h4")
    val ChevronDown = line("chevron_down", "M6 9.5l6 6l6-6")
    val Reset = line("reset", "M4.5 12a7.5 7.5 0 1 0 2.2-5.3", "M4.5 4.5v4h4")
    val Chip = line("chip", "M7 7h10v10H7z", "M10 10h4v4h-4z", "M9.5 3.5V7", "M14.5 3.5V7", "M9.5 17v3.5", "M14.5 17v3.5", "M3.5 9.5H7", "M3.5 14.5H7", "M17 9.5h3.5", "M17 14.5h3.5")
    val Code = line("code", "M8.5 7.5L4 12l4.5 4.5", "M15.5 7.5L20 12l-4.5 4.5", "M13.5 5l-3 14")
    val Book = line("book", "M5 4.5h5.5a2 2 0 0 1 2 2V20a1.5 1.5 0 0 0-1.5-1.5H5z", "M19 4.5h-5.5a2 2 0 0 0-1.5.7", "M19 4.5v14h-6", "M12.5 20a1.5 1.5 0 0 1 1.5-1.5")
    val External = line("external", "M13.5 4.5H19.5v6", "M19.5 4.5L11 13", "M17 13.5v5a1 1 0 0 1-1 1H6a1 1 0 0 1-1-1V8a1 1 0 0 1 1-1h5")
    val Layers = line("layers", "M12 4l8.5 4.5L12 13L3.5 8.5z", "M3.5 12.5L12 17l8.5-4.5", "M3.5 16.5L12 21l8.5-4.5")
    val Hand = line("hand", "M8 12V6.5a1.5 1.5 0 0 1 3 0V11", "M11 10.5V5a1.5 1.5 0 0 1 3 0v5.5", "M14 10.5V6.5a1.5 1.5 0 0 1 3 0V14a6 6 0 0 1-6 6h-.5a5.5 5.5 0 0 1-4.6-2.5L4.5 14.6a1.5 1.5 0 0 1 2.4-1.8L8 14.2")
}
