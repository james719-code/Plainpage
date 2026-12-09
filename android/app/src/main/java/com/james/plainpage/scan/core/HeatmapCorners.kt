package com.james.plainpage.scan.core

import kotlin.math.max
import kotlin.math.min

/**
 * Post-processing for DocAligner's heatmap output: 4 maps (TL, TR, BR, BL), each size x size.
 *
 * A map can contain more than one blob (e.g. a strong false peak along a page edge), and the
 * biggest or brightest blob is not always right. So every map yields a few candidates, and the
 * four-corner combination is chosen by how well its edges line up with real image edges.
 */
object HeatmapCorners {

    enum class Origin { MODEL, CLASSIC, COMPLETION }
    data class Candidate(val pt: Pt, val peak: Float, val area: Int, val origin: Origin = Origin.MODEL)
    data class Result(val quad: Quad, val confidence: Float, val edgeSupport: Float = 1f, val modelOnly: Boolean = true)

    /** Blobs per corner map, brightest first. A corner's list may be empty. */
    fun candidates(maps: FloatArray, size: Int, threshold: Float = 0.2f, maxPerCorner: Int = 3): List<List<Candidate>>? {
        val plane = size * size
        if (maps.size < 4 * plane) return null
        val out = ArrayList<List<Candidate>>(4)
        val seen = BooleanArray(plane)
        val stack = IntArray(plane)
        for (c in 0 until 4) {
            val off = c * plane
            seen.fill(false)
            val list = ArrayList<Candidate>()
            for (start in 0 until plane) {
                if (seen[start] || maps[off + start] <= threshold) continue
                var sp = 0; stack[sp++] = start; seen[start] = true
                var sx = 0f; var sy = 0f; var sw = 0f; var peak = 0f; var n = 0
                while (sp > 0) {
                    val p = stack[--sp]
                    val v = maps[off + p]
                    val x = p % size; val y = p / size
                    sx += (x + 0.5f) * v; sy += (y + 0.5f) * v; sw += v; n++
                    peak = max(peak, v)
                    if (x > 0 && !seen[p - 1] && maps[off + p - 1] > threshold) { seen[p - 1] = true; stack[sp++] = p - 1 }
                    if (x < size - 1 && !seen[p + 1] && maps[off + p + 1] > threshold) { seen[p + 1] = true; stack[sp++] = p + 1 }
                    if (y > 0 && !seen[p - size] && maps[off + p - size] > threshold) { seen[p - size] = true; stack[sp++] = p - size }
                    if (y < size - 1 && !seen[p + size] && maps[off + p + size] > threshold) { seen[p + size] = true; stack[sp++] = p + size }
                }
                list += Candidate(Pt(sx / sw / size, sy / sw / size), peak, n)
            }
            out += list.sortedByDescending { it.peak }.take(maxPerCorner)
        }
        return out
    }

    /**
     * Picks the best convex combination. [edgeSupport] scores a normalised quad 0..1 by image
     * evidence; without it, the brightest candidates win.
     */
    fun select(cands: List<List<Candidate>>, edgeSupport: ((Quad) -> Float)? = null): Result? {
        var best: Result? = null
        var bestScore = -1f
        if (cands.size != 4 || cands.any { it.isEmpty() }) return null
        for (a in cands[0]) for (b in cands[1]) for (c in cands[2]) for (d in cands[3]) {
            val q = Quad(a.pt, b.pt, c.pt, d.pt)
            if (!q.isConvex() || q.area() < 0.04f) continue
            val peak = (a.peak + b.peak + c.peak + d.peak) / 4f
            val edge = edgeSupport?.invoke(q) ?: 1f
            val score = if (edgeSupport == null) peak else 0.35f * peak + 0.65f * edge
            if (score > bestScore) {
                bestScore = score
                best = Result(
                    q.clamp(), min(min(a.peak, b.peak), min(c.peak, d.peak)), edge,
                    modelOnly = listOf(a, b, c, d).all { it.origin == Origin.MODEL }
                )
            }
        }
        return best
    }

    /**
     * Adds non-model guesses to each corner's list so one missed or misplaced model corner can be
     * recovered: the model-free detector's corner, and the parallelogram completion
     * (opposite corner + neighbours) from the other three corners' best model blobs.
     */
    fun fuse(model: List<List<Candidate>>?, classic: Quad?): List<List<Candidate>> {
        val lists = List(4) { c -> model?.getOrNull(c).orEmpty().toMutableList() }
        if (classic != null) classic.points.forEachIndexed { c, p -> lists[c] += Candidate(p, 0.5f, 0, Origin.CLASSIC) }
        val best = model?.map { it.firstOrNull()?.pt }
        if (best != null) for (c in 0 until 4) {
            val prev = best[(c + 3) % 4]; val next = best[(c + 1) % 4]; val opp = best[(c + 2) % 4]
            if (prev != null && next != null && opp != null) {
                val p = Pt(prev.x + next.x - opp.x, prev.y + next.y - opp.y)
                if (p.x in -0.02f..1.02f && p.y in -0.02f..1.02f) lists[c] += Candidate(p, 0.35f, 0, Origin.COMPLETION)
            }
        }
        return lists
    }

    /** Convenience: candidates + selection without image evidence. */
    fun decode(maps: FloatArray, size: Int, threshold: Float = 0.3f): Result? =
        candidates(maps, size, threshold)?.let { select(it) }
}

/** How strongly a quad's sides follow real edges in the image (page border vs. table). */
object EdgeSupport {

    /** Gradient magnitude of a small grayscale image, normalised so strong edges are ~1. */
    fun gradient(gray: IntArray, w: Int, h: Int): FloatArray {
        val g = ClassicCornerDetector.boxBlur(gray, w, h, 1)
        val mag = FloatArray(w * h)
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val i = y * w + x
            val gx = (g[i - w + 1] + 2 * g[i + 1] + g[i + w + 1]) - (g[i - w - 1] + 2 * g[i - 1] + g[i + w - 1])
            val gy = (g[i + w - 1] + 2 * g[i + w] + g[i + w + 1]) - (g[i - w - 1] + 2 * g[i - w] + g[i - w + 1])
            mag[i] = kotlin.math.sqrt((gx * gx + gy * gy).toFloat())
        }
        // Normalise by a high percentile so the score does not depend on exposure.
        val sorted = mag.copyOf().also { it.sort() }
        val ref = max(sorted[(sorted.size * 0.97f).toInt().coerceAtMost(sorted.size - 1)], 24f)
        for (i in mag.indices) mag[i] = min(1f, mag[i] / ref)
        return mag
    }

    fun score(grad: FloatArray, w: Int, h: Int, q: Quad): Float {
        val p = q.points
        var sum = 0f; var n = 0
        for (e in 0 until 4) {
            val a = p[e]; val b = p[(e + 1) % 4]
            val ax = a.x * (w - 1); val ay = a.y * (h - 1); val bx = b.x * (w - 1); val by = b.y * (h - 1)
            val len = kotlin.math.hypot(bx - ax, by - ay)
            val steps = max(16, len.toInt())
            var edgeSum = 0f
            for (s in 1 until steps) {
                val t = 0.06f + 0.88f * s / steps
                val x = (ax + (bx - ax) * t).toInt(); val y = (ay + (by - ay) * t).toInt()
                var m = 0f
                for (dy in -1..1) for (dx in -1..1) {
                    val xx = x + dx; val yy = y + dy
                    if (xx in 0 until w && yy in 0 until h) m = max(m, grad[yy * w + xx])
                }
                edgeSum += m
            }
            sum += edgeSum / (steps - 1); n++
        }
        return sum / n
    }
}
