package com.james.plainpage.ocr.core

import kotlin.math.max
import kotlin.math.min

/** Axis-aligned box in pixels. */
data class Box(val l: Float, val t: Float, val r: Float, val b: Float, val score: Float = 1f) {
    val w get() = r - l
    val h get() = b - t
    val cy get() = (t + b) / 2
}

/** A recognised piece of text with its box normalised to 0..1 of the page image. */
data class OcrWord(val text: String, val box: Box, val confidence: Float)

/** Greedy CTC decoding for PaddleOCR recognisers (softmax already applied by the model). */
object CtcDecoder {
    /**
     * [probs] is [steps x classes] row-major. Class 0 is blank, 1..n map to [dict], and the
     * class after the dictionary is a space.
     */
    fun decode(probs: FloatArray, steps: Int, classes: Int, dict: List<String>): Pair<String, Float> {
        val sb = StringBuilder()
        var prev = -1
        var confSum = 0f; var confN = 0
        for (t in 0 until steps) {
            var bi = 0; var bv = -1f
            val off = t * classes
            for (c in 0 until classes) if (probs[off + c] > bv) { bv = probs[off + c]; bi = c }
            if (bi != 0 && bi != prev) {
                sb.append(if (bi - 1 < dict.size) dict[bi - 1] else " ")
                confSum += bv; confN++
            }
            prev = bi
        }
        return sb.toString().trim() to (if (confN == 0) 0f else confSum / confN)
    }
}

/** DB (differentiable binarisation) text-detector post-processing, simplified to upright boxes. */
object DbPostProcess {
    fun boxes(
        prob: FloatArray, w: Int, h: Int,
        thresh: Float = 0.3f, boxThresh: Float = 0.6f, unclipRatio: Float = 1.6f, minSize: Int = 2,
    ): List<Box> {
        val seen = BooleanArray(w * h)
        val stack = IntArray(w * h)
        val out = ArrayList<Box>()
        for (start in 0 until w * h) {
            if (seen[start] || prob[start] <= thresh) continue
            var sp = 0; stack[sp++] = start; seen[start] = true
            var minX = w; var minY = h; var maxX = 0; var maxY = 0
            var sum = 0f; var n = 0
            while (sp > 0) {
                val p = stack[--sp]
                val x = p % w; val y = p / w
                minX = min(minX, x); maxX = max(maxX, x); minY = min(minY, y); maxY = max(maxY, y)
                sum += prob[p]; n++
                if (x > 0 && !seen[p - 1] && prob[p - 1] > thresh) { seen[p - 1] = true; stack[sp++] = p - 1 }
                if (x < w - 1 && !seen[p + 1] && prob[p + 1] > thresh) { seen[p + 1] = true; stack[sp++] = p + 1 }
                if (y > 0 && !seen[p - w] && prob[p - w] > thresh) { seen[p - w] = true; stack[sp++] = p - w }
                if (y < h - 1 && !seen[p + w] && prob[p + w] > thresh) { seen[p + w] = true; stack[sp++] = p + w }
            }
            val bw = maxX - minX + 1; val bh = maxY - minY + 1
            // Narrow is fine (a lone "1"), tiny specks are not.
            if (bw < minSize || bh < minSize || bw * bh < 8) continue
            val score = sum / n
            if (score < boxThresh) continue
            // DB shrinks text regions during training; grow them back by area*ratio/perimeter.
            val d = bw * bh * unclipRatio / (2f * (bw + bh))
            out += Box(
                max(0f, minX - d), max(0f, minY - d),
                min(w.toFloat(), maxX + 1 + d), min(h.toFloat(), maxY + 1 + d), score
            )
        }
        return out
    }
}

object TextLayout {
    /** Sorts boxes into reading order: rows top to bottom, then left to right. */
    fun readingOrder(boxes: List<Box>): List<Box> = rows(boxes) { it }.flatten()

    fun <T> rows(items: List<T>, box: (T) -> Box): List<List<T>> {
        val sorted = items.sortedBy { box(it).cy }
        val rows = ArrayList<MutableList<T>>()
        for (it in sorted) {
            val b = box(it)
            val row = rows.lastOrNull()
            if (row != null) {
                val rb = box(row.last())
                val overlap = min(rb.b, b.b) - max(rb.t, b.t)
                if (overlap > 0.5f * min(rb.h, b.h)) { row += it; continue }
            }
            rows += mutableListOf(it)
        }
        return rows.map { r -> r.sortedBy { box(it).l } }
    }

    /** Plain text of a page: words on one row joined by spaces, rows by newlines. */
    fun plainText(words: List<OcrWord>): String =
        rows(words) { it.box }.joinToString("\n") { row -> row.joinToString(" ") { it.text } }
}
