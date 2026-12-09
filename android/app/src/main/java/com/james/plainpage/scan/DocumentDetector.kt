package com.james.plainpage.scan

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import androidx.core.graphics.createBitmap
import android.util.Log
import com.james.plainpage.scan.core.ClassicCornerDetector
import com.james.plainpage.scan.core.EdgeSupport
import com.james.plainpage.scan.core.HeatmapCorners
import com.james.plainpage.scan.core.Quad
import java.nio.FloatBuffer

data class Detection(val quad: Quad, val confidence: Float, val source: Source, val edgeSupport: Float = 0f) {
    /** MODEL: all four corners from the network. FUSED: some corners recovered from image edges. */
    enum class Source { MODEL, FUSED, CLASSIC }
}

/**
 * Finds the page in a photo. Runs the open DocAligner heatmap model (Apache-2.0) on-device with
 * ONNX Runtime, fuses its corner guesses with a model-free detector, and lets image edges decide.
 */
class DocumentDetector(private val context: Context) {

    private val env: OrtEnvironment get() = com.james.plainpage.ml.Ort.env

    private val session: OrtSession? by lazy {
        runCatching { com.james.plainpage.ml.Ort.openSession(context, "models/corner_int8.onnx", threads = 2) }.onFailure { Log.w(TAG, "Corner model unavailable, using classic detector", it) }.getOrNull()
    }

    val modelAvailable: Boolean get() = session != null

    /**
     * Loads the model and runs it once ahead of time, so the first camera frame or import is
     * fast. The model's input is always [INPUT] square, so one run prepares it fully.
     */
    fun warmUp() {
        session ?: return
        // A camera-frame-shaped run through the whole live path (model, edge map, classic
        // detector), so the first real frame finds every piece of code loaded and ready.
        val frame = createBitmap(480, 640).apply { eraseColor(android.graphics.Color.WHITE) }
        runCatching { detect(frame, live = true) }
        frame.recycle()
    }

    /**
     * [live] is for camera preview frames: the model-free fallback must then be very sure, so a
     * bright wall or lamp is not outlined as a page.
     */
    fun detect(bitmap: Bitmap, live: Boolean = false): Detection? {
        val (gray, w, h) = ImageIO.grayThumb(bitmap, if (live) 192 else 256)
        val grad = EdgeSupport.gradient(gray, w, h)
        val edge = { q: Quad -> EdgeSupport.score(grad, w, h, q) }

        val model = modelCandidates(bitmap)
        val classic = ClassicCornerDetector.detect(gray, w, h)?.takeIf { !live || it.confidence >= 0.92f }
        val pick = HeatmapCorners.select(HeatmapCorners.fuse(model, classic?.quad), edge) ?: return null
        val source = when {
            pick.modelOnly -> Detection.Source.MODEL
            model.isNullOrEmpty() || model.all { it.isEmpty() } -> Detection.Source.CLASSIC
            else -> Detection.Source.FUSED
        }
        if (source == Detection.Source.MODEL && pick.confidence < MODEL_MIN_CONFIDENCE && pick.edgeSupport < 0.5f) return null
        if (live && pick.edgeSupport < LIVE_MIN_EDGE) return null
        return Detection(pick.quad, pick.confidence, source, pick.edgeSupport)
    }

    /** Model path only, with edge-support selection. For tests and diagnostics. */
    @androidx.annotation.VisibleForTesting
    fun detectModelOnly(bitmap: Bitmap): Detection? {
        val (gray, w, h) = ImageIO.grayThumb(bitmap, 256)
        val grad = EdgeSupport.gradient(gray, w, h)
        val cands = modelCandidates(bitmap) ?: return null
        return HeatmapCorners.select(cands) { EdgeSupport.score(grad, w, h, it) }
            ?.let { Detection(it.quad, it.confidence, Detection.Source.MODEL, it.edgeSupport) }
    }

    private fun modelCandidates(bitmap: Bitmap): List<List<HeatmapCorners.Candidate>>? {
        val s = session ?: return null
        val small = ImageIO.smoothScale(bitmap, INPUT, INPUT)
        val px = IntArray(INPUT * INPUT)
        small.getPixels(px, 0, INPUT, 0, 0, INPUT, INPUT)
        if (small !== bitmap) small.recycle()
        // NCHW, RGB, scaled to 0..1 (DocAligner's preprocessing).
        val plane = INPUT * INPUT
        val data = FloatArray(3 * plane)
        for (i in 0 until plane) {
            val c = px[i]
            data[i] = ((c shr 16) and 0xFF) / 255f
            data[plane + i] = ((c shr 8) and 0xFF) / 255f
            data[2 * plane + i] = (c and 0xFF) / 255f
        }
        return runCatching {
            OnnxTensor.createTensor(env, FloatBuffer.wrap(data), longArrayOf(1, 3, INPUT.toLong(), INPUT.toLong())).use { input ->
                s.run(mapOf(s.inputNames.first() to input)).use { result ->
                    val out = result[0] as OnnxTensor
                    val size = out.info.shape[2].toInt()
                    val buf = out.floatBuffer
                    val maps = FloatArray(buf.remaining()).also { buf.get(it) }
                    HeatmapCorners.candidates(maps, size).also {
                        if (Log.isLoggable(TAG, Log.DEBUG)) Log.d(TAG, "candidates: $it")
                    }
                }
            }
        }.onFailure { Log.w(TAG, "Corner model failed", it) }.getOrNull()
    }

    companion object {
        private const val TAG = "DocumentDetector"
        private const val INPUT = 256
        private const val MODEL_MIN_CONFIDENCE = 0.35f
        private const val LIVE_MIN_EDGE = 0.18f
    }
}
