package com.james.plainpage

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.FloatBuffer

/**
 * Times how long each model takes to open (session creation) and to run once, with different
 * ONNX Runtime settings. Results in logcat, tag "Bench". Not a pass/fail test.
 */
@RunWith(AndroidJUnit4::class)
class ModelLoadBenchmark {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext
    private val dir = File(app.cacheDir, "loadbench").apply { deleteRecursively(); mkdirs() }

    private fun ms(t: Long) = (SystemClock.elapsedRealtimeNanos() - t) / 1_000_000

    /** The model file the app ships for [name]. */
    private fun assetOf(name: String) = when (name) {
        "corner" -> "models/corner_int8.onnx"; "ocr_rec" -> "models/ocr_rec_int8.onnx"; else -> "models/$name.onnx"
    }

    private fun shapeOf(name: String) = when (name) {
        "corner" -> longArrayOf(1, 3, 256, 256)
        "ocr_det" -> longArrayOf(1, 3, 768, 288)
        else -> longArrayOf(1, 3, 48, 480)
    }

    private fun runOnce(env: OrtEnvironment, s: OrtSession, shape: LongArray): Long {
        val n = shape.fold(1L) { a, b -> a * b }.toInt()
        val t = SystemClock.elapsedRealtimeNanos()
        OnnxTensor.createTensor(env, FloatBuffer.wrap(FloatArray(n) { 0.5f }), shape).use { input ->
            s.run(mapOf(s.inputNames.first() to input)).use { }
        }
        return ms(t)
    }

    private fun median(n: Int, block: () -> Long): Long = LongArray(n) { block() }.sorted()[n / 2]

    @Test fun modelLoad() {
        val tEnv = SystemClock.elapsedRealtimeNanos()
        val env = OrtEnvironment.getEnvironment()
        Log.i(TAG, "ORT environment: ${ms(tEnv)} ms")

        for (name in listOf("corner", "ocr_det", "ocr_rec")) {
            val tRead = SystemClock.elapsedRealtimeNanos()
            val bytes = app.assets.open(assetOf(name)).use { it.readBytes() }
            Log.i(TAG, "$name: read asset ${bytes.size / 1024} KB in ${ms(tRead)} ms")
            val shape = shapeOf(name)

            fun variant(label: String, make: () -> OrtSession) {
                val t = SystemClock.elapsedRealtimeNanos()
                val s = make()
                val open = ms(t)
                val first = runOnce(env, s, shape)
                val warm = median(5) { runOnce(env, s, shape) }
                s.close()
                Log.i(TAG, "$name | $label | open $open ms | first run $first ms | warm run $warm ms")
            }

            fun opts(level: OrtSession.SessionOptions.OptLevel, threads: Int = 2) =
                OrtSession.SessionOptions().apply { setIntraOpNumThreads(threads); setOptimizationLevel(level) }

            variant("ALL (current)") { env.createSession(bytes, opts(OrtSession.SessionOptions.OptLevel.ALL_OPT)) }
            variant("EXTENDED") { env.createSession(bytes, opts(OrtSession.SessionOptions.OptLevel.EXTENDED_OPT)) }
            variant("BASIC") { env.createSession(bytes, opts(OrtSession.SessionOptions.OptLevel.BASIC_OPT)) }
            variant("ALL 4 threads") { env.createSession(bytes, opts(OrtSession.SessionOptions.OptLevel.ALL_OPT, 4)) }

            // Optimised model saved once (ORT format), then loaded with no further optimisation.
            for ((lvl, tag) in listOf(OrtSession.SessionOptions.OptLevel.ALL_OPT to "all", OrtSession.SessionOptions.OptLevel.EXTENDED_OPT to "ext")) {
                val ort = File(dir, "$name-$tag.ort")
                val tSave = SystemClock.elapsedRealtimeNanos()
                env.createSession(bytes, opts(lvl).apply {
                    setOptimizedModelFilePath(ort.path)
                    addConfigEntry("session.save_model_format", "ORT")
                }).close()
                Log.i(TAG, "$name | save optimised $tag .ort (${ort.length() / 1024} KB) in ${ms(tSave)} ms")
                variant("cached $tag .ort from file") {
                    env.createSession(ort.path, opts(OrtSession.SessionOptions.OptLevel.NO_OPT).apply {
                        addConfigEntry("session.load_model_format", "ORT")
                    })
                }
                val ortBytes = ort.readBytes()
                variant("cached $tag .ort from bytes") {
                    env.createSession(ortBytes, opts(OrtSession.SessionOptions.OptLevel.NO_OPT).apply {
                        addConfigEntry("session.load_model_format", "ORT")
                    })
                }
            }
        }
    }

