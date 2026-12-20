package com.igprod.solaris.core.designsystem.component

import androidx.annotation.StringRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.draw.innerShadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import com.igprod.solaris.core.designsystem.R
import com.igprod.solaris.core.designsystem.icon.SolarisIcons
import com.igprod.solaris.core.designsystem.layout.placeBaseline
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType
import com.igprod.solaris.core.designsystem.theme.frost
import com.igprod.solaris.core.designsystem.theme.themed
import kotlin.math.atan2
import kotlin.math.sqrt

/** The places of the bar: four screens and the quick menu in the middle. */
enum class SolarisDestination { Home, Modules, Quick, Activity, Settings }

/*
 * Geometry measured on the reference (distances above the bottom edge of the screen): bar top 78 dp,
 * orange disc 62 dp wide centred 52 dp up inside a 40 dp halo, label baselines 24 dp up. The disc and
 * its halo sit on the selected place and slide to the place the user taps.
 */
private val BarContent = 54.dp
private val MinBottomSpace = 24.dp
private val HaloRadius = 40.dp
private val FabSize = 62.dp
private val FabCentreBelowBarTop = 26.dp
private val Bump = HaloRadius - FabCentreBelowBarTop
private val ItemWidth = 72.dp
private val LabelBaseline = 54.2.dp
private val BarCorner = 26.dp
private val BarFillet = 10.dp

/*
 * The window screens are clipped to above the bar: its bottom edge runs a small gap above the bar's
 * top and bends round the halo at the same distance, so its fillet is the bar's minus the gap.
 */
private val WindowGap = 6.dp
private val WindowCorner = 30.dp
private val WindowFillet = BarFillet - WindowGap

/** A place as the reference draws it: glyph box, glyph centre below the bar's top edge, centre across the width. */
private class NavItem(
    val destination: SolarisDestination,
    val icon: ImageVector,
    val iconWidth: Dp,
    val iconHeight: Dp,
    val iconCentreY: Dp,
    @StringRes val label: Int,
    val centreFraction: Float,
)

private val NavItems = listOf(
    NavItem(SolarisDestination.Home, SolarisIcons.House, 28.dp, 26.dp, 21.25.dp, R.string.nav_home, 0.1187f),
    NavItem(SolarisDestination.Modules, SolarisIcons.Grid, 30.dp, 30.dp, 21.75.dp, R.string.nav_modules, 0.3076f),
    NavItem(SolarisDestination.Quick, SolarisIcons.LayersGlyph, 26.dp, 28.dp, 21.dp, R.string.nav_quick, 0.5f),
    NavItem(SolarisDestination.Activity, SolarisIcons.Activity, 26.dp, 24.dp, 21.dp, R.string.nav_activity, 0.7f),
    NavItem(SolarisDestination.Settings, SolarisIcons.Gear, 24.dp, 24.dp, 21.5.dp, R.string.nav_settings, 0.8833f),
)

/** Height the bar covers at the bottom of the screen, so screens can pad their content above it. */
@Composable
fun solarisBottomBarHeight(): Dp {
    val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    return Bump + BarContent + max(MinBottomSpace, navInset)
}

/**
 * Room a page leaves at its bottom for the bar drawn over it, where the page gets no content padding of
 * its own: the onboarding's pages opened from the dashboard (Accounts, signing in again). Zero where no
 * bar is drawn, and such a page clears the navigation bar instead.
 */
val LocalBarRoom = staticCompositionLocalOf { 0.dp }

/**
 * Where the disc stands, as a fraction of the bar's width, springing to [selected]. Shared by the bar
 * and [barWindow], so the window's edge bends round the halo as it slides.
 */
@Composable
fun rememberBarPosition(selected: SolarisDestination): State<Float> = animateFloatAsState(
    targetValue = NavItems.first { it.destination == selected }.centreFraction,
    animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
    label = "navDisc",
)

@Composable
fun SolarisBottomBar(
    selected: SolarisDestination,
    onSelect: (SolarisDestination) -> Unit,
    modifier: Modifier = Modifier,
    position: State<Float> = rememberBarPosition(selected),
) {
    val current = NavItems.first { it.destination == selected }
    val fraction by position
    BoxWithConstraints(modifier.fillMaxWidth().height(solarisBottomBarHeight())) {
        val width = maxWidth
        val barShape = remember(fraction) { BottomBarShape(fraction, Bump, HaloRadius, FabCentreBelowBarTop, BarCorner, BarFillet) }
        Box(
            Modifier
                .matchParentSize()
                .dropShadow(barShape, Shadow(radius = 18.dp, color = SolarisColors.GlassShadow, alpha = 0.28f))
                .background(
                    Brush.horizontalGradient(listOf(themed(Color(0xFFFEF2E8), Color(0xFF222529)), SolarisColors.BarFill, themed(Color(0xFFFDEEDD), Color(0xFF202327)))),
                    barShape,
                )
                .innerShadow(barShape, Shadow(radius = 8.dp, color = frost(), alpha = 0.6f))
                .border(1.dp, frost(0.85f), barShape),
        )
        NavItems.forEach { item ->
            BarItem(
                item = item,
                selected = item == current,
                onClick = { onSelect(item.destination) },
                modifier = Modifier.offset(x = width * item.centreFraction - ItemWidth / 2, y = Bump),
            )
        }
        SelectionDisc(
            selected = current,
            modifier = Modifier.offset {
                IntOffset((width * fraction - FabSize / 2).roundToPx(), (Bump + FabCentreBelowBarTop - FabSize / 2).roundToPx())
            },
        )
    }
}

