package com.james.plainpage.scan.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** The looks a page can have. Stored by name in doc.json, so do not rename entries. */
enum class FilterType(val label: String) {
    ORIGINAL("Original"),
    ENHANCED("Enhanced"),
    BOLD("Bold"),
    GRAYSCALE("Grayscale"),
    BLACK_WHITE("B&W");

    companion object {
        fun parse(s: String?): FilterType = entries.firstOrNull { it.name == s } ?: ENHANCED
    }
}

/**
 * Image filters on packed ARGB pixels (Android's Bitmap.getPixels layout). Pure Kotlin so they
 * run in JVM unit tests and need no OpenCV.
 */
object Filters {

    /**
     * Bump whenever any filter's output changes. Finished pages kept in the render cache are
     * keyed on it, so a page shown again in a filter is re-rendered with the new look.
     */
    const val LOOK_VERSION = 7

    /**
     * Row bands run on all cores. Every pixel is computed exactly as in a single loop, so the
     * output is identical either way (a unit test checks this); off only for that comparison.
     */
    internal var parallel = true
    private val BANDS = max(1, Runtime.getRuntime().availableProcessors() * 2)

    /** Runs [body] over row bands [y0, y1) of 0 until [h], in parallel when [parallel] is on. */
    private inline fun rows(h: Int, crossinline body: (y0: Int, y1: Int) -> Unit) {
        val bands = if (parallel) min(h, BANDS) else 1
        if (bands <= 1) { body(0, h); return }
        java.util.stream.IntStream.range(0, bands).parallel().forEach { b -> body(h * b / bands, h * (b + 1) / bands) }
    }

    fun apply(type: FilterType, px: IntArray, w: Int, h: Int): IntArray = when (type) {
        FilterType.ORIGINAL -> px
        FilterType.ENHANCED -> enhance(px, w, h)
        FilterType.BOLD -> bold(px, w, h)
        FilterType.GRAYSCALE -> grayscale(px)
        FilterType.BLACK_WHITE -> blackWhite(px, w, h)
    }

    fun luma(c: Int): Int {
        val r = (c shr 16) and 0xFF; val g = (c shr 8) and 0xFF; val b = c and 0xFF
        return (r * 299 + g * 587 + b * 114) / 1000
    }

    fun gray(c: Int): Int = (0xFF shl 24) or (c shl 16) or (c shl 8) or c

    fun grayscale(px: IntArray): IntArray = IntArray(px.size) { val l = luma(px[it]); gray(l) }

    /**
     * The everyday document look: clean white paper with shadow and colour-cast removal, crisp
     * natural text weight (no ink bloat or eroded punctuation), and faithful colours for both
     * vivid logos and faint coloured stamps/links.
     */
    fun enhance(px: IntArray, w: Int, h: Int): IntArray = enhanceClean(px, w, h)

    /**
     * The strong document look: white paper, solid black text, ink colour kept.
     *  1. Paper map: the paper's own colour is estimated everywhere, per channel, and divided
     *     out. Shadows and coloured light (a bluish lamp, warm daylight) both vanish.
     *  2. Darkness: how much darker than the paper each pixel is, lightly smoothed so camera
     *     grain is not mistaken for ink.
     *  3. Noise floor and ink level, measured on this page: darkness at the level of paper
     *     grain maps to pure white, the page's typical ink maps to black, with a smooth curve
     *     in between. The floor is raised locally in dim or shadowed areas where grain is
     *     stronger, so a hand's shadow turns white instead of grey speckle. Faint print and
     *     pencil therefore come out as solid as bold print.
     *  4. Colour only where it is real (pen ink, stamps, highlighter); grey grain stays grey.
     */
    fun bold(px: IntArray, w: Int, h: Int): IntArray = clean(px, w, h, SHARPEN, keepColor = true, natural = false)

    /**
     * What the text recogniser reads: the same cleaning as [bold] in grey, without the
     * sharpening, which can merge or thin small isolated glyphs (a lone "1"). Independent of
     * the filter the user picked.
     */
    fun ocrInput(px: IntArray, w: Int, h: Int): IntArray = clean(px, w, h, 0f, keepColor = false, natural = false)

    private const val SHARPEN = 0.8f
    private const val SOFT_SHARPEN = 1.0f
    private const val PAPER_CELLS = 80     // paper map resolution along the long side
    private const val NOISE_CELL = 64      // px; patch size for the local grain estimate
    private const val INK_RANGE = 0.10f    // minimum darkness span from noise floor to black

