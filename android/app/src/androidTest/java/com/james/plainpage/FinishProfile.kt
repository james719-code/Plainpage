package com.james.plainpage

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.james.plainpage.ocr.OcrEngine
import com.james.plainpage.scan.AutoStraightener
import com.james.plainpage.scan.DocumentDetector
import com.james.plainpage.scan.FinishPass
import com.james.plainpage.scan.ImageIO
import com.james.plainpage.scan.ScanPipeline
import com.james.plainpage.scan.core.FilterType
import com.james.plainpage.scan.core.Quad
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import java.nio.ByteBuffer
import java.security.MessageDigest

/**
 * Where the "Cleaning up the page…" wait goes, on a page the size the camera really gives
 * (the photo decoded to 3200 px, as the app does), plus a fingerprint of every filter's output so
 * a speed-up can be shown to change nothing.
 *
 *   adb shell am instrument -w -e class com.james.plainpage.FinishProfile \
 *       com.james.plainpage.test/androidx.test.runner.AndroidJUnitRunner
 *
 * `-e loop <seconds>` then repeats the whole clean-up for that long, for a CPU profiler to watch.
 * Results go to logcat, tag "Finish". Not a pass/fail test.
 */
@RunWith(AndroidJUnit4::class)
class FinishProfile {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext
    private val testAssets = InstrumentationRegistry.getInstrumentation().context.assets

    private fun line(s: String) = Log.i(TAG, s)

    private fun <T> time(n: Int, block: () -> T): Pair<Long, T> {
        val ms = LongArray(n)
        var r: T? = null
        repeat(n) { i ->
            val prev = r
            val t = SystemClock.elapsedRealtimeNanos()
            r = block()
            ms[i] = (SystemClock.elapsedRealtimeNanos() - t) / 1_000_000
            if (prev is Bitmap && prev !== r) prev.recycle()
        }
        ms.sort()
        @Suppress("UNCHECKED_CAST")
        return ms[n / 2] to (r as T)
    }

    private fun hash(b: Bitmap): String {
        val buf = ByteBuffer.allocate(b.byteCount)
        b.copyPixelsToBuffer(buf)
        val d = MessageDigest.getInstance("SHA-256").digest(buf.array())
        return "${b.width}x${b.height}:" + d.take(8).joinToString("") { "%02x".format(it) }
    }

    @Test fun profile() {
        val args = InstrumentationRegistry.getArguments()
        val loopSeconds = args.getString("loop")?.toIntOrNull() ?: 0
        val detector = DocumentDetector(app)
        val ocr = OcrEngine(app)
        val straightener = AutoStraightener(ocr)
        detector.warmUp(); ocr.warmUp()

        val photo = testAssets.open("invoice_photo.jpg").use { BitmapFactory.decodeStream(it) }
        // Phone photos are decoded to 3200 px on the long side before flattening.
        for ((label, src) in listOf(
            "test invoice (1500×2000)" to photo,
            "camera size (2400×3200)" to Bitmap.createScaledBitmap(photo, 2400, 3200, true),
        )) {
            val quad = detector.detect(src)?.quad ?: Quad.full()
            val flat = ScanPipeline.flatten(src, quad, 0)
            line("## $label → flat page ${flat.width}×${flat.height}")

            val (decide, d) = time(3) { straightener.decide(flat) }
            line("straighten decision alone: $decide ms (turns ${d.extraTurns}, skew ${d.skew})")
            val sc = 1400f / maxOf(flat.width, flat.height)
            val chk = if (sc < 1f) ImageIO.smoothScale(flat, (flat.width * sc).toInt(), (flat.height * sc).toInt()) else flat
            val (tChk, _) = time(3) { ImageIO.smoothScale(flat, (flat.width * sc).toInt(), (flat.height * sc).toInt()) }
            val (tUp, _) = time(3) { ocr.uprightScores(chk) }
            val (tLines, _) = time(3) { val (g, w, h) = ImageIO.grayThumb(chk, 900); com.james.plainpage.scan.core.Straighten.analyze(g, w, h) }
            val (tBend, _) = time(3) { val (g, w, h) = ImageIO.grayThumb(chk, 900); com.james.plainpage.scan.core.Straighten.bend(g, w, h) }
            line("· check image $tChk ms · upright check $tUp ms · line angles $tLines ms · curl $tBend ms")

            for (f in FilterType.entries) {
                val (tf, out) = time(3) { ScanPipeline.filterCopy(flat, f) }
                val (tl, lv) = time(3) { ScanPipeline.level(out.copy(Bitmap.Config.ARGB_8888, true), d.skew, d.bend) }
                line("filter ${f.name.lowercase()}: $tf ms · level $tl ms · output ${hash(lv)}")
                lv.recycle(); out.recycle()
            }
            args.getString("pools")?.split(',')?.mapNotNull { it.trim().toIntOrNull() }?.forEach { n ->
                val keep = FinishPass.filterPool
                FinishPass.filterPool = java.util.concurrent.ForkJoinPool(n)
                val (t, pg) = time(5) { runBlocking { FinishPass.run(flat, FilterType.ENHANCED, 0f, emptyList(), straightener) }.also { if (it.flat !== flat) it.flat.recycle() }.page }
                line("finish pass with $n filter threads: $t ms · output ${hash(pg)}")
                pg.recycle(); FinishPass.filterPool.shutdown(); FinishPass.filterPool = keep
            }
            val (pass, r) = time(3) { runBlocking { FinishPass.run(flat, FilterType.ENHANCED, 0f, emptyList(), straightener) }.also { if (it.flat !== flat) it.flat.recycle() }.page }
            line("FINISH PASS (enhanced + straighten together): $pass ms · output ${hash(r)}")
            r.recycle()

            // Text recognition, as the app runs it.
            val ocrIn = ScanPipeline.ocrFromFlat(flat, d.skew, d.bend)
            val (tOcr, words) = time(3) { ocr.recognize(ocrIn) }
            line("OCR one page: $tOcr ms · ${words?.words?.size} words")
            ocrIn.recycle()

            if (loopSeconds > 0 && src !== photo) {
                line("looping for ${loopSeconds}s")
                val end = SystemClock.elapsedRealtime() + loopSeconds * 1000L
                var n = 0
                while (SystemClock.elapsedRealtime() < end) {
                    runBlocking { FinishPass.run(flat, FilterType.ENHANCED, 0f, emptyList(), straightener) }.also { if (it.flat !== flat) it.flat.recycle() }.page.recycle()
                    n++
                }
                line("looped $n passes")
            }
            if (chk !== flat) chk.recycle()
            flat.recycle()
        }
    }

    private companion object { const val TAG = "Finish" }
}
