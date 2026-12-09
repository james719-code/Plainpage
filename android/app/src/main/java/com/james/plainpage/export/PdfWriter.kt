package com.james.plainpage.export

import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/** Invisible, selectable text placed over the page image. Coordinates in points, origin bottom-left. */
class PdfText(val text: String, val x: Float, val baseline: Float, val size: Float, val width: Float)

class PdfPage(
    val jpeg: ByteArray,
    val imageWidth: Int,
    val imageHeight: Int,
    val pageWidth: Float,
    val pageHeight: Float,
    /** Where the image is drawn on the page: x, y (bottom-left), width, height, in points. */
    val imageX: Float, val imageY: Float, val imageW: Float, val imageH: Float,
    val text: List<PdfText> = emptyList(),
)

/**
 * A minimal PDF 1.4 writer: JPEG pages embedded as-is (DCTDecode, so no re-compression) plus an
 * invisible text layer (render mode 3) that makes the scan searchable and selectable.
 */
object PdfWriter {

    fun write(pages: List<PdfPage>, out: OutputStream, title: String) {
        val w = CountingStream(out)
        val offsets = ArrayList<Long>()
        fun obj(n: Int, body: () -> Unit) {
            while (offsets.size < n) offsets += 0L
            offsets[n - 1] = w.count
            w.ascii("$n 0 obj\n"); body(); w.ascii("\nendobj\n")
        }
        val pageBase = 5
        val pageIds = pages.indices.map { pageBase + it * 3 }

        w.ascii("%PDF-1.4\n"); w.bytes(byteArrayOf('%'.code.toByte(), 0xE2.toByte(), 0xE3.toByte(), 0xCF.toByte(), 0xD3.toByte(), '\n'.code.toByte()))
        obj(1) { w.ascii("<< /Type /Catalog /Pages 2 0 R >>") }
        obj(2) { w.ascii("<< /Type /Pages /Count ${pages.size} /Kids [${pageIds.joinToString(" ") { "$it 0 R" }}] >>") }
        obj(3) { w.ascii("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>") }
        obj(4) { w.ascii("<< /Producer (Plainpage) /Title "); w.bytes(pdfString(title)); w.ascii(" >>") }

        pages.forEachIndexed { i, p ->
            val id = pageIds[i]
            val content = contentStream(p)
            obj(id) {
                w.ascii(
                    "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 ${num(p.pageWidth)} ${num(p.pageHeight)}] " +
                        "/Resources << /Font << /F1 3 0 R >> /XObject << /Im0 ${id + 2} 0 R >> >> " +
                        "/Contents ${id + 1} 0 R >>"
                )
            }
            obj(id + 1) {
                w.ascii("<< /Length ${content.size} >>\nstream\n"); w.bytes(content); w.ascii("\nendstream")
            }
            obj(id + 2) {
                val cs = if (jpegComponents(p.jpeg) == 1) "/DeviceGray" else "/DeviceRGB"
                w.ascii(
                    "<< /Type /XObject /Subtype /Image /Width ${p.imageWidth} /Height ${p.imageHeight} " +
                        "/ColorSpace $cs /BitsPerComponent 8 /Filter /DCTDecode /Length ${p.jpeg.size} >>\nstream\n"
                )
                w.bytes(p.jpeg); w.ascii("\nendstream")
            }
        }

        val xref = w.count
        w.ascii("xref\n0 ${offsets.size + 1}\n0000000000 65535 f \n")
        for (o in offsets) w.ascii(String.format(java.util.Locale.ROOT, "%010d 00000 n \n", o))
        w.ascii("trailer\n<< /Size ${offsets.size + 1} /Root 1 0 R /Info 4 0 R >>\nstartxref\n$xref\n%%EOF\n")
        w.flush()
    }

