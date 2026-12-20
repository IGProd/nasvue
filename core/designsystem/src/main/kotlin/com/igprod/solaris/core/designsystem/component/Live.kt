package com.igprod.solaris.core.designsystem.component

import android.graphics.Matrix
import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.SweepGradientShader
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.igprod.solaris.core.designsystem.theme.InterFamily
import com.igprod.solaris.core.designsystem.theme.SolarisColors

private const val ROLL_MS = 420

/** Digits of equal width, so a figure that changes every frame does not shake: merge into a text style. */
val TabularFigures = TextStyle(fontFeatureSettings = "tnum")

/**
 * Text whose characters roll like an odometer when they change: the new one comes up from below as
 * the old one leaves at the top. Digits use tabular figures, so the width does not jump, and the
 * layout (and so the baseline) never moves: only the drawing slides.
 */
@Composable
fun RollingText(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    val tabular = remember(style) { style.copy(fontFeatureSettings = "tnum") }
    // One character per Text for the roll; screen readers get the whole text instead.
    Row(modifier.clearAndSetSemantics { contentDescription = text }) {
        // Keyed from the end, so "9" becoming "10" rolls the units and brings in the tens.
        text.forEachIndexed { index, char ->
            key(text.length - index) { RollingChar(char, tabular, color) }
        }
    }
}

@Composable
private fun RollingChar(char: Char, style: TextStyle, color: Color) {
    var current by remember { mutableStateOf(char) }
    var leaving by remember { mutableStateOf<Char?>(null) }
    val roll = remember { Animatable(1f) }
    LaunchedEffect(char) {
        if (char == current) return@LaunchedEffect
        leaving = current
        current = char
        roll.snapTo(0f)
        roll.animateTo(1f, tween(ROLL_MS, easing = FastOutSlowInEasing))
        leaving = null
    }
    Box(Modifier.clipToBounds()) {
        Text(current.toString(), style = style, color = color, modifier = Modifier.graphicsLayer { translationY = (1f - roll.value) * size.height })
        leaving?.let { old ->
            Text(
                old.toString(),
                style = style,
                color = color,
                modifier = Modifier.graphicsLayer {
                    translationY = -roll.value * size.height
                    alpha = 1f - roll.value
                },
            )
        }
    }
}

private val LiveLabel = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, letterSpacing = 0.3.sp)

/** "Live" with a beating green dot while values stream in; a still grey dot and [label] otherwise. */
@Composable
fun LiveBadge(live: Boolean, label: String, modifier: Modifier = Modifier) {
    val beat by rememberInfiniteTransition(label = "live").animateFloat(
        0f,
        1f,
        infiniteRepeatable(tween(1_400, easing = LinearEasing)),
        label = "liveBeat",
    )
    val dot = if (live) SolarisColors.HealthyDotDark else SolarisColors.InkMuted.copy(alpha = 0.4f)
    Row(
        modifier
            .clip(CircleShape)
            .background(if (live) SolarisColors.PositiveFill else SolarisColors.NeutralFill)
            .padding(start = 7.dp, end = 9.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(10.dp)) {
            val r = size.minDimension / 2f
            if (live) drawCircle(dot.copy(alpha = (1f - beat) * 0.5f), radius = r * (0.55f + 0.45f * beat))
            drawCircle(dot, radius = r * 0.5f)
        }
        Spacer(Modifier.width(4.dp))
        Text(label, style = LiveLabel, color = if (live) SolarisColors.Positive else SolarisColors.InkMuted)
    }
}

/**
 * Live line chart on a time axis. [times] ([SystemClock.elapsedRealtime] of each reading, oldest
 * first) place the values of every line of [series], all on one scale: 0 to [top], or to a little
 * over the highest value when [top] is null. Each line takes the colours of its entry in [lines]:
 * one colour, or several spread from the left edge to the right (pale first colours fade the older
 * part out). The chart shows the last [windowMillis] and scrolls continuously, [delayMillis] behind
 * the clock, so a reading that comes early or late never makes it jump or stop: the line reaches the
 * right edge as the next one arrives. Where a line meets the right edge it carries a glowing dot.
 */
