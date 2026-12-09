package com.james.plainpage.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.james.plainpage.ui.theme.LocalExtraColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

private class AppSnack(
    override val message: String,
    override val actionLabel: String?,
    override val duration: SnackbarDuration,
    val error: Boolean,
) : SnackbarVisuals {
    override val withDismissAction: Boolean = false
}

/**
 * One message bar for the whole app (replaces Toasts). Any screen, or work running in the app
 * scope, can post to it; it survives navigation so "Saved" still shows after a sheet closes.
 */
class Messages {
    val host = SnackbarHostState()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** Space kept free at the bottom for the current screen's bottom bar. */
    var bottomInset by mutableStateOf(0.dp)

    fun show(message: String, error: Boolean = false, long: Boolean = false) {
        scope.launch {
            host.currentSnackbarData?.dismiss()
            host.showSnackbar(AppSnack(message, null, if (long || error) SnackbarDuration.Long else SnackbarDuration.Short, error))
        }
    }

    /** Shows [message] with one action; [onAction] runs if the user taps it. */
    fun action(message: String, action: String, long: Boolean = true, onAction: suspend () -> Unit) {
        scope.launch {
            host.currentSnackbarData?.dismiss()
            val r = host.showSnackbar(AppSnack(message, action, if (long) SnackbarDuration.Long else SnackbarDuration.Short, false))
            if (r == SnackbarResult.ActionPerformed) onAction()
        }
    }

    /** Suspending variant, for callers that wait for the answer (Undo). */
    suspend fun ask(message: String, action: String): Boolean {
        host.currentSnackbarData?.dismiss()
        return host.showSnackbar(AppSnack(message, action, SnackbarDuration.Long, false)) == SnackbarResult.ActionPerformed
    }
}

val LocalMessages = staticCompositionLocalOf<Messages> { error("No Messages") }

/** Keeps the message bar above this screen's bottom bar while the screen is shown. */
@Composable
fun ReserveMessageSpace(height: Dp) {
    val m = LocalMessages.current
    DisposableEffect(height) {
        m.bottomInset = height
        onDispose { if (m.bottomInset == height) m.bottomInset = 0.dp }
    }
}

@Composable
fun MessageHost(messages: Messages, modifier: Modifier = Modifier) {
    val inset by animateDpAsState(messages.bottomInset, label = "snackInset")
    Box(
        modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
            .padding(bottom = inset),
        contentAlignment = Alignment.BottomCenter,
    ) {
        SnackbarHost(messages.host, Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) { data ->
            val err = (data.visuals as? AppSnack)?.error == true
            val extra = LocalExtraColors.current
            Snackbar(
                shape = MaterialTheme.shapes.medium,
                containerColor = if (err) extra.dangerSoft else MaterialTheme.colorScheme.inverseSurface,
                contentColor = if (err) extra.danger else MaterialTheme.colorScheme.inverseOnSurface,
                action = data.visuals.actionLabel?.let { label ->
                    {
                        TextButton(onClick = { data.performAction() }) {
                            Text(label, color = if (err) extra.danger else MaterialTheme.colorScheme.inversePrimary, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                },
            ) { Text(data.visuals.message, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}
