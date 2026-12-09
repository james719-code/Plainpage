package com.james.plainpage.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.james.plainpage.ui.LocalContainer

/**
 * Holds background text recognition back while this screen is visible, so the screen keeps the
 * CPU (see DocumentRepository.holdOcr). Released when the screen goes away or the app leaves the
 * foreground, so queued pages are still read.
 */
@Composable
fun HoldOcrWhileVisible() {
    val repository = LocalContainer.current.repository
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, repository) {
        var release: (() -> Unit)? = null
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> if (release == null) release = repository.holdOcr()
                Lifecycle.Event.ON_STOP -> { release?.invoke(); release = null }
                else -> Unit
            }
        }
        // Delivers ON_START straight away when the screen is already started.
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            release?.invoke()
        }
    }
}
