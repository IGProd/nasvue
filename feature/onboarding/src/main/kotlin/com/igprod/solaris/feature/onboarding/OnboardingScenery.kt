package com.igprod.solaris.feature.onboarding

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.draw.innerShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.igprod.solaris.core.designsystem.component.GlassSurface
import com.igprod.solaris.core.designsystem.component.LocalBarRoom
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.themed
import com.igprod.solaris.core.model.NasLook
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * The scenery of the onboarding: warm lights drifting over the sunrise, orbits round the hero, a glass
 * panel whose top edge rolls as a wave with an orb on its crest, and the finder's radar.
 */

private class Light(val x: Float, val y: Float, val radius: Float, val drift: Float, val phase: Float, val color: Color)

private val Lights = listOf(
    Light(0.12f, 0.1f, 0.62f, 0.05f, 0f, Color(0x5CFFB46B)),
    Light(0.92f, 0.3f, 0.5f, 0.06f, 0.33f, Color(0x4DFF8A5C)),
    Light(0.32f, 0.58f, 0.56f, 0.045f, 0.66f, Color(0x42FFD08A)),
)

/** Three soft warm lights on slow loops of their own, so the backdrop is never still. */
@Composable
internal fun DriftingLights(modifier: Modifier = Modifier) {
    val turn by rememberInfiniteTransition(label = "lights").animateFloat(
        0f,
        1f,
        infiniteRepeatable(tween(20_000, easing = LinearEasing)),
        label = "lightsTurn",
    )
    Canvas(modifier.fillMaxSize()) {
        Lights.forEach { light ->
            val a = 2f * PI.toFloat() * (turn + light.phase)
            // Whole turns of the angle keep the loop seamless; the doubled one bends the path.
            val c = Offset(
                size.width * (light.x + light.drift * cos(a)),
                size.height * (light.y + light.drift * sin(2f * a) * 0.6f),
            )
            val r = size.minDimension * light.radius
            drawCircle(Brush.radialGradient(listOf(light.color, light.color.copy(alpha = 0f)), center = c, radius = r), radius = r, center = c)
        }
    }
}

private class Orbit(val scale: Float, val flat: Float, val tilt: Float, val laps: Int, val phase: Float)

private val Orbits = listOf(Orbit(1f, 0.32f, -11f, 1, 0f), Orbit(0.8f, 0.28f, 14f, -2, 0.35f))

/** Two tilted orbits round the hero, a small light travelling on each. */
@Composable
internal fun OrbitRings(modifier: Modifier = Modifier) {
    val turn by rememberInfiniteTransition(label = "orbits").animateFloat(
        0f,
        1f,
        infiniteRepeatable(tween(14_000, easing = LinearEasing)),
        label = "orbitsTurn",
    )
    Canvas(modifier) {
        val c = center
        Orbits.forEach { orbit ->
            val rx = size.width / 2f * orbit.scale
            val ry = rx * orbit.flat
            rotate(orbit.tilt, c) {
                drawOval(
                    Color.White.copy(alpha = 0.6f),
                    topLeft = Offset(c.x - rx, c.y - ry),
                    size = Size(2f * rx, 2f * ry),
                    style = Stroke(width = 1.3.dp.toPx()),
                )
                val a = 2f * PI.toFloat() * (turn * orbit.laps + orbit.phase)
                val p = Offset(c.x + rx * cos(a), c.y + ry * sin(a))
                val glow = 13.dp.toPx()
                drawCircle(Brush.radialGradient(listOf(SolarisColors.OrangeGlow.copy(alpha = 0.6f), Color.Transparent), center = p, radius = glow), radius = glow, center = p)
                drawCircle(Color.White, radius = 3.2.dp.toPx(), center = p)
            }
        }
    }
}

/** How deep the wave on the panel's top edge goes: from its crest down to its trough. */
internal val WaveDepth = 30.dp

/** Where the crest of the wave is, as a share of the width from the start side. */
private const val CREST_AT = 0.8f
private val PanelCorner = 30.dp
private val OrbSize = 60.dp

private val PanelFill get() = Brush.verticalGradient(
    listOf(themed(Color(0xF5FFF9F4), Color(0xF225282C)), themed(Color(0xF8FDEFE6), Color(0xF5212428)), themed(Color(0xFAFBE7DC), Color(0xF81C1F24))),
)

/**
 * The panel's outline: straight sides and bottom, and a top edge that rolls as a wave, from a
 * shoulder on the start side down to a trough and up to the crest the orb sits on, then down to a
 * round corner.
 */
