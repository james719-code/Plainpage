package com.james.plainpage.scan

import com.james.plainpage.scan.core.Filters
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Test
import kotlin.random.Random

/** The filters split rows across cores; the result must be exactly what one loop produces. */
class FiltersParallelTest {

    @After fun reset() { Filters.parallel = true }

    /** A page-like image: uneven paper (a shadow gradient), dark "text" strokes, a red stamp, grain. */
    private fun page(w: Int, h: Int): IntArray {
        val rnd = Random(7)
        return IntArray(w * h) { i ->
            val x = i % w; val y = i / w
            var v = 235 - (60 * x / w) - (25 * y / h)
            if (y % 23 in 9..12 && x % 97 < 70) v = 40
            v = (v + rnd.nextInt(-8, 9)).coerceIn(0, 255)
            val red = if ((x - w * 3 / 4) * (x - w * 3 / 4) + (y - h / 5) * (y - h / 5) < (w / 10) * (w / 10)) 90 else 0
            (0xFF shl 24) or ((v + red).coerceAtMost(255) shl 16) or (v shl 8) or v
        }
    }

    private fun both(run: () -> IntArray): Pair<IntArray, IntArray> {
        Filters.parallel = false; val one = run()
        Filters.parallel = true; val many = run()
        return one to many
    }

    @Test fun enhanceIsIdentical() {
        val w = 613; val h = 877; val px = page(w, h)
        val (a, b) = both { Filters.enhance(px, w, h) }
        assertArrayEquals(a, b)
    }

    @Test fun boldIsIdentical() {
        val w = 613; val h = 877; val px = page(w, h)
        val (a, b) = both { Filters.bold(px, w, h) }
        assertArrayEquals(a, b)
    }

    @Test fun blackWhiteIsIdentical() {
        val w = 401; val h = 1003; val px = page(w, h)
        val (a, b) = both { Filters.blackWhite(px, w, h) }
        assertArrayEquals(a, b)
    }

    @Test fun ocrInputIsIdentical() {
        val w = 512; val h = 700; val px = page(w, h)
        val (a, b) = both { Filters.ocrInput(px, w, h) }
        assertArrayEquals(a, b)
    }
}