@Composable
private fun BarItem(
    item: NavItem,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // The selected place is shown in the disc, so its flat glyph and label fade out under it.
    val flat by animateFloatAsState(if (selected) 0f else 1f, tween(180), label = "navItem")
    Box(
        modifier = modifier
            .width(ItemWidth)
            .height(BarContent)
            .semantics(mergeDescendants = true) { this.selected = selected }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .graphicsLayer { alpha = flat },
    ) {
        Icon(
            item.icon,
            contentDescription = null,
            tint = SolarisColors.IconMaroon,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = item.iconCentreY - item.iconHeight / 2)
                .size(item.iconWidth, item.iconHeight),
        )
        Text(
            text = stringResource(item.label),
            style = SolarisType.NavLabel,
            color = SolarisColors.InkNav,
            maxLines = 1,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .placeBaseline(baseline = LabelBaseline),
        )
    }
}

/** The glossy orange disc that marks the selected place (decorative: taps reach the place under it). */
@Composable
private fun SelectionDisc(selected: NavItem, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(FabSize)
            .dropShadow(
                CircleShape,
                Shadow(radius = 14.dp, color = SolarisColors.OrangeGlow, offset = DpOffset(0.dp, 6.dp), alpha = 0.5f),
            )
            .clip(CircleShape)
            .background(
                Brush.verticalGradient(
                    0f to SolarisColors.FabTop,
                    0.5f to SolarisColors.FabMiddle,
                    1f to SolarisColors.FabBottom,
                ),
            )
            .innerShadow(CircleShape, Shadow(radius = 5.dp, color = Color(0xFFFFF0B0), offset = DpOffset(0.dp, 2.dp), alpha = 0.9f))
            .innerShadow(CircleShape, Shadow(radius = 6.dp, color = Color(0xFFFF9C80), offset = DpOffset(0.dp, (-2).dp), alpha = 0.6f)),
        contentAlignment = Alignment.Center,
    ) {
        Crossfade(targetState = selected, animationSpec = tween(220), label = "navDiscIcon") { item ->
            if (item.destination == SolarisDestination.Quick) {
                Image(
                    painter = rememberVectorPainter(SolarisIcons.Layers),
                    contentDescription = null,
                    modifier = Modifier.size(width = 30.dp, height = 32.dp),
                )
            } else {
                Icon(
                    item.icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(item.iconWidth, item.iconHeight),
                )
            }
        }
    }
}

/**
 * The bar: full width, rounded top corners, and a round halo bump (joined to the top edge by small
 * concave fillets) centred at [centreFraction] of the width, under the disc. The corners tighten
 * when the halo comes close to an edge.
 */
private class BottomBarShape(
    private val centreFraction: Float,
    private val bump: Dp,
    private val haloRadius: Dp,
    private val haloCentreBelowTop: Dp,
    private val corner: Dp,
    private val fillet: Dp,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        with(density) {
            val top = bump.toPx()
            val r = haloRadius.toPx()
            val f = fillet.toPx()
            val fraction = if (layoutDirection == LayoutDirection.Rtl) 1f - centreFraction else centreFraction
            val cx = size.width * fraction
            val cy = top + haloCentreBelowTop.toPx()
            val d = cy - top
            val dx = sqrt((r + f) * (r + f) - (d + f) * (d + f))
            val theta = Math.toDegrees(atan2((d + f).toDouble(), dx.toDouble())).toFloat()
            val cl = corner.toPx().coerceAtMost((cx - dx).coerceAtLeast(0f))
            val cr = corner.toPx().coerceAtMost((size.width - cx - dx).coerceAtLeast(0f))
            val path = Path().apply {
                moveTo(0f, size.height)
                lineTo(0f, top + cl)
                if (cl > 0f) arcTo(Rect(0f, top, 2 * cl, top + 2 * cl), 180f, 90f, false)
                lineTo(cx - dx, top)
                arcTo(Rect(cx - dx - f, top - 2 * f, cx - dx + f, top), 90f, theta - 90f, false)
                arcTo(Rect(cx - r, cy - r, cx + r, cy + r), theta - 180f, 180f - 2 * theta, false)
                arcTo(Rect(cx + dx - f, top - 2 * f, cx + dx + f, top), 180f - theta, theta - 90f, false)
                lineTo(size.width - cr, top)
                if (cr > 0f) arcTo(Rect(size.width - 2 * cr, top, size.width, top + 2 * cr), 270f, 90f, false)
                lineTo(size.width, size.height)
                close()
            }
            return Outline.Generic(path)
        }
    }
}

