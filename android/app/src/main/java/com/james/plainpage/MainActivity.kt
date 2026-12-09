package com.james.plainpage

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.core.view.OneShotPreDrawListener
import com.james.plainpage.data.ThemeMode
import com.james.plainpage.ui.LocalContainer
import com.james.plainpage.ui.LocalNavigator
import com.james.plainpage.ui.Screen
import com.james.plainpage.ui.camera.CameraScreen
import com.james.plainpage.ui.components.LocalMessages
import com.james.plainpage.ui.components.MessageHost
import com.james.plainpage.ui.components.Motion
import com.james.plainpage.ui.crop.CropScreen
import com.james.plainpage.ui.document.DocumentScreen
import com.james.plainpage.ui.library.LibraryScreen
import com.james.plainpage.ui.onboarding.WelcomeScreen
import com.james.plainpage.ui.page.PageScreen
import com.james.plainpage.ui.rememberNavigator
import com.james.plainpage.ui.settings.AboutScreen
import com.james.plainpage.ui.settings.SettingsScreen
import com.james.plainpage.ui.theme.PlainpageTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as PlainpageApp).container
        // Edge to edge before the first frame, so it is laid out once with the right insets and
        // bar colours; the effect below only follows later theme changes.
        val systemDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        var barsDark = when (container.settings.state.value.theme) {
            ThemeMode.SYSTEM -> systemDark
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
        }
        applyBars(barsDark)
        // Models and camera load just after the first frame is on screen, never before it.
        OneShotPreDrawListener.add(window.decorView) { window.decorView.postDelayed({ container.warmUp() }, WARM_UP_AFTER_FIRST_FRAME_MS) }
        setContent {
            val settings by container.settings.state.collectAsState()
            val dark = when (settings.theme) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            LaunchedEffect(dark) { if (dark != barsDark) { barsDark = dark; applyBars(dark) } }
            val nav = rememberNavigator()
            val saveable = rememberSaveableStateHolder()
            PlainpageTheme(darkTheme = dark) {
                CompositionLocalProvider(
                    LocalContainer provides container,
                    LocalNavigator provides nav,
                    LocalMessages provides container.messages,
                ) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                        // First run: the welcome tour comes before everything else.
                        AnimatedContent(settings.onboarded, transitionSpec = { fadeIn(tween(Motion.MEDIUM)) togetherWith fadeOut(tween(Motion.SHORT)) }, label = "firstRun") { onboarded ->
                            if (!onboarded) WelcomeScreen(onFinish = { scan ->
                                container.settings.update { it.copy(onboarded = true) }
                                if (scan) nav.push(Screen.Camera(null))
                            })
                            else {
                                BackHandler(enabled = nav.canPop) { nav.pop() }
                                AnimatedContent(
                                    targetState = nav.current,
                                    transitionSpec = { transitionFor(initialState, targetState, nav.lastDirection) },
                                    label = "screen"
                                ) { screen ->
                                    // Keeps each screen's remembered state while it sits in the back stack.
                                    saveable.SaveableStateProvider(screen.toString()) {
                                        when (screen) {
                                            Screen.Library -> LibraryScreen()
                                            Screen.Welcome -> WelcomeScreen(onFinish = { scan ->
                                                nav.popIfTop(Screen.Welcome)
                                                if (scan) nav.push(Screen.Camera(null))
                                            })
                                            is Screen.Camera -> CameraScreen(screen.docId)
                                            is Screen.Crop -> CropScreen(screen.docId, screen.pageId, screen.fromCapture)
                                            is Screen.Doc -> DocumentScreen(screen.docId)
                                            is Screen.Page -> PageScreen(screen.docId, screen.pageId)
                                            Screen.Settings -> SettingsScreen()
                                            Screen.About -> AboutScreen()
                                        }
                                    }
                                }
                            }
                        }
                        MessageHost(container.messages)
                    }
                }
            }
        }
    }
}

/** A moment for the first frame to reach the screen before the background loading starts. */
private const val WARM_UP_AFTER_FIRST_FRAME_MS = 200L

private fun ComponentActivity.applyBars(dark: Boolean) {
    val style = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
    else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
    enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
}

/**
 * Screen transitions: forward slides in from the right, back slides away to the right, the
 * camera rises from the bottom, and the scan flow (camera ↔ crop) cross-fades on its dark canvas.
 */
private fun transitionFor(from: Screen, to: Screen, direction: Int): ContentTransform {
    val scanFlow = { s: Screen -> s is Screen.Camera || s is Screen.Crop }
    val slide = Motion.slide
    return when {
        scanFlow(from) && scanFlow(to) || direction == 0 ->
            fadeIn(tween(Motion.SHORT)) togetherWith fadeOut(tween(Motion.SHORT))
        to is Screen.Camera && direction > 0 ->
            (slideInVertically(slide) { it / 3 } + fadeIn(tween(Motion.MEDIUM))) togetherWith fadeOut(tween(Motion.SHORT))
        from is Screen.Camera && direction < 0 ->
            fadeIn(tween(Motion.MEDIUM)) togetherWith (slideOutVertically(slide) { it / 3 } + fadeOut(tween(Motion.SHORT)))
        direction > 0 ->
            (slideInHorizontally(slide) { it / 4 } + fadeIn(tween(Motion.MEDIUM))) togetherWith
                (slideOutHorizontally(slide) { -it / 10 } + fadeOut(tween(Motion.SHORT)))
        else ->
            (slideInHorizontally(slide) { -it / 10 } + fadeIn(tween(Motion.MEDIUM))) togetherWith
                (slideOutHorizontally(slide) { it / 4 } + fadeOut(tween(Motion.SHORT)) + scaleOut(targetScale = 0.98f))
    }.apply { targetContentZIndex = if (direction >= 0) 1f else -1f }
}
