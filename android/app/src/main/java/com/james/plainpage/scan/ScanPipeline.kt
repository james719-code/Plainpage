package com.james.plainpage.scan

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import com.james.plainpage.scan.core.Bend
import com.james.plainpage.scan.core.FilterType
import com.james.plainpage.scan.core.Filters
import com.james.plainpage.scan.core.Homography
import com.james.plainpage.scan.core.Pt
import com.james.plainpage.scan.core.Quad
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.roundToInt

/** Turns an original photo into a finished page: flatten (perspective warp), rotate, filter. */
object ScanPipeline {

    const val MAX_PAGE_SIDE = 2600

    /** [quad] is normalised to 0..1 of [src]. */
    fun warp(src: Bitmap, quad: Quad): Bitmap {
        val q = quad.scale(src.width.toFloat(), src.height.toFloat())
        var (w, h) = q.flatSize()
        val s = MAX_PAGE_SIDE / max(w, h)
        if (s < 1f) { w *= s; h *= s }
        val ow = w.roundToInt().coerceAtLeast(16); val oh = h.roundToInt().coerceAtLeast(16)
        // Map the quad a hair beyond the output edges: trims the strip of desk that sits just
        // outside a slightly loose outline, and the half-covered antialiased border pixels.
        val inset = max(3f, 0.006f * max(ow, oh))
        val dst = listOf(
            Pt(-inset, -inset), Pt(ow + inset, -inset), Pt(ow + inset, oh + inset), Pt(-inset, oh + inset),
        )
        val m = Matrix().apply { setValues(Homography.solve(q.points, dst)) }
        val out = Bitmap.createBitmap(ow, oh, Bitmap.Config.ARGB_8888)
        Canvas(out).apply {
            drawColor(Color.WHITE)
            drawBitmap(src, m, Paint(Paint.FILTER_BITMAP_FLAG))
        }
        return out
    }

    fun filter(b: Bitmap, type: FilterType): Bitmap {
        if (type == FilterType.ORIGINAL) return b
        val px = ImageIO.pixels(b)
        return ImageIO.fromPixels(Filters.apply(type, px, b.width, b.height), b.width, b.height)
    }

    /**
     * Rotates by a small angle (degrees, clockwise positive) onto a white canvas just large
     * enough to keep every pixel, so nothing near the page edge is cut off.
     */
    fun deskew(b: Bitmap, degrees: Float): Bitmap {
        if (abs(degrees) < 0.05f) return b
        val a = Math.toRadians(degrees.toDouble())
        val c = abs(cos(a)); val s = abs(sin(a))
        val ow = (b.width * c + b.height * s).roundToInt(); val oh = (b.width * s + b.height * c).roundToInt()
        val out = Bitmap.createBitmap(ow, oh, Bitmap.Config.ARGB_8888)
        Canvas(out).apply {
            drawColor(Color.WHITE)
            translate(ow / 2f, oh / 2f)
            rotate(degrees)
            drawBitmap(b, -b.width / 2f, -b.height / 2f, Paint(Paint.FILTER_BITMAP_FLAG))
        }
        return out
    }

    /** Flatten, turn (quarter turns), deskew, level a curled sheet ([bend]). */
    fun geometry(original: Bitmap, quad: Quad, rotation: Int, skew: Float, bend: List<Float> = emptyList()): Bitmap =
        level(flatten(original, quad, rotation), skew, bend)

    /**
     * Flatten and apply the quarter turns. No blank fill inside: the warp overshoots the edges.
     * This is the expensive half of [render]; keep its result and call [finish] to try filters.
     */
    fun flatten(original: Bitmap, quad: Quad, rotation: Int): Bitmap = turn(original, quad, rotation)

    /**
     * The cheap half of [render]: filter then level a page from [flatten]. [flat] is left
     * untouched (not recycled), so it can be reused for the next filter.
     */
    fun finish(flat: Bitmap, type: FilterType, skew: Float = 0f, bend: List<Float> = emptyList()): Bitmap =
        level(filterCopy(flat, type), skew, bend)

    /** [filter] that always returns a new bitmap, leaving [flat] untouched. */
    fun filterCopy(flat: Bitmap, type: FilterType): Bitmap =
        if (type == FilterType.ORIGINAL) flat.copy(Bitmap.Config.ARGB_8888, true) else filter(flat, type)

    private fun turn(original: Bitmap, quad: Quad, rotation: Int): Bitmap {
        val flat = warp(original, quad)
        val rotated = ImageIO.rotate(flat, rotation)
        if (rotated !== flat) flat.recycle()
        return rotated
    }

    /** Deskew and bend; the corners this uncovers are filled white. Recycles [b] if it makes a new one. */
    fun level(b: Bitmap, skew: Float, bend: List<Float>): Bitmap {
        val straight = deskew(b, skew)
        if (straight !== b) b.recycle()
        if (bend.size < 4) return straight
        val px = Bend.apply(ImageIO.pixels(straight), straight.width, straight.height, bend.toFloatArray())
        val out = ImageIO.fromPixels(px, straight.width, straight.height)
        straight.recycle()
        return out
    }

    /**
     * The flattened page as the text recogniser should see it (see [Filters.ocrInput]).
     * Cleaned before levelling, like [render].
     */
    fun ocrImage(original: Bitmap, quad: Quad, rotation: Int, skew: Float = 0f, bend: List<Float> = emptyList()): Bitmap {
        val turned = turn(original, quad, rotation)
        return ocrFromFlat(turned, skew, bend).also { turned.recycle() }
    }

    /** [ocrImage] from a page already through [flatten]; [flat] is not recycled. */
    fun ocrFromFlat(flat: Bitmap, skew: Float = 0f, bend: List<Float> = emptyList()): Bitmap {
        val px = ImageIO.pixels(flat)
        val clean = ImageIO.fromPixels(Filters.ocrInput(px, flat.width, flat.height), flat.width, flat.height)
        return level(clean, skew, bend)
    }

    /**
     * Flatten, turn, filter, then level. The filter runs before deskew/bend so the white
     * corners those uncover are never mistaken for paper by the shadow removal.
     */
    fun render(original: Bitmap, quad: Quad, rotation: Int, type: FilterType, skew: Float = 0f, bend: List<Float> = emptyList()): Bitmap {
        val turned = turn(original, quad, rotation)
        val filtered = filter(turned, type)
        if (filtered !== turned) turned.recycle()
        return level(filtered, skew, bend)
    }
}
