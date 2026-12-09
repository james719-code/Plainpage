package com.james.plainpage.scan.core

import kotlin.math.floor
import kotlin.math.tan

/**
 * Levels text lines whose tilt changes down the page (see [Straighten.bend]). Each output row
 * y samples the input along the line through (centre, y) at that height's measured angle, so
 * every line comes out horizontal. Columns only move up or down; for the few degrees of a
 * curled sheet the letters themselves are unaffected.
 */
object Bend {

    /** Line angle in degrees at height [t] (0..1), linear between knots, constant past the ends. */
    fun angleAt(knots: FloatArray, t: Float): Float {
        val n = knots.size / 2
        if (n == 0) return 0f
        if (t <= knots[0]) return knots[1]
        for (k in 1 until n) {
            val y0 = knots[2 * k - 2]; val y1 = knots[2 * k]
            if (t <= y1) {
                val f = if (y1 > y0) (t - y0) / (y1 - y0) else 1f
                return knots[2 * k - 1] + f * (knots[2 * k + 1] - knots[2 * k - 1])
            }
        }
        return knots[2 * n - 1]
    }

    fun apply(px: IntArray, w: Int, h: Int, knots: FloatArray): IntArray {
        if (knots.size < 4) return px
        val cx = w / 2f
        val slope = FloatArray(h) { y -> tan(Math.toRadians(angleAt(knots, (y + 0.5f) / h).toDouble())).toFloat() }
        val out = IntArray(px.size)
        for (y in 0 until h) {
            val s = slope[y]
            val row = y * w
            for (x in 0 until w) {
                val sy = y + s * (x - cx)
                val y0 = floor(sy).toInt(); val f = sy - y0
                val a = if (y0 in 0 until h) px[y0 * w + x] else WHITE
                val b = if (y0 + 1 in 0 until h) px[(y0 + 1) * w + x] else WHITE
                out[row + x] = mix(a, b, f)
            }
        }
        return out
    }

    private const val WHITE = -0x1

    private fun mix(a: Int, b: Int, f: Float): Int {
        if (a == b || f <= 0f) return a
        val g = 1f - f
        val r = (((a shr 16) and 0xFF) * g + ((b shr 16) and 0xFF) * f + 0.5f).toInt()
        val gg = (((a shr 8) and 0xFF) * g + ((b shr 8) and 0xFF) * f + 0.5f).toInt()
        val bb = ((a and 0xFF) * g + (b and 0xFF) * f + 0.5f).toInt()
        return (0xFF shl 24) or (r shl 16) or (gg shl 8) or bb
    }
}
