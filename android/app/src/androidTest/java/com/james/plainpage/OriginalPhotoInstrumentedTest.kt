package com.james.plainpage

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.exifinterface.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.james.plainpage.scan.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

/**
 * Page originals are kept as the camera or gallery wrote them (no re-encode), EXIF and all.
 * Phones often store a portrait shot as landscape pixels plus an "rotate 90°" tag, so every
 * read of an original must apply that tag or the crop corners land on the wrong picture.
 */
@RunWith(AndroidJUnit4::class)
class OriginalPhotoInstrumentedTest {

    private val app = InstrumentationRegistry.getInstrumentation().targetContext
    private val testAssets = InstrumentationRegistry.getInstrumentation().context.assets
    private val dir = File(app.cacheDir, "original-test").apply { deleteRecursively(); mkdirs() }

    private fun invoice(): Bitmap = testAssets.open("invoice_photo.jpg").use { BitmapFactory.decodeStream(it) }

    /** Mean grey-level difference of two images compared at 32x32. */
    private fun diff(a: Bitmap, b: Bitmap): Double {
        val sa = Bitmap.createScaledBitmap(a, 32, 32, true); val sb = Bitmap.createScaledBitmap(b, 32, 32, true)
        var sum = 0.0
        for (y in 0 until 32) for (x in 0 until 32) {
            sum += abs(com.james.plainpage.scan.core.Filters.luma(sa.getPixel(x, y)) - com.james.plainpage.scan.core.Filters.luma(sb.getPixel(x, y)))
        }
        return sum / 1024
    }

    @Test fun keptCameraJpegComesBackUpright() {
        val upright = invoice()
        // What a phone camera writes: the pixels turned a quarter, and a tag saying "turn 90° to view".
        val sideways = ImageIO.rotate(upright, 270)
        val capture = File(dir, "capture.jpg")
        ImageIO.saveJpeg(sideways, capture, 92)
        ExifInterface(capture).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            saveAttributes()
        }

        val original = File(dir, "page-orig.jpg")
        assertTrue("a camera JPEG is kept as it is", ImageIO.moveJpeg(capture, original))
        assertFalse("the capture file is moved, not copied", capture.exists())

        val read = ImageIO.decodeFile(original, 3200, applyExif = true)!!
        assertEquals(upright.width, read.width)
        assertEquals(upright.height, read.height)
        val turned = ImageIO.rotate(upright, 180)
        assertTrue("reads back the right way up", diff(read, upright) < diff(read, turned))
    }

    @Test fun onlyJpegsWithinTheSizeLimitAreKeptAsTheyAre() {
        val png = File(dir, "photo.png").apply { outputStream().use { invoice().compress(Bitmap.CompressFormat.PNG, 100, it) } }
        val out = File(dir, "orig.jpg")
        assertFalse("a PNG is re-encoded instead", ImageIO.copyJpeg({ png.inputStream() }, out))
        assertFalse(out.exists())

        val jpeg = File(dir, "photo.jpg").apply { testAssets.open("invoice_photo.jpg").use { i -> outputStream().use { i.copyTo(it) } } }
        assertFalse("too large: re-encoded instead", ImageIO.copyJpeg({ jpeg.inputStream() }, out, maxBytes = 1024))
        assertFalse(out.exists())
        assertFalse("no temp file left behind", File(dir, "orig.jpg.tmp").exists())

        assertTrue(ImageIO.copyJpeg({ jpeg.inputStream() }, out))
        assertTrue("copied byte for byte", jpeg.readBytes().contentEquals(out.readBytes()))
    }
}