    /** Where the first detect / first OCR after launch spend their time, step by step. */
    @Test fun coldPath() {
        fun <T> step(label: String, block: () -> T): T {
            val t = SystemClock.elapsedRealtimeNanos(); val r = block(); Log.i(TAG, "cold | $label | ${ms(t)} ms"); return r
        }
        val detector = step("new DocumentDetector") { com.james.plainpage.scan.DocumentDetector(app) }
        step("ORT env") { com.james.plainpage.ml.Ort.env }
        step("corner session (modelAvailable)") { detector.modelAvailable }
        step("detector.warmUp") { detector.warmUp() }
        val tiny = android.graphics.Bitmap.createBitmap(64, 64, android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(-1) }
        step("detect(tiny) #1") { detector.detect(tiny) }
        step("detect(tiny) #2") { detector.detect(tiny) }
        val photo = android.graphics.BitmapFactory.decodeStream(InstrumentationRegistry.getInstrumentation().context.assets.open("invoice_photo.jpg"))
        step("detect(photo) #1") { detector.detect(photo) }
        step("detect(photo) #2") { detector.detect(photo) }
        val ocr = com.james.plainpage.ocr.OcrEngine(app)
        step("ocr.available (both sessions)") { ocr.available }
        step("ocr.warmUp") { ocr.warmUp() }
        step("ocr.recognize(tiny)") { ocr.recognize(tiny) }
    }

    /** First-run cost of new input shapes: the straighten decision repeated on one page. */
    @Test fun repeatDecide() {
        val ocr = com.james.plainpage.ocr.OcrEngine(app)
        ocr.warmUp()
        val st = com.james.plainpage.scan.AutoStraightener(ocr)
        val photo = android.graphics.BitmapFactory.decodeStream(InstrumentationRegistry.getInstrumentation().context.assets.open("invoice_photo.jpg"))
        val det = com.james.plainpage.scan.DocumentDetector(app).detect(photo)!!
        val flat = com.james.plainpage.scan.ScanPipeline.flatten(photo, det.quad, 0)
        repeat(6) { i ->
            val t = SystemClock.elapsedRealtimeNanos(); st.decide(flat); Log.i(TAG, "decide #$i | ${ms(t)} ms")
        }
        repeat(4) { i ->
            val t = SystemClock.elapsedRealtimeNanos(); ocr.uprightScores(flat); Log.i(TAG, "uprightScores #$i | ${ms(t)} ms")
        }
        val ocrIn = com.james.plainpage.scan.ScanPipeline.ocrFromFlat(flat)
        for (k in listOf(1, 2, 3, 4, 1, 2, 3, 4)) {
            com.james.plainpage.ocr.OcrEngine.lineWorkers = k
            val times = LongArray(5) { val t = SystemClock.elapsedRealtimeNanos(); ocr.recognize(ocrIn); ms(t) }.sorted()
            Log.i(TAG, "recognize lineWorkers=$k | median ${times[2]} ms | $times")
        }
        com.james.plainpage.ocr.OcrEngine.lineWorkers = 2
        // Detection alone (the first half of recognize), at full OCR size.
        val m = com.james.plainpage.ocr.OcrEngine::class.java.getDeclaredMethod("detect", ai.onnxruntime.OrtSession::class.java, android.graphics.Bitmap::class.java, Int::class.javaPrimitiveType)
        m.isAccessible = true
        val detF = com.james.plainpage.ocr.OcrEngine::class.java.getDeclaredField("det" + "$" + "delegate").apply { isAccessible = true }
        val detS = (detF.get(ocr) as Lazy<*>).value
        val dt = LongArray(5) { val t = SystemClock.elapsedRealtimeNanos(); m.invoke(ocr, detS, ocrIn, 960); ms(t) }.sorted()
        Log.i(TAG, "text detection alone (960) | median ${dt[2]} ms")
    }