    private fun clean(px: IntArray, w: Int, h: Int, sharpen: Float, keepColor: Boolean, natural: Boolean): IntArray {
        val n = px.size
        val bgR = paperMap(px, w, h, 16); val bgG = paperMap(px, w, h, 8); val bgB = paperMap(px, w, h, 0)
        val dark = FloatArray(n)
        val sat = if (keepColor) FloatArray(n) else null
        rows(h) { ya, yb ->
          val rowR = FloatArray(w); val rowG = FloatArray(w); val rowB = FloatArray(w)
          for (y in ya until yb) {
            bgR.row(y, w, rowR); bgG.row(y, w, rowG); bgB.row(y, w, rowB)
            val base = y * w
            for (x in 0 until w) {
                val i = base + x; val c = px[i]
                val r = min(1.2f, ((c shr 16) and 0xFF) * rowR[x])
                val g = min(1.2f, ((c shr 8) and 0xFF) * rowG[x])
                val b = min(1.2f, (c and 0xFF) * rowB[x])
                val l = 0.299f * r + 0.587f * g + 0.114f * b
                dark[i] = if (l >= 1f) 0f else if (l <= 0f) 1f else 1f - l
                if (sat != null) sat[i] = max(abs(r - l), max(abs(g - l), abs(b - l)))
            }
          }
        }
        val ds = smooth(dark, w, h)

        // Global noise floor (robust spread of mostly-paper pixels) and typical ink darkness.
        val hist = IntArray(BINS); for (v in ds) hist[bin(v)]++
        val med = percentile(hist, n, 0.5f)
        val dev = IntArray(BINS); for (v in ds) dev[bin(abs(v - med))]++
        val sigma = percentile(dev, n, 0.5f) * 1.4826f
        val t0 = med + 3f * sigma + 0.015f
        val inkHist = IntArray(BINS); var inkCount = 0
        for (k in bin(t0 + 0.05f) until BINS) { inkHist[k] = hist[k]; inkCount += hist[k] }
        val t1 = max(if (inkCount > 0) percentile(inkHist, inkCount, 0.55f) else 0f, t0 + INK_RANGE)
        val (noise, level) = localNoise(ds, w, h, 3f * sigma)

        val detail = if (sharpen > 0f) smooth(ds, w, h) else null
        val satS = sat?.let { smooth(it, w, h) }
        val out = IntArray(n)
        rows(h) { ya, yb ->
          val rowN = FloatArray(w); val rowL = FloatArray(w)
          val rowR = FloatArray(w); val rowG = FloatArray(w); val rowB = FloatArray(w)
          for (y in ya until yb) {
            noise.row(y, w, rowN); level.row(y, w, rowL)
            if (satS != null) { bgR.row(y, w, rowR); bgG.row(y, w, rowG); bgB.row(y, w, rowB) }
            val base = y * w
            for (x in 0 until w) {
                val i = base + x
                val t0m = max(t0, rowL[x] + 3.5f * rowN[x] + 0.015f)
                val t1m = max(t1, t0m + INK_RANGE)
                val d = if (detail != null) ds[i] + sharpen * (ds[i] - detail[i]) else ds[i]
                val k = if (natural) naturalTone(d, t0m) else {
                    var f = (d - t0m) / (t1m - t0m)
                    f = if (f <= 0f) 0f else if (f >= 1f) 1f else f
                    f * f * (3f - 2f * f)
                }
                val lo = 1f - 0.97f * k
                if (satS == null) { out[i] = gray(clamp255(lo * 255f)); continue }
                var gain = (satS[i] - 0.07f) * 10f
                if (gain <= 0f) { val v = clamp255(lo * 255f); out[i] = gray(v); continue }
                if (gain > 1f) gain = 1f
                gain *= 1.1f + 1.4f * k
                val c = px[i]
                val r = min(1.2f, ((c shr 16) and 0xFF) * rowR[x])
                val g = min(1.2f, ((c shr 8) and 0xFF) * rowG[x])
                val b = min(1.2f, (c and 0xFF) * rowB[x])
                val l = 0.299f * r + 0.587f * g + 0.114f * b
                out[i] = (0xFF shl 24) or (clamp255((lo + (r - l) * gain) * 255f) shl 16) or
                    (clamp255((lo + (g - l) * gain) * 255f) shl 8) or clamp255((lo + (b - l) * gain) * 255f)
            }
          }
        }
        return out
    }

    /**
     * Ink strength 0..1 for [enhance], from [d], the pixel's darkness against the paper, and
     * [t0], the noise floor there. Unlike [bold] this is not scaled to the page's typical ink:
     * a stroke keeps its own darkness (stretched, since the paper is now white), so thin print
     * stays thin and grey pencil stays grey. A soft start keeps paper grain from turning to speckle.
     */
    private fun naturalTone(d: Float, t0: Float): Float {
        val x = d - t0
        if (x <= 0f) return 0f
        val e = if (x < NATURAL_KNEE) x * x / (2f * NATURAL_KNEE) else x - NATURAL_KNEE / 2f
        val lin = min(1f, e * NATURAL_GAIN / 0.97f)
        val r = 1f - lin
        return 1f - r * r  // ease-out: stroke cores reach black, faint edges stay lighter
    }
    private const val NATURAL_KNEE = 0.08f
    // Tuned on a printed letter viewed as a whole page on a phone: black text without the
    // washed-out look, still a step lighter than Bold.
    private const val NATURAL_GAIN = 3.0f

    private const val ENHANCE_KNEE = 0.025f
    private const val ENHANCE_RL_ITERS = 6
    private const val ENHANCE_POST_USM = 0.25f

