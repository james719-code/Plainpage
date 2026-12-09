package com.james.plainpage

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.james.plainpage.export.PdfPage
import com.james.plainpage.export.PdfText
import com.james.plainpage.export.PdfWriter
import com.james.plainpage.ocr.OcrEngine
import com.james.plainpage.scan.AutoStraightener
import com.james.plainpage.scan.DocumentDetector
import com.james.plainpage.scan.ImageIO
import com.james.plainpage.scan.ScanPipeline
import com.james.plainpage.scan.core.FilterType
import com.james.plainpage.scan.core.Quad
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Times every stage of the scan pipeline on this device, the way the app runs it.
 *
 * Photos: phone paths passed with `-e photos` (comma-separated, e.g. in DCIM), else the bundled
 * test invoice. They are copied in with the test runner's shell access, so the app needs no
 * storage permission. Results go to logcat (tag "Bench") and to bench/results.md in the app's
 * external files; the finished pages and recognised text are saved next to it.
 *
 *   adb shell am instrument -w -e class com.james.plainpage.BenchmarkInstrumentedTest \
 *       -e photos /sdcard/DCIM/Camera/IMG_1.jpg,/sdcard/DCIM/Camera/IMG_2.jpg \
 *       com.james.plainpage.test/androidx.test.runner.AndroidJUnitRunner
 *
 * Not a pass/fail test: it only fails if the pipeline itself throws.
 */
