package com.james.plainpage.ui.camera

import android.Manifest
import androidx.compose.ui.unit.IntOffset
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import android.util.Size
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.james.plainpage.R
import com.james.plainpage.data.Page
import com.james.plainpage.scan.Detection
import com.james.plainpage.scan.ImageIO
import com.james.plainpage.scan.core.Quad
import com.james.plainpage.ui.LocalContainer
import com.james.plainpage.ui.LocalNavigator
import com.james.plainpage.ui.ImportProgress
import com.james.plainpage.ui.ImportState
import com.james.plainpage.ui.ScanActions
import com.james.plainpage.ui.Screen
import com.james.plainpage.ui.components.HoldOcrWhileVisible
import com.james.plainpage.ui.components.AppIcons
import com.james.plainpage.ui.components.CameraIllustration
import com.james.plainpage.ui.components.DarkSystemBars
import com.james.plainpage.ui.components.Motion
import com.james.plainpage.ui.components.PrimaryButton
import com.james.plainpage.ui.components.ScanProgress
import com.james.plainpage.ui.components.ScanStep
import com.james.plainpage.ui.components.pressScale
import com.james.plainpage.ui.components.rememberHaptics
import com.james.plainpage.ui.components.BitmapCache
import com.james.plainpage.ui.components.rememberPageBitmap
import com.james.plainpage.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors

/** [sure]: the ML model agrees and the outline sits on strong edges, so auto-capture may fire. */
private data class LiveFrame(val quad: Quad?, val aspect: Float, val time: Long, val sure: Boolean = false)

@Composable
fun CameraScreen(initialDocId: String?) {
    val c = LocalContainer.current
    HoldOcrWhileVisible()
    val nav = LocalNavigator.current
    val context = LocalContext.current
    val settings by c.settings.state.collectAsState()
    var docId by rememberSaveable { mutableStateOf(initialDocId) }
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var asked by rememberSaveable { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it; asked = true }
    LaunchedEffect(Unit) { if (!granted && !asked) permission.launch(Manifest.permission.CAMERA) }

    val scope = rememberCoroutineScope()
    var importing by remember { mutableStateOf<ImportState?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        importing = ImportState(1, uris.size, null)
        scope.launch {
            val id = ScanActions.importImages(c, context.contentResolver, uris, docId) { importing = it }
            importing = null
            if (id != null) nav.finishScan(id)
        }
    }
    val pickImages = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

    fun close() {
        val id = docId
        if (id != null) c.scope.launch { c.repository.pruneEmpty(id) }
        nav.pop()
    }
    BackHandler { close() }
    DarkSystemBars()

    Box(Modifier.fillMaxSize().background(Palette.Scanner)) {
        if (granted) CameraContent(
            docId = docId,
            onDocCreated = { docId = it },
            live = settings.liveDetection,
            autoCapture = settings.liveDetection && settings.autoCapture,
            batch = settings.batchMode,
            showTip = settings.liveDetection && !settings.seenCameraTip,
            onDismissTip = { c.settings.update { s -> s.copy(seenCameraTip = true) } },
            onToggleAuto = { c.settings.update { s -> s.copy(autoCapture = !s.autoCapture) } },
            onToggleBatch = { b -> c.settings.update { s -> s.copy(batchMode = b) } },
            onClose = ::close,
            onPickImages = pickImages,
        ) else PermissionNeeded(
            asked = asked,
            onAllow = {
                if (!asked) permission.launch(Manifest.permission.CAMERA)
                else context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                )
            },
            onImport = pickImages,
            onClose = ::close,
        )
        importing?.let { ImportProgress(it) }
    }

    // Returning from system settings: pick up a newly granted permission.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
            }
        }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }
}

