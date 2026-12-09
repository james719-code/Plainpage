package com.james.plainpage.ui.camera

import com.james.plainpage.scan.core.Pt
import com.james.plainpage.scan.core.Quad
import kotlin.math.PI
import kotlin.math.abs

/** One-Euro filter: smooth when still, responsive when moving. Keeps the live outline from jittering. */
class OneEuroFilter(private val minCutoff: Double = 1.2, private val beta: Double = 8.0, private val dCutoff: Double = 1.0) {
    private var x: Double? = null
    private var dx = 0.0
    private var lastT = 0L

    fun reset() { x = null; dx = 0.0 }

    fun filter(value: Double, tMillis: Long): Double {
        val prev = x
        if (prev == null) { x = value; lastT = tMillis; return value }
        val dt = ((tMillis - lastT).coerceAtLeast(1)) / 1000.0
        lastT = tMillis
        val a = alpha(dt, dCutoff)
        dx = a * ((value - prev) / dt) + (1 - a) * dx
        val cutoff = minCutoff + beta * abs(dx)
        val next = alpha(dt, cutoff) * value + (1 - alpha(dt, cutoff)) * prev
        x = next
        return next
    }

    private fun alpha(dt: Double, cutoff: Double): Double {
        val tau = 1.0 / (2 * PI * cutoff)
        return 1.0 / (1.0 + tau / dt)
    }
}

class QuadSmoother {
    private val f = List(8) { OneEuroFilter() }
    fun reset() = f.forEach { it.reset() }
    fun smooth(q: Quad, t: Long): Quad {
        val v = q.toList().mapIndexed { i, c -> f[i].filter(c.toDouble(), t).toFloat() }
        return Quad(Pt(v[0], v[1]), Pt(v[2], v[3]), Pt(v[4], v[5]), Pt(v[6], v[7]))
    }
}
