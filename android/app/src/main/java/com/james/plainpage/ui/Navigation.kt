package com.james.plainpage.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.staticCompositionLocalOf
import com.james.plainpage.AppContainer

/** Every screen in the app. A tiny back stack replaces a navigation library to keep the APK lean. */
sealed interface Screen {
    data object Library : Screen
    /** First-run tour. */
    data object Welcome : Screen
    /** [docId] is set when adding pages to an existing document. */
    data class Camera(val docId: String?) : Screen
    data class Crop(val docId: String, val pageId: String, val fromCapture: Boolean) : Screen
    data class Doc(val docId: String) : Screen
    data class Page(val docId: String, val pageId: String) : Screen
    data object Settings : Screen
    data object About : Screen
}

private fun Screen.encode(): String = when (this) {
    Screen.Library -> "library"
    Screen.Welcome -> "welcome"
    is Screen.Camera -> "camera|${docId.orEmpty()}"
    is Screen.Crop -> "crop|$docId|$pageId|$fromCapture"
    is Screen.Doc -> "doc|$docId"
    is Screen.Page -> "page|$docId|$pageId"
    Screen.Settings -> "settings"
    Screen.About -> "about"
}

private fun decode(s: String): Screen {
    val p = s.split("|")
    return when (p[0]) {
        "camera" -> Screen.Camera(p.getOrNull(1)?.ifEmpty { null })
        "crop" -> Screen.Crop(p[1], p[2], p[3].toBoolean())
        "doc" -> Screen.Doc(p[1])
        "page" -> Screen.Page(p[1], p[2])
        "settings" -> Screen.Settings
        "about" -> Screen.About
        "welcome" -> Screen.Welcome
        else -> Screen.Library
    }
}

class Navigator(val stack: SnapshotStateList<Screen>) {
    val current: Screen get() = stack.last()
    val canPop: Boolean get() = stack.size > 1

    fun push(s: Screen) { val n = stack.size; stack.add(s); noteDirection(n) }
    fun pop() { if (stack.size > 1) { val n = stack.size; stack.removeAt(stack.lastIndex); noteDirection(n) } }
    fun replace(s: Screen) { stack[stack.lastIndex] = s; lastDirection = 0 }

    /** Pops only if [s] is still on top: a screen fading out must not pop the one below it. */
    fun popIfTop(s: Screen) { if (current == s) pop() }

    /** Leaves the camera/crop flow and lands on the document, reusing it if it is already below. */
    fun finishScan(docId: String) {
        while (stack.size > 1 && (current is Screen.Camera || current is Screen.Crop)) pop()
        if (current != Screen.Doc(docId)) push(Screen.Doc(docId))
    }

    /** Pops back to the camera (after "Retake"), or pushes a new one. */
    fun backToCamera(docId: String) {
        while (stack.size > 1 && current is Screen.Crop) pop()
        if (current !is Screen.Camera) push(Screen.Camera(docId))
    }

    fun popToLibrary() { while (stack.size > 1) pop() }

    /** Direction of the last change, for the screen transition: +1 forward, -1 back, 0 replace. */
    var lastDirection = 0
        private set

    internal fun noteDirection(oldSize: Int) { lastDirection = (stack.size - oldSize).coerceIn(-1, 1) }
}

@Composable
fun rememberNavigator(): Navigator {
    val stack = rememberSaveable(
        saver = listSaver<SnapshotStateList<Screen>, String>(
            save = { list -> list.map { it.encode() } },
            restore = { saved -> mutableStateListOf<Screen>().apply { addAll(saved.map(::decode)) } }
        )
    ) { mutableStateListOf<Screen>(Screen.Library) }
    return androidx.compose.runtime.remember(stack) { Navigator(stack) }
}

val LocalContainer = staticCompositionLocalOf<AppContainer> { error("No AppContainer") }
val LocalNavigator = staticCompositionLocalOf<Navigator> { error("No Navigator") }
