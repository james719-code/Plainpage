package com.james.plainpage.ui.crop

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.james.plainpage.R
import com.james.plainpage.scan.core.Pt
import com.james.plainpage.scan.core.Quad
import com.james.plainpage.ui.LocalContainer
import com.james.plainpage.ui.LocalNavigator
import com.james.plainpage.ui.Screen
import com.james.plainpage.ui.components.HoldOcrWhileVisible
import com.james.plainpage.ui.components.AppIcons
import com.james.plainpage.ui.camera.SHOT_SIDE
import com.james.plainpage.ui.components.BitmapCache
import com.james.plainpage.ui.components.DarkSystemBars
import com.james.plainpage.ui.components.Motion
import com.james.plainpage.ui.components.PrimaryButton
import com.james.plainpage.ui.components.RibbonButton
import com.james.plainpage.ui.components.ScanProgress
import com.james.plainpage.ui.components.ScanStep
import com.james.plainpage.ui.components.ScanSteps
import com.james.plainpage.ui.components.rememberHaptics
import com.james.plainpage.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.min
import kotlin.math.roundToInt

private val Handle = Palette.ScanAccent
private val Invalid = Color(0xFFFF6B5E)

@Composable
fun CropScreen(docId: String, pageId: String, fromCapture: Boolean) {
    val c = LocalContainer.current
    HoldOcrWhileVisible()
    val nav = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val docs by c.repository.docs.collectAsState()
    val page = docs.firstOrNull { it.id == docId }?.pages?.firstOrNull { it.id == pageId }
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    // The corners as they were when the screen opened, for "Reset".
    val initialQuad = remember(pageId) { page?.quad ?: Quad.full() }
    var quad by remember(pageId) { mutableStateOf(initialQuad) }
    var detecting by remember { mutableStateOf(false) }
    var processing by remember { mutableStateOf(false) }

    // Straight from a capture, the camera's own copy of the shot shows at once; the sharper copy
    // (for the magnifier and "Auto") replaces it as soon as it is loaded.
    var sharp by remember { mutableStateOf(false) }
    LaunchedEffect(pageId) {
        val orig = c.repository.origFile(docId, pageId)
        BitmapCache.get(BitmapCache.key(orig, 0, SHOT_SIDE))?.let { bitmap = it }
        BitmapCache.load(orig, 0, 1600, exif = true)?.let { bitmap = it; sharp = true }
    }
    DarkSystemBars()

    fun retakeOrCancel() {
        if (fromCapture) {
            c.scope.launch { c.repository.discardPage(docId, pageId) }
            nav.backToCamera(docId)
        } else nav.pop()
    }
    BackHandler { if (!processing) retakeOrCancel() }

    // Renders once with the final corners, behind a full-screen step, then opens the document.
    fun apply() {
        if (processing) return
        processing = true
        haptics.confirm()
        val q = quad
        c.scope.launch {
            if (fromCapture) c.repository.finishPage(docId, pageId, q) else c.repository.updatePage(docId, pageId, quad = q)
            withContext(Dispatchers.Main) { if (fromCapture) nav.finishScan(docId) else nav.popIfTop(Screen.Crop(docId, pageId, fromCapture)) }
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().background(Palette.Scanner)) {
            Column(
                Modifier.fillMaxWidth().background(Palette.ScannerBar).windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Text(stringResource(R.string.crop_title), color = Color.White, style = MaterialTheme.typography.headlineSmall)
                Text(stringResource(R.string.crop_hint), color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.bodyMedium)
                if (fromCapture) ScanSteps(ScanStep.ADJUST, Modifier.padding(top = 12.dp).align(Alignment.CenterHorizontally))
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                val b = bitmap
                if (b == null || page == null) CircularProgressIndicator(color = Palette.ScanAccent)
                else CropCanvas(b, quad, onGrab = { haptics.grab() }, onReject = { haptics.reject() }) { quad = it }
            }
            Column(Modifier.fillMaxWidth().background(Palette.ScannerBar).windowInsetsPadding(WindowInsets.navigationBars)) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    RibbonButton(AppIcons.Sparkle, stringResource(if (detecting) R.string.crop_finding else R.string.crop_auto), {
                        val b = bitmap?.takeIf { sharp } ?: return@RibbonButton
                        detecting = true
                        scope.launch {
                            val d = withContext(Dispatchers.Default) { c.detector.detect(b) }
                            detecting = false
                            quad = d?.quad ?: Quad.full()
                            haptics.tick()
                        }
                    }, enabled = !detecting, contentColor = Color.White, modifier = Modifier.weight(1f))
                    RibbonButton(AppIcons.FullPage, stringResource(R.string.crop_full), { quad = Quad.full(); haptics.tick() }, contentColor = Color.White, modifier = Modifier.weight(1f))
                    RibbonButton(AppIcons.Reset, stringResource(R.string.crop_reset), { quad = initialQuad; haptics.tick() }, enabled = quad != initialQuad, contentColor = Color.White, modifier = Modifier.weight(1f))
                }
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 14.dp, top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    androidx.compose.material3.OutlinedButton(
                        onClick = ::retakeOrCancel, modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                        shape = androidx.compose.foundation.shape.CircleShape,
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.4f)),
                        colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                    ) {
                        androidx.compose.material3.Icon(if (fromCapture) AppIcons.Camera else AppIcons.Close, null, Modifier.padding(end = 8.dp))
                        Text(stringResource(if (fromCapture) R.string.crop_retake else R.string.action_cancel), style = MaterialTheme.typography.labelLarge)
                    }
                    PrimaryButton(
                        stringResource(if (fromCapture) R.string.crop_keep else R.string.crop_apply), ::apply,
                        icon = AppIcons.Check, modifier = Modifier.weight(1.3f), enabled = bitmap != null
                    )
                }
            }
        }
        if (processing) ScanProgress(
            step = ScanStep.PROCESS,
            title = stringResource(R.string.crop_processing),
            detail = stringResource(R.string.crop_processing_detail),
            preview = remember(bitmap) { bitmap?.asImageBitmap() },
            showSteps = fromCapture,
        )
    }
}

