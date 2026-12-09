package com.james.plainpage.ocr

import com.james.plainpage.BackgroundWork
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import androidx.core.graphics.createBitmap
import android.util.Log
import com.james.plainpage.ocr.core.Box
import com.james.plainpage.ocr.core.CtcDecoder
import com.james.plainpage.ocr.core.DbPostProcess
import com.james.plainpage.ocr.core.OcrWord
import com.james.plainpage.ocr.core.TextLayout
import java.nio.FloatBuffer
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class OcrResult(val words: List<OcrWord>, val text: String)

/**
 * On-device OCR with PaddleOCR PP-OCRv5 mobile models (Apache-2.0): a DB text detector and a
 * Latin-script CTC recogniser, both run with ONNX Runtime. Nothing leaves the phone.
 */
class OcrEngine(private val context: Context) {

    private val env: OrtEnvironment get() = com.james.plainpage.ml.Ort.env
    private val det: OrtSession? by lazy { load("models/ocr_det.onnx") }
    private val rec: OrtSession? by lazy { load("models/ocr_rec_int8.onnx") }
    private val dict: List<String> by lazy {
        context.assets.open("models/latin_dict.txt").bufferedReader(Charsets.UTF_8).readLines()
    }

    val available: Boolean get() = det != null && rec != null

    // Opened below normal priority: the worker threads ONNX Runtime starts for the session keep
    // it, so text recognition never outranks the screen (see BackgroundWork).
    private fun load(path: String): OrtSession? = runCatching {
        BackgroundWork.lowered { com.james.plainpage.ml.Ort.openSession(context, path, threads = 2) }
    }.onFailure { Log.w(TAG, "OCR model $path unavailable", it) }.getOrNull()

    /**
     * Loads both models and runs each once on a tiny image, so the first page after launch
     * doesn't wait for model loading (about 1.5 s on a mid-range phone). Blocking.
     */
    fun warmUp() {
        // The two models (and the dictionary) load side by side: the wait is the slower one.
        val recLoad = side.submit<OrtSession?> { rec.also { dict } }
        val d = det
        val r = recLoad.get()
        if (d == null || r == null) return
        // Shapes like a real upright check (a page at 768 px, a dozen-character line), so the
        // runtime has its buffers and kernels ready for those sizes, not just for a toy input.
        val page = createBitmap(288, UPRIGHT_DET_SIDE).apply { eraseColor(android.graphics.Color.WHITE) }
        runCatching {
            detect(d, page, UPRIGHT_DET_SIDE)
            recognizeBox(r, IntArray(480 * REC_HEIGHT) { -1 }, 480, REC_HEIGHT, Box(0f, 0f, 480f, REC_HEIGHT.toFloat()))
        }.onFailure { Log.w(TAG, "Warm-up failed", it) }
        page.recycle()
    }

    /** Recognises text on a finished (flattened) page. Blocking; call from a background thread. */
    fun recognize(page: Bitmap): OcrResult? {
        val d = det ?: return null
        val r = rec ?: return null
        val px = IntArray(page.width * page.height).also { page.getPixels(it, 0, page.width, 0, 0, page.width, page.height) }
        val boxes = TextLayout.readingOrder(detect(d, page))
        // Lines are read independently, so several workers share them, each taking the next unread
        // line; the words go back in reading order afterwards, so the result is the same as
        // reading them one by one.
        fun read(b: Box): OcrWord? {
            val (text, conf) = recognizeBox(r, px, page.width, page.height, b) ?: return null
            if (text.isBlank() || conf < MIN_CONFIDENCE) return null
            return OcrWord(text, Box(b.l / page.width, b.t / page.height, b.r / page.width, b.b / page.height), conf)
        }
        val found = arrayOfNulls<OcrWord>(boxes.size)
        val next = java.util.concurrent.atomic.AtomicInteger()
        val work = Runnable { while (true) { val i = next.getAndIncrement(); if (i >= boxes.size) break; found[i] = read(boxes[i]) } }
        val helpers = (1 until min(lineWorkers, boxes.size)).map { side.submit(work) }
        work.run()
        helpers.forEach { it.get() }
        val words = found.filterNotNull()
        return OcrResult(words, TextLayout.plainText(words))
    }

