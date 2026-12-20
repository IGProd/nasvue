package com.igprod.solaris.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.draw.innerShadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisShapes

/**
 * Warm frosted glass of the Solaris cards: cream to peach fill, white rim, inner light, soft warm shadow.
 * At night the same roles draw solid graphite cards: a hairline rim, a sheen from above, a deep shadow.
 */
object GlassDefaults {
    // Getters: each read follows the theme in use.
    val CardFill: Brush get() = Brush.linearGradient(listOf(SolarisColors.GlassTopStart, SolarisColors.GlassBottomEnd))
    val TileFill: Brush get() = Brush.linearGradient(listOf(SolarisColors.TileTopStart, SolarisColors.TileBottomEnd))

    /**
     * Whiter glass of the sheet 2 screens (System Monitor, Network, Notifications, Activity), measured
     * on their cards and tiles: less peach than [CardFill], above all towards the right.
     */
    val PaleFill: Brush get() = Brush.linearGradient(listOf(SolarisColors.PaleStart, SolarisColors.PaleEnd))

    /** Lighter glass of the panels set inside a card (gauges, transfer rates, activity rows), sheet 2. */
    val InnerFill: Brush get() = Brush.linearGradient(listOf(SolarisColors.InnerFillStart, SolarisColors.InnerFillEnd))
    val Rim: Brush get() = Brush.verticalGradient(listOf(SolarisColors.RimTop, SolarisColors.RimBottom))
}

@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = SolarisShapes.Card,
    fill: Brush = GlassDefaults.CardFill,
    shadowRadius: Dp = 18.dp,
    shadowOffset: Dp = 7.dp,
    shadowAlpha: Float = 0.32f,
    content: @Composable BoxScope.() -> Unit,
) {
    val dark = SolarisColors.Dark
    Box(
        modifier = modifier
            .dropShadow(
                shape,
                Shadow(
                    radius = shadowRadius,
                    color = SolarisColors.GlassShadow,
                    offset = DpOffset(0.dp, shadowOffset),
                    // A black shadow only shows on the graphite page when it is deeper.
                    alpha = if (dark) maxOf(shadowAlpha, 0.55f) else shadowAlpha,
                ),
            )
            .clip(shape)
            .background(fill)
            .then(
                if (dark) {
                    // Night: a solid card lit from above, no frost (a white haze on dark looked dull).
                    Modifier.background(DarkSheen)
                } else {
                    Modifier.innerShadow(shape, Shadow(radius = 9.dp, color = Color.White, alpha = 0.55f))
                },
            )
            .border(1.dp, GlassDefaults.Rim, shape),
        content = content,
    )
}

/** The light from above on the night cards: a faint white at the top edge, gone by the middle. */
private val DarkSheen = Brush.verticalGradient(0f to Color.White.copy(alpha = 0.045f), 0.5f to Color.Transparent)
