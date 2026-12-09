package com.james.plainpage.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.james.plainpage.R
import com.james.plainpage.ui.components.AppIcons
import com.james.plainpage.ui.components.BrandMark
import com.james.plainpage.ui.components.Motion
import com.james.plainpage.ui.components.PrimaryButton
import com.james.plainpage.ui.components.PrivacyIllustration
import com.james.plainpage.ui.components.SearchIllustration
import com.james.plainpage.ui.components.SnapIllustration
import com.james.plainpage.ui.components.rememberHaptics
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

private data class Slide(val title: Int, val body: Int, val art: @Composable (Modifier) -> Unit)

private val slides = listOf(
    Slide(R.string.welcome_1_title, R.string.welcome_1_body) { SnapIllustration(it) },
    Slide(R.string.welcome_2_title, R.string.welcome_2_body) { PrivacyIllustration(it) },
    Slide(R.string.welcome_3_title, R.string.welcome_3_body) { SearchIllustration(it) },
)

/**
 * The first-run tour: three short slides with large type, then "Start scanning". [onFinish]
 * gets true when the user wants to go straight to the camera.
 */
@Composable
fun WelcomeScreen(onFinish: (startScanning: Boolean) -> Unit) {
    val pager = rememberPagerState { slides.size }
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val last = pager.currentPage == slides.lastIndex
    BackHandler(enabled = pager.currentPage > 0) { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            BrandMark(Modifier.size(32.dp))
            Spacer(Modifier.width(10.dp))
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            if (!last) TextButton(onClick = { onFinish(false) }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.welcome_skip), style = MaterialTheme.typography.labelLarge)
            }
        }

        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth()) { i ->
            val s = slides[i]
            // Gentle parallax: the picture drifts and fades as the page is swiped.
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
            ) {
                s.art(
                    Modifier.size(240.dp).graphicsLayer {
                        val offset = pager.currentPage - i + pager.currentPageOffsetFraction
                        translationX = offset * size.width * 0.35f
                        alpha = 1f - offset.absoluteValue.coerceIn(0f, 1f) * 0.6f
                    }
                )
                Spacer(Modifier.height(32.dp))
                Text(
                    stringResource(s.title), style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 420.dp).semantics { heading() }
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(s.body), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.widthIn(max = 420.dp)
                )
            }
        }

        val pageLabel = stringResource(R.string.welcome_page_of, pager.currentPage + 1, slides.size)
        Row(
            Modifier.fillMaxWidth().padding(vertical = 16.dp).semantics { contentDescription = pageLabel },
            horizontalArrangement = Arrangement.Center
        ) {
            repeat(slides.size) { i ->
                val sel = i == pager.currentPage
                val w by animateDpAsState(if (sel) 28.dp else 8.dp, Motion.bouncy(), label = "dot")
                val col by animateColorAsState(if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, label = "dotColor")
                Box(Modifier.padding(horizontal = 4.dp).height(8.dp).width(w).clip(CircleShape).background(col))
            }
        }

        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            AnimatedContent(last, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "cta") { isLast ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (isLast) {
                        PrimaryButton(
                            stringResource(R.string.welcome_start), { haptics.confirm(); onFinish(true) },
                            Modifier.fillMaxWidth().heightIn(min = 56.dp), icon = AppIcons.Camera
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            stringResource(R.string.welcome_camera_note), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center
                        )
                    } else PrimaryButton(
                        stringResource(R.string.welcome_next), { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
                        Modifier.fillMaxWidth().heightIn(min = 56.dp), icon = AppIcons.Later
                    )
                }
            }
        }
    }
}