/**
 * The photo with a draggable quad. Corners move one point; edge midpoints move both ends of that
 * edge. While dragging, a loupe magnifies the area under the finger for precise placement. A drag
 * that would fold the page inside-out is refused with a short red flash and a vibration.
 */
@Composable
private fun CropCanvas(bitmap: Bitmap, quad: Quad, onGrab: () -> Unit, onReject: () -> Unit, onChange: (Quad) -> Unit) {
    val image: ImageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
    var active by remember { mutableIntStateOf(-1) }
    var lastActive by remember { mutableIntStateOf(0) }
    val currentQuad by rememberUpdatedState(quad)
    val scope = rememberCoroutineScope()
    val rejectFlash = remember { Animatable(0f) }
    var rejecting by remember { mutableStateOf(false) }
    val loupe by animateFloatAsState(if (active >= 0) 1f else 0f, tween(Motion.SHORT), label = "loupe")
    val grow by animateFloatAsState(if (active >= 0) 1f else 0f, Motion.bouncy(), label = "grow")

    fun fit(s: Size): Rect {
        val scale = min(s.width / bitmap.width, s.height / bitmap.height)
        val w = bitmap.width * scale; val h = bitmap.height * scale
        return Rect(Offset((s.width - w) / 2, (s.height - h) / 2), Size(w, h))
    }

    Canvas(
        Modifier.fillMaxSize().pointerInput(bitmap) {
            val grab = 44.dp.toPx()
            detectDragGestures(
                onDragStart = { pos ->
                    val r = fit(Size(this.size.width.toFloat(), this.size.height.toFloat()))
                    val handles = handlePoints(currentQuad).map { Offset(r.left + it.x * r.width, r.top + it.y * r.height) }
                    val best = handles.indices.minBy { (handles[it] - pos).getDistance() }
                    active = if ((handles[best] - pos).getDistance() <= grab) best else -1
                    if (active >= 0) { lastActive = active; onGrab() }
                },
                onDrag = { change, delta ->
                    if (active < 0) return@detectDragGestures
                    change.consume()
                    val r = fit(Size(this.size.width.toFloat(), this.size.height.toFloat()))
                    val dx = delta.x / r.width; val dy = delta.y / r.height
                    val q = currentQuad
                    val moved = if (active < 4) q.with(active, q.points[active].shift(dx, dy))
                    else {
                        val a = active - 4; val b2 = (a + 1) % 4
                        q.with(a, q.points[a].shift(dx, dy)).let { it.with(b2, it.points[b2].shift(dx, dy)) }
                    }
                    if (moved.isConvex() && moved.area() > 0.01f) { onChange(moved); rejecting = false }
                    else if (!rejecting) {
                        rejecting = true
                        onReject()
                        scope.launch { rejectFlash.snapTo(1f); rejectFlash.animateTo(0f, tween(500)) }
                    }
                },
                onDragEnd = { active = -1; rejecting = false },
                onDragCancel = { active = -1; rejecting = false },
            )
        }
    ) {
        val r = fit(this.size)
        drawImage(
            image, dstOffset = IntOffset(r.left.roundToInt(), r.top.roundToInt()),
            dstSize = IntSize(r.width.roundToInt(), r.height.roundToInt())
        )
        fun pt(p: Pt) = Offset(r.left + p.x * r.width, r.top + p.y * r.height)
        val path = Path().apply {
            moveTo(pt(quad.tl).x, pt(quad.tl).y); lineTo(pt(quad.tr).x, pt(quad.tr).y)
            lineTo(pt(quad.br).x, pt(quad.br).y); lineTo(pt(quad.bl).x, pt(quad.bl).y); close()
        }
        // Dim everything outside the page.
        val shade = Path().apply {
            fillType = PathFillType.EvenOdd
            addRect(r); addPath(path)
        }
        drawPath(shade, Color.Black.copy(alpha = 0.55f))
        val lineCol = lerp(Handle, Invalid, rejectFlash.value)
        drawPath(path, lineCol, style = Stroke(width = 2.5.dp.toPx(), join = StrokeJoin.Round))
        handlePoints(quad).forEachIndexed { i, p ->
            val o = pt(p)
            val base = if (i < 4) 14.dp.toPx() else 10.dp.toPx()
            val rad = base + if (i == lastActive) 4.dp.toPx() * grow else 0f
            drawCircle(Color.Black.copy(alpha = 0.25f), rad + 1.5.dp.toPx(), o)
            drawCircle(Color.White, rad, o)
            drawCircle(lineCol, rad - 3.5.dp.toPx(), o)
        }

        // Loupe, placed in the top corner away from the finger; it scales in and out.
        if (loupe > 0.01f) {
            val focus = pt(handlePoints(quad)[lastActive])
            val radius = 60.dp.toPx()
            val margin = 8.dp.toPx()
            val center = if (focus.x < this.size.width / 2) Offset(this.size.width - radius - margin, radius + margin)
            else Offset(radius + margin, radius + margin)
            scale(0.6f + 0.4f * loupe, center) {
                val zoom = 2.5f
                val pxPerScreen = bitmap.width / r.width
                val srcHalf = radius / zoom * pxPerScreen
                val fx = (focus.x - r.left) * pxPerScreen; val fy = (focus.y - r.top) * pxPerScreen
                val circle = Path().apply { addOval(Rect(center, radius)) }
                drawCircle(Color.Black.copy(alpha = loupe), radius, center)
                clipPath(circle, ClipOp.Intersect) {
                    val srcL = (fx - srcHalf).roundToInt(); val srcT = (fy - srcHalf).roundToInt()
                    val side = (2 * srcHalf).roundToInt().coerceAtLeast(1)
                    // Clamp the source into the bitmap and offset the destination to match.
                    val cl = srcL.coerceIn(0, bitmap.width - 1); val ct = srcT.coerceIn(0, bitmap.height - 1)
                    val cw = (minOf(srcL + side, bitmap.width) - cl).coerceAtLeast(1)
                    val ch = (minOf(srcT + side, bitmap.height) - ct).coerceAtLeast(1)
                    val scale = 2 * radius / side
                    drawImage(
                        image,
                        srcOffset = IntOffset(cl, ct), srcSize = IntSize(cw, ch),
                        dstOffset = IntOffset((center.x - radius + (cl - srcL) * scale).roundToInt(), (center.y - radius + (ct - srcT) * scale).roundToInt()),
                        dstSize = IntSize((cw * scale).roundToInt(), (ch * scale).roundToInt()),
                        alpha = loupe,
                    )
                    val l = 10.dp.toPx()
                    drawLine(Handle, center - Offset(l, 0f), center + Offset(l, 0f), 1.5.dp.toPx(), alpha = loupe)
                    drawLine(Handle, center - Offset(0f, l), center + Offset(0f, l), 1.5.dp.toPx(), alpha = loupe)
                }
                drawCircle(Color.White.copy(alpha = loupe), radius, center, style = Stroke(2.5.dp.toPx()))
            }
        }
    }
}

/** 4 corners followed by 4 edge midpoints (top, right, bottom, left). */
private fun handlePoints(q: Quad): List<Pt> {
    val p = q.points
    return p + List(4) { i -> val a = p[i]; val b = p[(i + 1) % 4]; Pt((a.x + b.x) / 2, (a.y + b.y) / 2) }
}

private fun Pt.shift(dx: Float, dy: Float) = Pt((x + dx).coerceIn(0f, 1f), (y + dy).coerceIn(0f, 1f))
