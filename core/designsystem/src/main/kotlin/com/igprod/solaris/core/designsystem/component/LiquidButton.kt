package com.igprod.solaris.core.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.draw.innerShadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.igprod.solaris.core.designsystem.theme.SolarisType
import kotlin.math.hypot
import kotlin.math.sin
import kotlinx.coroutines.launch

private class Ripple(val origin: Offset) {
    val progress = Animatable(0f)
}

private const val RIPPLE_MS = 1_100

/**
 * The main action of a page as a capsule of glossy orange liquid: a slow swell keeps crossing it, a
 * touch sends rings across the surface from the finger and the label rides them. Its only shadow is
 * a warm glow, never grey, so it sits on glass and on the page alike.
 */
@Composable
fun LiquidButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leading: @Composable (() -> Unit)? = null,
    textStyle: TextStyle = SolarisType.Button,
) {
    val ripples = remember { mutableStateListOf<Ripple>() }
    val scope = rememberCoroutineScope()
    val click by rememberUpdatedState(onClick)
    var pressed by remember { mutableStateOf(false) }
    val squeeze by animateFloatAsState(if (pressed) 0.97f else 1f, spring(dampingRatio = 0.5f, stiffness = 900f), label = "liquidSqueeze")
    val swell by rememberInfiniteTransition(label = "liquid").animateFloat(
        0f,
        1f,
        infiniteRepeatable(tween(3_600, easing = LinearEasing)),
        label = "liquidSwell",
    )
    // How hard the surface still moves from the last touches: the label bobs with it.
    val energy = ripples.maxOfOrNull { 1f - it.progress.value } ?: 0f
    Box(
        modifier
            .fillMaxWidth()
            .height(56.dp)
            .graphicsLayer {
                scaleX = squeeze
                scaleY = squeeze
            }
            .dropShadow(CircleShape, Shadow(radius = 16.dp, color = Color(0xFFFF7A1A), offset = DpOffset(0.dp, 6.dp), alpha = 0.38f))
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(Color(0xFFFFB12E), Color(0xFFFD8A16), Color(0xFFF2560A))))
            .innerShadow(CircleShape, Shadow(radius = 10.dp, color = Color(0xFFFFE6A8), offset = DpOffset(0.dp, 3.dp), alpha = 0.75f))
            .innerShadow(CircleShape, Shadow(radius = 9.dp, color = Color(0xFFC63A04), offset = DpOffset(0.dp, (-3).dp), alpha = 0.45f))
            .border(1.dp, Color.White.copy(alpha = 0.5f), CircleShape)
            .semantics {
                role = Role.Button
                onClick(label) { click(); true }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = { at ->
                        pressed = true
                        val ripple = Ripple(at)
                        ripples += ripple
                        scope.launch {
                            ripple.progress.animateTo(1f, tween(RIPPLE_MS, easing = FastOutSlowInEasing))
                            ripples -= ripple
                        }
                        tryAwaitRelease()
                        pressed = false
                    },
                    onTap = { click() },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.matchParentSize()) {
            // The swell: a soft band of light drifting across the liquid.
            val bandX = size.width * (-0.35f + 1.7f * swell)
            drawRect(
                Brush.linearGradient(
                    listOf(Color.White.copy(alpha = 0f), Color.White.copy(alpha = 0.26f), Color.White.copy(alpha = 0f)),
                    start = Offset(bandX - size.width * 0.22f, 0f),
                    end = Offset(bandX + size.width * 0.22f, size.height),
                ),
            )
            // Studio light on the rim: a long highlight in the upper part of the capsule.
            val inset = size.height * 0.16f
            drawRoundRect(
                Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0f)), startY = inset, endY = size.height * 0.52f),
                topLeft = Offset(size.height * 0.42f, inset),
                size = Size(size.width - size.height * 0.84f, size.height * 0.3f),
                cornerRadius = CornerRadius(size.height * 0.15f),
            )
            // Rings running out from each touch.
            val reach = hypot(size.width, size.height)
            ripples.forEach { ripple ->
                val p = ripple.progress.value
                repeat(3) { k ->
                    val t = (p - k * 0.16f).coerceIn(0f, 1f)
                    if (t > 0f) {
                        drawCircle(
                            Color.White.copy(alpha = (1f - t) * 0.5f),
                            radius = reach * 0.55f * t,
                            center = ripple.origin,
                            style = Stroke(width = (3.dp - 2.dp * t).toPx()),
                        )
                    }
                }
            }
        }
        Row(
            Modifier.graphicsLayer {
                translationY = sin(swell * 12.566f) * 1.2f * energy * density
                val s = 1f + 0.035f * energy
                scaleX = s
                scaleY = s
            },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (leading != null) {
                leading()
                Spacer(Modifier.width(14.dp))
            }
            Text(label, style = textStyle, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
