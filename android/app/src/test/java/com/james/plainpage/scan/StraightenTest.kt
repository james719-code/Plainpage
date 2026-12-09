package com.james.plainpage.scan

import com.james.plainpage.scan.core.Bend
import com.james.plainpage.scan.core.Filters
import com.james.plainpage.scan.core.Straighten
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan
import kotlin.random.Random

class StraightenTest {

    /**
     * A synthetic text page (dark "words" in rows on light paper), rotated clockwise by [deg]
     * around its centre, like a photo taken with the phone slightly turned.
     */
    private fun page(deg: Double, w: Int = 600, h: Int = 800, seed: Int = 7): IntArray {
        val rnd = Random(seed)
        // Word boxes in page coordinates.
        val words = ArrayList<IntArray>()
        var y = 90
        while (y < 700) {
            var x = 70
            while (x < 520) {
                val len = rnd.nextInt(18, 70)
                words += intArrayOf(x, y, minOf(x + len, 530), y + 11)
                x += len + rnd.nextInt(10, 18)
            }
            y += 28
        }
        val a = Math.toRadians(deg); val c = cos(a); val s = sin(a)
        val cx = w / 2.0; val cy = h / 2.0
        val out = IntArray(w * h) { 228 }
        for (py in 0 until h) for (px in 0 until w) {
            // Inverse rotation: where in the upright page does this pixel come from?
            val dx = px - cx; val dy = py - cy
            val u = cx + dx * c + dy * s
            val v = cy - dx * s + dy * c
            for (b in words) if (u >= b[0] && u < b[2] && v >= b[1] && v < b[3]) { out[py * w + px] = 40; break }
        }
        return out
    }

    @Test fun straightPageNeedsNothing() {
        val r = Straighten.analyze(page(0.0), 600, 800)
        assertEquals(0, r.quarterTurns)
        assertEquals(0f, r.skew, 0.31f)
    }

    @Test fun tiltedPageIsDeskewed() {
        for (deg in listOf(4.0, -7.5, 12.0)) {
            val r = Straighten.analyze(page(deg), 600, 800)
            assertEquals("turns for $deg°", 0, r.quarterTurns)
            assertEquals("skew for $deg°", -deg.toFloat(), r.skew, 0.4f)
        }
    }

    @Test fun sidewaysPageIsTurned() {
        // Text running bottom-to-top, 3° off: a quarter turn plus a -3° deskew undoes it.
        val src = page(-87.0, 800, 800)
        val r = Straighten.analyze(src, 800, 800)
        assertEquals(1, r.quarterTurns)
        assertEquals(-3f, r.skew, 0.4f)
    }

    @Test fun blankOrNoisyPageIsLeftAlone() {
        val blank = IntArray(600 * 800) { 230 }
        assertEquals(Straighten.Result(0, 0f, 1f), Straighten.analyze(blank, 600, 800))
        val rnd = Random(3)
        val noise = IntArray(600 * 800) { if (rnd.nextFloat() < 0.04f) 40 else 230 }
        val r = Straighten.analyze(noise, 600, 800)
        assertEquals(0, r.quarterTurns)
        assertEquals(0f, r.skew, 0f)
    }

    /**
     * A curled sheet: text lines level at the top that tilt more and more further down
     * (0° at the top, -5° at the bottom), as when the page bends in a hand.
     */
    private fun bentPage(w: Int = 600, h: Int = 800): IntArray {
        val rnd = Random(3)
        val out = IntArray(w * h) { Filters.gray(228) }
        val cx = w / 2f
        var y0 = 90
        while (y0 < 710) {
            val t = Math.tan(Math.toRadians(-5.0 * y0 / h)).toFloat()
            var x = 70
            while (x < 520) {
                val len = rnd.nextInt(18, 70)
                for (xx in x until minOf(x + len, 530)) {
                    val yy = (y0 + t * (xx - cx)).toInt()
                    for (dy in 0 until 11) if (yy + dy in 0 until h) out[(yy + dy) * w + xx] = Filters.gray(40)
                }
                x += len + rnd.nextInt(10, 18)
            }
            y0 += 28
        }
        return out
    }

    @Test fun curledPageIsLevelledByBend() {
        val w = 600; val h = 800
        val src = bentPage(w, h)
        val knots = Straighten.bend(IntArray(src.size) { Filters.luma(src[it]) }, w, h)
        assertTrue("a curled page should be detected", knots.size >= 4)
        val angles = knots.filterIndexed { i, _ -> i % 2 == 1 }
        assertTrue("angles should span the curl, were $angles", angles.max() - angles.min() > 3f)
        val fixed = Bend.apply(src, w, h, knots)
        val again = Straighten.bend(IntArray(fixed.size) { Filters.luma(fixed[it]) }, w, h)
        assertEquals("after bending, lines should be straight; left ${again.toList()}", 0, again.size)
    }

    @Test fun flatPageNeedsNoBend() {
        val g = page(0.0)
        assertEquals(0, Straighten.bend(g, 600, 800).size)
    }
}
