package com.james.plainpage

import android.graphics.BitmapFactory
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.james.plainpage.ocr.OcrEngine
import com.james.plainpage.scan.AutoStraightener
import com.james.plainpage.scan.DocumentDetector
import com.james.plainpage.scan.ImageIO
import com.james.plainpage.scan.ScanPipeline
import com.james.plainpage.scan.core.FilterType
import com.james.plainpage.scan.core.Quad
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Auto-straighten on a real device: the invoice photo taken sideways / upside down, and a page
 * photographed tilted with no visible edges, must all come out upright and readable.
 */
@RunWith(AndroidJUnit4::class)
class StraightenInstrumentedTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext
    private val testAssets = InstrumentationRegistry.getInstrumentation().context.assets
    private val detector = DocumentDetector(app)
    private val ocr = OcrEngine(app)
    private val straightener = AutoStraightener(ocr)

    private fun photo() = testAssets.open("invoice_photo.jpg").use { BitmapFactory.decodeStream(it) }

    private fun readsInvoice(text: String) =
        listOf("INVOICE", "Northwind", "321.50").all { text.contains(it, ignoreCase = true) }

    @Test fun photoTakenSidewaysOrUpsideDownComesOutUpright() {
        for (turn in listOf(0, 90, 180, 270)) {
            val shot = ImageIO.rotate(photo(), turn)
            val quad = detector.detect(shot)?.quad ?: Quad.full()
            val flat = ScanPipeline.geometry(shot, quad, 0, 0f)
            val t = SystemClock.elapsedRealtime()
            val d = straightener.decide(flat)
            Log.i(TAG, "photo turned $turn°: $d in ${SystemClock.elapsedRealtime() - t} ms")
            // Undoing a clockwise turn of `turn` needs (360 - turn) more degrees.
            assertEquals("photo turned $turn°", ((360 - turn) % 360) / 90, d.extraTurns)
            val page = ScanPipeline.render(shot, quad, 90 * d.extraTurns, FilterType.ENHANCED, d.skew)
            val text = ocr.recognize(page)!!.text
            assertTrue("photo turned $turn° should read upright, got: $text", readsInvoice(text))
        }
    }

    @Test fun tiltedPageWithoutEdgesIsLevelled() {
        // The flattened invoice, then turned 7° as if shot crooked and kept as the full photo.
        val src = photo()
        val quad = detector.detect(src)?.quad ?: Quad.full()
        val flat = ScanPipeline.geometry(src, quad, 0, 0f)
        for (tilt in listOf(7f, -5f)) {
            val crooked = ScanPipeline.deskew(flat, tilt)
            val d = straightener.decide(crooked)
            Log.i(TAG, "tilted $tilt°: $d")
            assertEquals("tilted $tilt°", 0, d.extraTurns)
            assertEquals("tilted $tilt°", -tilt, d.skew, 0.6f)
            val fixed = ScanPipeline.deskew(crooked, d.skew)
            assertTrue(readsInvoice(ocr.recognize(fixed)!!.text))
        }
    }

    companion object { private const val TAG = "StraightenTest" }
}