@Composable
private fun CameraContent(
    docId: String?,
    onDocCreated: (String) -> Unit,
    live: Boolean,
    autoCapture: Boolean,
    batch: Boolean,
    showTip: Boolean,
    onDismissTip: () -> Unit,
    onToggleAuto: () -> Unit,
    onToggleBatch: (Boolean) -> Unit,
    onClose: () -> Unit,
    onPickImages: () -> Unit,
) {
    val c = LocalContainer.current
    val nav = LocalNavigator.current
    val context = LocalContext.current
    val res = LocalResources.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = rememberHaptics()
    val docs by c.repository.docs.collectAsState()
    val pages = docs.firstOrNull { it.id == docId }?.pages.orEmpty()
    val pageCount = pages.size

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FIT_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val frames = remember { MutableStateFlow(LiveFrame(null, 0.75f, 0L)) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var torch by remember { mutableStateOf(false) }
    var capturing by remember { mutableStateOf(false) }
    // The full-screen step shown from the shutter until the crop screen opens.
    var stage by remember { mutableStateOf<ScanStep?>(null) }
    var shot by remember { mutableStateOf<ImageBitmap?>(null) }
    var active by remember { mutableStateOf(true) }
    val shutterFlash = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    // Callbacks outlive the composition that created them; always read the latest document id.
    val currentDocId by rememberUpdatedState(docId)

    // Bind preview + still capture, plus low-res analysis when live edge detection is on.
    DisposableEffect(lifecycleOwner, live) {
        val executor = Executors.newSingleThreadExecutor()
        var provider: ProcessCameraProvider? = null
        val job = scope.launch {
            val p = ProcessCameraProvider.awaitInstance(context)
            provider = p
            val ratio = ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY).build()
            val preview = Preview.Builder().setResolutionSelector(ratio).build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
            val capture = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                .setResolutionSelector(ratio).build()
            val analysis = ImageAnalysis.Builder()
                .setResolutionSelector(
                    ResolutionSelector.Builder()
                        .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                        .setResolutionStrategy(ResolutionStrategy(Size(640, 480), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER))
                        .build()
                )
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .build()
            var last = 0L
            analysis.setAnalyzer(executor) { image ->
                val now = SystemClock.elapsedRealtime()
                if (now - last < 110) { image.close(); return@setAnalyzer }
                last = now
                val rotation = image.imageInfo.rotationDegrees
                val raw = runCatching { image.toBitmap() }.getOrNull()
                image.close()
                if (raw == null) return@setAnalyzer
                val upright = ImageIO.rotate(raw, rotation)
                val det = runCatching { c.detector.detect(upright, live = true) }.getOrNull()
                // The classic fallback alone can mistake any bright rectangle (a window, a screen) for a
                // page: it may draw the outline, but only a model-backed detection auto-captures.
                val sure = det != null && det.source != Detection.Source.CLASSIC && det.edgeSupport >= 0.5f
                frames.value = LiveFrame(det?.quad, upright.width / upright.height.toFloat(), now, sure)
                if (upright !== raw) upright.recycle()
                raw.recycle()
            }
            runCatching {
                p.unbindAll()
                camera = if (live) p.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture, analysis)
                else p.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture)
                imageCapture = capture
            }.onFailure { c.messages.show(res.getString(R.string.cam_unavailable), error = true) }
        }
        onDispose {
            active = false
            job.cancel()
            provider?.unbindAll()
            executor.shutdown()
        }
    }

    fun capture() {
        val ic = imageCapture ?: return
        if (capturing) return
        capturing = true
        haptics.confirm()
        val batch = c.settings.state.value.batchMode
        if (!batch) stage = ScanStep.CAPTURE
        scope.launch { shutterFlash.snapTo(1f); shutterFlash.animateTo(0f, tween(250)) }
        val file = File(context.cacheDir, "capture-${System.currentTimeMillis()}.jpg")
        ic.takePicture(
            ImageCapture.OutputFileOptions.Builder(file).build(),
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    // Processing runs in the app scope so it completes even if the user leaves.
                    c.scope.launch {
                        // A small copy is enough to show the shot and find the page (the corner
                        // models work at 256 px). The photo itself is kept as the original untouched.
                        val bmp = ImageIO.decodeFile(file, SHOT_SIDE, applyExif = true)
                        if (bmp == null) {
                            file.delete()
                            withContext(Dispatchers.Main) {
                                capturing = false; stage = null
                                c.messages.show(res.getString(R.string.cam_read_failed), error = true)
                            }
                            return@launch
                        }
                        if (!batch) withContext(Dispatchers.Main) { shot = bmp.asImageBitmap(); stage = ScanStep.EDGES }
                        // Edges are found on the photo, not the low-res live preview.
                        val det = c.detector.detect(bmp)
                        if (batch) bmp.recycle()
                        val id = currentDocId ?: c.repository.createDocument().id
                        val page = runCatching { c.repository.addPageForReview(id, file, det?.quad, c.settings.state.value.defaultFilter) }.getOrElse {
                            withContext(Dispatchers.Main) {
                                capturing = false; stage = null; shot = null
                                c.messages.show(res.getString(R.string.cam_read_failed), error = true)
                            }
                            return@launch
                        }
                        // The crop screen shows this copy at once while it loads its sharper one.
                        if (!batch) BitmapCache.put(c.repository.origFile(id, page.id), 0, SHOT_SIDE, bmp)
                        // Batch mode skips the review: finish the page in the background and keep shooting.
                        if (batch) c.scope.launch { c.repository.finishPage(id, page.id, null) }
                        withContext(Dispatchers.Main) {
                            if (currentDocId == null) onDocCreated(id)
                            if (!batch) {
                                if (active) nav.push(Screen.Crop(id, page.id, fromCapture = true))
                                else c.scope.launch { c.repository.finishPage(id, page.id, null) }
                            }
                            capturing = false; stage = null; shot = null
                        }
                    }
                }

                override fun onError(e: ImageCaptureException) {
                    capturing = false; stage = null
                    c.messages.show(res.getString(R.string.cam_capture_failed), error = true)
                }
            }
        )
    }

    val captureNow by rememberUpdatedState { capture() }

    // Smoothing, steadiness tracking and auto-capture.
    val smoother = remember { QuadSmoother() }
    var shown by remember { mutableStateOf<Quad?>(null) }
    var aspect by remember { mutableFloatStateOf(0.75f) }
    var steadiness by remember { mutableFloatStateOf(0f) }
    var sure by remember { mutableStateOf(false) }
    var missing by remember { mutableIntStateOf(0) }
    LaunchedEffect(live) { if (!live) { shown = null; smoother.reset(); steadiness = 0f } }
    LaunchedEffect(autoCapture) {
        val history = ArrayDeque<Pair<Long, Quad>>()
        var armed = true
        var lastShot: Quad? = null
        frames.collect { f ->
            aspect = f.aspect
            val q = f.quad
            if (q == null) {
                missing++
                if (missing >= 3) { shown = null; smoother.reset(); history.clear(); steadiness = 0f; armed = true }
                return@collect
            }
            missing = 0
            sure = f.sure
            shown = smoother.smooth(q, f.time)
            history.addLast(f.time to q)
            while (history.isNotEmpty() && history.first().first < f.time - 900) history.removeFirst()
            val steadyFor = if (history.all { it.second.maxCornerDistance(q) < 0.03f }) f.time - history.first().first else 0L
            steadiness = (steadyFor / 750f).coerceIn(0f, 1f)
            if (!armed && lastShot != null && q.maxCornerDistance(lastShot!!) > 0.15f) armed = true
            if (autoCapture && f.sure && armed && steadiness >= 1f && !capturing && q.area() > 0.12f) {
                armed = false; lastShot = q; history.clear(); steadiness = 0f
                captureNow()
            }
        }
    }

    // The outline fades rather than blinking: keep drawing the last quad while it fades out.
    var lastQuad by remember { mutableStateOf<Quad?>(null) }
    LaunchedEffect(shown) { shown?.let { lastQuad = it } }
    val outlineAlpha by animateFloatAsState(if (shown != null) 1f else 0f, tween(Motion.MEDIUM), label = "outline")
    val steadyMix by animateFloatAsState(if (sure && autoCapture) steadiness else 0f, label = "steady")
    val ringProgress by animateFloatAsState(if (sure && autoCapture && shown != null) steadiness else 0f, tween(120), label = "ring")

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            // Top bar
            Row(
                Modifier.fillMaxWidth().background(Palette.ScannerBar).windowInsetsPadding(WindowInsets.statusBars)
                    .heightIn(min = 60.dp).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DarkIcon(AppIcons.Close, stringResource(R.string.cam_close), onClose)
                Text(
                    if (pageCount > 0) pluralStringResource(R.plurals.cam_title_count, pageCount, pageCount) else stringResource(R.string.cam_title),
                    color = Color.White, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 4.dp).weight(1f)
                )
                if (camera?.cameraInfo?.hasFlashUnit() == true) DarkToggle(
                    if (torch) AppIcons.Flash else AppIcons.FlashOff, stringResource(R.string.cam_light), torch, Palette.Torch
                ) { torch = !torch; camera?.cameraControl?.enableTorch(torch); haptics.tick() }
                if (live) DarkToggle(AppIcons.Auto, stringResource(R.string.cam_auto), autoCapture, Palette.ScanSteady) { onToggleAuto(); haptics.tick() }
                Spacer(Modifier.width(4.dp))
            }

            // Preview with live outline
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                AndroidView({ previewView }, Modifier.fillMaxSize())
                Canvas(Modifier.fillMaxSize()) {
                    val q = lastQuad ?: return@Canvas
                    if (outlineAlpha <= 0.01f) return@Canvas
                    val (rw, rh) = if (size.width / size.height > aspect) size.height * aspect to size.height else size.width to size.width / aspect
                    val ox = (size.width - rw) / 2; val oy = (size.height - rh) / 2
                    fun pt(p: com.james.plainpage.scan.core.Pt) = Offset(ox + p.x * rw, oy + p.y * rh)
                    val path = Path().apply {
                        moveTo(pt(q.tl).x, pt(q.tl).y); lineTo(pt(q.tr).x, pt(q.tr).y)
                        lineTo(pt(q.br).x, pt(q.br).y); lineTo(pt(q.bl).x, pt(q.bl).y); close()
                    }
                    val col = lerp(Palette.ScanAccent, Palette.ScanSteady, steadyMix)
                    drawPath(path, col.copy(alpha = 0.16f * outlineAlpha))
                    drawPath(path, col.copy(alpha = outlineAlpha), style = Stroke(width = 3.dp.toPx(), join = StrokeJoin.Round))
                    q.points.forEach {
                        drawCircle(Color.White.copy(alpha = outlineAlpha), 6.dp.toPx(), pt(it))
                        drawCircle(col.copy(alpha = outlineAlpha), 3.5.dp.toPx(), pt(it))
                    }
                }
                if (shutterFlash.value > 0f) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = shutterFlash.value * 0.7f)))
                val status = when {
                    capturing -> R.string.cam_status_capturing
                    !live -> R.string.cam_status_manual
                    shown == null -> R.string.cam_status_looking
                    !autoCapture || !sure -> R.string.cam_status_found_tap
                    steadiness > 0.05f -> R.string.cam_status_hold
                    else -> R.string.cam_status_found
                }
                StatusPill(
                    stringResource(status),
                    dot = when (status) {
                        R.string.cam_status_hold, R.string.cam_status_found, R.string.cam_status_capturing -> Palette.ScanSteady
                        R.string.cam_status_found_tap -> Palette.ScanAccent
                        else -> Color.White.copy(alpha = 0.5f)
                    },
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 14.dp)
                )
                androidx.compose.animation.AnimatedVisibility(
                    showTip, Modifier.align(Alignment.BottomCenter).padding(16.dp),
                    enter = slideInVertically { it / 2 } + fadeIn(), exit = slideOutVertically { it / 2 } + fadeOut()
                ) { CameraTip(onDismissTip) }
            }

            // Bottom controls
            Column(
                Modifier.fillMaxWidth().background(Palette.ScannerBar).windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(top = 12.dp, bottom = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ModeSwitch(batch) { onToggleBatch(it); haptics.tick() }
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        LabeledDarkButton(AppIcons.Gallery, stringResource(R.string.cam_import), onPickImages)
                    }
                    Shutter(capturing, ringProgress) { capture() }
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                        androidx.compose.animation.AnimatedVisibility(pageCount > 0 && docId != null, enter = fadeIn() + androidx.compose.animation.scaleIn(), exit = fadeOut()) {
                            if (docId != null) DoneThumb(docId, pages.takeLast(3), pageCount) { nav.finishScan(docId) }
                        }
                    }
                }
            }
        }
        stage?.let { st ->
            ScanProgress(
                step = st,
                title = stringResource(if (st == ScanStep.CAPTURE) R.string.cam_progress_photo else R.string.cam_progress_edges),
                detail = stringResource(if (st == ScanStep.CAPTURE) R.string.cam_progress_photo_detail else R.string.cam_progress_edges_detail),
                preview = shot,
            )
        }
    }
}

