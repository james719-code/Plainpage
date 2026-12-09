package com.james.plainpage.scan.core

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max

data class Pt(val x: Float, val y: Float) {
    fun dist(o: Pt): Float = hypot(x - o.x, y - o.y)
}

/** Four page corners in clockwise order starting top-left. Coordinates are usually normalised to 0..1. */
data class Quad(val tl: Pt, val tr: Pt, val br: Pt, val bl: Pt) {
    val points: List<Pt> get() = listOf(tl, tr, br, bl)

    fun scale(sx: Float, sy: Float) = Quad(
        Pt(tl.x * sx, tl.y * sy), Pt(tr.x * sx, tr.y * sy),
        Pt(br.x * sx, br.y * sy), Pt(bl.x * sx, bl.y * sy)
    )

    fun with(index: Int, p: Pt): Quad = when (index) {
        0 -> copy(tl = p); 1 -> copy(tr = p); 2 -> copy(br = p); else -> copy(bl = p)
    }

    /** Shoelace area (absolute). */
    fun area(): Float {
        val p = points
        var s = 0f
        for (i in 0 until 4) {
            val a = p[i]; val b = p[(i + 1) % 4]
            s += a.x * b.y - b.x * a.y
        }
        return abs(s) / 2f
    }

    fun isConvex(): Boolean {
        val p = points
        var sign = 0
        for (i in 0 until 4) {
            val a = p[i]; val b = p[(i + 1) % 4]; val c = p[(i + 2) % 4]
            val cross = (b.x - a.x) * (c.y - b.y) - (b.y - a.y) * (c.x - b.x)
            if (abs(cross) < 1e-9f) continue
            val s = if (cross > 0) 1 else -1
            if (sign == 0) sign = s else if (s != sign) return false
        }
        return sign != 0
    }

    fun maxCornerDistance(o: Quad): Float =
        points.zip(o.points).maxOf { (a, b) -> a.dist(b) }

    fun clamp(maxX: Float = 1f, maxY: Float = 1f): Quad = Quad(
        tl.clamp(maxX, maxY), tr.clamp(maxX, maxY), br.clamp(maxX, maxY), bl.clamp(maxX, maxY)
    )

    fun toList(): List<Float> = points.flatMap { listOf(it.x, it.y) }

    /** Output size for a flattened page: the longer of each pair of opposite edges. */
    fun flatSize(): Pair<Float, Float> {
        val w = max(tl.dist(tr), bl.dist(br))
        val h = max(tl.dist(bl), tr.dist(br))
        return w to h
    }

    companion object {
        fun full(w: Float = 1f, h: Float = 1f) = Quad(Pt(0f, 0f), Pt(w, 0f), Pt(w, h), Pt(0f, h))

        fun fromList(v: List<Float>): Quad? =
            if (v.size != 8) null else Quad(Pt(v[0], v[1]), Pt(v[2], v[3]), Pt(v[4], v[5]), Pt(v[6], v[7]))

        /** Orders any four points clockwise (y grows downward), starting at the top-left one. */
        fun order(pts: List<Pt>): Quad {
            require(pts.size == 4)
            val cx = pts.sumOf { it.x.toDouble() } / 4
            val cy = pts.sumOf { it.y.toDouble() } / 4
            val sorted = pts.sortedBy { atan2(it.y - cy, it.x - cx) }
            val start = sorted.indices.minBy { sorted[it].x + sorted[it].y }
            val r = List(4) { sorted[(start + it) % 4] }
            return Quad(r[0], r[1], r[2], r[3])
        }
    }
}

private fun Pt.clamp(mx: Float, my: Float) = Pt(x.coerceIn(0f, mx), y.coerceIn(0f, my))
