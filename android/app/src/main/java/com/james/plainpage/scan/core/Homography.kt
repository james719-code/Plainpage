package com.james.plainpage.scan.core

import kotlin.math.abs

/** 3x3 projective transforms, row-major (the layout android.graphics.Matrix.setValues expects). */
object Homography {

    /** Matrix mapping [src] corners onto the rectangle (0,0)-(w,h). */
    fun quadToRect(src: Quad, w: Float, h: Float): FloatArray =
        solve(src.points, listOf(Pt(0f, 0f), Pt(w, 0f), Pt(w, h), Pt(0f, h)))

    /** Solves for H with H·src[i] = dst[i] for the four point pairs. */
    fun solve(src: List<Pt>, dst: List<Pt>): FloatArray {
        val a = Array(8) { DoubleArray(9) }
        for (i in 0 until 4) {
            val (x, y) = src[i].x.toDouble() to src[i].y.toDouble()
            val (u, v) = dst[i].x.toDouble() to dst[i].y.toDouble()
            a[2 * i] = doubleArrayOf(x, y, 1.0, 0.0, 0.0, 0.0, -u * x, -u * y, u)
            a[2 * i + 1] = doubleArrayOf(0.0, 0.0, 0.0, x, y, 1.0, -v * x, -v * y, v)
        }
        // Gaussian elimination with partial pivoting on the 8x9 augmented matrix.
        for (col in 0 until 8) {
            var piv = col
            for (r in col + 1 until 8) if (abs(a[r][col]) > abs(a[piv][col])) piv = r
            require(abs(a[piv][col]) > 1e-12) { "Degenerate quad" }
            val t = a[col]; a[col] = a[piv]; a[piv] = t
            for (r in 0 until 8) {
                if (r == col) continue
                val f = a[r][col] / a[col][col]
                if (f == 0.0) continue
                for (c in col until 9) a[r][c] -= f * a[col][c]
            }
        }
        val h = FloatArray(9)
        for (i in 0 until 8) h[i] = (a[i][8] / a[i][i]).toFloat()
        h[8] = 1f
        return h
    }

    fun apply(h: FloatArray, p: Pt): Pt {
        val w = h[6] * p.x + h[7] * p.y + h[8]
        return Pt((h[0] * p.x + h[1] * p.y + h[2]) / w, (h[3] * p.x + h[4] * p.y + h[5]) / w)
    }
}
