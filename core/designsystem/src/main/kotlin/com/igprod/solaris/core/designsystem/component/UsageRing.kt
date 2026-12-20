package com.igprod.solaris.core.designsystem.component

import android.graphics.BlurMaskFilter
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import kotlin.math.cos
import kotlin.math.sin

/**
 * Colours of a usage ring, sampled from the reference sheets.
 *
 * The arc is a glass tube lit from above: [inner] runs along its inner edge and [outer] along its
 * outer edge, each from the arc's start to its end in evenly spaced stops, and across the band the
 * colour moves from one to the other. So the upper half of a ring can be lighter outside and the
 * lower half lighter inside. [track] colours the empty part by degrees after the arc's end; its last
 * colour runs on to the arc's start and also tints the shade along the upper inside edge. [ticks]
 * are the angles of the faint seams some reference rings show on their track, drawn in [tick].
 * [lead] is the lighter arc some reference rings show just before the arc's start.
 */
@Immutable
data class RingColors(
    val inner: List<Color>,
    val outer: List<Color>,
    val track: List<Pair<Float, Color>>,
    val glow: Color,
    val tick: Color = Color.Transparent,
    val ticks: List<Float> = emptyList(),
    val lead: RingLead? = null,
)

/**
 * A lighter arc on the track from [from] (degrees, 0 = 3 o'clock, clockwise) up to the arc's start:
 * rounded where it begins, cut straight where the arc begins, and coloured like the arc ([inner] and
 * [outer] edge colours spread evenly along it). A long arc that reaches it hides the part it covers.
 */
@Immutable
data class RingLead(val from: Float, val inner: List<Color>, val outer: List<Color>)

object RingDefaults {
    val Cpu = RingColors(
        inner = listOf(
            Color(0xFF14ABFB), Color(0xFF34BAF9), Color(0xFF40B4F8), Color(0xFF3CB6F7),
            Color(0xFF3ABBF8), Color(0xFF3AB9F6), Color(0xFF3AB7F7),
        ),
        outer = listOf(
            Color(0xFF14B8FC), Color(0xFF6DDFFE), Color(0xFFA6ECFE), Color(0xFFBEF0FE),
            Color(0xFFBBEEFE), Color(0xFFB5EBFD), Color(0xFF8EDFFE),
        ),
        track = listOf(
            0f to Color(0xFF80C9FD), 10f to Color(0xFF88CBFD), 50f to Color(0xFFB2D2FD),
            80f to Color(0xFFB8CEFD), 110f to Color(0xFFD6D8FB), 120f to Color(0xFFDCDCFB),
            140f to Color(0xFFDDD2F5), 176f to Color(0xFFDBCDE9), 200f to Color(0xFFE1D5E6),
            220f to Color(0xFFDED3E4), 250f to Color(0xFFDCDAEB),
        ),
        glow = Color(0xFF22AEF8),
        tick = Color(0x334C93F7),
        ticks = listOf(0f),
    )
    val Ram = RingColors(
        inner = listOf(
            Color(0xFFFE8E11), Color(0xFFFD8F0C), Color(0xFFFA7C02), Color(0xFFFC8F0A),
            Color(0xFFFA8B05), Color(0xFFFBA10B), Color(0xFFFEB519), Color(0xFFFFCC3D),
            Color(0xFFFED050), Color(0xFFFECD51), Color(0xFFFCBA22), Color(0xFFFDBB35),
        ),
        outer = listOf(
            Color(0xFFFDBC0A), Color(0xFFFDBF11), Color(0xFFFEB610), Color(0xFFFDC018),
            Color(0xFFFEB006), Color(0xFFFFC211), Color(0xFFFEC328), Color(0xFFFEC53B),
            Color(0xFFFDAB1C), Color(0xFFFEA81E), Color(0xFFFA950F), Color(0xFFFBA036),
        ),
        track = listOf(
            0f to Color(0xFFF9D0BF), 68f to Color(0xFFFBD4C4), 78f to Color(0xFFFDC9AC),
            100f to Color(0xFFFED1B2), 151f to Color(0xFFFECB94),
        ),
        glow = Color(0xFFFFAE1A),
        tick = Color(0x33F79C6E),
        ticks = listOf(180f),
    )
    val Storage = RingColors(
        inner = listOf(
            Color(0xFFFD6809), Color(0xFFFD680A), Color(0xFFFC6C15), Color(0xFFFB6817),
            Color(0xFFFD6425), Color(0xFFFC5525), Color(0xFFFB5433), Color(0xFFFB5740),
            Color(0xFFFA493A), Color(0xFFF96054), Color(0xFFFA7060), Color(0xFFF9806D),
            Color(0xFFFD734E), Color(0xFFFC9061),
        ),
        outer = listOf(
            Color(0xFFFD9A11), Color(0xFFFCB12B), Color(0xFFFEC34B), Color(0xFFFD9D32),
            Color(0xFFFD7F2E), Color(0xFFFC824B), Color(0xFFFD895E), Color(0xFFFC6D50),
            Color(0xFFFD6954), Color(0xFFFB6459), Color(0xFFFA5548), Color(0xFFFB4639),
            Color(0xFFFE3E29), Color(0xFFFC3E1E),
        ),
        track = listOf(
            0f to Color(0xFFFEB4A0), 30f to Color(0xFFFEB4A0), 50f to Color(0xFFFEB8A0),
            70f to Color(0xFFFDC2A8), 101f to Color(0xFFFEC4A8),
        ),
        glow = Color(0xFFFC5E4E),
    )
}