    /**
     * Clean, crisp document enhancement powered by regularized Richardson-Lucy deconvolution:
     *  1. Per-channel paper map divides out uneven lighting, shadows, and colour casts.
     *  2. Global + local paper noise floor is measured on smoothed darkness; pre-subtracting
     *     most of the local floor keeps paper grain at zero so deconvolution never amplifies
     *     background noise.
     *  3. Regularized Richardson-Lucy deconvolution (positivity-preserving, scale-aware Gaussian
     *     PSF) mathematically inverts camera lens and bilinear warp blur, narrowing soft letter
     *     strokes back to crisp print without unsharp-mask halos or stroke bloating.
     *  4. Hue-preserving proportional tone mapping gated by relative saturation (`spread / cMax`):
     *     black/grey text stretches tightly to the page's adaptive black point for solid black
     *     cores, faint coloured stamps keep their crisp hue, and vivid logos scale RGB
     *     proportionally on a wider span so their exact hue and brightness stay natural.
     */
    private fun enhanceClean(px: IntArray, w: Int, h: Int): IntArray {
        val n = px.size
        val bgR = paperMap(px, w, h, 16); val bgG = paperMap(px, w, h, 8); val bgB = paperMap(px, w, h, 0)
        val dR = FloatArray(n); val dG = FloatArray(n); val dB = FloatArray(n)
        val dark = FloatArray(n)
        rows(h) { ya, yb ->
            val rowR = FloatArray(w); val rowG = FloatArray(w); val rowB = FloatArray(w)
            for (y in ya until yb) {
                bgR.row(y, w, rowR); bgG.row(y, w, rowG); bgB.row(y, w, rowB)
                val base = y * w
                for (x in 0 until w) {
                    val i = base + x; val c = px[i]
                    val r = min(1.2f, ((c shr 16) and 0xFF) * rowR[x])
                    val g = min(1.2f, ((c shr 8) and 0xFF) * rowG[x])
                    val b = min(1.2f, (c and 0xFF) * rowB[x])
                    dR[i] = if (r >= 1f) 0f else if (r <= 0f) 1f else 1f - r
                    dG[i] = if (g >= 1f) 0f else if (g <= 0f) 1f else 1f - g
                    dB[i] = if (b >= 1f) 0f else if (b <= 0f) 1f else 1f - b
                    val l = 0.299f * r + 0.587f * g + 0.114f * b
                    dark[i] = if (l >= 1f) 0f else if (l <= 0f) 1f else 1f - l
                }
            }
        }

        // Paper noise floor (global MAD + local shadowed-patch floor) on smoothed darkness.
        val ds = smooth(dark, w, h)
        val hist = IntArray(BINS); for (v in ds) hist[bin(v)]++
        val med = percentile(hist, n, 0.5f)
        val dev = IntArray(BINS); for (v in ds) dev[bin(abs(v - med))]++
        val sigma = percentile(dev, n, 0.5f) * 1.4826f
        val t0 = med + 3f * sigma + 0.015f
        val (noise, level) = localNoise(ds, w, h, 3f * sigma)

        // High-frequency pixel grain amplitude for RL damping & neutral chroma gating.
        val hfDev = IntArray(BINS)
        for (i in 0 until n) hfDev[bin(abs(dark[i] - ds[i]))]++
        val sigmaRaw = percentile(hfDev, n, 0.5f) * 1.4826f
        val rlEps = max(0.025f, 2.5f * sigmaRaw)
        val chromaFloor = max(0.018f, 1.5f * sigmaRaw)

        // Pre-subtract 75% of the local paper floor before deconvolution and zero out pure paper
        // grain pixels (where both the smoothed neighbourhood and pixel itself sit within sensor
        // noise) so RL deconvolution never amplifies camera grain on blank paper.
        // Reuse `dark` to store the remaining per-pixel residual floor (`foot`).
        val grainMargin = 2.2f * sigmaRaw
        rows(h) { ya, yb ->
            val rowN = FloatArray(w); val rowL = FloatArray(w)
            for (y in ya until yb) {
                noise.row(y, w, rowN); level.row(y, w, rowL)
                val base = y * w
                for (x in 0 until w) {
                    val i = base + x
                    val t0m = max(t0, rowL[x] + 3.5f * rowN[x] + 0.015f)
                    val maxCh = max(dR[i], max(dG[i], dB[i]))
                    if (ds[i] <= t0m && maxCh <= t0m + grainMargin) {
                        dR[i] = 0f; dG[i] = 0f; dB[i] = 0f
                    } else {
                        val pre = t0m * 0.75f
                        dR[i] = max(0f, dR[i] - pre)
                        dG[i] = max(0f, dG[i] - pre)
                        dB[i] = max(0f, dB[i] - pre)
                    }
                    dark[i] = max(0.015f, t0m * 0.35f)
                }
            }
        }

        // Regularized Richardson-Lucy deconvolution per channel, reusing scratch buffers.
        val widePsf = max(w, h) >= 1500
        val scratchA = FloatArray(n)
        val scratchB = FloatArray(n)
        val scratchC = FloatArray(n)
        richardsonLucyInPlace(dR, w, h, ENHANCE_RL_ITERS, rlEps, widePsf, scratchA, scratchB, scratchC)
        richardsonLucyInPlace(dG, w, h, ENHANCE_RL_ITERS, rlEps, widePsf, scratchA, scratchB, scratchC)
        richardsonLucyInPlace(dB, w, h, ENHANCE_RL_ITERS, rlEps, widePsf, scratchA, scratchB, scratchC)

        // Subtle 3-tap micro-contrast finish on deconvolved channels.
        if (ENHANCE_POST_USM > 0f) {
            crispFinishInPlace(dR, w, h, ENHANCE_POST_USM, scratchA, scratchB)
            crispFinishInPlace(dG, w, h, ENHANCE_POST_USM, scratchA, scratchB)
            crispFinishInPlace(dB, w, h, ENHANCE_POST_USM, scratchA, scratchB)
        }

        // Adaptive black point on deconvolved ink cores (42nd percentile of ink) so normal
        // printed strokes reach solid black without thickening their outer antialiased edges.
        val inkHist = IntArray(BINS); var inkCount = 0
        for (i in 0 until n) {
            val l = 0.299f * dR[i] + 0.587f * dG[i] + 0.114f * dB[i]
            if (l > 0.05f) { inkHist[bin(min(1f, l))]++; inkCount++ }
        }
        val p42 = if (inkCount > 0) percentile(inkHist, inkCount, 0.42f) else 0.23f
        val textSpan = p42.coerceIn(0.15f, 0.29f)
        val colorSpan = max(0.56f, textSpan * 2.05f)

        val out = IntArray(n)
        rows(h) { ya, yb ->
            for (y in ya until yb) {
                val base = y * w
                for (x in 0 until w) {
                    val i = base + x
                    val foot = dark[i]
                    val cR = dR[i]; val cG = dG[i]; val cB = dB[i]
                    val cMax = max(cR, max(cG, cB))
                    if (cMax <= foot) {
                        out[i] = 0xFFFFFFFF.toInt()
                        continue
                    }

                    val cMin = min(cR, min(cG, cB))
                    val spread = cMax - cMin
                    val relSat = spread / cMax

                    // Relative saturation separates real colour (stamps/links/logos, relSat >= 0.42)
                    // from neutral black text with slight camera chromatic aberration (relSat <= 0.20).
                    val colorMix = ((spread - chromaFloor) / 0.035f).coerceIn(0f, 1f) *
                        ((relSat - 0.20f) / 0.22f).coerceIn(0f, 1f)
                    val vividMix = ((relSat - 0.35f) / 0.30f).coerceIn(0f, 1f) *
                        ((spread - 0.14f) / 0.20f).coerceIn(0f, 1f)

                    val span = textSpan + (colorSpan - textSpan) * vividMix

                    val cL = 0.299f * cR + 0.587f * cG + 0.114f * cB
                    // Gentle S-curve on neutral text: keeps outer antialiased edges thin & crisp
                    // (less than Bold) while pulling the body of every letter into true solid black.
                    val uNeutral = enhanceTone(cL, foot, textSpan)
                    val sNeutral = uNeutral * uNeutral * (3f - 2f * uNeutral)
                    val kNeutral = min(1f, (0.25f * uNeutral + 0.75f * sNeutral) * 1.5f)
                    val kMax = enhanceTone(cMax, foot, span)
                    val scale = kMax / cMax

                    val kR = kNeutral + (cR * scale - kNeutral) * colorMix
                    val kG = kNeutral + (cG * scale - kNeutral) * colorMix
                    val kB = kNeutral + (cB * scale - kNeutral) * colorMix

                    // True jet black (1.0) on neutral text cores; 0.98 headroom on vivid colours.
                    val inkDepth = 1.0f - 0.02f * colorMix
                    val oR = 1f - inkDepth * kR
                    val oG = 1f - inkDepth * kG
                    val oB = 1f - inkDepth * kB
                    out[i] = (0xFF shl 24) or (clamp255(oR * 255f) shl 16) or
                        (clamp255(oG * 255f) shl 8) or clamp255(oB * 255f)
                }
            }
        }
        return out
    }