    /**
     * Mean recogniser confidence of the page's main text lines read as they are and turned
     * 180°. Upside-down Latin text reads as low-confidence noise, so the larger value tells
     * which way up the page is. Null when there is no usable text.
     *
     * When the first two lines already read cleanly as they are ([SURE_AS_IS]), the page is
     * upright and the upside-down reads are skipped; the second value is then 0.
     */
    fun uprightScores(page: Bitmap): Pair<Float, Float>? {
        val d = det ?: return null
        val r = rec ?: return null
        // The tallest lines: big print (titles, headings) reads most reliably. Detection runs a
        // little smaller than for full OCR; tall lines survive that easily.
        val lines = detect(d, page, UPRIGHT_DET_SIDE)
            .filter { (it.r - it.l) >= 2.5f * (it.b - it.t) && (it.b - it.t) >= 8f }
            .sortedByDescending { it.b - it.t }
            .take(UPRIGHT_LINES)
        if (lines.size < 2) return null
        val px = IntArray(page.width * page.height).also { page.getPixels(it, 0, page.width, 0, 0, page.width, page.height) }
        // A dozen characters settle which way up the text is. Reading a whole long line
        // would squeeze it into the recogniser's width limit, blurring it and costing more.
        val crops = lines.map { b ->
            val half = min((b.r - b.l) / 2f, UPRIGHT_CROP_ASPECT * (b.b - b.t) / 2f)
            val cx = (b.l + b.r) / 2f
            Box(cx - half, b.t, cx + half, b.b, b.score)
        }
        fun read(crop: Box, flip: Boolean) = recognizeBox(r, px, page.width, page.height, crop, flip)?.second ?: 0f
        val first = crops.take(2).map { read(it, flip = false) }
        if (first.all { it >= SURE_AS_IS }) {
            return first.average().toFloat() to 0f
        }
        var asIs = 0f; var flipped = 0f; var n = 0
        for ((i, crop) in crops.withIndex()) {
            asIs += if (i < first.size) first[i] else read(crop, flip = false)
            flipped += read(crop, flip = true)
            n++
            // Clear-cut after two lines: the rest would not change the answer.
            if (n >= 2 && abs(asIs - flipped) / n >= UPRIGHT_DECISIVE) break
        }
        return asIs / n to flipped / n
    }

    private fun detect(s: OrtSession, page: Bitmap, maxSide: Int = DET_MAX_SIDE): List<Box> {
        // Long side up to 960, both sides multiples of 32 (PP-OCRv5 det preprocessing).
        val scale = min(1f, maxSide / max(page.width, page.height).toFloat())
        val w = max(32, (page.width * scale / 32f).roundToInt() * 32)
        val h = max(32, (page.height * scale / 32f).roundToInt() * 32)
        val small = com.james.plainpage.scan.ImageIO.smoothScale(page, w, h)
        val px = IntArray(w * h).also { small.getPixels(it, 0, w, 0, 0, w, h) }
        if (small !== page) small.recycle()
        val plane = w * h
        val data = FloatArray(3 * plane)
        // BGR channel order with ImageNet mean/std, as PaddleOCR feeds the model.
        for (i in 0 until plane) {
            val c = px[i]
            val bl = (c and 0xFF) / 255f; val g = ((c shr 8) and 0xFF) / 255f; val rd = ((c shr 16) and 0xFF) / 255f
            data[i] = (bl - 0.485f) / 0.229f
            data[plane + i] = (g - 0.456f) / 0.224f
            data[2 * plane + i] = (rd - 0.406f) / 0.225f
        }
        val prob = OnnxTensor.createTensor(env, FloatBuffer.wrap(data), longArrayOf(1, 3, h.toLong(), w.toLong())).use { input ->
            s.run(mapOf(s.inputNames.first() to input)).use { res ->
                val buf = (res[0] as OnnxTensor).floatBuffer
                FloatArray(buf.remaining()).also { buf.get(it) }
            }
        }
        val sx = page.width / w.toFloat(); val sy = page.height / h.toFloat()
        return DbPostProcess.boxes(prob, w, h).map { Box(it.l * sx, it.t * sy, it.r * sx, it.b * sy, it.score) }
    }

