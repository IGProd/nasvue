package com.igprod.solaris.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.frost
import kotlin.math.abs

/*
 * Measured on the System Monitor charts (sheet 2): a 2.6 dp line with a thin white sheen 2.2 dp above
 * it; the fill keeps about a third of the line colour under the highest point and thins out to
 * nothing at the bottom; the marker is a 4 dp ring 2.5 dp thick around a pale centre.
 */
private val SheenOffset = 2.2.dp
private val SheenWidth = 1.6.dp
private val MarkerRadius = 4.dp
private val MarkerRing = 2.5.dp
private val MarkerHalo = 6.5.dp

/**
 * Smooth line chart with a soft fill under it, as on System Monitor and Activity: [points] are
 * heights from 0 (bottom) to 1 (top), evenly spread across the width. The line takes the colours of
 * [line] (two or more) from start to end, so pale first colours make it fade in (on the dark theme
 * too: see [forDark]); the fill under it
 * takes the same colours at [fillAlpha] and fades out downwards, over [fadeDepth] below the highest
 * point when given (so a chart drawn above another one leaves it clean), else down to the bottom.
 * A ringed dot marks point [marker] when given.
 */
@Composable
fun AreaChart(
    points: List<Float>,
    line: List<Color>,
    modifier: Modifier = Modifier,
    marker: Int? = null,
    strokeWidth: Dp = 2.6.dp,
    fillAlpha: Float = 0.36f,
    fadeDepth: Dp = Dp.Unspecified,
) {
    val colours = if (SolarisColors.Dark) remember(line) { line.forDark() } else line
    // Offscreen, so the fade of the fill (DstIn) touches only what is drawn before it.
    Canvas(modifier.graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)) {
        if (points.size < 2 || colours.size < 2) return@Canvas
        val inset = strokeWidth.toPx()
        val h = size.height - 2 * inset
        val step = size.width / (points.size - 1)
        val pts = points.mapIndexed { i, v -> Offset(i * step, inset + h * (1f - v.coerceIn(0f, 1f))) }
        val curve = smoothPath(pts)
        val area = Path().apply {
            addPath(curve)
            lineTo(pts.last().x, size.height)
            lineTo(pts.first().x, size.height)
            close()
        }
        drawPath(area, Brush.horizontalGradient(colours.map { it.copy(alpha = it.alpha * fillAlpha) }))
        val top = pts.minOf { it.y }
        drawRect(
            Brush.verticalGradient(
                0f to Color.Black,
                0.3f to Color.Black.copy(alpha = 0.9f),
                0.55f to Color.Black.copy(alpha = 0.62f),
                1f to Color.Transparent,
                startY = top,
                endY = if (fadeDepth.isSpecified) top + fadeDepth.toPx() else size.height,
            ),
            blendMode = BlendMode.DstIn,
        )
        translate(top = -SheenOffset.toPx()) {
            drawPath(curve, frost(0.75f), style = Stroke(width = SheenWidth.toPx(), cap = StrokeCap.Round))
        }
        drawPath(
            curve,
            Brush.horizontalGradient(colours),
            style = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        if (marker != null && marker in pts.indices) {
            val p = pts[marker]
            val colour = colours.at(marker.toFloat() / (pts.size - 1))
            drawCircle(frost(0.85f), radius = MarkerHalo.toPx(), center = p)
            drawCircle(lerp(Color.White, colour, 0.25f), radius = MarkerRadius.toPx(), center = p)
            drawCircle(colour, radius = MarkerRadius.toPx(), center = p, style = Stroke(width = MarkerRing.toPx()))
        }
    }
}

/**
 * On the dark theme a pale stop would glow instead of fading the line in or out: each takes the
 * colour of the nearest strong stop, nearly transparent.
 */
private fun List<Color>.forDark(): List<Color> {
    val strong = indices.filter { this[it].luminance() < PALE }
    if (strong.isEmpty()) return this
    return mapIndexed { i, c -> if (c.luminance() < PALE) c else this[strong.minBy { abs(it - i) }].copy(alpha = 0.15f) }
}

private const val PALE = 0.7f

/** Colour of an evenly spread gradient at [fraction] of its length. */
private fun List<Color>.at(fraction: Float): Color {
    val position = fraction.coerceIn(0f, 1f) * (size - 1)
    val i = position.toInt().coerceAtMost(size - 2)
    return lerp(this[i], this[i + 1], position - i)
}

/** Curve through every point (cubic pieces with Catmull-Rom tangents, flattened at the ends). */
private fun smoothPath(pts: List<Offset>): Path = Path().apply {
    moveTo(pts[0].x, pts[0].y)
    for (i in 0 until pts.size - 1) {
        val p0 = pts[maxOf(i - 1, 0)]
        val p1 = pts[i]
        val p2 = pts[i + 1]
        val p3 = pts[minOf(i + 2, pts.size - 1)]
        val c1 = Offset(p1.x + (p2.x - p0.x) / 6f, p1.y + (p2.y - p0.y) / 6f)
        val c2 = Offset(p2.x - (p3.x - p1.x) / 6f, p2.y - (p3.y - p1.y) / 6f)
        cubicTo(c1.x, c1.y, c2.x, c2.y, p2.x, p2.y)
    }
}