    /**
     * In-place regularized Richardson-Lucy deconvolution on a non-negative darkness channel.
     * Positivity-preserving (no dark/bright ringing halos) and damped by [eps] to ignore grain.
     *
     * Each iteration is: blur the estimate, divide the observation by it, blur that ratio, and
     * multiply it into the estimate. The blurs are separable, so the work is fused into two
     * sweeps per iteration: the vertical half of one blur, the per-pixel step after it, and the
     * horizontal half of the next blur are done row by row together. Every value is computed
     * with the same arithmetic as running the steps one after another over the whole image.
     */
    private fun richardsonLucyInPlace(
        obs: FloatArray, w: Int, h: Int, iters: Int, eps: Float, widePsf: Boolean,
        est: FloatArray, tmp: FloatArray, conv: FloatArray,
    ) {
        // est = max(1e-4, obs); tmp = horizontal blur of est.
        rows(h) { ya, yb ->
            for (y in ya until yb) {
                val base = y * w
                for (x in 0 until w) {
                    val i = base + x
                    est[i] = max(1e-4f, obs[i])
                }
                blurRow(est, base, tmp, base, w, widePsf)
            }
        }
        for (it in 0 until iters) {
            // conv = horizontal blur of (obs + eps) / (vertical blur of tmp + eps).
            rows(h) { ya, yb ->
                val r = FloatArray(w)
                for (y in ya until yb) {
                    val base = y * w
                    blurColumn(tmp, y, w, h, r, widePsf)
                    for (x in 0 until w) r[x] = (obs[base + x] + eps) / (r[x] + eps)
                    blurRow(r, 0, conv, base, w, widePsf)
                }
            }
            // est = min(1.3, est * vertical blur of conv); tmp = horizontal blur of est for the next round.
            val last = it == iters - 1
            rows(h) { ya, yb ->
                val r = FloatArray(w)
                for (y in ya until yb) {
                    val base = y * w
                    blurColumn(conv, y, w, h, r, widePsf)
                    for (x in 0 until w) {
                        val i = base + x
                        est[i] = min(1.3f, est[i] * r[x])
                    }
                    if (!last) blurRow(est, base, tmp, base, w, widePsf)
                }
            }
        }
        System.arraycopy(est, 0, obs, 0, obs.size)
    }

