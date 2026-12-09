package com.james.plainpage

import android.graphics.BitmapFactory
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.james.plainpage.data.PageSize
import com.james.plainpage.export.PdfPage
import com.james.plainpage.export.PdfText
import com.james.plainpage.export.PdfWriter
import com.james.plainpage.ocr.OcrEngine
import com.james.plainpage.scan.DocumentDetector
import com.james.plainpage.scan.ImageIO
import com.james.plainpage.scan.ScanPipeline
import com.james.plainpage.scan.core.FilterType
import com.james.plainpage.scan.core.Pt
import com.james.plainpage.scan.core.Quad
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * End-to-end check on a real device/emulator: ONNX corner model -> flatten -> enhance -> OCR -> PDF.
 * Uses a synthetic photo of a tilted invoice with a shadow (androidTest/assets/invoice_photo.jpg).
 */
@RunWith(AndroidJUnit4::class)
class PipelineInstrumentedTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext
    private val testAssets = InstrumentationRegistry.getInstrumentation().context.assets
    private val truth = Quad(Pt(0.1533f, 0.13f), Pt(0.86f, 0.165f), Pt(0.9067f, 0.9f), Pt(0.1067f, 0.86f))

    private fun photo() = testAssets.open("invoice_photo.jpg").use { BitmapFactory.decodeStream(it) }

    @Test fun modelFindsPageCorners() {
        val detector = DocumentDetector(app)
        assertTrue("corner model should load", detector.modelAvailable)
        val t0 = SystemClock.elapsedRealtime()
        val d = detector.detect(photo())
        Log.i(TAG, "detect ${SystemClock.elapsedRealtime() - t0} ms -> $d")
        assertNotNull(d)
        val err = d!!.quad.maxCornerDistance(truth)
        Log.i(TAG, "chosen ${d.source}, corner error $err (normalised)")
        assertTrue("corner error $err", err < 0.03f)

        assertTrue("edges should support the outline", d.edgeSupport > 0.6f)
        // For the record: the network alone, which misplaces one corner on this photo.
        val m = detector.detectModelOnly(photo())
        Log.i(TAG, "model only -> $m, error ${m?.quad?.maxCornerDistance(truth)}")
    }

    @Test fun flattenEnhanceOcrAndPdf() {
        val detector = DocumentDetector(app)
        val ocr = OcrEngine(app)
        val src = photo()
        val quad = detector.detect(src)?.quad ?: truth
        var t = SystemClock.elapsedRealtime()
        val page = ScanPipeline.render(src, quad, 0, FilterType.ENHANCED)
        Log.i(TAG, "render ${page.width}x${page.height} in ${SystemClock.elapsedRealtime() - t} ms")
        File(app.getExternalFilesDir(null), "test_page.jpg").also { ImageIO.saveJpeg(page, it, 88) }

        t = SystemClock.elapsedRealtime()
        val ocrInput = ScanPipeline.ocrImage(src, quad, 0)
        val result = ocr.recognize(ocrInput)
        Log.i(TAG, "ocr ${SystemClock.elapsedRealtime() - t} ms, ${result?.words?.size} words:\n${result?.text}")
        assertNotNull(result)
        val text = result!!.text
        listOf("INVOICE", "Invoice number", "2026-118", "Northwind", "321.50", "Thank you", "chair 1 ").forEach {
            assertTrue("missing '$it' in:\n$text", text.contains(it, ignoreCase = true))
        }

        // Searchable PDF with the same layout maths the exporter uses (A4, 18pt margin).
        val jpeg = ImageIO.jpegBytes(page, 85)
        val (pw, ph) = if (PageSize.A4 == PageSize.A4) 595f to 842f else 0f to 0f
        val s = minOf((pw - 36) / page.width, (ph - 36) / page.height)
        val w = page.width * s; val h = page.height * s; val x = (pw - w) / 2; val y = (ph - h) / 2
        val words = result.words.map { wd ->
            val bh = (wd.box.b - wd.box.t) * h
            PdfText(wd.text, x + wd.box.l * w, y + (1 - wd.box.b) * h + bh * 0.28f, bh * 0.62f, (wd.box.r - wd.box.l) * w)
        }
        val pdf = File(app.getExternalFilesDir(null), "test_scan.pdf")
        pdf.outputStream().use { PdfWriter.write(listOf(PdfPage(jpeg, page.width, page.height, pw, ph, x, y, w, h, words)), it, "Test invoice") }
        Log.i(TAG, "pdf ${pdf.length()} bytes at ${pdf.path}")
        assertTrue(pdf.length() > 10_000)
    }

    companion object { private const val TAG = "PlainpageTest" }
}
