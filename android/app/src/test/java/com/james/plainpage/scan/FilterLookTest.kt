package com.james.plainpage.scan

import com.james.plainpage.scan.core.ClassicCornerDetector
import com.james.plainpage.scan.core.Filters
import com.james.plainpage.scan.core.FilterType
import com.james.plainpage.scan.core.Straighten
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.security.MessageDigest
import javax.imageio.ImageIO
import kotlin.random.Random

/**
 * Every filter's exact output, the text-reader image, the box blur and the line analysis, as
 * fingerprints, checked against src/test/resources/filter-fingerprints.txt. A speed-up must not
 * change a single pixel; this fails if it does.
 *
 * Changing a look on purpose: bump [Filters.LOOK_VERSION], then rewrite the file with
 *   ./gradlew testDebugUnitTest --tests '*FilterLookTest*' -PupdateFingerprints
 */
class FilterLookTest {
    private fun md(a: IntArray): String {
        val d = MessageDigest.getInstance("SHA-256")
        val b = java.nio.ByteBuffer.allocate(a.size * 4); b.asIntBuffer().put(a); d.update(b.array())
        return d.digest().take(8).joinToString("") { "%02x".format(it) }
    }

    @Test fun outputIsUnchanged() {
        val img = ImageIO.read(File("src/androidTest/assets/invoice_photo.jpg"))
        val inputs = mutableListOf<Triple<String, IntArray, Pair<Int, Int>>>()
        inputs += Triple("invoice", img.getRGB(0, 0, img.width, img.height, null, 0, img.width), img.width to img.height)
        val small = java.awt.image.BufferedImage(600, 800, java.awt.image.BufferedImage.TYPE_INT_RGB).also { it.createGraphics().drawImage(img, 0, 0, 600, 800, null) }
        inputs += Triple("small", small.getRGB(0, 0, 600, 800, null, 0, 600), 600 to 800)
        val rnd = Random(3)
        for ((w, h) in listOf(7 to 5, 9 to 300, 1 to 40, 300 to 3, 8 to 8, 1501 to 40)) {
            inputs += Triple("rand${w}x$h", IntArray(w * h) { (0xFF shl 24) or rnd.nextInt(0x1000000) }, w to h)
        }
        val out = StringBuilder()
        for ((name, px, size) in inputs) {
            val (w, h) = size
            for (f in FilterType.entries) out.appendLine("$name ${f.name} ${md(Filters.apply(f, px.copyOf(), w, h))}")
            out.appendLine("$name OCR ${md(Filters.ocrInput(px.copyOf(), w, h))}")
            val g = IntArray(px.size) { Filters.luma(px[it]) }
            for (r in listOf(1, 2, 4, 22, 60)) out.appendLine("$name box$r ${md(ClassicCornerDetector.boxBlur(g, w, h, r))}")
            if (w >= 32 && h >= 32) {
                out.appendLine("$name analyze ${Straighten.analyze(g, w, h)}")
                out.appendLine("$name bend ${Straighten.bend(g, w, h).toList()}")
            }
        }
        val expected = File("src/test/resources/filter-fingerprints.txt")
        if (System.getProperty("updateFingerprints") != null) { expected.writeText(out.toString()); return }
        assertEquals("A filter's output changed (see the class comment if that was intended)", expected.readText(), out.toString())
    }
}