/** White shutter with a ring that fills while the page is held steady for auto-capture. */
@Composable
private fun Shutter(busy: Boolean, progress: Float, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val inner by animateDpAsState(if (busy) 46.dp else 60.dp, Motion.bouncy(), label = "shutterInner")
    val label = stringResource(R.string.cam_take_photo)
    Box(
        Modifier.size(84.dp).pressScale(interaction, 0.9f).clip(CircleShape)
            .clickable(interaction, indication = null, enabled = !busy, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = 4.dp.toPx()
            drawCircle(Color.White.copy(alpha = 0.9f), radius = size.minDimension / 2 - w / 2, style = Stroke(w))
            if (progress > 0f) drawArc(
                Palette.ScanSteady, -90f, 360f * progress, false,
                topLeft = Offset(w / 2, w / 2), size = androidx.compose.ui.geometry.Size(size.width - w, size.height - w),
                style = Stroke(w + 1.dp.toPx(), cap = StrokeCap.Round)
            )
        }
        Box(Modifier.size(inner).clip(CircleShape).background(if (busy) Color.White.copy(alpha = 0.5f) else Color.White))
    }
}

/** The last pages as a small fanned stack with a count badge that pops when a page is added. */
@Composable
private fun DoneThumb(docId: String, last: List<Page>, count: Int, onClick: () -> Unit) {
    val c = LocalContainer.current
    val rendering by c.repository.rendering.collectAsState()
    val pop = remember { Animatable(1f) }
    LaunchedEffect(count) { pop.snapTo(1.35f); pop.animateTo(1f, Motion.bouncy()) }
    val label = pluralStringResource(R.plurals.cam_done_label, count, count)
    val interaction = remember { MutableInteractionSource() }
    Row(
        Modifier.pressScale(interaction).clip(RoundedCornerShape(14.dp))
            .clickable(interaction, indication = androidx.compose.material3.ripple(), role = Role.Button, onClick = onClick)
            .padding(6.dp).semantics(mergeDescendants = true) { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(58.dp, 66.dp)) {
            last.forEachIndexed { i, page ->
                val fromTop = last.size - 1 - i
                Box(
                    Modifier.align(Alignment.BottomStart).offset(x = (fromTop * 4).dp, y = (-fromTop * 3).dp)
                        .rotate(fromTop * -5f).size(44.dp, 58.dp)
                        .clip(RoundedCornerShape(5.dp)).background(Color.DarkGray)
                        .border(1.5.dp, Color.White, RoundedCornerShape(5.dp))
                ) {
                    val bmp by rememberPageBitmap(c.repository.pageFile(docId, page.id), page.rev, 160, page.id in rendering)
                    bmp?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                }
            }
            Box(
                Modifier.align(Alignment.TopEnd).offset(4.dp, (-4).dp).size(24.dp)
                    .graphicsLayer { scaleX = pop.value; scaleY = pop.value }
                    .background(Palette.ScanAccent, CircleShape),
                contentAlignment = Alignment.Center
            ) { Text("$count", color = Palette.Scanner, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold) }
        }
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.cam_done), color = Color.White, style = MaterialTheme.typography.labelLarge)
    }
}

