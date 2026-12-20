package com.igprod.solaris.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType

/** Glossy mint-to-teal disc with a white tick (the "all good" mark on the NAS). Designed at 51 dp. */
@Composable
fun CheckBadge(modifier: Modifier = Modifier) {
    Canvas(
        modifier.dropShadow(
            CircleShape,
            Shadow(radius = 10.dp, color = Color(0xFF0E9C7A), offset = DpOffset(0.dp, 4.dp), alpha = 0.35f),
        ),
    ) {
        val r = size.minDimension / 2f
        val unit = size.minDimension / 51f
        drawCircle(
            Brush.verticalGradient(
                0f to Color(0xFF7CF8AF),
                0.5f to Color(0xFF19C978),
                1f to Color(0xFF00B6D3),
            ),
            r,
        )
        drawCircle(
            Brush.radialGradient(
                listOf(Color.White.copy(alpha = 0.35f), Color.Transparent),
                center = Offset(r * 0.7f, r * 0.55f),
                radius = r * 0.9f,
            ),
            r,
        )
        drawCircle(Color.White.copy(alpha = 0.55f), r - 0.6.dp.toPx(), style = Stroke(1.2.dp.toPx()))
        val tick = Path().apply {
            moveTo(center.x - 11.1f * unit, center.y + 0.5f * unit)
            lineTo(center.x - 3.6f * unit, center.y + 7.5f * unit)
            lineTo(center.x + 9.9f * unit, center.y - 7.5f * unit)
        }
        drawPath(tick, Color.White, style = Stroke(4.6f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/**
 * Glossy disc with a white exclamation mark, the CheckBadge of a NAS that needs attention: amber for
 * DSM "Warning", red for "Critical". Designed at 51 dp.
 */
@Composable
fun AlertBadge(critical: Boolean, modifier: Modifier = Modifier) {
    val glow = if (critical) Color(0xFFD7261E) else Color(0xFFE57A0C)
    val fill = if (critical) {
        Brush.verticalGradient(0f to Color(0xFFFF8A7A), 0.5f to Color(0xFFF2382C), 1f to Color(0xFFC8102E))
    } else {
        Brush.verticalGradient(0f to Color(0xFFFFD46B), 0.5f to Color(0xFFFF9F1C), 1f to Color(0xFFF26A0A))
    }
    Canvas(modifier.dropShadow(CircleShape, Shadow(radius = 10.dp, color = glow, offset = DpOffset(0.dp, 4.dp), alpha = 0.35f))) {
        val r = size.minDimension / 2f
        val unit = size.minDimension / 51f
        drawCircle(fill, r)
        drawCircle(
            Brush.radialGradient(
                listOf(Color.White.copy(alpha = 0.35f), Color.Transparent),
                center = Offset(r * 0.7f, r * 0.55f),
                radius = r * 0.9f,
            ),
            r,
        )
        drawCircle(Color.White.copy(alpha = 0.55f), r - 0.6.dp.toPx(), style = Stroke(1.2.dp.toPx()))
        drawLine(
            Color.White,
            Offset(center.x, center.y - 11f * unit),
            Offset(center.x, center.y + 3.5f * unit),
            strokeWidth = 5f * unit,
            cap = StrokeCap.Round,
        )
        drawCircle(Color.White, 2.9f * unit, Offset(center.x, center.y + 11f * unit))
    }
}

/** The white sign inside a [HealthDot]. */
enum class DotGlyph {
    /** A soft highlight: the NAS is healthy. */
    Shine,

    /** An exclamation mark: a warning, a critical state, or a sign-in to do again. */
    Alert,

    /** A cross: the NAS does not answer. */
    Off,

    /** Three dots: the app is reaching the NAS. */
    Busy,
}

/**
 * Small glossy status dot (green for a healthy NAS) with a white [glyph] that reads at its small size:
 * a highlight when healthy, an exclamation mark for an alert, a cross when offline, three dots while connecting.
 */
@Composable
fun HealthDot(
    light: Color,
    dark: Color,
    modifier: Modifier = Modifier,
    alert: Boolean = false,
    glyph: DotGlyph = if (alert) DotGlyph.Alert else DotGlyph.Shine,
) {
    Canvas(modifier) {
        val r = size.minDimension / 2f
        drawCircle(Brush.verticalGradient(listOf(light, dark)), r)
        when (glyph) {
            DotGlyph.Alert -> {
                drawLine(
                    Color.White,
                    Offset(center.x, center.y - 0.5f * r),
                    Offset(center.x, center.y + 0.12f * r),
                    strokeWidth = 0.24f * r,
                    cap = StrokeCap.Round,
                )
                drawCircle(Color.White, 0.14f * r, Offset(center.x, center.y + 0.5f * r))
            }
            DotGlyph.Off -> {
                val d = 0.36f * r
                drawLine(Color.White, center + Offset(-d, -d), center + Offset(d, d), strokeWidth = 0.22f * r, cap = StrokeCap.Round)
                drawLine(Color.White, center + Offset(-d, d), center + Offset(d, -d), strokeWidth = 0.22f * r, cap = StrokeCap.Round)
            }
            DotGlyph.Busy -> listOf(-0.42f, 0f, 0.42f).forEach { x ->
                drawCircle(Color.White, 0.13f * r, Offset(center.x + x * r, center.y))
            }
            DotGlyph.Shine -> drawOval(
                Color.White.copy(alpha = 0.9f),
                topLeft = Offset(center.x - 2.dp.toPx(), center.y + 0.2.dp.toPx()),
                size = Size(4.dp.toPx(), 2.2.dp.toPx()),
            )
        }
    }
}

/** Red counter on top of an icon, such as unread notifications on the bell. */
@Composable
fun CountBadge(count: Int, modifier: Modifier = Modifier) {
    Box(
        modifier.background(SolarisColors.BadgeRed, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(if (count > 9) "9+" else count.toString(), style = SolarisType.Badge, color = Color.White)
    }
}
