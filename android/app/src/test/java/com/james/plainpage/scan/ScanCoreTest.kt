package com.james.plainpage.scan

import com.james.plainpage.scan.core.ClassicCornerDetector
import com.james.plainpage.scan.core.Filters
import com.james.plainpage.scan.core.HeatmapCorners
import com.james.plainpage.scan.core.Homography
import com.james.plainpage.scan.core.Pt
import com.james.plainpage.scan.core.Quad
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.exp

class ScanCoreTest {

    private val tilted = Quad(Pt(150f, 120f), Pt(650f, 180f), Pt(700f, 880f), Pt(100f, 820f))

    @Test fun orderSortsShuffledCornersClockwiseFromTopLeft() {
        val shuffled = listOf(tilted.br, tilted.tl, tilted.bl, tilted.tr)
        assertEquals(tilted, Quad.order(shuffled))
    }

    @Test fun convexityAndArea() {
        assertTrue(tilted.isConvex())
        assertEquals(1f, Quad.full().area(), 1e-6f)
        val bowtie = Quad(Pt(0f, 0f), Pt(1f, 1f), Pt(1f, 0f), Pt(0f, 1f))
        assertFalse(bowtie.isConvex())
    }

    @Test fun homographyMapsCornersOntoRectangle() {
        val (w, h) = tilted.flatSize()
        val m = Homography.quadToRect(tilted, w, h)
        val targets = listOf(Pt(0f, 0f), Pt(w, 0f), Pt(w, h), Pt(0f, h))
        tilted.points.zip(targets).forEach { (src, dst) ->
            val p = Homography.apply(m, src)
            assertEquals(dst.x, p.x, 0.01f)
            assertEquals(dst.y, p.y, 0.01f)
        }
    }