@Composable
fun LiveChart(
    series: List<List<Float>>,
    times: List<Long>,
    lines: List<List<Color>>,
    windowMillis: Long,
    modifier: Modifier = Modifier,
    delayMillis: Long = 1_000,
    top: Float? = null,
    strokeWidth: Dp = 2.2.dp,
) {
    // The clock moves every frame while the chart is on screen; only the drawing reads it.
    val clock = remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(Unit) {
        while (true) withFrameMillis { clock.longValue = SystemClock.elapsedRealtime() }
    }
    // The scale follows what is on screen (and the reading just off its left edge), not older peaks.
    val since = SystemClock.elapsedRealtime() - delayMillis - windowMillis - 10_000
    val peak = series.maxOfOrNull { line -> peakSince(line, times, since) } ?: 0f
    val scale by animateFloatAsState(top ?: (peak * 1.25f).coerceAtLeast(1f), tween(800), label = "liveChartTop")
    // A new delay slides the lines over two seconds instead of making them jump.
    val delay by animateFloatAsState(delayMillis.toFloat(), tween(2_000), label = "liveChartDelay")
    Canvas(modifier.clipToBounds()) {
        val pad = 7.dp.toPx()
        val width = size.width - pad
        val height = size.height - 2 * pad
        val shown = clock.longValue - delay.toLong()
        series.forEachIndexed { index, line ->
            val count = minOf(line.size, times.size)
            if (count < 2) return@forEachIndexed
            val colors = lines[index % lines.size]
            val color = colors.last()
            val points = (0 until count).map { i ->
                val t = times[times.size - count + i]
                val value = line[line.size - count + i]
                Offset(width - (shown - t).toFloat() / windowMillis * width, pad + height * (1f - (value / scale).coerceIn(0f, 1f)))
            }
            if (points.last().x < 0f) return@forEachIndexed
            val path = smoothLine(points)
            val end = minOf(points.last().x, width)
            val fill = Path().apply {
                addPath(path)
                lineTo(points.last().x, size.height)
                lineTo(points.first().x, size.height)
                close()
            }
            val stroke = if (colors.size > 1) Brush.horizontalGradient(colors, startX = 0f, endX = width) else SolidColor(color)
            clipRect(right = end) {
                drawPath(fill, Brush.verticalGradient(listOf(color.copy(alpha = 0.22f), color.copy(alpha = 0f)), startY = pad, endY = size.height))
                drawPath(path, stroke, style = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round))
            }
            val head = Offset(end, lineHeight(points, end))
            drawCircle(color.copy(alpha = 0.22f), radius = 6.5.dp.toPx(), center = head)
            drawCircle(Color.White, radius = 3.6.dp.toPx(), center = head)
            drawCircle(color, radius = 2.4.dp.toPx(), center = head)
        }
    }
}

/**
 * The reading a [LiveChart] line has last passed at the chart's right edge ([delayMillis] behind the
 * clock): the exact figure the NAS gave, as DSM's Resource Monitor shows it, never a value in
 * between. It changes once per reading, the moment the line's head reaches that reading, so the
 * figure and its line move together. Null before the first reading. Read it while drawing, or
 * through `derivedStateOf`, so only what changes is drawn again.
 */
@Composable
fun rememberLiveValue(times: List<Long>, values: List<Float>, delayMillis: Long): State<Float?> {
    val currentTimes by rememberUpdatedState(times)
    val currentValues by rememberUpdatedState(values)
    // Slides with the chart when the delay changes (same animation as LiveChart).
    val delay by animateFloatAsState(delayMillis.toFloat(), tween(2_000), label = "liveValueDelay")
    val value = remember { mutableStateOf(values.lastOrNull()) }
    LaunchedEffect(Unit) {
        while (true) {
            withFrameMillis {
                value.value = readingAt(currentTimes, currentValues, SystemClock.elapsedRealtime() - delay.toLong())
            }
        }
    }
    return value
}