    /** Where one live camera frame's detection spends its time. */
    @Test fun liveFrame() {
        val detector = com.james.plainpage.scan.DocumentDetector(app)
        detector.warmUp()
        val photo = android.graphics.BitmapFactory.decodeStream(InstrumentationRegistry.getInstrumentation().context.assets.open("invoice_photo.jpg"))
        val frame = android.graphics.Bitmap.createScaledBitmap(photo, 480, 640, true)
        fun t(label: String, block: () -> Unit) {
            repeat(5) { block() }
            val v = LongArray(15) { val t0 = SystemClock.elapsedRealtimeNanos(); block(); (SystemClock.elapsedRealtimeNanos() - t0) / 1000 }.sorted()
            Log.i(TAG, "live | $label | median ${v[7] / 1000.0} ms")
        }
        t("whole detect(live)") { detector.detect(frame, live = true) }
        t("rotate 90 (frame upright)") { com.james.plainpage.scan.ImageIO.rotate(frame, 90).recycle() }
        t("grayThumb 192") { com.james.plainpage.scan.ImageIO.grayThumb(frame, 192) }
        val (g, w, h) = com.james.plainpage.scan.ImageIO.grayThumb(frame, 192)
        t("edge gradient") { com.james.plainpage.scan.core.EdgeSupport.gradient(g, w, h) }
        t("classic detector") { com.james.plainpage.scan.core.ClassicCornerDetector.detect(g, w, h) }
        t("smoothScale 256") { com.james.plainpage.scan.ImageIO.smoothScale(frame, 256, 256).recycle() }
        t("model path (detectModelOnly)") { detector.detectModelOnly(frame) }
    }

    /** Inference speed of each model under different threading set-ups (warm runs). */
    @Test fun threading() {
        val env = OrtEnvironment.getEnvironment()
        for (name in listOf("corner", "ocr_det", "ocr_rec")) {
            val bytes = app.assets.open(assetOf(name)).use { it.readBytes() }
            val shape = shapeOf(name)
            fun v(label: String, make: () -> OrtSession.SessionOptions) {
                runCatching {
                    env.createSession(bytes, make()).use { s ->
                        repeat(3) { runOnce(env, s, shape) }
                        val warm = median(9) { runOnce(env, s, shape) }
                        Log.i(TAG, "threads | $name | $label | warm $warm ms")
                    }
                }.onFailure { Log.i(TAG, "threads | $name | $label | failed: $it") }
            }
            fun base(t: Int) = OrtSession.SessionOptions().apply { setIntraOpNumThreads(t); setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT) }
            for (t in listOf(1, 2, 3, 4, 6)) v("$t threads") { base(t) }
            v("2 threads, no spinning") { base(2).apply { addConfigEntry("session.intra_op.allow_spinning", "0") } }
            v("2 threads, worker on core 7") { base(2).apply { addConfigEntry("session.intra_op_thread_affinities", "8") } }
            // XNNPACK was tried too (Dec 2026, Unisoc T612-class phone): no faster on the corner model,
            // slower on text detection, and it crashed the process on the text recogniser.
        }
    }

    /**
     * Inference speed of model files pushed to the app's external files, folder "q" (for comparing
     * variants such as int8 builds). The file name's start says which model it is.
     */
    @Test fun pushedModels() {
        val env = OrtEnvironment.getEnvironment()
        val files = File(app.getExternalFilesDir(null), "q").listFiles { f -> f.name.endsWith(".onnx") }.orEmpty().sortedBy { it.name }
        for (f in files) {
            val name = when { f.name.startsWith("corner") -> "corner"; f.name.startsWith("ocr_det") -> "ocr_det"; else -> "ocr_rec" }
            runCatching {
                val t = SystemClock.elapsedRealtimeNanos()
                env.createSession(f.path, OrtSession.SessionOptions().apply {
                    setIntraOpNumThreads(2); setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                }).use { s ->
                    val open = ms(t)
                    val shapes = if (name == "ocr_det") listOf(longArrayOf(1, 3, 960, 768)) else if (name == "ocr_rec") listOf(longArrayOf(1, 3, 48, 480), longArrayOf(1, 3, 48, 160)) else listOf(shapeOf(name))
                    val r = shapes.joinToString(" · ") { sh ->
                        repeat(2) { runOnce(env, s, sh) }
                        "${sh.last()}w ${median(7) { runOnce(env, s, sh) }} ms"
                    }
                    Log.i(TAG, "pushed | ${f.name} | open $open ms | warm $r")
                }
            }.onFailure { Log.i(TAG, "pushed | ${f.name} | failed: $it") }
        }
    }

    companion object { private const val TAG = "Bench" }
}