/** The same ring for the dark theme: its pale track sunk into the smoked glass it sits on. */
private fun RingColors.night() = copy(track = track.map { (angle, colour) -> angle to lerp(colour, NightTrackGround, 0.72f) })

private val NightTrackGround = Color(0xFF26282E)

/**
 * A glossy usage ring. [progress] is 0..1, [startAngle] in degrees (0 = 3 o'clock, clockwise), so a
 * screen can place each ring's arc where its design wants it. The ring fills the composable, with
 * no white rim or white light around it.
 */
@Composable
fun UsageRing(
    progress: Float,
    colors: RingColors,
    modifier: Modifier = Modifier,
    startAngle: Float = -90f,
    strokeWidth: Dp = 9.5.dp,
    glowRadius: Dp = 5.dp,
    content: @Composable BoxScope.() -> Unit,
) = UsageRing({ progress }, colors, modifier, startAngle, strokeWidth, glowRadius, content)

/** [UsageRing] whose [progress] is read while drawing only: a value that moves every frame redraws the arc, nothing else. */
@Composable
fun UsageRing(
    progress: () -> Float,
    colors: RingColors,
    modifier: Modifier = Modifier,
    startAngle: Float = -90f,
    strokeWidth: Dp = 9.5.dp,
    glowRadius: Dp = 5.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val ring = if (SolarisColors.Dark) remember(colors) { colors.night() } else colors
    Box(
        modifier = modifier.drawBehind {
            drawUsageRing(progress().coerceIn(0f, 1f), ring, startAngle, strokeWidth.toPx(), glowRadius.toPx())
        },
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/** How far the arc moves from its inner colour to its outer colour across the band (-1 inner edge, 1 outer edge). */
private val BandBlend = listOf(
    -1f to 0f, -0.79f to 0f, -0.53f to 0.3f, -0.2f to 0.37f, 0f to 0.43f, 0.42f to 0.7f, 0.79f to 1f, 1f to 1f,
)

private fun DrawScope.drawUsageRing(
    progress: Float,
    colors: RingColors,
    startAngle: Float,
    stroke: Float,
    glow: Float,
) {
    val radius = (size.minDimension - stroke) / 2f
    val outer = radius + stroke / 2f
    val inner = radius - stroke / 2f
    val topLeft = Offset(center.x - radius, center.y - radius)
    val arcSize = Size(radius * 2f, radius * 2f)
    val sweep = 360f * progress
    val bounds = Rect(center, outer + 8.dp.toPx())

    // Inside: the tube's tinted shade along the top edge.
    val shade = colors.track.last().second
    drawCircle(
        Brush.verticalGradient(
            0f to shade.copy(alpha = 0.6f),
            0.3f to shade.copy(alpha = 0f),
            startY = center.y - inner,
            endY = center.y + inner,
        ),
        radius = inner - 0.75.dp.toPx(),
        style = Stroke(1.5.dp.toPx()),
    )

    // Track with its seams and the arc's glow, all kept inside the band.
    layer(bounds) {
        rotate(startAngle + sweep, center) {
            drawCircle(
                brush = Brush.sweepGradient(*trackStops(colors.track, 360f - sweep), center = center),
                radius = radius,
                style = Stroke(stroke),
            )
        }
        colors.ticks.forEach { angle ->
            val a = Math.toRadians(angle.toDouble())
            val dir = Offset(cos(a).toFloat(), sin(a).toFloat())
            drawLine(
                colors.tick,
                center + dir * (inner - 1f),
                center + dir * (outer + 1f),
                strokeWidth = 1.6.dp.toPx(),
                blendMode = BlendMode.SrcAtop,
            )
        }
        if (sweep > 0f && glow > 0f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            drawIntoCanvas { canvas ->
                val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    style = android.graphics.Paint.Style.STROKE
                    strokeWidth = stroke
                    strokeCap = android.graphics.Paint.Cap.ROUND
                    color = colors.glow.copy(alpha = 0.38f).toArgb()
                    maskFilter = BlurMaskFilter(glow, BlurMaskFilter.Blur.NORMAL)
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
                }
                canvas.nativeCanvas.drawArc(
                    topLeft.x, topLeft.y, topLeft.x + arcSize.width, topLeft.y + arcSize.height,
                    startAngle, sweep, false, paint,
                )
            }
        }
    }

    val capFraction = ((stroke / 2f) / radius) * (180f / Math.PI.toFloat()) / 360f
    val band = Band(radius, stroke, outer, bounds, capFraction)

    // Arc: its inner colours, moving to its outer colours across the band (drawn only where the arc is).
    if (sweep > 0f) glassBand(band, startAngle, 0f, sweep, sweep, colors.inner, colors.outer, roundStart = true)

    // Lead-in, over the arc's rounded start so the two meet on a straight line.
    val lead = colors.lead ?: return
    val leadStart = ((lead.from - startAngle) % 360f + 360f) % 360f
    val span = 360f - leadStart
    val covered = if (sweep > 0f) sweep + 2f * capFraction * 360f - leadStart else 0f
    if (covered < span) glassBand(band, startAngle + leadStart, covered.coerceAtLeast(0f), span, span, lead.inner, lead.outer, roundStart = covered <= 0f, roundEnd = false)
}

/** Where the ring's band lies: centre line radius, width, outer edge, layer bounds and a cap's share of the circle. */
private class Band(val radius: Float, val stroke: Float, val outer: Float, val bounds: Rect, val capFraction: Float)

/**
 * A glossy stretch of the band from [from] to [to] degrees after [rotation], coloured by [inner]
 * and [outer] spread over 0 to [span] degrees and moving from one to the other across the band.
 */
private fun DrawScope.glassBand(
    band: Band,
    rotation: Float,
    from: Float,
    to: Float,
    span: Float,
    inner: List<Color>,
    outer: List<Color>,
    roundStart: Boolean,
    roundEnd: Boolean = true,
) {
    layer(band.bounds) {
        rotate(rotation, center) {
            val brush = Brush.sweepGradient(*arcStops(inner, span, band.capFraction), center = center)
            val topLeft = Offset(center.x - band.radius, center.y - band.radius)
            val arcSize = Size(band.radius * 2f, band.radius * 2f)
            val cap = if (roundStart && roundEnd) StrokeCap.Round else StrokeCap.Butt
            drawArc(brush, from, to - from, useCenter = false, topLeft = topLeft, size = arcSize, style = Stroke(band.stroke, cap = cap))
            if (roundStart != roundEnd) {
                val a = Math.toRadians((if (roundStart) from else to).toDouble())
                drawCircle(brush, band.stroke / 2f, center + Offset(cos(a).toFloat(), sin(a).toFloat()) * band.radius)
            }
        }
        layer(band.bounds, BlendMode.SrcAtop) {
            rotate(rotation, center) {
                drawCircle(
                    brush = Brush.sweepGradient(*arcStops(outer, span, band.capFraction), center = center),
                    radius = band.radius,
                    style = Stroke(band.stroke + 2f),
                )
            }
            drawCircle(
                brush = Brush.radialGradient(*bandMask(band.outer, band.radius, band.stroke), center = center, radius = band.outer),
                radius = band.outer + 2f,
                blendMode = BlendMode.DstIn,
            )
        }
    }
}

/** Draws [block] into an offscreen layer that is then composited with [blendMode]. */
private inline fun DrawScope.layer(bounds: Rect, blendMode: BlendMode = BlendMode.SrcOver, block: DrawScope.() -> Unit) {
    drawIntoCanvas { it.saveLayer(bounds, Paint().apply { this.blendMode = blendMode }) }
    block()
    drawIntoCanvas { it.restore() }
}

/** Track stops, rotated so 0 is the arc's end: the listed colours, then the colour at the arc's start up to it. */
private fun trackStops(track: List<Pair<Float, Color>>, span: Float): Array<Pair<Float, Color>> {
    val cut = span.coerceAtLeast(1f)
    val stops = track.filter { it.first < cut }.map { it.first / 360f to it.second }.toMutableList()
    if (stops.isEmpty() || stops.first().first > 0f) stops.add(0, 0f to track.first().second)
    val atStart = colourAt(track, cut)
    stops += cut / 360f to atStart
    if (cut < 360f) stops += 1f to atStart
    return stops.toTypedArray()
}

private fun colourAt(track: List<Pair<Float, Color>>, degrees: Float): Color {
    val next = track.indexOfFirst { it.first >= degrees }
    return when {
        next < 0 -> track.last().second
        next == 0 -> track.first().second
        else -> {
            val (d0, c0) = track[next - 1]
            val (d1, c1) = track[next]
            lerp(c0, c1, (degrees - d0) / (d1 - d0))
        }
    }
}

/** Arc stops, rotated so 0 is its start: the colours spread over the sweep; the caps keep the end colours. */
private fun arcStops(colours: List<Color>, sweep: Float, capFraction: Float): Array<Pair<Float, Color>> {
    val end = (sweep / 360f).coerceAtMost(1f)
    val last = (colours.size - 1).coerceAtLeast(1)
    return buildList {
        colours.forEachIndexed { i, c -> add(end * i / last to c) }
        val after = (end + capFraction).coerceAtMost(1f)
        val before = (1f - capFraction).coerceAtLeast(after)
        add(after to colours.last())
        add(before to colours.first())
        add(1f to colours.first())
    }.distinctBy { it.first }.toTypedArray()
}

/** Alpha mask across the band (radial-gradient stops over the outer radius), following [BandBlend]. */
private fun bandMask(outer: Float, radius: Float, stroke: Float): Array<Pair<Float, Color>> =
    (listOf(0f to Color.Transparent) + BandBlend.map { (u, w) -> (radius + u * stroke / 2f) / outer to Color.Black.copy(alpha = w) })
        .toTypedArray()
