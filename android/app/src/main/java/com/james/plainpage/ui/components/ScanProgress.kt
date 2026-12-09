package com.james.plainpage.ui.components

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.james.plainpage.R
import com.james.plainpage.ui.theme.Palette

/** The stages of one scan, shown so the user knows what the app is doing and what comes next. */
enum class ScanStep(@StringRes val label: Int) {
    CAPTURE(R.string.step_capture), EDGES(R.string.step_edges), ADJUST(R.string.step_adjust), PROCESS(R.string.step_process)
}

/**
 * Full-screen busy step during a scan (after the shutter, after "Keep scan"). It covers and
 * blocks everything underneath, so a second photo cannot be taken by accident, and shows the
 * photo being worked on behind the spinner with a slow "breathing" glow.
 */
@Composable
fun ScanProgress(
    step: ScanStep,
    title: String,
    detail: String,
    modifier: Modifier = Modifier,
    preview: ImageBitmap? = null,
    showSteps: Boolean = true,
) {
    val pulse = rememberInfiniteTransition(label = "pulse")
    val glow by pulse.animateFloat(0.22f, 0.38f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "glow")
    Box(
        modifier.fillMaxSize().background(Palette.Scanner)
            // Swallow every tap: nothing underneath may react while the scan is being handled.
            .clickable(remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        if (preview != null) Image(
            preview, contentDescription = null, contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().padding(32.dp).alpha(glow),
        )
        Column(
            Modifier.padding(horizontal = 32.dp).widthIn(max = 360.dp).semantics { liveRegion = LiveRegionMode.Polite },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(64.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Palette.ScanAccent, trackColor = Color.White.copy(alpha = 0.12f), strokeWidth = 3.dp, modifier = Modifier.size(44.dp))
            }
            Spacer(Modifier.height(20.dp))
            AnimatedContent(title to detail, transitionSpec = { fadeIn(tween(Motion.SHORT)) togetherWith fadeOut(tween(Motion.SHORT)) }, label = "progressText") { (t, d) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(t, color = Color.White, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(6.dp))
                    Text(d, color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                }
            }
        }
        if (showSteps) ScanSteps(
            step,
            Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 28.dp),
        )
    }
}

/** Take photo · Find page · Adjust · Clean up, with finished steps ticked and the current one lit. */
@Composable
fun ScanSteps(current: ScanStep, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.Top) {
        ScanStep.entries.forEachIndexed { i, s ->
            if (i > 0) Box(
                Modifier.padding(top = 11.dp).width(14.dp).height(2.dp).clip(CircleShape)
                    .background(Color.White.copy(alpha = if (s <= current) 0.7f else 0.2f))
            )
            val done = s < current
            val now = s == current
            val fill by animateColorAsState(if (done || now) Palette.ScanAccent else Color.Transparent, label = "stepFill")
            Column(Modifier.width(72.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(24.dp)
                        .graphicsLayer { val sc = if (now) 1.1f else 1f; scaleX = sc; scaleY = sc }
                        .background(fill, CircleShape)
                        .border(1.5.dp, if (done || now) Palette.ScanAccent else Color.White.copy(alpha = 0.35f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (done) Icon(AppIcons.Check, contentDescription = null, tint = Palette.Scanner, modifier = Modifier.size(14.dp))
                    else Text("${i + 1}", color = if (now) Palette.Scanner else Color.White.copy(alpha = 0.55f), style = MaterialTheme.typography.labelSmall)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    stringResource(s.label), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 2,
                    color = Color.White.copy(alpha = if (now) 1f else if (done) 0.75f else 0.45f),
                )
            }
        }
    }
}
