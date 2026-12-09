package com.james.plainpage.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import com.james.plainpage.ui.theme.LocalExtraColors
import com.james.plainpage.ui.theme.Palette

/*
 * Brand drawings, made from a few paths so they stay crisp and add nothing to the download.
 * All of them draw in a 100x100 design box scaled to the given size.
 */

private fun DrawScope.unit(block: DrawScope.() -> Unit) {
    val s = minOf(size.width, size.height) / 100f
    translate((size.width - 100f * s) / 2, (size.height - 100f * s) / 2) { scale(s, s, pivot = Offset.Zero) { block() } }
}

/** The page outline of the logo: a sheet with a folded top-right corner. */
private fun pagePath(l: Float, t: Float, w: Float, h: Float, fold: Float) = Path().apply {
    moveTo(l + 4, t); lineTo(l + w - fold, t); lineTo(l + w, t + fold); lineTo(l + w, t + h - 4)
    quadraticTo(l + w, t + h, l + w - 4, t + h); lineTo(l + 4, t + h); quadraticTo(l, t + h, l, t + h - 4)
    lineTo(l, t + 4); quadraticTo(l, t, l + 4, t); close()
}

/**
 * The Plainpage mark: an ink page with a folded corner, three text lines, a marker swipe over
 * the first line, and four soft scan brackets around it.
 */
