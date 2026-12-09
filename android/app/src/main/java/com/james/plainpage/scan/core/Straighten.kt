package com.james.plainpage.scan.core

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Finds how a flattened page must be turned so its text lines run horizontally:
 * a quarter turn for sideways pages plus a small deskew angle.
 *
 * Method: projection profiles. Ink pixels are projected across candidate line directions.
 * When the direction matches the text lines, ink piles up in narrow rows separated by empty
 * gaps, so the sum of squared row counts peaks. Testing both the page as-is and turned 90°
 * tells horizontal from vertical lines. Upside-down text (0° vs 180°) cannot be told apart
 * this way; the OCR recogniser decides that afterwards.
 */
object Straighten {

    /**
     * [quarterTurns]: clockwise 90° turns to apply first (0 or 1).
     * [skew]: then rotate by this many degrees, clockwise positive (as Canvas.rotate).
     * [strength]: how clearly the page shows text lines (1 = no structure).
     * [turnRatio]: line evidence turned 90° over as-is; near 1 means sideways or not is unclear.
     */
    data class Result(val quarterTurns: Int, val skew: Float, val strength: Float, val turnRatio: Float = 1f)

    const val MAX_SKEW = 20f
    private const val MIN_SKEW = 0.3f
    private const val MIN_STRENGTH = 1.12f
    private const val TURN_MARGIN = 1.25f
    private const val MAX_POINTS = 30_000

    /** [gray] luma 0..255, row-major [w]x[h]; ~600–1000 px on the long side works best. */
    fun analyze(gray: IntArray, w: Int, h: Int): Result {
        val none = Result(0, 0f, 1f)
        val (xs, ys) = inkPoints(gray, w, h) ?: return none
        val upright = bestAngle(xs, ys, w, h, turned = false)
        val turned = bestAngle(xs, ys, w, h, turned = true)
        val useTurned = turned.score > upright.score * TURN_MARGIN && turned.strength >= MIN_STRENGTH
        val best = if (useTurned) turned else upright
        val ratio = if (upright.score > 0f) (turned.score / upright.score).toFloat() else 1f
        if (best.strength < MIN_STRENGTH) return Result(0, 0f, best.strength, ratio)
        val skew = if (abs(best.angle) < MIN_SKEW) 0f else -best.angle
        return Result(if (useTurned) 1 else 0, skew, best.strength, ratio)
    }

    /**
     * How the text-line angle changes down an already-deskewed page: a curled or bent sheet
     * (held in a hand, a book page) has lines that tilt more in one part than another, which
     * no single rotation can fix. Returns knots (y / h, line angle in degrees, y down) for
     * [Bend], or an empty array when the lines are straight enough already.
     */
    fun bend(gray: IntArray, w: Int, h: Int): FloatArray {
        val (xs, ys) = inkPoints(gray, w, h) ?: return FloatArray(0)
        val knots = ArrayList<Pair<Float, Float>>()
        val half = h / BEND_BANDS.toFloat()          // bands overlap by half
        for (i in 0 until BEND_BANDS) {
            val yc = (i + 0.5f) * h / BEND_BANDS - h / 2f
            val pick = ys.indices.filter { abs(ys[it] - yc) < half }
            if (pick.size < BEND_MIN_POINTS) continue
            val fit = bestAngle(FloatArray(pick.size) { xs[pick[it]] }, FloatArray(pick.size) { ys[pick[it]] }, w, h, false, BEND_RANGE)
            if (fit.strength >= BEND_MIN_STRENGTH) knots += (yc + h / 2f) / h to fit.angle
        }
        if (knots.size < 2) return FloatArray(0)
        // Median of neighbours: one band misread (a logo, a drawing) must not kink the page.
        val angles = knots.indices.map { i ->
            listOf(knots[maxOf(0, i - 1)].second, knots[i].second, knots[minOf(knots.size - 1, i + 1)].second).sorted()[1]
        }
        if (angles.max() - angles.min() < BEND_MIN_SPREAD) return FloatArray(0)
        return FloatArray(knots.size * 2) { if (it % 2 == 0) knots[it / 2].first else angles[it / 2] }
    }

    private const val BEND_BANDS = 10
    private const val BEND_RANGE = 8
    private const val BEND_MIN_POINTS = 150
    private const val BEND_MIN_STRENGTH = 1.3f
    private const val BEND_MIN_SPREAD = 0.8f

    private class Fit(val angle: Float, val score: Double, val strength: Float)

    /** Dark pixels that stand out from their neighbourhood (text, lines), centred on the page. */
    internal fun inkPoints(gray: IntArray, w: Int, h: Int): Pair<FloatArray, FloatArray>? {
        if (w < 32 || h < 32) return null
        val r = max(4, max(w, h) / 40)
        val mean = ClassicCornerDetector.boxBlur(gray, w, h, r)
        // Ignore a thin border: leftover desk or a shadow at the page edge is not text.
        val mx = (w * 0.04f).toInt(); val my = (h * 0.04f).toInt()
        val cx = w / 2f; val cy = h / 2f
        var count = 0
        val ink = BooleanArray(w * h)
        for (y in my until h - my) for (x in mx until w - mx) {
            val i = y * w + x
            val m = mean[i]
            if (gray[i] < m - max(14, m / 7)) { ink[i] = true; count++ }
        }
        // Too little ink: blank page or a photo without text. Too much: not a text page.
        if (count < 250 || count > w * h / 3) return null
        val step = max(1, ceil(count / MAX_POINTS.toFloat()).toInt())
        val n = count / step + 1
        val xs = FloatArray(n); val ys = FloatArray(n)
        var k = 0; var seen = 0
        for (i in ink.indices) {
            if (!ink[i]) continue
            if (seen++ % step == 0 && k < n) { xs[k] = i % w - cx; ys[k] = i / w - cy; k++ }
        }
        return xs.copyOf(k) to ys.copyOf(k)
    }

    private fun bestAngle(xs: FloatArray, ys: FloatArray, w: Int, h: Int, turned: Boolean, range: Int = MAX_SKEW.toInt()): Fit {
        val diag = sqrt((w * w + h * h).toFloat())
        val bins = IntArray(ceil(diag).toInt() + 4)
        val half = bins.size / 2f
        fun score(deg: Float): Double {
            bins.fill(0)
            val a = Math.toRadians(deg.toDouble())
            val s = sin(a).toFloat(); val c = cos(a).toFloat()
            for (i in xs.indices) {
                // Turned: rotate the point 90° clockwise first, (x, y) -> (-y, x).
                val x = if (turned) -ys[i] else xs[i]
                val y = if (turned) xs[i] else ys[i]
                val v = -x * s + y * c
                bins[(v + half).toInt().coerceIn(0, bins.size - 1)]++
            }
            var sum = 0.0
            for (b in bins) sum += b.toDouble() * b
            return sum / xs.size
        }
        val coarse = (-range..range).map { it.toFloat() to score(it.toFloat()) }
        var (bestA, bestS) = coarse.maxBy { it.second }
        val center = bestA
        var a = center - 1f
        while (a <= center + 1f + 1e-3f) {
            val sc = score(a)
            if (sc > bestS) { bestS = sc; bestA = a }
            a += 0.1f
        }
        val median = coarse.map { it.second }.sorted()[coarse.size / 2]
        return Fit(bestA, bestS, (bestS / median).toFloat())
    }
}