    /** One row of [gaussian7] (wide) or [gaussian5]'s horizontal pass, from [s] at [so] into [d] at [dOff]. */
    private fun blurRow(s: FloatArray, so: Int, d: FloatArray, dOff: Int, w: Int, wide: Boolean) =
        if (wide) row7(s, so, d, dOff, w) else row5(s, so, d, dOff, w)

    /** Row [y] of [gaussian7] (wide) or [gaussian5]'s vertical pass over [t], into [d] (one row long). */
    private fun blurColumn(t: FloatArray, y: Int, w: Int, h: Int, d: FloatArray, wide: Boolean) {
        if (wide) {
            val r0 = max(0, y - 3) * w; val r1 = max(0, y - 2) * w; val r2 = max(0, y - 1) * w
            val r3 = y * w
            val r4 = min(h - 1, y + 1) * w; val r5 = min(h - 1, y + 2) * w; val r6 = min(h - 1, y + 3) * w
            for (x in 0 until w) {
                d[x] = (t[r0 + x] + 6f * t[r1 + x] + 15f * t[r2 + x] + 20f * t[r3 + x] +
                    15f * t[r4 + x] + 6f * t[r5 + x] + t[r6 + x]) * (1f / 64f)
            }
        } else {
            val r0 = max(0, y - 2) * w; val r1 = max(0, y - 1) * w; val r2 = y * w
            val r3 = min(h - 1, y + 1) * w; val r4 = min(h - 1, y + 2) * w
            for (x in 0 until w) {
                d[x] = (t[r0 + x] + 4f * t[r1 + x] + 6f * t[r2 + x] + 4f * t[r3 + x] + t[r4 + x]) * (1f / 16f)
            }
        }
    }

    /** Light 3-tap [1 2 1]/4 unsharp finish to tighten micro-edges after deconvolution. */
    private fun crispFinishInPlace(ch: FloatArray, w: Int, h: Int, amount: Float, tmp: FloatArray, blur: FloatArray) {
        gaussian3(ch, w, h, tmp, blur)
        rows(h) { ya, yb ->
            for (y in ya until yb) {
                val base = y * w
                for (x in 0 until w) {
                    val i = base + x
                    val v = ch[i]
                    ch[i] = max(0f, v + amount * (v - blur[i]))
                }
            }
        }
    }

    /** Separable 3-tap Gaussian [1 2 1]/4 (sigma ≈ 0.71 px). Safe when [src] === [out]. */
    private fun gaussian3(src: FloatArray, w: Int, h: Int, tmp: FloatArray, out: FloatArray) {
        rows(h) { ya, yb ->
            for (y in ya until yb) {
                row3(src, y * w, tmp, y * w, w)
            }
        }
        rows(h) { ya, yb ->
            for (y in ya until yb) {
                val r0 = max(0, y - 1) * w; val r1 = y * w; val r2 = min(h - 1, y + 1) * w
                for (x in 0 until w) {
                    out[r1 + x] = (tmp[r0 + x] + 2f * tmp[r1 + x] + tmp[r2 + x]) * 0.25f
                }
            }
        }
    }

    /** Separable 5-tap Gaussian [1 4 6 4 1]/16 (sigma ≈ 1.0 px). Safe when [src] === [out]. */
    private fun gaussian5(src: FloatArray, w: Int, h: Int, tmp: FloatArray, out: FloatArray) {
        rows(h) { ya, yb ->
            for (y in ya until yb) {
                row5(src, y * w, tmp, y * w, w)
            }
        }
        rows(h) { ya, yb ->
            for (y in ya until yb) {
                val r0 = max(0, y - 2) * w; val r1 = max(0, y - 1) * w; val r2 = y * w
                val r3 = min(h - 1, y + 1) * w; val r4 = min(h - 1, y + 2) * w
                for (x in 0 until w) {
                    out[r2 + x] = (tmp[r0 + x] + 4f * tmp[r1 + x] + 6f * tmp[r2 + x] + 4f * tmp[r3 + x] + tmp[r4 + x]) * (1f / 16f)
                }
            }
        }
    }

    /** Separable 7-tap Gaussian [1 6 15 20 15 6 1]/64 (sigma ≈ 1.22 px). Safe when [src] === [out]. */
    private fun gaussian7(src: FloatArray, w: Int, h: Int, tmp: FloatArray, out: FloatArray) {
        rows(h) { ya, yb ->
            for (y in ya until yb) {
                row7(src, y * w, tmp, y * w, w)
            }
        }
        rows(h) { ya, yb ->
            for (y in ya until yb) {
                val r0 = max(0, y - 3) * w; val r1 = max(0, y - 2) * w; val r2 = max(0, y - 1) * w
                val r3 = y * w
                val r4 = min(h - 1, y + 1) * w; val r5 = min(h - 1, y + 2) * w; val r6 = min(h - 1, y + 3) * w
                for (x in 0 until w) {
                    out[r3 + x] = (tmp[r0 + x] + 6f * tmp[r1 + x] + 15f * tmp[r2 + x] + 20f * tmp[r3 + x] +
                        15f * tmp[r4 + x] + 6f * tmp[r5 + x] + tmp[r6 + x]) * (1f / 64f)
                }
            }
        }
    }

