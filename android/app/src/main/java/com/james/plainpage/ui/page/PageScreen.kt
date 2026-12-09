package com.james.plainpage.ui.page

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.scale
import com.james.plainpage.R
import com.james.plainpage.data.Document
import com.james.plainpage.data.OcrState
import com.james.plainpage.data.Page
import com.james.plainpage.scan.ImageIO
import com.james.plainpage.scan.ScanPipeline
import com.james.plainpage.scan.core.FilterType
import com.james.plainpage.ui.LocalContainer
import com.james.plainpage.ui.LocalNavigator
import com.james.plainpage.ui.Screen
import com.james.plainpage.ui.components.AppIcons
import com.james.plainpage.ui.components.AppSheet
import com.james.plainpage.ui.components.CommandBar
import com.james.plainpage.ui.components.IconCommand
import com.james.plainpage.ui.components.LocalMessages
import com.james.plainpage.ui.components.Motion
import com.james.plainpage.ui.components.PrimaryButton
import com.james.plainpage.ui.components.ReserveMessageSpace
import com.james.plainpage.ui.components.RibbonButton
import com.james.plainpage.ui.components.labelRes
import com.james.plainpage.ui.components.rememberHaptics
import com.james.plainpage.ui.components.rememberPageBitmap
import com.james.plainpage.ui.document.copyText
import com.james.plainpage.ui.rememberGallerySaver
import com.james.plainpage.ui.theme.LocalExtraColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun PageScreen(docId: String, pageId: String) {
    val c = LocalContainer.current
    val nav = LocalNavigator.current
    val haptics = rememberHaptics()
    val docs by c.repository.docs.collectAsState()
    val rendering by c.repository.rendering.collectAsState()
    val doc = docs.firstOrNull { it.id == docId }
    // The page shown can change by swiping; remember it across Crop and back.
    var currentId by rememberSaveable { mutableStateOf(pageId) }
    val index = doc?.pages?.indexOfFirst { it.id == currentId } ?: -1
    var showText by remember { mutableStateOf(false) }
    var zoomed by remember { mutableStateOf(false) }
    val saveToGallery = rememberGallerySaver()

    LaunchedEffect(index) { if (index < 0) nav.popIfTop(Screen.Page(docId, pageId)) }
    if (doc == null || index < 0) return
    val page = doc.pages[index]
    ReserveMessageSpace(196.dp)

    val pager = rememberPagerState(initialPage = index) { doc.pages.size }
    val scope = rememberCoroutineScope()
    // Swiping picks the current page; a reorder elsewhere keeps the pager on the same page.
    LaunchedEffect(pager, doc.pages) {
        snapshotFlow { pager.settledPage }.collect { p -> doc.pages.getOrNull(p)?.let { if (it.id != currentId) { currentId = it.id; haptics.tick() } } }
    }
    LaunchedEffect(index) { if (pager.currentPage != index && !pager.isScrollInProgress) pager.scrollToPage(index) }

    fun edit(block: suspend () -> Unit) { c.scope.launch { block() } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            CommandBar(
                title = stringResource(R.string.page_of, index + 1, doc.pages.size),
                subtitle = doc.title,
                onBack = { nav.pop() },
            ) {
                IconCommand(AppIcons.Earlier, stringResource(R.string.page_previous), { scope.launch { pager.animateScrollToPage(index - 1) } }, enabled = index > 0)
                IconCommand(AppIcons.Later, stringResource(R.string.page_next), { scope.launch { pager.animateScrollToPage(index + 1) } }, enabled = index < doc.pages.lastIndex)
                var menu by remember { mutableStateOf(false) }
                Box {
                    IconCommand(AppIcons.More, stringResource(R.string.action_more), { menu = true })
                    DropdownMenu(menu, { menu = false }, shape = MaterialTheme.shapes.medium) {
                        PageMenuItem(AppIcons.Earlier, stringResource(R.string.page_move_earlier), index > 0) {
                            menu = false; edit { c.repository.movePage(docId, page.id, -1) }
                        }
                        PageMenuItem(AppIcons.Later, stringResource(R.string.page_move_later), index < doc.pages.lastIndex) {
                            menu = false; edit { c.repository.movePage(docId, page.id, 1) }
                        }
                    }
                }
            }
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 8.dp) {
                Column(Modifier.navigationBarsPadding()) {
                    FilterStrip(doc, page) { f ->
                        if (page.filter != f) { haptics.tick(); edit { c.repository.updatePage(docId, page.id, filter = f) } }
                    }
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
                        RibbonButton(AppIcons.Crop, stringResource(R.string.page_crop), { nav.push(Screen.Crop(docId, page.id, fromCapture = false)) }, Modifier.weight(1f))
                        RibbonButton(AppIcons.Rotate, stringResource(R.string.page_rotate), {
                            haptics.tick(); edit { c.repository.updatePage(docId, page.id, rotation = (page.rotation + 90) % 360) }
                        }, Modifier.weight(1f))
                        RibbonButton(AppIcons.Text, stringResource(R.string.page_text), { showText = true }, Modifier.weight(1f))
                        RibbonButton(AppIcons.Save, stringResource(R.string.page_save), { saveToGallery(doc, listOf(page)) }, Modifier.weight(1f))
                        RibbonButton(AppIcons.Delete, stringResource(R.string.action_delete), {
                            edit { c.repository.deletePage(docId, page.id) }
                            nav.pop()
                        }, Modifier.weight(1f), danger = true)
                    }
                }
            }
        },
    ) { pad ->
        HorizontalPager(
            pager, Modifier.padding(pad).fillMaxSize(),
            userScrollEnabled = !zoomed, beyondViewportPageCount = 1, key = { doc.pages.getOrNull(it)?.id ?: it }
        ) { i ->
            val p = doc.pages.getOrNull(i) ?: return@HorizontalPager
            val busy = p.id in rendering
            ZoomablePage(
                p, docId, busy, i + 1,
                onZoomChange = { if (i == pager.currentPage) zoomed = it },
                resetKey = pager.currentPage,
            )
        }
    }

    if (showText) TextSheet(page) { showText = false }
}