/** Single / Batch, with a sliding white pill. Each half is a 44dp-tall target. */
@Composable
private fun ModeSwitch(batch: Boolean, onChange: (Boolean) -> Unit) {
    val options = listOf(false to stringResource(R.string.cam_mode_single), true to stringResource(R.string.cam_mode_batch))
    BoxWithConstraints(Modifier.width(240.dp).height(48.dp).clip(CircleShape).background(Palette.ScannerChip).padding(2.dp)) {
        val half = maxWidth / 2
        val x by animateDpAsState(if (batch) half else 0.dp, Motion.gentle(), label = "mode")
        Box(Modifier.offset { IntOffset(x.roundToPx(), 0) }.width(half).fillMaxHeight().clip(CircleShape).background(Color.White))
        Row(Modifier.fillMaxSize()) {
            options.forEach { (b, label) ->
                val sel = b == batch
                val col by animateColorAsState(if (sel) Palette.Scanner else Color.White.copy(alpha = 0.85f), label = "modeText")
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(CircleShape)
                        .clickable(role = Role.RadioButton) { if (!sel) onChange(b) }
                        .semantics { contentDescription = label + if (sel) ", ✓" else "" },
                    contentAlignment = Alignment.Center
                ) { Text(label, color = col, style = MaterialTheme.typography.labelLarge) }
            }
        }
    }
}