    // Horizontal halves of the blurs, one row at a time: [s] from offset [so] into [d] from [dOff].
    // Away from the row ends no neighbour can fall outside the row, so the middle skips the edge
    // clamping; the ends use it. Same arithmetic in both, so the results are identical.

    /** [1 2 1]/4. */
    private fun row3(s: FloatArray, so: Int, d: FloatArray, dOff: Int, w: Int) {
        fun at(x: Int) = (s[so + max(0, x - 1)] + 2f * s[so + x] + s[so + min(w - 1, x + 1)]) * 0.25f
        if (w < 4) { for (x in 0 until w) d[dOff + x] = at(x); return }
        d[dOff] = at(0)
        var p0 = s[so]; var p1 = s[so + 1]
        for (x in 1 until w - 1) { val p2 = s[so + x + 1]; d[dOff + x] = (p0 + 2f * p1 + p2) * 0.25f; p0 = p1; p1 = p2 }
        d[dOff + w - 1] = at(w - 1)
    }

    /** [1 4 6 4 1]/16. */
    private fun row5(s: FloatArray, so: Int, d: FloatArray, dOff: Int, w: Int) {
        fun at(x: Int): Float {
            val a = s[so + max(0, x - 2)]; val b = s[so + max(0, x - 1)]; val c = s[so + x]
            val e1 = s[so + min(w - 1, x + 1)]; val e2 = s[so + min(w - 1, x + 2)]
            return (a + 4f * b + 6f * c + 4f * e1 + e2) * (1f / 16f)
        }
        if (w < 6) { for (x in 0 until w) d[dOff + x] = at(x); return }
        for (x in 0 until 2) d[dOff + x] = at(x)
        var p0 = s[so]; var p1 = s[so + 1]; var p2 = s[so + 2]; var p3 = s[so + 3]
        for (x in 2 until w - 2) {
            val p4 = s[so + x + 2]
            d[dOff + x] = (p0 + 4f * p1 + 6f * p2 + 4f * p3 + p4) * (1f / 16f)
            p0 = p1; p1 = p2; p2 = p3; p3 = p4
        }
        for (x in w - 2 until w) d[dOff + x] = at(x)
    }

    /** [1 6 15 20 15 6 1]/64. */
    private fun row7(s: FloatArray, so: Int, d: FloatArray, dOff: Int, w: Int) {
        fun at(x: Int): Float {
            val p0 = s[so + max(0, x - 3)]; val p1 = s[so + max(0, x - 2)]; val p2 = s[so + max(0, x - 1)]
            val p3 = s[so + x]
            val p4 = s[so + min(w - 1, x + 1)]; val p5 = s[so + min(w - 1, x + 2)]; val p6 = s[so + min(w - 1, x + 3)]
            return (p0 + 6f * p1 + 15f * p2 + 20f * p3 + 15f * p4 + 6f * p5 + p6) * (1f / 64f)
        }
        if (w < 8) { for (x in 0 until w) d[dOff + x] = at(x); return }
        for (x in 0 until 3) d[dOff + x] = at(x)
        // The seven taps slide along in registers: one new load per pixel instead of seven.
        var p0 = s[so]; var p1 = s[so + 1]; var p2 = s[so + 2]; var p3 = s[so + 3]; var p4 = s[so + 4]; var p5 = s[so + 5]
        for (x in 3 until w - 3) {
            val p6 = s[so + x + 3]
            d[dOff + x] = (p0 + 6f * p1 + 15f * p2 + 20f * p3 + 15f * p4 + 6f * p5 + p6) * (1f / 64f)
            p0 = p1; p1 = p2; p2 = p3; p3 = p4; p4 = p5; p5 = p6
        }
        for (x in w - 3 until w) d[dOff + x] = at(x)
    }

    /** [1 2 3 2 1]/9, [smooth]'s kernel. */
    private fun rowSmooth(s: FloatArray, so: Int, d: FloatArray, dOff: Int, w: Int) {
        fun at(x: Int): Float {
            val a = s[so + max(0, x - 2)]; val b = s[so + max(0, x - 1)]; val c = s[so + x]
            val e1 = s[so + min(w - 1, x + 1)]; val e2 = s[so + min(w - 1, x + 2)]
            return (a + 2f * b + 3f * c + 2f * e1 + e2) * (1f / 9f)
        }
        if (w < 6) { for (x in 0 until w) d[dOff + x] = at(x); return }
        for (x in 0 until 2) d[dOff + x] = at(x)
        var p0 = s[so]; var p1 = s[so + 1]; var p2 = s[so + 2]; var p3 = s[so + 3]
        for (x in 2 until w - 2) {
            val p4 = s[so + x + 2]
            d[dOff + x] = (p0 + 2f * p1 + 3f * p2 + 2f * p3 + p4) * (1f / 9f)
            p0 = p1; p1 = p2; p2 = p3; p3 = p4
        }
        for (x in w - 2 until w) d[dOff + x] = at(x)
    }