/** The last of [values] taken at or before [at] ([times] of each); the first when [at] is before them all. */
internal fun readingAt(times: List<Long>, values: List<Float>, at: Long): Float? {
    val count = minOf(times.size, values.size)
    if (count == 0) return null
    val t = times.subList(times.size - count, times.size)
    val v = values.subList(values.size - count, values.size)
    if (at < t.first()) return v.first()
    var low = 0
    var high = count
    // First index after [at]; the reading before it is the one passed.
    while (low < high) {
        val mid = (low + high) ushr 1
        if (t[mid] <= at) low = mid + 1 else high = mid
    }
    return v[low - 1]
}

private fun peakSince(line: List<Float>, times: List<Long>, since: Long): Float {
    val count = minOf(line.size, times.size)
    var peak = 0f
    for (i in 0 until count) {
        if (times[times.size - count + i] >= since) peak = maxOf(peak, line[line.size - count + i])
    }
    return peak
}

/** Height of [smoothLine] through [points] at [x]: the bend of the segment that spans it, solved by halving. */
private fun lineHeight(points: List<Offset>, x: Float): Float {
    val after = points.indexOfFirst { it.x >= x }
    if (after <= 0) return if (after == 0) points.first().y else points.last().y
    val a = points[after - 1]
    val b = points[after]
    val mid = (a.x + b.x) / 2f
    var low = 0f
    var high = 1f
    repeat(16) {
        val t = (low + high) / 2f
        if (cubic(a.x, mid, mid, b.x, t) < x) low = t else high = t
    }
    return cubic(a.y, a.y, b.y, b.y, (low + high) / 2f)
}

private fun cubic(p0: Float, p1: Float, p2: Float, p3: Float, t: Float): Float {
    val u = 1f - t
    return u * u * u * p0 + 3f * u * u * t * p1 + 3f * u * t * t * p2 + t * t * t * p3
}

/** A line through [points] with soft S bends between them. */
private fun smoothLine(points: List<Offset>): Path = Path().apply {
    moveTo(points.first().x, points.first().y)
    for (i in 1 until points.size) {
        val a = points[i - 1]
        val b = points[i]
        val mid = (a.x + b.x) / 2f
        cubicTo(mid, a.y, mid, b.y, b.x, b.y)
    }
}

/**
 * A light that runs round [shape]'s outline while [live], one lap every [lapMillis]: a bright head
 * with a fading orange tail, like a signal going round the card.
 */
@Composable
fun BoxScope.RunningLight(shape: Shape, live: Boolean, lapMillis: Int = 5_600) {
    val angle by rememberInfiniteTransition(label = "runningLight").animateFloat(
        0f,
        360f,
        infiniteRepeatable(tween(lapMillis, easing = LinearEasing)),
        label = "runningLightAngle",
    )
    val strength by animateFloatAsState(if (live) 1f else 0f, tween(700), label = "runningLightStrength")
    Canvas(Modifier.matchParentSize()) {
        if (strength <= 0f) return@Canvas
        val outline = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@Canvas)) }
        val brush = rotatingSweep(angle, strength)
        drawPath(outline, brush, alpha = 0.45f, style = Stroke(width = 5.dp.toPx()))
        drawPath(outline, brush, style = Stroke(width = 1.6.dp.toPx()))
    }
}

private val LightStops = floatArrayOf(0f, 0.72f, 0.9f, 0.975f, 0.99f, 1f)

private fun DrawScope.rotatingSweep(angle: Float, strength: Float): Brush {
    val colors = listOf(
        Color.Transparent,
        Color.Transparent,
        SolarisColors.OrangeGlow.copy(alpha = 0.35f * strength),
        Color(0xFFFFD27A).copy(alpha = 0.9f * strength),
        Color.White.copy(alpha = strength),
        Color.Transparent,
    )
    val centre = Offset(size.width / 2f, size.height / 2f)
    return object : ShaderBrush() {
        override fun createShader(size: Size): Shader =
            SweepGradientShader(centre, colors, LightStops.toList()).also { it.setLocalMatrix(Matrix().apply { setRotate(angle, centre.x, centre.y) }) }
    }
}