@Composable
private fun StatusPill(text: String, dot: Color, modifier: Modifier = Modifier) {
    val dotColor by animateColorAsState(dot, label = "dot")
    Surface(color = Color.Black.copy(alpha = 0.62f), shape = CircleShape, modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).background(dotColor, CircleShape))
            Spacer(Modifier.width(8.dp))
            AnimatedContent(text, transitionSpec = { fadeIn(tween(Motion.SHORT)) togetherWith fadeOut(tween(Motion.SHORT)) }, label = "status") {
                Text(it, color = Color.White, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** One-time guidance for first-time users, dismissed for good with "Got it". */
@Composable
private fun CameraTip(onDismiss: () -> Unit) {
    Surface(color = Color.White, shape = RoundedCornerShape(20.dp), shadowElevation = 8.dp, modifier = Modifier.widthIn(max = 420.dp)) {
        Row(Modifier.padding(start = 16.dp, top = 14.dp, bottom = 8.dp, end = 8.dp), verticalAlignment = Alignment.Top) {
            Box(Modifier.size(36.dp).background(Palette.AccentSoft, CircleShape), contentAlignment = Alignment.Center) {
                Icon(AppIcons.Hand, null, tint = Palette.Accent, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.cam_tip_title), color = Palette.Text, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(2.dp))
                Text(stringResource(R.string.cam_tip_body), color = Palette.TextSecondary, style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End).heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.cam_tip_ok), color = Palette.Accent, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun DarkIcon(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, label, tint = Color.White, modifier = Modifier.size(24.dp)) }
}

/** Icon with a label under it, for the bottom bar (Import). */
@Composable
private fun LabeledDarkButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(44.dp).background(Palette.ScannerChip, CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(4.dp))
        Text(label, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelMedium)
    }
}