private object WavePanelShape : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val a = with(density) { WaveDepth.toPx() }
        val c = with(density) { PanelCorner.toPx() }
        val w = size.width
        val h = size.height
        val x: (Float) -> Float = if (layoutDirection == LayoutDirection.Rtl) { v -> w - v } else { v -> v }
        val shoulder = 0.42f * a
        val end = 0.45f * a
        val path = Path().apply {
            moveTo(x(0f), h)
            lineTo(x(0f), shoulder + c)
            quadraticTo(x(0f), shoulder, x(c), shoulder)
            cubicTo(x(0.2f * w), shoulder, x(0.27f * w), a, x(0.42f * w), a)
            cubicTo(x(0.58f * w), a, x(0.68f * w), 0f, x(CREST_AT * w), 0f)
            cubicTo(x(0.9f * w), 0f, x(w - c - 0.03f * w), end, x(w - c), end)
            quadraticTo(x(w), end, x(w), end + c)
            lineTo(x(w), h)
            close()
        }
        return Outline.Generic(path)
    }
}

/**
 * Frame of the onboarding steps: [header] under the status bar, [hero] centred in the room the
 * header and the panel leave, and [panel] in a glass sheet flush with the bottom of the screen, its
 * top edge a wave with [orb] on the crest. [hero] learns the room it has, to size its art. Taller
 * content scrolls, and the keyboard lifts the page.
 */
@Composable
internal fun ShapedPage(
    header: @Composable () -> Unit,
    orb: @Composable BoxScope.() -> Unit,
    hero: @Composable ColumnScope.(room: Dp) -> Unit,
    panel: @Composable ColumnScope.() -> Unit,
) {
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .imePadding(),
    ) {
        val viewport = constraints.maxHeight
        SubcomposeLayout(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) { outer ->
            val width = outer.maxWidth
            val loose = Constraints(maxWidth = width)
            val top = subcompose("header") { Box(Modifier.statusBarsPadding()) { header() } }.map { it.measure(loose) }
            val bottom = subcompose("panel") { WavePanel(orb, panel) }.map { it.measure(loose) }
            val topHeight = top.maxOfOrNull { it.height } ?: 0
            val bottomHeight = bottom.maxOfOrNull { it.height } ?: 0
            val room = (viewport - topHeight - bottomHeight).coerceAtLeast(0)
            val middle = subcompose("hero") {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) { hero((room.toDp() - 20.dp).coerceAtLeast(0.dp)) }
            }.map { it.measure(Constraints(minWidth = width, maxWidth = width, minHeight = room)) }
            val middleHeight = middle.maxOfOrNull { it.height } ?: 0
            layout(width, topHeight + middleHeight + bottomHeight) {
                top.forEach { it.place(0, 0) }
                middle.forEach { it.place(0, topHeight) }
                bottom.forEach { it.place(0, topHeight + middleHeight) }
            }
        }
    }
}

/** Clears the navigation bar, or the app's own bar where the dashboard draws it over these pages ([barRoom]). */
internal fun Modifier.bottomClear(barRoom: Dp): Modifier = if (barRoom > 0.dp) padding(bottom = barRoom) else navigationBarsPadding()

@Composable
private fun WavePanel(orb: @Composable BoxScope.() -> Unit, content: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        GlassSurface(
            Modifier
                .fillMaxWidth()
                .padding(top = OrbSize / 2),
            shape = WavePanelShape,
            fill = PanelFill,
            shadowRadius = 26.dp,
            shadowOffset = (-6).dp,
            shadowAlpha = 0.3f,
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .bottomClear(LocalBarRoom.current)
                    .padding(start = 20.dp, end = 20.dp, top = WaveDepth + 24.dp, bottom = 16.dp),
                content = content,
            )
        }
        Box(
            Modifier
                .offset(x = maxWidth * CREST_AT - OrbSize / 2)
                .size(OrbSize),
            content = orb,
        )
    }
}

/**
 * The orb on the wave's crest: a glossy orange disc holding a white glyph, breathing slowly. With
 * [onClick], it is a button, named for screen readers by its glyph's description.
 */
