package com.james.plainpage.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class PdfWriterTest {

    // Smallest useful fake JPEG header: SOI, SOF0 with 1 component, EOI.
    private val grayJpeg = byteArrayOf(
        0xFF.toByte(), 0xD8.toByte(),
        0xFF.toByte(), 0xC0.toByte(), 0x00, 0x0B, 0x08, 0x00, 0x10, 0x00, 0x10, 0x01, 0x01, 0x11, 0x00,
        0xFF.toByte(), 0xD9.toByte()
    )

    @Test fun writesValidXrefAndInvisibleText() {
        val page = PdfPage(
            grayJpeg, 16, 16, 595f, 842f, 24f, 24f, 547f, 794f,
            listOf(PdfText("Total (EUR) 12€", 50f, 700f, 12f, 120f))
        )
        val out = ByteArrayOutputStream()
        PdfWriter.write(listOf(page, page), out, "Receipt")
        val bytes = out.toByteArray()
        val s = String(bytes, Charsets.ISO_8859_1)
        assertTrue(s.startsWith("%PDF-1.4"))
        assertTrue(s.trimEnd().endsWith("%%EOF"))
        assertTrue("render mode 3", s.contains("BT 3 Tr"))
        assertTrue("escaped parens and euro as WinAnsi 0x80", s.contains("(Total \\(EUR\\) 12\\200)"))
        assertTrue(s.contains("/DeviceGray"))
        assertTrue(s.contains("/Count 2"))

        // Every xref entry must point at "N 0 obj".
        val startxref = s.substringAfterLast("startxref\n").trim().lines().first().toInt()
        val xref = s.substring(startxref).lines()
        val count = xref[1].split(" ")[1].toInt()
        for (n in 1 until count) {
            val off = xref[2 + n].substring(0, 10).toInt()
            assertTrue("object $n at $off", s.startsWith("$n 0 obj", off))
        }
        assertEquals(1 + 4 + 2 * 3, count)
    }

    @Test fun readsJpegComponentCount() {
        assertEquals(1, PdfWriter.jpegComponents(grayJpeg))
        assertEquals(3, PdfWriter.jpegComponents(byteArrayOf(0xFF.toByte(), 0xD8.toByte())))
    }
}