    /** Dark table with a lighter tilted page, rendered by point-in-quad tests. */
    private fun syntheticPage(w: Int, h: Int, q: Quad, paper: Int = 230, table: Int = 50): IntArray {
        val g = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) g[y * w + x] = if (inside(q, x + 0.5f, y + 0.5f)) paper else table
        return g
    }

    private fun inside(q: Quad, x: Float, y: Float): Boolean {
        val p = q.points
        for (i in 0 until 4) {
            val a = p[i]; val b = p[(i + 1) % 4]
            if ((b.x - a.x) * (y - a.y) - (b.y - a.y) * (x - a.x) < 0) return false
        }
        return true
    }

    @Test fun classicDetectorFindsTiltedPage() {
        val w = 200; val h = 250
        val q = tilted.scale(w / 800f, h / 1000f)
        val r = ClassicCornerDetector.detect(syntheticPage(w, h, q), w, h)
        assertNotNull(r)
        val expected = q.scale(1f / (w - 1), 1f / (h - 1))
        assertTrue("corner error ${r!!.quad.maxCornerDistance(expected)}", r.quad.maxCornerDistance(expected) < 0.03f)
        assertTrue(r.confidence > 0.9f)
    }

    @Test fun classicDetectorRejectsEmptyFrame() {
        assertNull(ClassicCornerDetector.detect(IntArray(100 * 100) { 128 }, 100, 100))
    }

    @Test fun heatmapDecodeFindsGaussianPeaks() {
        val size = 64
        val peaks = listOf(Pt(0.2f, 0.1f), Pt(0.8f, 0.15f), Pt(0.85f, 0.9f), Pt(0.1f, 0.85f))
        val maps = FloatArray(4 * size * size)
        peaks.forEachIndexed { c, p ->
            for (y in 0 until size) for (x in 0 until size) {
                val dx = (x + 0.5f) / size - p.x; val dy = (y + 0.5f) / size - p.y
                maps[c * size * size + y * size + x] = 0.9f * exp(-(dx * dx + dy * dy) / 0.0008f)
            }
        }
        val r = HeatmapCorners.decode(maps, size)
        assertNotNull(r)
        r!!.quad.points.zip(peaks).forEach { (a, b) -> assertTrue(a.dist(b) < 0.01f) }
    }

    @Test fun edgeSupportPicksTheCornerOnTheRealPageBorder() {
        // Rendered page plus a heatmap whose bottom-left map has a brighter false blob mid-edge.
        val w = 200; val h = 250
        val q = tilted.scale(w / 800f, h / 1000f)
        val gray = syntheticPage(w, h, q)
        val truthN = q.scale(1f / (w - 1), 1f / (h - 1))
        val falseBl = Pt(truthN.tl.x * 0.4f + truthN.bl.x * 0.6f, truthN.tl.y * 0.4f + truthN.bl.y * 0.6f)
        val cands = listOf(
            listOf(HeatmapCorners.Candidate(truthN.tl, 0.9f, 30)),
            listOf(HeatmapCorners.Candidate(truthN.tr, 0.9f, 30)),
            listOf(HeatmapCorners.Candidate(truthN.br, 0.9f, 30)),
            listOf(HeatmapCorners.Candidate(falseBl, 0.75f, 35), HeatmapCorners.Candidate(truthN.bl, 0.55f, 16)),
        )
        assertTrue("without evidence the bright false peak wins", HeatmapCorners.select(cands)!!.quad.bl.dist(falseBl) < 1e-4f)
        val grad = com.james.plainpage.scan.core.EdgeSupport.gradient(gray, w, h)
        val r = HeatmapCorners.select(cands) { com.james.plainpage.scan.core.EdgeSupport.score(grad, w, h, it) }!!
        assertTrue("edge support should choose the true corner", r.quad.bl.dist(truthN.bl) < 1e-4f)
        assertTrue(r.edgeSupport > 0.5f)
    }

    @Test fun fusionRecoversACornerTheModelGotWrong() {
        val w = 200; val h = 250
        val q = tilted.scale(w / 800f, h / 1000f)
        val gray = syntheticPage(w, h, q)
        val truthN = q.scale(1f / (w - 1), 1f / (h - 1))
        val falseBl = Pt(truthN.tl.x * 0.4f + truthN.bl.x * 0.6f, truthN.tl.y * 0.4f + truthN.bl.y * 0.6f)
        // The model's only bottom-left guess is wrong, and there is no classic result.
        val model = listOf(
            listOf(HeatmapCorners.Candidate(truthN.tl, 0.9f, 30)),
            listOf(HeatmapCorners.Candidate(truthN.tr, 0.9f, 30)),
            listOf(HeatmapCorners.Candidate(truthN.br, 0.9f, 30)),
            listOf(HeatmapCorners.Candidate(falseBl, 0.7f, 35)),
        )
        val grad = com.james.plainpage.scan.core.EdgeSupport.gradient(gray, w, h)
        val edge = { qq: Quad -> com.james.plainpage.scan.core.EdgeSupport.score(grad, w, h, qq) }
        // With the model-free detector's corner available, the bad corner is replaced.
        val classic = ClassicCornerDetector.detect(gray, w, h)!!.quad
        val r = HeatmapCorners.select(HeatmapCorners.fuse(model, classic), edge)!!
        assertFalse(r.modelOnly)
        assertTrue("bl error ${r.quad.bl.dist(truthN.bl)}", r.quad.bl.dist(truthN.bl) < 0.02f)
        // Fusion never does worse (by edge evidence) than the model's own pick.
        val modelPick = HeatmapCorners.select(model, edge)!!
        assertTrue(r.edgeSupport >= modelPick.edgeSupport)
    }

    @Test fun enhanceFlattensShadowAndKeepsTextDark() {
        // Paper brightness falls from 220 to 120 left to right (a shadow), with a dark text bar.
        val w = 400; val h = 300
        val px = IntArray(w * h) { i ->
            val x = i % w; val y = i / w
            val paper = 220 - (100 * x / w)
            val v = if (y in 140..150 && x in 40..360) paper / 5 else paper
            Filters.gray(v)
        }
        val out = Filters.enhance(px, w, h)
        val left = Filters.luma(out[60 * w + 20]); val right = Filters.luma(out[60 * w + 380])
        assertTrue("paper should be near white on both sides: $left $right", left > 235 && right > 235)
        assertTrue(abs(left - right) < 15)
        assertTrue("text should stay dark", Filters.luma(out[145 * w + 200]) < 80)
    }

    @Test fun boldAndEnhanceTurnGreyTextDark() {
        // A dim photo: paper at 190 under a soft shadow, text only reaching grey 130.
        val w = 400; val h = 300
        val px = IntArray(w * h) { i ->
            val x = i % w; val y = i / w
            val paper = 190 - (30 * x / w)
            // Thin strokes, like print: 3 px rows every 12 px, broken into letters.
            val text = y % 12 in 4..6 && y in 60..240 && x in 30..370 && (x / 3) % 3 != 0
            Filters.gray(if (text) paper - 60 else paper)
        }
        val at = (12 * 10 + 5) * w + 103; val gap = (12 * 10 + 10) * w + 100
        val bold = Filters.bold(px, w, h)
        assertTrue("Bold: grey text should become near black, was ${Filters.luma(bold[at])}", Filters.luma(bold[at]) < 50)
        assertTrue("Bold: paper should be white, was ${Filters.luma(bold[gap])}", Filters.luma(bold[gap]) > 245)
        // Enhanced also turns faint print dark (no washed-out look), but adds less weight:
        // across the stroke, fewer pixels go dark than with Bold.
        val soft = Filters.enhance(px, w, h)
        val ink = Filters.luma(soft[at])
        assertTrue("Enhanced: grey text should become dark, was $ink", ink < 80)
        val column = (100 until 140).map { y -> y * w + 103 }
        val darkSoft = column.count { Filters.luma(soft[it]) < 128 }; val darkBold = column.count { Filters.luma(bold[it]) < 128 }
        assertTrue("Enhanced strokes should be no heavier than Bold: $darkSoft vs $darkBold", darkSoft <= darkBold)
        assertTrue("Enhanced: paper should be white, was ${Filters.luma(soft[gap])}", Filters.luma(soft[gap]) > 245)
    }

    @Test fun ocrInputKeepsALoneDigit() {
        // A thin, isolated "1" on a shadowed, grainy page must survive cleaning for OCR.
        val w = 300; val h = 200
        val rnd = kotlin.random.Random(5)
        val px = IntArray(w * h) { i ->
            val x = i % w; val y = i / w
            val paper = 200 - (50 * x / w) + rnd.nextInt(-8, 9)
            val one = x in 149..151 && y in 90..107
            Filters.gray(if (one) paper - 70 else paper)
        }
        val out = Filters.ocrInput(px, w, h)
        val ink = Filters.luma(out[98 * w + 150])
        val paper = Filters.luma(out[60 * w + 250])
        assertTrue("the lone stroke should stay dark, was $ink", ink < 90)
        assertTrue("shadowed paper should be white, was $paper", paper > 240)
    }

    @Test fun enhanceRemovesColourCastAndGrain() {
        // Bluish lamp light and camera grain: paper must come out neutral white, not speckled pink.
        val w = 400; val h = 300
        val rnd = kotlin.random.Random(9)
        val px = IntArray(w * h) { i ->
            val x = i % w; val y = i / w
            val text = y % 20 in 8..10 && y in 40..260 && x in 40..360 && (x / 4) % 3 != 0
            fun ch(base: Int) = (if (text) base - 70 else base) + rnd.nextInt(-12, 13)
            (0xFF shl 24) or (ch(150).coerceIn(0, 255) shl 16) or (ch(162).coerceIn(0, 255) shl 8) or ch(190).coerceIn(0, 255)
        }
        val out = Filters.enhance(px, w, h)
        var clean = 0; var total = 0
        for (y in 0 until h) for (x in 0 until w) {
            if (y in 30..270 && y % 20 in 6..12) continue // around text rows
            val c = out[y * w + x]
            val r = (c shr 16) and 0xFF; val g = (c shr 8) and 0xFF; val b = c and 0xFF
            total++
            if (minOf(r, g, b) > 240 && maxOf(r, g, b) - minOf(r, g, b) < 8) clean++
        }
        assertTrue("paper should be clean neutral white, ${100 * clean / total}% was", clean > total * 0.98)
    }

    @Test fun enhancePreservesFaintBlueStampAndLogoColours() {
        // White paper under dim light, with a faint blue stamp and an orange logo block.
        val w = 400; val h = 300
        val px = IntArray(w * h) { i ->
            val x = i % w; val y = i / w
            val paper = 195
            when {
                // Thin faint blue stamp strokes (2 px tall)
                y in 70..110 && y % 6 in 0..1 && x in 60..180 ->
                    (0xFF shl 24) or ((paper - 45) shl 16) or ((paper - 28) shl 8) or (paper - 4)
                // Orange logo mark (sized realistically relative to a 400x300 page)
                y in 182..198 && x in 252..268 ->
                    (0xFF shl 24) or (paper shl 16) or ((paper * 58 / 100) shl 8) or (paper * 22 / 100)
                else -> Filters.gray(paper)
            }
        }
        val out = Filters.enhance(px, w, h)
        val stamp = out[72 * w + 120]
        val sr = (stamp shr 16) and 0xFF; val sb = stamp and 0xFF
        assertTrue("faint blue stamp should keep its blue hue (r=$sr, b=$sb)", sb - sr > 25)
        val logo = out[190 * w + 260]
        val lr = (logo shr 16) and 0xFF; val lg = (logo shr 8) and 0xFF; val lb = logo and 0xFF
        assertTrue("orange logo should stay natural orange, not crushed dark red (r=$lr, g=$lg, b=$lb)", lr > 235 && lg in 50..180 && lb < 50)
    }

    @Test fun sauvolaSeparatesTextFromPaper() {
        val w = 200; val h = 100
        val g = IntArray(w * h) { i -> if ((i / w) in 45..55 && (i % w) in 20..180) 30 else 225 }
        val bin = Filters.sauvola(g, w, h)
        assertTrue(bin[10 * w + 10])
        assertFalse(bin[50 * w + 100])
    }
}