@Composable
internal fun BoxScope.CrestOrb(onClick: (() -> Unit)? = null, content: @Composable BoxScope.() -> Unit) {
    val breath by rememberInfiniteTransition(label = "orb").animateFloat(
        0f,
        1f,
        infiniteRepeatable(tween(2_400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "orbBreath",
    )
    Box(
        Modifier
            .matchParentSize()
            .graphicsLayer {
                scaleX = 1f + 0.05f * breath
                scaleY = 1f + 0.05f * breath
            }
            .dropShadow(CircleShape, Shadow(radius = 16.dp, color = SolarisColors.OrangeGlow, offset = DpOffset(0.dp, 6.dp), alpha = 0.4f + 0.2f * breath))
            .clip(CircleShape)
            .background(Brush.verticalGradient(0f to SolarisColors.FabTop, 0.5f to SolarisColors.FabMiddle, 1f to SolarisColors.FabBottom))
            .innerShadow(CircleShape, Shadow(radius = 5.dp, color = Color(0xFFFFF0B0), offset = DpOffset(0.dp, 2.dp), alpha = 0.9f))
            .border(2.dp, Color.White.copy(alpha = 0.92f), CircleShape)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

private class Blip(val angle: Float, val distance: Float)

/** Echoes on the radar: each one flares as the sweep passes it, then fades. */
private val Blips = listOf(Blip(28f, 0.66f), Blip(118f, 0.42f), Blip(205f, 0.78f), Blip(292f, 0.55f), Blip(338f, 0.3f))

private const val SWEEP_MS = 2_400
private const val PING_MS = 2_000

/**
 * The finder's radar, [size] wide: a glass disc with range rings, a bright sweep turning while
 * [scanning], echoes flaring behind it and pings leaving the centre. [found]'s NAS pops onto the
 * pedestal in the middle when the search ends.
 */
@Composable
internal fun Radar(scanning: Boolean, found: NasLook?, size: Dp, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "radar")
    val sweep by transition.animateFloat(0f, 360f, infiniteRepeatable(tween(SWEEP_MS, easing = LinearEasing)), label = "radarSweep")
    val ping by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(PING_MS, easing = LinearEasing)), label = "radarPing")
    val live by animateFloatAsState(if (scanning) 1f else 0f, tween(700), label = "radarLive")
    val pop by animateFloatAsState(if (found != null) 1f else 0.9f, spring(dampingRatio = 0.42f, stiffness = 260f), label = "radarPop")
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val c = center
            val r = this.size.minDimension / 2f
            // The disc: bright glass in the middle, clearing towards the rim.
            drawCircle(
                Brush.radialGradient(listOf(Color.White.copy(alpha = 0.55f), Color(0x66FFE3C4), Color(0x14FFB36B)), center = c, radius = r),
                radius = r,
                center = c,
            )
            drawCircle(Color.White.copy(alpha = 0.9f), radius = r - 1.dp.toPx(), center = c, style = Stroke(width = 2.dp.toPx()))
            for (k in 1..3) {
                drawCircle(SolarisColors.OrangeGlow.copy(alpha = 0.32f), radius = r * k / 4f, center = c, style = Stroke(width = 1.2.dp.toPx()))
            }
            val cross = SolarisColors.OrangeGlow.copy(alpha = 0.18f)
            drawLine(cross, Offset(c.x - r, c.y), Offset(c.x + r, c.y), strokeWidth = 1.dp.toPx())
            drawLine(cross, Offset(c.x, c.y - r), Offset(c.x, c.y + r), strokeWidth = 1.dp.toPx())
            if (live <= 0f) return@Canvas
            // Pings leaving the centre.
            repeat(2) { i ->
                val p = (ping + i / 2f) % 1f
                drawCircle(
                    SolarisColors.Orange.copy(alpha = (1f - p) * 0.55f * live),
                    radius = r * p,
                    center = c,
                    style = Stroke(width = (1.dp + 3.dp * (1f - p)).toPx()),
                )
            }
            // The sweep: a wedge fading behind its bright leading edge.
            rotate(sweep, c) {
                drawCircle(
                    Brush.sweepGradient(
                        0f to Color.Transparent,
                        0.72f to Color.Transparent,
                        0.94f to SolarisColors.OrangeGlow.copy(alpha = 0.35f * live),
                        1f to SolarisColors.Orange.copy(alpha = 0.7f * live),
                        center = c,
                    ),
                    radius = r,
                    center = c,
                )
                drawLine(
                    Color.White.copy(alpha = 0.95f * live),
                    c,
                    Offset(c.x + r, c.y),
                    strokeWidth = 2.4.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
            // Echoes flare as the sweep passes them.
            Blips.forEach { blip ->
                val since = ((sweep - blip.angle) % 360f + 360f) % 360f / 360f
                val strength = (1f - since).let { it * it * it } * live
                if (strength < 0.02f) return@forEach
                val a = Math.toRadians(blip.angle.toDouble())
                val p = Offset(c.x + r * blip.distance * cos(a).toFloat(), c.y + r * blip.distance * sin(a).toFloat())
                val glow = 12.dp.toPx()
                drawCircle(Brush.radialGradient(listOf(SolarisColors.Orange.copy(alpha = 0.6f * strength), Color.Transparent), center = p, radius = glow), radius = glow, center = p)
                drawCircle(Color.White.copy(alpha = strength), radius = 3.dp.toPx(), center = p)
            }
        }
        NasOnPedestal(
            found,
            size * 0.56f,
            modifier = Modifier
                .offset(y = size * 0.05f)
                .graphicsLayer {
                    scaleX = pop
                    scaleY = pop
                },
            glow = 0.6f + 0.4f * (1f - live),
        )
    }
}