    private fun contentStream(p: PdfPage): ByteArray {
        val b = ByteArrayOutputStream()
        fun a(s: String) = b.write(s.toByteArray(Charsets.US_ASCII))
        // Text first, image on top: the text stays selectable but can never show through.
        if (p.text.isNotEmpty()) {
            a("BT 3 Tr\n")
            for (t in p.text) {
                if (t.text.isBlank() || t.size <= 0f) continue
                val natural = helveticaWidth(t.text) * t.size / 1000f
                val scale = if (natural > 0f) (t.width / natural * 100f).coerceIn(10f, 1000f) else 100f
                a("/F1 ${num(t.size)} Tf ${num(scale)} Tz 1 0 0 1 ${num(t.x)} ${num(t.baseline)} Tm ")
                b.write(pdfString(t.text)); a(" Tj\n")
            }
            a("ET\n")
        }
        a("q ${num(p.imageW)} 0 0 ${num(p.imageH)} ${num(p.imageX)} ${num(p.imageY)} cm /Im0 Do Q\n")
        return b.toByteArray()
    }

    private val winAnsi: Charset = Charset.forName("windows-1252")

    /** Literal string in WinAnsi; unmappable characters become '?'. Non-ASCII bytes are octal-escaped. */
    internal fun pdfString(s: String): ByteArray {
        val enc = winAnsi.newEncoder()
            .onMalformedInput(CodingErrorAction.REPLACE)
            .onUnmappableCharacter(CodingErrorAction.REPLACE)
            .replaceWith(byteArrayOf('?'.code.toByte()))
        val bb: ByteBuffer = enc.encode(CharBuffer.wrap(s))
        val out = ByteArrayOutputStream()
        out.write('('.code)
        while (bb.hasRemaining()) {
            val v = bb.get().toInt() and 0xFF
            when {
                v == '('.code || v == ')'.code || v == '\\'.code -> { out.write('\\'.code); out.write(v) }
                v < 0x20 || v > 0x7E -> out.write(String.format(java.util.Locale.ROOT, "\\%03o", v).toByteArray(Charsets.US_ASCII))
                else -> out.write(v)
            }
        }
        out.write(')'.code)
        return out.toByteArray()
    }

    /** Number of colour components in a baseline/progressive JPEG (from its SOF marker); 3 if unknown. */
    internal fun jpegComponents(j: ByteArray): Int {
        var i = 2
        while (i + 9 < j.size) {
            if (j[i].toInt() and 0xFF != 0xFF) { i++; continue }
            val m = j[i + 1].toInt() and 0xFF
            if (m in 0xC0..0xC3 || m in 0xC5..0xC7 || m in 0xC9..0xCB || m in 0xCD..0xCF) return j[i + 9].toInt() and 0xFF
            if (m == 0xD8 || m == 0x01 || m in 0xD0..0xD7) { i += 2; continue }
            val len = ((j[i + 2].toInt() and 0xFF) shl 8) or (j[i + 3].toInt() and 0xFF)
            i += 2 + len
        }
        return 3
    }

    private fun num(f: Float): String {
        val r = Math.round(f * 100) / 100.0
        return if (r == Math.floor(r)) r.toLong().toString() else r.toString()
    }

    // Standard Helvetica advance widths (1/1000 em) for ASCII 32..126.
    private val HELV = intArrayOf(
        278, 278, 355, 556, 556, 889, 667, 191, 333, 333, 389, 584, 278, 333, 278, 278,
        556, 556, 556, 556, 556, 556, 556, 556, 556, 556, 278, 278, 584, 584, 584, 556,
        1015, 667, 667, 722, 722, 667, 611, 778, 722, 278, 500, 667, 556, 833, 722, 778,
        667, 778, 722, 667, 611, 722, 667, 944, 667, 667, 611, 278, 278, 278, 469, 556,
        333, 556, 556, 500, 556, 556, 278, 556, 556, 222, 222, 500, 222, 833, 556, 556,
        556, 556, 333, 500, 278, 556, 500, 722, 500, 500, 500, 334, 260, 334, 584
    )

    internal fun helveticaWidth(s: String): Int = s.sumOf { c ->
        val code = c.code
        if (code in 32..126) HELV[code - 32] else 556
    }

    private class CountingStream(val out: OutputStream) {
        var count = 0L
        fun bytes(b: ByteArray) { out.write(b); count += b.size }
        fun ascii(s: String) = bytes(s.toByteArray(Charsets.US_ASCII))
        fun flush() = out.flush()
    }
}