@Composable
fun BrandMark(modifier: Modifier = Modifier.size(40.dp), tile: Boolean = true) {
    val ink = MaterialTheme.colorScheme.primary
    val paper = if (LocalExtraColors.current.isDark) Palette.SurfaceAltDark else Palette.Canvas
    val marker = LocalExtraColors.current.highlight
    Canvas(modifier) {
        unit {
            if (tile) drawRoundRect(ink, Offset.Zero, Size(100f, 100f), CornerRadius(26f))
            val pageCol = if (tile) Color.White else ink
            val lineCol = if (tile) ink else paper
            val page = pagePath(30f, 24f, 40f, 52f, 12f)
            drawPath(page, pageCol)
            if (!tile) drawPath(page, ink, style = Stroke(3f))
            // folded corner
            drawPath(Path().apply { moveTo(58f, 24f); lineTo(58f, 32f); quadraticTo(58f, 36f, 62f, 36f); lineTo(70f, 36f); close() }, lineCol.copy(alpha = 0.35f))
            drawRoundRect(marker.copy(alpha = 0.9f), Offset(34f, 43f), Size(30f, 9f), CornerRadius(4f))
            listOf(46.5f to 26f, 58f to 26f, 66f to 17f).forEach { (y, w) ->
                drawLine(lineCol, Offset(37f, y), Offset(37f + w, y), strokeWidth = 3.4f, cap = StrokeCap.Round)
            }
            val b = if (tile) Color.White.copy(alpha = 0.85f) else ink
            val st = Stroke(4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            listOf(
                Path().apply { moveTo(16f, 30f); lineTo(16f, 20f); quadraticTo(16f, 16f, 20f, 16f); lineTo(30f, 16f) },
                Path().apply { moveTo(70f, 16f); lineTo(80f, 16f); quadraticTo(84f, 16f, 84f, 20f); lineTo(84f, 30f) },
                Path().apply { moveTo(84f, 70f); lineTo(84f, 80f); quadraticTo(84f, 84f, 80f, 84f); lineTo(70f, 84f) },
                Path().apply { moveTo(30f, 84f); lineTo(20f, 84f); quadraticTo(16f, 84f, 16f, 80f); lineTo(16f, 70f) },
            ).forEach { drawPath(it, b, style = st) }
        }
    }
}

/** A loose stack of three scanned pages: the empty-library picture. */
@Composable
fun PaperStackIllustration(modifier: Modifier = Modifier) {
    val ink = MaterialTheme.colorScheme.primary
    val sheet = MaterialTheme.colorScheme.surface
    val edge = MaterialTheme.colorScheme.outline
    val soft = MaterialTheme.colorScheme.primaryContainer
    val marker = LocalExtraColors.current.highlight
    Canvas(modifier) {
        unit {
            drawCircle(soft, 44f, Offset(50f, 54f))
            rotate(-10f, Offset(50f, 55f)) { drawPage(sheet, edge, ink, marker, false) }
            rotate(6f, Offset(50f, 55f)) { drawPage(sheet, edge, ink, marker, false) }
            drawPage(sheet, edge, ink, marker, true)
        }
    }
}

private fun DrawScope.drawPage(sheet: Color, edge: Color, ink: Color, marker: Color, front: Boolean) {
    val p = pagePath(29f, 20f, 42f, 56f, 11f)
    drawPath(p, sheet)
    drawPath(p, edge.copy(alpha = 0.6f), style = Stroke(1.2f))
    if (!front) return
    drawRoundRect(marker.copy(alpha = 0.8f), Offset(33f, 37f), Size(26f, 8f), CornerRadius(3f))
    listOf(41f to 24f, 50f to 30f, 57f to 30f, 64f to 18f).forEach { (y, w) ->
        drawLine(ink.copy(alpha = 0.85f), Offset(35f, y), Offset(35f + w, y), strokeWidth = 2.6f, cap = StrokeCap.Round)
    }
}

/** Onboarding 1: a phone outline over a page, with the live outline snapping on. */
@Composable
fun SnapIllustration(modifier: Modifier = Modifier) {
    val ink = MaterialTheme.colorScheme.primary
    val sheet = MaterialTheme.colorScheme.surface
    val edge = MaterialTheme.colorScheme.outline
    val soft = MaterialTheme.colorScheme.primaryContainer
    val steady = LocalExtraColors.current.success
    val marker = LocalExtraColors.current.highlight
    Canvas(modifier) {
        unit {
            drawCircle(soft, 46f, Offset(50f, 52f))
            rotate(-8f, Offset(50f, 60f)) { drawPage(sheet, edge, ink, marker, true) }
            // phone
            drawRoundRect(ink, Offset(22f, 12f), Size(56f, 80f), CornerRadius(10f), style = Stroke(3.5f))
            drawLine(ink, Offset(44f, 17f), Offset(56f, 17f), strokeWidth = 3f, cap = StrokeCap.Round)
            // live outline
            rotate(-8f, Offset(50f, 60f)) {
                drawPath(pagePath(29f, 20f, 42f, 56f, 0.1f), steady, style = Stroke(2.6f, join = StrokeJoin.Round))
                listOf(Offset(29f, 20f), Offset(71f, 20f), Offset(71f, 76f), Offset(29f, 76f)).forEach {
                    drawCircle(Color.White, 3.6f, it); drawCircle(steady, 2.2f, it)
                }
            }
        }
    }
}

/** Onboarding 2: a shield with a lock: nothing leaves the phone. */
@Composable
fun PrivacyIllustration(modifier: Modifier = Modifier) {
    val ink = MaterialTheme.colorScheme.primary
    val soft = MaterialTheme.colorScheme.primaryContainer
    val sheet = MaterialTheme.colorScheme.surface
    val marker = LocalExtraColors.current.highlight
    Canvas(modifier) {
        unit {
            drawCircle(soft, 46f, Offset(50f, 52f))
            val shield = Path().apply {
                moveTo(50f, 14f); lineTo(78f, 25f); lineTo(78f, 47f)
                cubicTo(78f, 66f, 66f, 80f, 50f, 88f); cubicTo(34f, 80f, 22f, 66f, 22f, 47f); lineTo(22f, 25f); close()
            }
            drawPath(shield, sheet)
            drawPath(shield, ink, style = Stroke(3.5f, join = StrokeJoin.Round))
            drawRoundRect(ink, Offset(38f, 46f), Size(24f, 20f), CornerRadius(4f))
            drawArc(ink, 180f, 180f, false, Offset(42f, 34f), Size(16f, 22f), style = Stroke(3.5f))
            drawCircle(marker, 3f, Offset(50f, 55f))
        }
    }
}

/** Onboarding 3: a magnifier over lines of text with one word highlighted. */
@Composable
fun SearchIllustration(modifier: Modifier = Modifier) {
    val ink = MaterialTheme.colorScheme.primary
    val soft = MaterialTheme.colorScheme.primaryContainer
    val sheet = MaterialTheme.colorScheme.surface
    val edge = MaterialTheme.colorScheme.outline
    val marker = LocalExtraColors.current.highlight
    Canvas(modifier) {
        unit {
            drawCircle(soft, 46f, Offset(50f, 52f))
            val p = pagePath(22f, 18f, 46f, 62f, 12f)
            drawPath(p, sheet); drawPath(p, edge.copy(alpha = 0.6f), style = Stroke(1.2f))
            listOf(32f to 30f, 40f to 26f, 48f to 30f, 56f to 22f, 64f to 28f).forEach { (y, w) ->
                drawLine(ink.copy(alpha = 0.45f), Offset(28f, y), Offset(28f + w, y), strokeWidth = 2.6f, cap = StrokeCap.Round)
            }
            drawRoundRect(marker, Offset(36f, 44f), Size(20f, 8f), CornerRadius(3f))
            drawLine(ink, Offset(38f, 48f), Offset(54f, 48f), strokeWidth = 2.6f, cap = StrokeCap.Round)
            drawCircle(sheet.copy(alpha = 0.6f), 13f, Offset(48f, 48f))
            drawCircle(ink, 13f, Offset(48f, 48f), style = Stroke(3.5f))
            drawLine(ink, Offset(57.5f, 57.5f), Offset(70f, 70f), strokeWidth = 5f, cap = StrokeCap.Round)
        }
    }
}

/** Camera permission: a camera with a heart-shaped promise that it is only for pages. */
@Composable
fun CameraIllustration(modifier: Modifier = Modifier, onDark: Boolean = true) {
    val ink = if (onDark) Palette.ScanAccent else MaterialTheme.colorScheme.primary
    val soft = if (onDark) Color.White.copy(alpha = 0.06f) else MaterialTheme.colorScheme.primaryContainer
    Canvas(modifier) {
        unit {
            drawCircle(soft, 46f, Offset(50f, 52f))
            val body = Path().apply {
                moveTo(24f, 38f); lineTo(36f, 38f); lineTo(41f, 31f); lineTo(59f, 31f); lineTo(64f, 38f); lineTo(76f, 38f)
                quadraticTo(80f, 38f, 80f, 42f); lineTo(80f, 70f); quadraticTo(80f, 74f, 76f, 74f); lineTo(24f, 74f)
                quadraticTo(20f, 74f, 20f, 70f); lineTo(20f, 42f); quadraticTo(20f, 38f, 24f, 38f); close()
            }
            drawPath(body, ink, style = Stroke(3.5f, join = StrokeJoin.Round))
            drawCircle(ink, 11f, Offset(50f, 56f), style = Stroke(3.5f))
            drawCircle(ink, 3f, Offset(70f, 46f))
        }
    }
}