/**
 * Clips a screen to the window above the bar: content scrolling down meets an edge with round
 * corners that bends round the halo, a small gap above the bar, instead of being cut by the bar.
 * [position] is the bar's ([rememberBarPosition]); [barHeight] is [solarisBottomBarHeight].
 */
fun Modifier.barWindow(position: State<Float>, barHeight: Dp): Modifier = graphicsLayer {
    // Read here, in the layer, so the sliding halo reshapes the clip without recomposing the screen.
    shape = BarWindowShape(position.value, barHeight)
    clip = true
}

/** The bar's top outline moved up by [WindowGap], closing a window over the whole screen above it. */
private class BarWindowShape(private val centreFraction: Float, private val barHeight: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        with(density) {
            val barTop = size.height - barHeight.toPx() + Bump.toPx()
            val top = barTop - WindowGap.toPx()
            val r = (HaloRadius + WindowGap).toPx()
            val f = WindowFillet.toPx()
            val fraction = if (layoutDirection == LayoutDirection.Rtl) 1f - centreFraction else centreFraction
            val cx = size.width * fraction
            val cy = barTop + FabCentreBelowBarTop.toPx()
            val d = cy - top
            val dx = sqrt((r + f) * (r + f) - (d + f) * (d + f))
            val theta = Math.toDegrees(atan2((d + f).toDouble(), dx.toDouble())).toFloat()
            val cl = WindowCorner.toPx().coerceAtMost((cx - dx).coerceAtLeast(0f))
            val cr = WindowCorner.toPx().coerceAtMost((size.width - cx - dx).coerceAtLeast(0f))
            val path = Path().apply {
                moveTo(0f, 0f)
                lineTo(size.width, 0f)
                lineTo(size.width, top - cr)
                if (cr > 0f) arcTo(Rect(size.width - 2 * cr, top - 2 * cr, size.width, top), 0f, 90f, false)
                lineTo(cx + dx, top)
                // Round the halo, right to left: fillet, the arc over the halo, fillet.
                arcTo(Rect(cx + dx - f, top - 2 * f, cx + dx + f, top), 90f, 90f - theta, false)
                arcTo(Rect(cx - r, cy - r, cx + r, cy + r), -theta, -(180f - 2 * theta), false)
                arcTo(Rect(cx - dx - f, top - 2 * f, cx - dx + f, top), theta, 90f - theta, false)
                lineTo(cl, top)
                if (cl > 0f) arcTo(Rect(0f, top - 2 * cl, 2 * cl, top), 90f, 90f, false)
                close()
            }
            return Outline.Generic(path)
        }
    }
}

/** How far above the screen's bottom a panel on the bar's centre place stands, as [QuickPanelShape] expects. */
@Composable
fun quickPanelBottom(): Dp = solarisBottomBarHeight() - Bump + WindowGap

/**
 * A panel on the bar's centre place (Quick): round corners, and a bottom edge that bends round the halo at the
 * window's gap, as the screens' edge does, so panel and halo close one circle round the disc. The panel is centred
 * across the bar, its bottom [quickPanelBottom] above the screen's bottom.
 */
val QuickPanelShape: Shape = object : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        with(density) {
            val w = size.width
            val h = size.height
            val c = WindowCorner.toPx().coerceAtMost(minOf(w, h) / 2f)
            val r = (HaloRadius + WindowGap).toPx()
            val f = WindowFillet.toPx()
            val cx = w / 2f
            // The bar's top runs the window's gap under the panel, and the disc's centre sits under that.
            val cy = h + (WindowGap + FabCentreBelowBarTop).toPx()
            val d = cy - h
            val dx = sqrt((r + f) * (r + f) - (d + f) * (d + f))
            val theta = Math.toDegrees(atan2((d + f).toDouble(), dx.toDouble())).toFloat()
            val path = Path().apply {
                moveTo(0f, c)
                arcTo(Rect(0f, 0f, 2 * c, 2 * c), 180f, 90f, false)
                lineTo(w - c, 0f)
                arcTo(Rect(w - 2 * c, 0f, w, 2 * c), 270f, 90f, false)
                lineTo(w, h - c)
                arcTo(Rect(w - 2 * c, h - 2 * c, w, h), 0f, 90f, false)
                lineTo(cx + dx, h)
                // Round the halo, right to left: fillet, the arc over the halo, fillet.
                arcTo(Rect(cx + dx - f, h - 2 * f, cx + dx + f, h), 90f, 90f - theta, false)
                arcTo(Rect(cx - r, cy - r, cx + r, cy + r), -theta, -(180f - 2 * theta), false)
                arcTo(Rect(cx - dx - f, h - 2 * f, cx - dx + f, h), theta, 90f - theta, false)
                lineTo(c, h)
                arcTo(Rect(0f, h - 2 * c, 2 * c, h), 90f, 90f, false)
                close()
            }
            return Outline.Generic(path)
        }
    }
}