    private fun enhanceTone(d: Float, t0: Float, span: Float): Float {
        val x = d - t0
        if (x <= 0f) return 0f
        val e = if (x < ENHANCE_KNEE) x * x / (2f * ENHANCE_KNEE) else x - ENHANCE_KNEE / 2f
        val u = e / span
        return if (u >= 1f) 1f else u
    }

    private fun clamp255(v: Float): Int { val i = (v + 0.5f).toInt(); return if (i < 0) 0 else if (i > 255) 255 else i }

    private const val BINS = 1024
    private fun bin(v: Float): Int { val k = (v * (BINS - 1)).toInt(); return if (k < 0) 0 else if (k > BINS - 1) BINS - 1 else k }
    private fun percentile(hist: IntArray, total: Int, q: Float): Float {
        val target = total * q; var acc = 0
        for (k in hist.indices) { acc += hist[k]; if (acc >= target) return (k + 0.5f) / (BINS - 1) }
        return 1f
    }

    /** A coarse grid of values, interpolated bilinearly between cell centres. */
    internal class Grid(private val v: FloatArray, private val gw: Int, private val gh: Int, private val cell: Float) {
        /** Per-column lookup, built once; one immutable object so threads can share it safely. */
        private class Cols(val a: IntArray, val b: IntArray, val t: FloatArray)
        @Volatile private var cols: Cols? = null

        /** Fills [out] with row [y] (fast path for whole-image loops). Safe to call from several threads. */
        fun row(y: Int, w: Int, out: FloatArray) {
            var c = cols
            if (c == null || c.a.size != w) {
                val a = IntArray(w); val b = IntArray(w); val t = FloatArray(w)
                for (x in 0 until w) {
                    val fx = ((x + 0.5f) / cell - 0.5f).coerceIn(0f, (gw - 1).toFloat())
                    a[x] = fx.toInt(); b[x] = min(gw - 1, a[x] + 1); t[x] = fx - a[x]
                }
                c = Cols(a, b, t); cols = c
            }
            val a = c.a; val b = c.b; val t = c.t
            val fy = ((y + 0.5f) / cell - 0.5f).coerceIn(0f, (gh - 1).toFloat())
            val y0 = fy.toInt(); val y1 = min(gh - 1, y0 + 1); val ty = fy - y0
            val r0 = y0 * gw; val r1 = y1 * gw
            for (x in 0 until w) {
                val top = v[r0 + a[x]] + (v[r0 + b[x]] - v[r0 + a[x]]) * t[x]
                val bot = v[r1 + a[x]] + (v[r1 + b[x]] - v[r1 + a[x]]) * t[x]
                out[x] = top + (bot - top) * ty
            }
        }
    }

    /**
     * Reciprocal paper brightness of one channel ([shift] 16/8/0 = R/G/B). 4x4 averages, then the 90th
     * percentile per cell (paper, stepping over text without chasing single bright noise
     * pixels), lifted towards brighter neighbours so cells full of ink still find the paper.
     */
    internal fun paperMap(px: IntArray, w: Int, h: Int, shift: Int): Grid {
        val ap = 4
        val aw = max(1, w / ap); val ah = max(1, h / ap)
        val avg = FloatArray(aw * ah)
        rows(ah) { ya, yb ->
          for (y in ya until yb) for (x in 0 until aw) {
            var s = 0
            for (dy in 0 until ap) {
                val row = min(h - 1, y * ap + dy) * w
                for (dx in 0 until ap) s += (px[row + min(w - 1, x * ap + dx)] shr shift) and 0xFF
            }
            avg[y * aw + x] = s / 16f
          }
        }
        val cell = max(2, max(w, h) / ap / PAPER_CELLS)
        val gw = (aw + cell - 1) / cell; val gh = (ah + cell - 1) / cell
        var grid = FloatArray(gw * gh)
        rows(gh) { ga, gb ->
          val buf = FloatArray(cell * cell)
          for (gy in ga until gb) for (gx in 0 until gw) {
            var k = 0
            for (y in gy * cell until min(ah, (gy + 1) * cell)) for (x in gx * cell until min(aw, (gx + 1) * cell)) buf[k++] = avg[y * aw + x]
            java.util.Arrays.sort(buf, 0, k)
            grid[gy * gw + gx] = buf[((k - 1) * 0.9f).toInt()]
          }
        }
        val lifted = FloatArray(grid.size)
        for (gy in 0 until gh) for (gx in 0 until gw) {
            var m = 0f
            for (dy in -1..1) for (dx in -1..1) {
                val yy = gy + dy; val xx = gx + dx
                if (yy in 0 until gh && xx in 0 until gw) m = max(m, grid[yy * gw + xx])
            }
            lifted[gy * gw + gx] = max(grid[gy * gw + gx], m - 12f)
        }
        grid = boxBlur3(lifted, gw, gh)
        // Stored as 1 / paper level so the per-pixel work is a multiply, not a divide.
        for (k in grid.indices) grid[k] = 1f / max(grid[k], 24f)
        return Grid(grid, gw, gh, (cell * ap).toFloat())
    }