    private fun recognizeBox(s: OrtSession, px: IntArray, pw: Int, ph: Int, b: Box, flip: Boolean = false): Pair<String, Float>? {
        val l = b.l.toInt().coerceIn(0, pw - 1); val t = b.t.toInt().coerceIn(0, ph - 1)
        val r = ceil(b.r).toInt().coerceIn(l + 1, pw); val bt = ceil(b.b).toInt().coerceIn(t + 1, ph)
        val cw = r - l; val ch = bt - t
        if (cw < 4 || ch < 4) return null
        val outW = min(REC_MAX_WIDTH, max(16, ceil(REC_HEIGHT * cw / ch.toFloat()).toInt()))
        val plane = REC_HEIGHT * outW
        val data = FloatArray(3 * plane)
        // Bilinear resample of the crop to height 48; BGR, scaled to -1..1.
        for (y in 0 until REC_HEIGHT) {
            val fy0 = ((y + 0.5f) * ch / REC_HEIGHT - 0.5f).coerceIn(0f, (ch - 1).toFloat())
            val fy = if (flip) (ch - 1) - fy0 else fy0
            val y0 = fy.toInt(); val y1 = min(ch - 1, y0 + 1); val ty = fy - y0
            for (x in 0 until outW) {
                val fx0 = ((x + 0.5f) * cw / outW - 0.5f).coerceIn(0f, (cw - 1).toFloat())
                val fx = if (flip) (cw - 1) - fx0 else fx0
                val x0 = fx.toInt(); val x1 = min(cw - 1, x0 + 1); val tx = fx - x0
                val c00 = px[(t + y0) * pw + l + x0]; val c01 = px[(t + y0) * pw + l + x1]
                val c10 = px[(t + y1) * pw + l + x0]; val c11 = px[(t + y1) * pw + l + x1]
                val i = y * outW + x
                data[i] = sample(c00, c01, c10, c11, 0, tx, ty)               // B
                data[plane + i] = sample(c00, c01, c10, c11, 8, tx, ty)       // G
                data[2 * plane + i] = sample(c00, c01, c10, c11, 16, tx, ty)  // R
            }
        }
        return OnnxTensor.createTensor(env, FloatBuffer.wrap(data), longArrayOf(1, 3, REC_HEIGHT.toLong(), outW.toLong())).use { input ->
            s.run(mapOf(s.inputNames.first() to input)).use { res ->
                val out = res[0] as OnnxTensor
                val shape = out.info.shape
                val buf = out.floatBuffer
                val probs = FloatArray(buf.remaining()).also { buf.get(it) }
                CtcDecoder.decode(probs, shape[1].toInt(), shape[2].toInt(), dict)
            }
        }
    }

    private fun sample(c00: Int, c01: Int, c10: Int, c11: Int, shift: Int, tx: Float, ty: Float): Float {
        val v = lerp(lerp(chan(c00, shift), chan(c01, shift), tx), lerp(chan(c10, shift), chan(c11, shift), tx), ty)
        return v / 127.5f - 1f
    }

    private fun chan(c: Int, shift: Int) = ((c shr shift) and 0xFF).toFloat()
    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

    companion object {
        /** Lines read at once by [recognize]. Settable only to compare timings. */
        @androidx.annotation.VisibleForTesting internal var lineWorkers = 2
        /** Side work: loading the second model, reading every other line. */
        private val side = java.util.concurrent.Executors.newCachedThreadPool(BackgroundWork.threads("ocr"))
        private const val TAG = "OcrEngine"
        private const val DET_MAX_SIDE = 960
        private const val REC_HEIGHT = 48
        private const val REC_MAX_WIDTH = 1600
        private const val MIN_CONFIDENCE = 0.5f
        private const val UPRIGHT_LINES = 4
        private const val UPRIGHT_DET_SIDE = 768
        /** Crop width / text height for the upright check: about 12–15 characters. */
        private const val UPRIGHT_CROP_ASPECT = 10f
        /** Mean confidence gap that settles the answer early. */
        private const val UPRIGHT_DECISIVE = 0.35f
        /** Both of the first two lines reading this well as they are means the page is upright. */
        private const val SURE_AS_IS = 0.9f
    }
}
