package com.james.plainpage.ocr

import com.james.plainpage.ocr.core.Box
import com.james.plainpage.ocr.core.CtcDecoder
import com.james.plainpage.ocr.core.DbPostProcess
import com.james.plainpage.ocr.core.OcrWord
import com.james.plainpage.ocr.core.TextLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OcrCoreTest {

    private val dict = listOf("a", "b", "c")

    private fun probs(vararg classes: Int, n: Int = 5): FloatArray {
        val p = FloatArray(classes.size * n)
        classes.forEachIndexed { t, c -> p[t * n + c] = 0.9f }
        return p
    }

    @Test fun ctcCollapsesRepeatsAndBlanks() {
        // a a _ a b b _ space c  -> "aab c"
        val p = probs(1, 1, 0, 1, 2, 2, 0, 4, 3)
        val (text, conf) = CtcDecoder.decode(p, 9, 5, dict)
        assertEquals("aab c", text)
        assertEquals(0.9f, conf, 1e-5f)
    }

    @Test fun dbFindsSeparateTextLinesAndGrowsThem() {
        val w = 100; val h = 60
        val prob = FloatArray(w * h)
        fun fill(x0: Int, y0: Int, x1: Int, y1: Int) { for (y in y0..y1) for (x in x0..x1) prob[y * w + x] = 0.9f }
        fill(10, 10, 80, 15); fill(10, 30, 50, 35)
        fill(90, 50, 91, 51) // too small: ignored
        val boxes = DbPostProcess.boxes(prob, w, h)
        assertEquals(2, boxes.size)
        val first = boxes.minBy { it.t }
        assertTrue(first.l < 10f && first.r > 81f && first.t < 10f && first.b > 16f)
    }

    @Test fun plainTextGroupsRowsInReadingOrder() {
        val words = listOf(
            OcrWord("world", Box(0.5f, 0.1f, 0.9f, 0.2f), 1f),
            OcrWord("Second", Box(0.1f, 0.4f, 0.5f, 0.5f), 1f),
            OcrWord("Hello", Box(0.1f, 0.11f, 0.4f, 0.21f), 1f),
        )
        assertEquals("Hello world\nSecond", TextLayout.plainText(words))
    }
}