    /**
     * Grain strength and paper darkness per patch, from the lighter part of each patch only
     * (10th and 30th percentile), so text in the patch does not count as noise.
     */
    private fun localNoise(ds: FloatArray, w: Int, h: Int, cap: Float): Pair<Grid, Grid> {
        val c = NOISE_CELL
        val gw = (w + c - 1) / c; val gh = (h + c - 1) / c
        var noise = FloatArray(gw * gh); var level = FloatArray(gw * gh)
        rows(gh) { ga, gb ->
          val hist = IntArray(256)
          for (gy in ga until gb) for (gx in 0 until gw) {
            hist.fill(0); var k = 0
            for (y in gy * c until min(h, (gy + 1) * c)) for (x in gx * c until min(w, (gx + 1) * c)) {
                hist[(ds[y * w + x] * 255f).toInt().coerceIn(0, 255)]++; k++
            }
            fun pct(q: Float): Float { var acc = 0; for (b in 0 until 256) { acc += hist[b]; if (acc >= k * q) return (b + 0.5f) / 255f }; return 1f }
            val p10 = pct(0.1f); val p30 = pct(0.3f)
            val nm = min((p30 - p10) / 0.757f, cap)
            noise[gy * gw + gx] = nm; level[gy * gw + gx] = p30 + 0.524f * nm
          }
        }
        repeat(2) { noise = boxBlur3(noise, gw, gh); level = boxBlur3(level, gw, gh) }
        return Grid(noise, gw, gh, c.toFloat()) to Grid(level, gw, gh, c.toFloat())
    }

    /**
     * Light smoothing, the same as two 3x3 box blurs: a 5-tap [1 2 3 2 1]/9 filter per axis,
     * edges clamped. Both passes walk the image row by row, which keeps it cache-friendly.
     */
    private fun smooth(src: FloatArray, w: Int, h: Int): FloatArray {
        val tmp = FloatArray(src.size)
        rows(h) { ya, yb ->
          for (y in ya until yb) {
            rowSmooth(src, y * w, tmp, y * w, w)
          }
        }
        val out = FloatArray(src.size)
        rows(h) { ya, yb ->
          for (y in ya until yb) {
            val ra = max(0, y - 2) * w; val rb = max(0, y - 1) * w; val rc = y * w
            val rd = min(h - 1, y + 1) * w; val re = min(h - 1, y + 2) * w
            for (x in 0 until w) {
                out[rc + x] = (tmp[ra + x] + 2f * tmp[rb + x] + 3f * tmp[rc + x] + 2f * tmp[rd + x] + tmp[re + x]) * (1f / 9f)
            }
          }
        }
        return out
    }

    private fun boxBlur3(src: FloatArray, w: Int, h: Int): FloatArray {
        val out = FloatArray(src.size)
        for (y in 0 until h) for (x in 0 until w) {
            var s = 0f; var n = 0
            for (dy in -1..1) for (dx in -1..1) {
                val xx = x + dx; val yy = y + dy
                if (xx in 0 until w && yy in 0 until h) { s += src[yy * w + xx]; n++ }
            }
            out[y * w + x] = s / n
        }
        return out
    }

    /** Crisp black-and-white: shadow/grain cleaning, then Sauvola adaptive threshold via integral images. */
    fun blackWhite(px: IntArray, w: Int, h: Int): IntArray {
        val norm = clean(px, w, h, SOFT_SHARPEN, keepColor = true, natural = true)
        val g = IntArray(norm.size) { luma(norm[it]) }
        val bin = sauvola(g, w, h)
        return IntArray(bin.size) { if (bin[it]) gray(255) else gray(0) }
    }

    /** true = white (background). */
    fun sauvola(g: IntArray, w: Int, h: Int, k: Double = 0.2, radius: Int = max(8, min(w, h) / 50)): BooleanArray {
        val iw = w + 1
        val sum = LongArray(iw * (h + 1))
        val sq = LongArray(iw * (h + 1))
        for (y in 0 until h) {
            var rs = 0L; var rq = 0L
            for (x in 0 until w) {
                val v = g[y * w + x].toLong()
                rs += v; rq += v * v
                sum[(y + 1) * iw + x + 1] = sum[y * iw + x + 1] + rs
                sq[(y + 1) * iw + x + 1] = sq[y * iw + x + 1] + rq
            }
        }
        val out = BooleanArray(w * h)
        rows(h) { ya, yb -> for (y in ya until yb) {
            val y0 = max(0, y - radius); val y1 = min(h, y + radius + 1)
            for (x in 0 until w) {
                val x0 = max(0, x - radius); val x1 = min(w, x + radius + 1)
                val n = ((y1 - y0) * (x1 - x0)).toDouble()
                val s = sum[y1 * iw + x1] - sum[y0 * iw + x1] - sum[y1 * iw + x0] + sum[y0 * iw + x0]
                val q = sq[y1 * iw + x1] - sq[y0 * iw + x1] - sq[y1 * iw + x0] + sq[y0 * iw + x0]
                val mean = s / n
                val sd = sqrt(max(0.0, q / n - mean * mean))
                val t = mean * (1 + k * (sd / 128.0 - 1))
                out[y * w + x] = g[y * w + x] > t || g[y * w + x] > 230
            }
        } }
        return out
    }
}