/** Labelled on/off chip for the camera's top bar (Light, Auto); both share this one style. */
@Composable
private fun DarkToggle(icon: ImageVector, label: String, on: Boolean, onColor: Color, onClick: () -> Unit) {
    val bg by animateColorAsState(if (on) onColor.copy(alpha = 0.22f) else Color.Transparent, label = "toggleBg")
    val border by animateColorAsState(if (on) onColor else Color.White.copy(alpha = 0.35f), label = "toggleBorder")
    val state = stringResource(if (on) R.string.toggle_on else R.string.toggle_off)
    Row(
        Modifier.padding(horizontal = 4.dp).heightIn(min = 40.dp).clip(CircleShape)
            .background(bg).border(BorderStroke(1.dp, border), CircleShape)
            .clickable(role = Role.Switch, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = "$label, $state" }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = if (on) onColor else Color.White, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, color = Color.White, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun PermissionNeeded(asked: Boolean, onAllow: () -> Unit, onImport: () -> Unit, onClose: () -> Unit) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars)) {
        Row(Modifier.heightIn(min = 60.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            DarkIcon(AppIcons.Close, stringResource(R.string.action_close), onClose)
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
        ) {
            CameraIllustration(Modifier.size(180.dp))
            Spacer(Modifier.height(24.dp))
            Text(stringResource(R.string.cam_perm_title), color = Color.White, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
            Spacer(Modifier.height(10.dp))
            Text(
                stringResource(if (asked) R.string.cam_perm_body_settings else R.string.cam_perm_body),
                color = Color.White.copy(alpha = 0.78f), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 420.dp)
            )
            Spacer(Modifier.height(28.dp))
            PrimaryButton(
                stringResource(if (asked) R.string.cam_perm_open_settings else R.string.cam_perm_allow), onAllow,
                Modifier.widthIn(min = 240.dp).heightIn(min = 56.dp), icon = AppIcons.Camera
            )
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onImport, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.cam_perm_import), color = Palette.ScanAccent, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** Long side of the shot shown while the page is found (and the copy it is found on). */
/** The camera's quick copy of a shot; the crop screen shows it while its sharper copy loads. */
internal const val SHOT_SIDE = 1200
