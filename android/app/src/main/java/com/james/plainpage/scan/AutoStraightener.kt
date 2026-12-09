package com.james.plainpage.scan

import android.graphics.Bitmap
import android.util.Log
import com.james.plainpage.ocr.OcrEngine
import com.james.plainpage.scan.core.Straighten
import java.util.concurrent.Executors
import java.util.concurrent.Future
import kotlin.math.abs
import kotlin.math.max

/**
 * Decides how to turn a flattened page so it reads upright:
 *  1. [Straighten] finds the text-line direction (sideways or not) and the small skew angle.
 *  2. The OCR recogniser reads the main lines as-is and turned 180°; upside-down Latin text
 *     reads as low-confidence noise, which settles which way up the page is.
 * Uses only the models the app already ships, so it adds nothing to the download.
 */
class AutoStraightener(private val ocr: OcrEngine) {

    /** Apply [extraTurns] clockwise quarter turns, rotate by [skew] degrees (clockwise), then [bend]. */
    data class Decision(val extraTurns: Int, val skew: Float, val bend: List<Float> = emptyList())

    /** [page] is the flattened page as currently rotated; it is not recycled. */
    fun decide(page: Bitmap): Decision {
        // Work on a smaller copy: plenty for line angles and for reading a few lines of text.
        val scale = CHECK_SIDE / maxOf(page.width, page.height).toFloat()
        val flat = if (scale < 1f) ImageIO.smoothScale(page, (page.width * scale).toInt(), (page.height * scale).toInt()) else page
        // Most pages already sit the right way round and nearly level, so start the upright check
        // on the page as it is now, alongside the line analysis, and keep it if the analysis agrees.
        val early = pool.submit<Pair<Float, Float>?> { ocr.uprightScores(flat) }
        try {
            return decideOn(flat, early)
        } finally {
            // An unused early check must be done reading [flat] before it is freed.
            runCatching { early.get() }
            if (flat !== page) flat.recycle()
        }
    }

    /** One way of holding the page: quarter turns and skew, the check image, its text scores and curl. */
    private class View(val turns: Int, val skew: Float, val image: Bitmap, val scores: Pair<Float, Float>?, val bend: FloatArray) {
        val best get() = scores?.let { max(it.first, it.second) } ?: 0f
    }

    /**
     * The page turned [turns] quarters, levelled by its own line analysis, read by the text models
     * ([known] when that reading was already made) and measured for curl. The curl measurement
     * doesn't need the text models, so it runs alongside them.
     */
    private fun view(flat: Bitmap, turns: Int, st: Straighten.Result? = null, known: Future<Pair<Float, Float>?>? = null): View {
        val turned = ImageIO.rotate(flat, 90 * turns)
        val lines = st ?: ImageIO.grayThumb(turned, ANALYSIS_SIDE).let { (g, w, h) -> Straighten.analyze(g, w, h) }
        // Only trust a skew measured along these lines; if the analysis wants another turn, don't level.
        val skew = if (st != null || lines.quarterTurns == 0) lines.skew else 0f
        val image = ScanPipeline.deskew(turned, skew)
        if (turned !== flat && turned !== image) turned.recycle()
        val bend = pool.submit<FloatArray> { ImageIO.grayThumb(image, ANALYSIS_SIDE).let { (g, w, h) -> Straighten.bend(g, w, h) } }
        val scores = known?.get() ?: ocr.uprightScores(image)
        return View(turns, skew, image, scores, bend.get())
    }

    private fun decideOn(flat: Bitmap, early: Future<Pair<Float, Float>?>): Decision {
        val (gray, w, h) = ImageIO.grayThumb(flat, ANALYSIS_SIDE)
        val st = Straighten.analyze(gray, w, h)
        val asItIs = st.quarterTurns == 0 && abs(st.skew) <= EARLY_MAX_SKEW
        var pick = view(flat, st.quarterTurns, st, if (asItIs) early else null)

        // Forms, tables and long receipts can show almost as much "line" structure across the page
        // as along it. When the direction is unclear and the text doesn't read convincingly this
        // way, read the page turned a quarter too, and keep whichever way reads better.
        val unclear = st.turnRatio in AMBIGUOUS_LOW..AMBIGUOUS_HIGH
        val convincing = pick.scores?.let { (a, b) -> max(a, b) >= CONVINCING && abs(a - b) >= FLIP_MARGIN * 2 } == true
        if (unclear && !convincing) {
            val other = view(flat, (st.quarterTurns + 1) % 4)
            if (other.best >= MIN_FLIPPED && other.best > pick.best + FLIP_MARGIN) {
                if (pick.image !== flat) pick.image.recycle()
                pick = other
            } else if (other.image !== flat) other.image.recycle()
        }
        val scores = pick.scores
        // Residual tilt that changes down the page (a curled sheet), measured after the deskew.
        val knots = pick.bend
        if (pick.image !== flat) pick.image.recycle()
        val upsideDown = scores != null && scores.second > scores.first + FLIP_MARGIN && scores.second > MIN_FLIPPED
        // Turning 180° keeps each line's slope but mirrors its height.
        val bend = if (!upsideDown) knots.toList()
        else (knots.size / 2 - 1 downTo 0).flatMap { listOf(1f - knots[2 * it], knots[2 * it + 1]) }
        Log.d(TAG, "turns=${pick.turns} (lines said ${st.quarterTurns}, ratio=${st.turnRatio}) skew=${pick.skew} strength=${st.strength} upright=$scores flip=$upsideDown bend=$bend")
        return Decision((pick.turns + if (upsideDown) 2 else 0) % 4, pick.skew, bend)
    }

    companion object {
        private const val TAG = "AutoStraighten"
        private const val ANALYSIS_SIDE = 900
        private const val CHECK_SIDE = 1400
        private const val FLIP_MARGIN = 0.08f
        private const val MIN_FLIPPED = 0.6f
        /** Line evidence this close both ways (turned / as-is) leaves sideways-or-not to the text models. */
        private const val AMBIGUOUS_LOW = 0.67f
        private const val AMBIGUOUS_HIGH = 1.5f
        /** A reading this confident settles the direction without trying the page turned. */
        private const val CONVINCING = 0.85f
        /** Skew (degrees) small enough that the upright check on the unlevelled page still holds. */
        private const val EARLY_MAX_SKEW = 3f

        /** Side work (early upright check, curl measurement); not the shared pool the filters fill. */
        private val pool = Executors.newCachedThreadPool { r -> Thread(r, "straighten").apply { isDaemon = true } }
    }
}
