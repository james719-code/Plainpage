package com.james.plainpage

import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.james.plainpage.data.DocumentRepository
import com.james.plainpage.ocr.OcrEngine
import com.james.plainpage.scan.DocumentDetector
import com.james.plainpage.scan.ImageIO
import com.james.plainpage.scan.core.FilterType
import com.james.plainpage.scan.core.Pt
import com.james.plainpage.scan.core.Quad
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * The crop screen's "Keep": the page rendered early (while the crop screen is open) must be the
 * same, byte for byte, as one rendered after Keep, and moving the corners must still render the
 * new crop. Timings go to logcat, tag "Bench".
 */
@RunWith(AndroidJUnit4::class)
class KeepInstrumentedTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext
    private val testAssets = InstrumentationRegistry.getInstrumentation().context.assets

    private fun photoFile(): File =
        File(app.cacheDir, "keep-${System.nanoTime()}.jpg").also { f -> testAssets.open("invoice_photo.jpg").use { i -> f.outputStream().use { i.copyTo(it) } } }

    @Test fun earlyRenderMatchesAndIsUsed() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val ocr = OcrEngine(app).apply { warmUp() }
        val repo = DocumentRepository(app, scope, ocr)
        repo.load()
        val detector = DocumentDetector(app).apply { warmUp() }
        val quad = ImageIO.decodeFile(photoFile(), 1600, applyExif = true)!!.let { detector.detect(it)!!.quad }
        val doc = repo.createDocument("keep test")

        // Keep straight away (no early render to use yet: it is waited for), after a look at the
        // crop screen (early render done), and with the corners moved (rendered after Keep).
        suspend fun keep(lookMs: Long, moved: Quad?): Pair<Long, ByteArray> {
            val page = repo.addPageForReview(doc.id, photoFile(), quad, FilterType.ENHANCED)
            if (lookMs > 0) delay(lookMs)
            val t = SystemClock.elapsedRealtime()
            repo.finishPage(doc.id, page.id, moved)
            val ms = SystemClock.elapsedRealtime() - t
            assertFalse(page.id in repo.rendering.value)
            return ms to repo.pageFile(doc.id, page.id).readBytes()
        }

        val (instant, a) = keep(0, null)
        val (looked, b) = keep(2500, null)
        val shifted = Quad(Pt(quad.tl.x + 0.02f, quad.tl.y), quad.tr, quad.br, quad.bl)
        val (moved, c) = keep(2500, shifted)
        // Reference: the same page rendered the old way, with no early render at all.
        val ref = repo.addPage(doc.id, ImageIO.decodeFile(photoFile(), 3200, applyExif = true)!!, quad, FilterType.ENHANCED)
        val r = repo.pageFile(doc.id, ref.id).readBytes()

        Log.i(TAG, "Keep → page ready: tapped at once $instant ms · after a look $looked ms · corners moved $moved ms")
        assertArrayEquals("early render differs from a normal render", r, b)
        assertArrayEquals("waited-for early render differs", r, a)
        assertFalse("moved corners must give a different page", r.contentEquals(c))
        val pages = repo.doc(doc.id)!!.pages
        assertEquals(shifted, pages[2].quad)
        assertEquals(pages[3].rotation, pages[1].rotation)
        assertEquals(pages[3].skew, pages[1].skew)
        repo.deleteDocument(doc.id)
        scope.cancel()
    }

    companion object { private const val TAG = "Bench" }
}