@RunWith(AndroidJUnit4::class)
class BenchmarkInstrumentedTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext
    private val testAssets = InstrumentationRegistry.getInstrumentation().context.assets
    private val dir = File(app.getExternalFilesDir(null), "bench").apply { mkdirs() }
    private val out = File(dir, "out").apply { mkdirs() }
    private val report = StringBuilder()

    private fun line(s: String = "") { report.appendLine(s); Log.i(TAG, s) }

    /** Runs [block] [n] times and returns the median wall time in ms, plus the last result. */
    private fun <T> time(n: Int, block: () -> T): Pair<Long, T> {
        val ms = LongArray(n)
        var r: T? = null
        repeat(n) { i ->
            val prev = r
            val t = SystemClock.elapsedRealtimeNanos()
            r = block()
            ms[i] = (SystemClock.elapsedRealtimeNanos() - t) / 1_000_000
            // Only the last result is used; free earlier full-size bitmaps as we go.
            if (prev is Bitmap && prev !== r) prev.recycle()
        }
        ms.sort()
        @Suppress("UNCHECKED_CAST")
        return ms[n / 2] to (r as T)
    }

    private fun once(block: () -> Unit): Long {
        val t = SystemClock.elapsedRealtimeNanos(); block(); return (SystemClock.elapsedRealtimeNanos() - t) / 1_000_000
    }

    /** Copies a file the shell can read (e.g. in DCIM) into the app's folder. */
    private fun copyAsShell(path: String): File? {
        val dest = File(dir, path.substringAfterLast('/'))
        val pfd = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("cat $path")
        android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd).use { i -> dest.outputStream().use { i.copyTo(it) } }
        return dest.takeIf { it.length() > 0 }
    }

    @Test fun benchmark() {
        val photos = InstrumentationRegistry.getArguments().getString("photos").orEmpty()
            .split(',').filter { it.isNotBlank() }.mapNotNull { copyAsShell(it.trim()) }
            .ifEmpty { listOf(File(dir, "invoice_photo.jpg").also { f -> testAssets.open("invoice_photo.jpg").use { i -> f.outputStream().use { i.copyTo(it) } } }) }

        line("# Plainpage benchmark")
        line()
        line("Device: ${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})" +
            (if (Build.VERSION.SDK_INT >= 31) " · SoC ${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL}" else "") +
            " · ${Runtime.getRuntime().availableProcessors()} cores · app build ${BuildConfig.VERSION_NAME}")
        line()

        // Cold start: model files loaded into ONNX Runtime on first use.
        val detector = DocumentDetector(app)
        val ocr = OcrEngine(app)
        val straightener = AutoStraightener(ocr)
        val tiny = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(-1) }
        val coldDetector = once { detector.warmUp(); detector.detect(tiny) }
        val coldOcr = once { ocr.recognize(tiny) }
        line("Cold start (first use after launch): corner model ${coldDetector} ms · text models ${coldOcr} ms")
        line()

        for (photo in photos) {
            val name = photo.nameWithoutExtension
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(photo.path, o)
            line("## ${photo.name} (${o.outWidth}×${o.outHeight}, ${photo.length() / 1024} KB)")
            line()

            val (decode, src) = time(5) { ImageIO.decodeFile(photo, 3200, applyExif = true)!! }
            val (detect, det) = time(5) { detector.detect(src) }
            val quad = det?.quad ?: Quad.full()
            val small = ImageIO.smoothScale(src, 640, (640f * src.height / src.width).toInt())
            val (live, _) = time(9) { detector.detect(small, live = true) }
            val (flatten, flat) = time(5) { ScanPipeline.flatten(src, quad, 0) }
            val (decide, d) = time(3) { straightener.decide(flat) }
            // Where the straighten time goes (same steps as AutoStraightener.decide).
            val sc = 1400f / maxOf(flat.width, flat.height)
            val chk = if (sc < 1f) ImageIO.smoothScale(flat, (flat.width * sc).toInt(), (flat.height * sc).toInt()) else flat
            val (tAnalyze, st) = time(3) { val (g, w, h) = ImageIO.grayThumb(chk, 900); com.james.plainpage.scan.core.Straighten.analyze(g, w, h) }
            val (tTurn, cand) = time(3) { ScanPipeline.deskew(ImageIO.rotate(chk, 90 * st.quarterTurns), st.skew) }
            val (tUpright, scores) = time(3) { ocr.uprightScores(cand) }
            val (tBend, _) = time(3) { val (g, w, h) = ImageIO.grayThumb(cand, 900); com.james.plainpage.scan.core.Straighten.bend(g, w, h) }
            // Does it still find "up" when the page is turned? Expected extra turns undo the turn.
            val orient = listOf(0, 90, 180, 270).map { turn ->
                val shot = ImageIO.rotate(flat, turn)
                val t0 = SystemClock.elapsedRealtime()
                val got = straightener.decide(shot).extraTurns
                val ms = SystemClock.elapsedRealtime() - t0
                if (shot !== flat) shot.recycle()
                val want = (((360 - turn) % 360) / 90 + d.extraTurns) % 4
                Triple(turn, got == want, ms)
            }
            val upright = ImageIO.rotate(flat, 90 * d.extraTurns)
            val finishMs = FilterType.entries.associateWith { f ->
                time(5) { ScanPipeline.finish(upright, f, d.skew, d.bend) }.also { (_, b) ->
                    ImageIO.saveJpeg(b, File(out, "${name}_${f.name.lowercase()}.jpg"), 88)
                }
            }
            val enhanced = finishMs.getValue(FilterType.ENHANCED).second
            // The real "Keep -> page ready" pass: straighten decision and filter side by side.
            val (pass, _) = time(3) {
                kotlinx.coroutines.runBlocking { com.james.plainpage.scan.FinishPass.run(flat, FilterType.ENHANCED, 0f, emptyList(), straightener) }
                    .also { if (it.flat !== flat) it.flat.recycle() }.page
            }
            val (save, _) = time(5) { ImageIO.saveJpeg(enhanced, File(out, "${name}_save.jpg"), 88) }
            val saved = File(out, "${name}_save.jpg")
            val (copy, _) = time(5) { saved.copyTo(File(out, "${name}_copy.jpg"), overwrite = true) }
            val (ocrPrep, ocrIn) = time(3) { ScanPipeline.ocrFromFlat(upright, d.skew, d.bend) }
            val (read, result) = time(3) { ocr.recognize(ocrIn) }
            File(out, "${name}_text.txt").writeText(result?.text.orEmpty())
            val (pdf, pdfBytes) = time(3) {
                val jpeg = saved.readBytes()
                val pw = 595f; val ph = 842f; val m = 18f
                val s = minOf((pw - 2 * m) / enhanced.width, (ph - 2 * m) / enhanced.height)
                val w = enhanced.width * s; val h = enhanced.height * s; val x = (pw - w) / 2; val y = (ph - h) / 2
                val words = result?.words.orEmpty().map { wd ->
                    val bh = (wd.box.b - wd.box.t) * h
                    PdfText(wd.text, x + wd.box.l * w, y + (1 - wd.box.b) * h + bh * 0.28f, bh * 0.62f, (wd.box.r - wd.box.l) * w)
                }
                File(out, "$name.pdf").also { f -> f.outputStream().buffered().use { PdfWriter.write(listOf(PdfPage(jpeg, enhanced.width, enhanced.height, pw, ph, x, y, w, h, words)), it, name) } }.length()
            }

            val f = finishMs.mapValues { it.value.first }
            line("Found page: ${det?.source ?: "none (whole photo)"}, confidence ${"%.2f".format(det?.confidence ?: 0f)} · " +
                "page ${upright.width}×${upright.height} · turned ${d.extraTurns * 90}°, skew ${"%.1f".format(d.skew)}° · " +
                "${result?.words?.size ?: 0} words read · PDF ${pdfBytes / 1024} KB")
            line()
            line("| Stage | Median |")
            line("|---|---:|")
            line("| Open photo (decode to 3200 px, EXIF) | $decode ms |")
            line("| Find page corners (full photo) | $detect ms |")
            line("| Live outline, one 640 px camera frame | $live ms (≈ ${if (live > 0) 1000 / live else 0} fps) |")
            line("| Flatten (perspective warp) | $flatten ms |")
            line("| Auto-straighten decision | $decide ms |")
            line("| · line angles (projection profiles) | $tAnalyze ms |")
            line("| · turn + deskew check image | $tTurn ms |")
            line("| · upright check with the text models | $tUpright ms (scores $scores) |")
            line("| · curl (bend) measurement | $tBend ms |")
            line("| Page turned 0/90/180/270° → comes out upright | " +
                orient.joinToString(" · ") { (t, ok, ms) -> "$t° ${if (ok) "yes" else "**no**"} ${ms} ms" } + " |")
            FilterType.entries.forEach { line("| Filter: ${it.name.lowercase()} | ${f.getValue(it)} ms |") }
            line("| Finish pass: filter + straighten together | $pass ms |")
            line("| Save page JPEG | $save ms |")
            line("| Prepare text image | $ocrPrep ms |")
            line("| Read text (OCR) | $read ms |")
            line("| Build searchable PDF (A4) | $pdf ms |")
            line()

            // What the person waits for, before and after this change.
            val e = f.getValue(FilterType.ENHANCED)
            val oldFirst = decode + flatten + e + save
            val oldSecond = decode + flatten + decide + (if (d.extraTurns != 0 || d.skew != 0f || d.bend.isNotEmpty()) decode + flatten + e + save else 0)
            val newOnce = decode + flatten + pass + save
            line("| What you wait for | Before | Now |")
            line("|---|---:|---:|")
            line("| Tap Keep → page ready | $oldFirst ms, then a 2nd spinner for $oldSecond ms | $newOnce ms, one step |")
            line("| Switch filter (first time) | ${decode + flatten + e + save} ms | ${e + save} ms (flat page cached) |")
            line("| Switch back to a filter already seen | ${decode + flatten + e + save} ms | $copy ms (result cached) |")
            line("| Text searchable after page is ready | ${ocrPrep + read} ms in the background | same |")
            line()

            listOf(src, small, flat, ocrIn).forEach { if (!it.isRecycled) it.recycle() }
            if (upright !== flat) upright.recycle()
            finishMs.values.forEach { it.second.recycle() }
        }
        File(dir, "results.md").writeText(report.toString())
    }

    companion object { private const val TAG = "Bench" }
}
