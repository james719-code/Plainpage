package com.james.plainpage.scan

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.james.plainpage.scan.core.Filters
import java.io.File
import java.io.InputStream
import kotlin.math.max
import kotlin.math.roundToInt

/** Bitmap decoding and encoding helpers. All functions block; call them off the main thread. */
object ImageIO {

    fun decodeFile(file: File, maxSide: Int, applyExif: Boolean = false): Bitmap? =
        decode({ file.inputStream() }, maxSide, applyExif)

    fun decodeUri(cr: ContentResolver, uri: Uri, maxSide: Int): Bitmap? =
        decode({ cr.openInputStream(uri) ?: error("Cannot open $uri") }, maxSide, true)

    private fun decode(open: () -> InputStream, maxSide: Int, applyExif: Boolean): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open().use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val raw = open().use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
        val orientation = if (applyExif) open().use {
            ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        } else ExifInterface.ORIENTATION_NORMAL
        orient(scaleDown(raw, maxSide), orientation)
    }.getOrNull()

    fun scaleDown(b: Bitmap, maxSide: Int): Bitmap {
        val m = max(b.width, b.height)
        if (m <= maxSide) return b
        val s = maxSide.toFloat() / m
        val out = Bitmap.createScaledBitmap(b, (b.width * s).roundToInt().coerceAtLeast(1), (b.height * s).roundToInt().coerceAtLeast(1), true)
        if (out !== b) b.recycle()
        return out
    }

    private fun orient(b: Bitmap, orientation: Int): Bitmap {
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { m.postRotate(90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { m.postRotate(270f); m.postScale(-1f, 1f) }
            else -> return b
        }
        val out = Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
        if (out !== b) b.recycle()
        return out
    }

    fun rotate(b: Bitmap, degrees: Int): Bitmap {
        if (degrees % 360 == 0) return b
        val m = Matrix().apply { postRotate(degrees.toFloat()) }
        return Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
    }

    /** Writes atomically so a crash never leaves a half-written page behind. */
    fun saveJpeg(b: Bitmap, file: File, quality: Int = 90) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, quality, it) }
        if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
    }

    /**
     * Keeps a JPEG exactly as it is (no decode, no re-encode: faster, and no quality lost) at
     * [file]. False, writing nothing, if it isn't a JPEG or is larger than [maxBytes]. EXIF stays
     * in the file, so read it back with `applyExif = true`.
     */
    fun copyJpeg(open: () -> InputStream, file: File, maxBytes: Long = MAX_ORIGINAL_BYTES): Boolean = runCatching {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        val ok = open().use copy@{ input ->
            val head = ByteArray(3)
            if (input.read(head) != 3 || head[0] != 0xFF.toByte() || head[1] != 0xD8.toByte() || head[2] != 0xFF.toByte()) return@copy false
            tmp.outputStream().use { out ->
                out.write(head)
                val buf = ByteArray(64 * 1024)
                var total = 3L
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > maxBytes) return@copy false
                    out.write(buf, 0, n)
                }
            }
            true
        }
        if (!ok) { tmp.delete(); return@runCatching false }
        tmp.renameTo(file) || (file.delete() && tmp.renameTo(file))
    }.getOrDefault(false)

    fun copyJpeg(cr: ContentResolver, uri: Uri, file: File): Boolean =
        copyJpeg({ cr.openInputStream(uri) ?: error("Cannot open $uri") }, file)

    /** Like [copyJpeg] for a file of ours that is no longer needed: moved when possible. */
    fun moveJpeg(src: File, file: File): Boolean {
        if (src.length() > MAX_ORIGINAL_BYTES) return false
        file.parentFile?.mkdirs()
        return src.renameTo(file) || copyJpeg({ src.inputStream() }, file).also { if (it) src.delete() }
    }

    /** Above this a photo is re-encoded at 3200 px instead of kept whole (a 100 MP shot, say). */
    private const val MAX_ORIGINAL_BYTES = 16L * 1024 * 1024

    fun jpegBytes(b: Bitmap, quality: Int): ByteArray =
        java.io.ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()

    fun pixels(b: Bitmap): IntArray = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }

    fun fromPixels(px: IntArray, w: Int, h: Int): Bitmap = Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)

    /**
     * Downscale without aliasing: halve repeatedly (each bilinear step averages 2x2), then do the
     * final resize. A single big bilinear step skips pixels and changes what the models see.
     */
    fun smoothScale(b: Bitmap, w: Int, h: Int): Bitmap {
        var cur = b
        while (cur.width / 2 >= w && cur.height / 2 >= h) {
            val next = Bitmap.createScaledBitmap(cur, cur.width / 2, cur.height / 2, true)
            if (cur !== b) cur.recycle()
            cur = next
        }
        if (cur.width == w && cur.height == h) return cur
        val out = Bitmap.createScaledBitmap(cur, w, h, true)
        if (cur !== b && cur !== out) cur.recycle()
        return out
    }

    /** Small grayscale copy (0..255 per pixel) for the classic detector. */
    fun grayThumb(b: Bitmap, maxSide: Int): Triple<IntArray, Int, Int> {
        val s = maxSide.toFloat() / max(b.width, b.height)
        val w = (b.width * s).roundToInt().coerceAtLeast(1); val h = (b.height * s).roundToInt().coerceAtLeast(1)
        val small = smoothScale(b, w, h)
        val px = pixels(small)
        if (small !== b) small.recycle()
        return Triple(IntArray(px.size) { Filters.luma(px[it]) }, w, h)
    }
}