@Composable
private fun PageMenuItem(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, enabled: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(text, style = MaterialTheme.typography.bodyLarge) },
        leadingIcon = { Icon(icon, null, Modifier.size(20.dp)) },
        enabled = enabled, onClick = onClick, modifier = Modifier.heightIn(min = 48.dp)
    )
}

/** One page on paper. Pinch or double-tap to zoom; pan while zoomed; swipe pages when not. */
@Composable
private fun ZoomablePage(page: Page, docId: String, busy: Boolean, number: Int, onZoomChange: (Boolean) -> Unit, resetKey: Int) {
    val c = LocalContainer.current
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val scope = rememberCoroutineScope()
    val anim = remember { Animatable(1f) }
    LaunchedEffect(resetKey) { scale = 1f; offset = Offset.Zero; onZoomChange(false) }

    Box(
        Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 20.dp)
            .pointerInput(page.id) {
                detectTapGestures(onDoubleTap = { tap ->
                    scope.launch {
                        val target = if (scale > 1.1f) 1f else 2.5f
                        val start = scale
                        val startOffset = offset
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val goal = if (target == 1f) Offset.Zero else (center - tap) * (target - 1f)
                        anim.snapTo(0f)
                        anim.animateTo(1f, Motion.gentle()) {
                            scale = start + (target - start) * value
                            offset = startOffset + (goal - startOffset) * value
                        }
                        onZoomChange(scale > 1.01f)
                    }
                })
            }
            .pointerInput(page.id) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val zoom = event.calculateZoom()
                        val pan = event.calculatePan()
                        if (event.changes.size > 1 || scale > 1.01f) {
                            scale = (scale * zoom).coerceIn(1f, 5f)
                            val maxX = size.width * (scale - 1f) / 2f
                            val maxY = size.height * (scale - 1f) / 2f
                            offset = Offset((offset.x + pan.x).coerceIn(-maxX, maxX), (offset.y + pan.y).coerceIn(-maxY, maxY))
                            if (scale <= 1.01f) offset = Offset.Zero
                            onZoomChange(scale > 1.01f)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center
    ) {
        val bmp by rememberPageBitmap(c.repository.pageFile(docId, page.id), page.rev, ScanPipeline.MAX_PAGE_SIDE / 2, busy)
        bmp?.let {
            Image(
                it.asImageBitmap(), stringResource(R.string.page_n, number), contentScale = ContentScale.Fit,
                modifier = Modifier
                    .graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y }
                    .shadow(8.dp, RoundedCornerShape(4.dp)).clip(RoundedCornerShape(4.dp))
            )
        }
        AnimatedVisibility(busy || bmp == null, enter = fadeIn(), exit = fadeOut()) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface, shadowElevation = 4.dp) {
                Row(Modifier.padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.page_processing), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

/**
 * Filter thumbnails by page geometry. They stay valid until the page is re-cropped, turned or
 * straightened, so swiping back to a page or reopening the strip shows them at once.
 */
private object PreviewCache {
    private val map = object : LinkedHashMap<List<Any>, Map<FilterType, Bitmap>>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<List<Any>, Map<FilterType, Bitmap>>) = size > 8
    }
    @Synchronized fun get(key: List<Any>) = map[key]
    @Synchronized fun put(key: List<Any>, value: Map<FilterType, Bitmap>) { map[key] = value }
}

