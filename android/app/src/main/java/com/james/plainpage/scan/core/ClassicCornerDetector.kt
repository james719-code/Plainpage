package com.james.plainpage.scan.core

import kotlin.math.max
import kotlin.math.min

/**
 * Model-free fallback: finds the largest bright region (paper is usually lighter than the table)
 * and takes its four extreme points as corners. Works on a small grayscale image (~256 px).
 */
object ClassicCornerDetector {

    data class Result(val quad: Quad, val confidence: Float)

    /** [gray] holds 0..255 values, row-major. Returns corners normalised to 0..1, or null. */
    fun detect(gray: IntArray, w: Int, h: Int): Result? {
        if (w < 16 || h < 16) return null
        val blurred = boxBlur(gray, w, h, 2)
        val t = otsu(blurred)
        val mask = BooleanArray(w * h) { blurred[it] > t }

        // Largest 4-connected bright component.
        val label = IntArray(w * h)
        var best = 0; var bestSize = 0; var next = 1
        val stack = IntArray(w * h)
        for (start in mask.indices) {
            if (!mask[start] || label[start] != 0) continue
            var sp = 0; stack[sp++] = start; label[start] = next
            var size = 0
            while (sp > 0) {
                val p = stack[--sp]; size++
                val x = p % w; val y = p / w
                if (x > 0) push(p - 1, mask, label, next, stack, sp).also { sp = it }
                if (x < w - 1) push(p + 1, mask, label, next, stack, sp).also { sp = it }
                if (y > 0) push(p - w, mask, label, next, stack, sp).also { sp = it }
                if (y < h - 1) push(p + w, mask, label, next, stack, sp).also { sp = it }
            }
            if (size > bestSize) { bestSize = size; best = next }
            next++
        }
        if (best == 0 || bestSize < w * h * 0.12) return null

        var tl = Pt(0f, 0f); var tr = tl; var br = tl; var bl = tl
        var minSum = Float.MAX_VALUE; var maxSum = -Float.MAX_VALUE
        var minDiff = Float.MAX_VALUE; var maxDiff = -Float.MAX_VALUE
        for (p in label.indices) {
            if (label[p] != best) continue
            val x = (p % w).toFloat(); val y = (p / w).toFloat()
            val s = x + y; val d = x - y
            if (s < minSum) { minSum = s; tl = Pt(x, y) }
            if (s > maxSum) { maxSum = s; br = Pt(x, y) }
            if (d > maxDiff) { maxDiff = d; tr = Pt(x, y) }
            if (d < minDiff) { minDiff = d; bl = Pt(x, y) }
        }
        val quad = Quad(tl, tr, br, bl)
        val area = quad.area()
        if (!quad.isConvex() || area < w * h * 0.12f) return null
        // A region filling the whole frame means we found the table, not a page.
        if (area > w * h * 0.97f) return null
        val solidity = min(1f, bestSize / max(1f, area))
        val norm = quad.scale(1f / (w - 1), 1f / (h - 1)).clamp()
        return Result(norm, solidity)
    }

    private fun push(q: Int, mask: BooleanArray, label: IntArray, id: Int, stack: IntArray, sp: Int): Int {
        if (mask[q] && label[q] == 0) { label[q] = id; stack[sp] = q; return sp + 1 }
        return sp
    }

    internal fun otsu(g: IntArray): Int {
        val hist = IntArray(256)
        for (v in g) hist[v.coerceIn(0, 255)]++
        val total = g.size.toDouble()
        var sumAll = 0.0
        for (i in 0..255) sumAll += i * hist[i].toDouble()
        var sumB = 0.0; var wB = 0.0; var best = 0.0; var t = 127
        for (i in 0..255) {
            wB += hist[i]
            if (wB == 0.0) continue
            val wF = total - wB
            if (wF == 0.0) break
            sumB += i * hist[i].toDouble()
            val mB = sumB / wB; val mF = (sumAll - sumB) / wF
            val between = wB * wF * (mB - mF) * (mB - mF)
            if (between > best) { best = between; t = i }
        }
        return t
    }

    /**
     * Mean over a (2r+1)-wide window, first along rows then along columns, the window clipped at
     * the edges. Running sums: each step adds the value entering the window and drops the one
     * leaving it, so the cost doesn't grow with [r]. Integer sums, so the result is exactly that
     * of adding up every window.
     */
    internal fun boxBlur(g: IntArray, w: Int, h: Int, r: Int): IntArray {
        val tmp = IntArray(g.size); val out = IntArray(g.size)
        for (y in 0 until h) {
            val row = y * w
            var s = 0
            for (xx in 0..min(w - 1, r)) s += g[row + xx]
            for (x in 0 until w) {
                tmp[row + x] = s / (min(w - 1, x + r) - max(0, x - r) + 1)
                val add = x + 1 + r; if (add < w) s += g[row + add]
                val rem = x - r; if (rem >= 0) s -= g[row + rem]
            }
        }
        val col = IntArray(w)
        for (yy in 0..min(h - 1, r)) { val row = yy * w; for (x in 0 until w) col[x] += tmp[row + x] }
        for (y in 0 until h) {
            val n = min(h - 1, y + r) - max(0, y - r) + 1
            val row = y * w
            for (x in 0 until w) out[row + x] = col[x] / n
            val add = y + 1 + r
            if (add < h) { val ra = add * w; for (x in 0 until w) col[x] += tmp[ra + x] }
            val rem = y - r
            if (rem >= 0) { val rr = rem * w; for (x in 0 until w) col[x] -= tmp[rr + x] }
        }
        return out
    }
}