private const val PREVIEW_DECODE = 1600
private const val PREVIEW_ASPECT = 0.78f
private const val PREVIEW_WIDTH = 220

/** The top of [page] in the thumbnail's shape, scaled down; [page] is recycled. */
private fun previewThumb(page: Bitmap): Bitmap {
    val cw = min(page.width, (page.height * PREVIEW_ASPECT).roundToInt()).coerceAtLeast(1)
    val ch = min(page.height, (cw / PREVIEW_ASPECT).roundToInt()).coerceAtLeast(1)
    val top = Bitmap.createBitmap(page, (page.width - cw) / 2, 0, cw, ch)
    val out = top.scale(PREVIEW_WIDTH, (PREVIEW_WIDTH / PREVIEW_ASPECT).roundToInt())
    if (top !== page && top !== out) top.recycle()
    if (out !== page) page.recycle()
    return out
}

/**
 * The look choices as small live previews of this page, rendered with the same pipeline the
 * full page uses: the photo is flattened once at [PREVIEW_DECODE], each filter runs on that page,
 * and the top of the result becomes the thumbnail. The filters' windows are sized for real pages,
 * so running them on a thumbnail-sized page (the old 360 px decode) erased the text.
 */
@Composable
private fun FilterStrip(doc: Document, page: Page, onPick: (FilterType) -> Unit) {
    val c = LocalContainer.current
    val key = listOf(page.id, page.quad, page.rotation, page.skew, page.bend)
    val previews by produceState(PreviewCache.get(key) ?: emptyMap(), key) {
        if (value.size == FilterType.entries.size) return@produceState
        val original = withContext(Dispatchers.IO) { c.repository.decodeOriginal(doc.id, page.id, PREVIEW_DECODE) } ?: return@produceState
        val flat = withContext(Dispatchers.Default) { runCatching { ScanPipeline.flatten(original, page.quad, page.rotation) }.getOrNull() }
        original.recycle()
        if (flat == null) return@produceState
        val out = mutableMapOf<FilterType, Bitmap>()
        for (f in FilterType.entries) {
            val b = withContext(Dispatchers.Default) {
                runCatching { previewThumb(ScanPipeline.finish(flat, f, page.skew, page.bend)) }.getOrNull()
            } ?: continue
            out[f] = b
            value = out.toMap()
        }
        flat.recycle()
        PreviewCache.put(key, out.toMap())
    }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
    ) {
        FilterType.entries.forEach { f ->
            val sel = page.filter == f
            val border by animateColorAsState(if (sel) MaterialTheme.colorScheme.primary else Color.Transparent, label = "filterBorder")
            val w by animateDpAsState(if (sel) 3.dp else 0.dp, label = "filterBorderW")
            Column(
                Modifier.width(72.dp).clip(MaterialTheme.shapes.small)
                    .selectable(sel, role = Role.RadioButton) { onPick(f) }.padding(2.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    Modifier.fillMaxWidth().aspectRatio(0.78f).clip(RoundedCornerShape(10.dp))
                        .background(LocalExtraColors.current.paper)
                        .border(w, border, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    val b = previews[f]
                    if (b != null) Image(b.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    else CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    if (sel) Box(
                        Modifier.align(Alignment.TopEnd).padding(4.dp).size(20.dp).background(MaterialTheme.colorScheme.primary, CircleShape),
                        contentAlignment = Alignment.Center
                    ) { Icon(AppIcons.Check, null, Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onPrimary) }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(f.labelRes), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun TextSheet(page: Page, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val messages = LocalMessages.current
    AppSheet(onDismiss) {
        Column(Modifier.padding(horizontal = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.text_title), style = MaterialTheme.typography.headlineSmall)
                    Text(stringResource(R.string.text_subtitle), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (page.text.isNotEmpty()) PrimaryButton(stringResource(R.string.action_copy), { copyText(context, messages, page.text) }, icon = AppIcons.Copy)
            }
            Spacer(Modifier.height(16.dp))
            when {
                page.ocrState == OcrState.PENDING -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.text_reading), style = MaterialTheme.typography.bodyLarge)
                }
                page.ocrState == OcrState.UNAVAILABLE -> Text(stringResource(R.string.text_unavailable), style = MaterialTheme.typography.bodyLarge)
                page.text.isEmpty() -> Text(stringResource(R.string.text_none), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                else -> Surface(
                    shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 440.dp)
                ) {
                    SelectionContainer {
                        Text(
                            page.text, style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp)
                        )
                    }
                }
            }
        }
    }
}
