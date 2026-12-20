package com.igprod.solaris

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.igprod.solaris.core.designsystem.component.ArtIcon
import com.igprod.solaris.core.designsystem.component.GlassDefaults
import com.igprod.solaris.core.designsystem.component.GlassSurface
import com.igprod.solaris.core.designsystem.component.RowChevron
import com.igprod.solaris.core.designsystem.component.nasPicture
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisShapes
import com.igprod.solaris.core.designsystem.theme.SolarisType
import com.igprod.solaris.core.designsystem.theme.themed
import com.igprod.solaris.core.dsm.SavedNas
import com.igprod.solaris.core.model.NasLook
import com.igprod.solaris.core.model.NasPackage
import kotlin.math.abs
import com.igprod.solaris.core.designsystem.R as DesignR

/** A line of the menu; no [screen] means "sign in again". */
private class MenuItem(val screen: Screen?, @DrawableRes val art: Int, @StringRes val label: Int)

private class MenuGroup(@StringRes val title: Int, val items: List<MenuItem>)

/** The screens in DSM's own order: its main menu's apps, Control Panel, then its user menu. */
private val MenuGroups = listOf(
    MenuGroup(
        R.string.menu_group_apps,
        listOf(
            MenuItem(Screen.Files, DesignR.drawable.sol_ic_files, R.string.quick_files),
            MenuItem(Screen.Storage, DesignR.drawable.sol_ic_storage, R.string.quick_storage),
            MenuItem(Screen.Packages, DesignR.drawable.sol_ic_packages, R.string.menu_packages),
            MenuItem(Screen.Docker, DesignR.drawable.sol_ic_docker, R.string.quick_docker),
            MenuItem(Screen.Downloads, DesignR.drawable.sol_ic_download_station, R.string.menu_downloads),
            MenuItem(Screen.Backup, DesignR.drawable.sol_ic_backup, R.string.quick_backup),
            MenuItem(Screen.Logs, DesignR.drawable.sol_ic_logs, R.string.menu_logs),
        ),
    ),
    MenuGroup(
        R.string.menu_group_control_panel,
        listOf(
            MenuItem(Screen.Users, DesignR.drawable.sol_ic_users, R.string.menu_users),
            MenuItem(Screen.Network, DesignR.drawable.sol_ic_network, R.string.quick_network),
            MenuItem(Screen.Security, DesignR.drawable.sol_ic_security, R.string.quick_security),
            MenuItem(Screen.Notifications, DesignR.drawable.sol_ic_info, R.string.menu_notifications),
            MenuItem(Screen.Tasks, DesignR.drawable.sol_ic_tasks, R.string.menu_tasks),
            MenuItem(Screen.Terminal, DesignR.drawable.sol_ic_terminal, R.string.menu_terminal),
        ),
    ),
    MenuGroup(
        R.string.menu_group_account,
        listOf(
            MenuItem(Screen.Personal, DesignR.drawable.sol_ic_user, R.string.menu_personal),
            MenuItem(Screen.Pro, DesignR.drawable.sol_ic_crown, R.string.menu_pro),
            MenuItem(null, DesignR.drawable.sol_ic_drives, R.string.menu_accounts),
        ),
    ),
)

private val PanelMaxWidth = 320.dp
private val PanelCorner = 34.dp

/** How far the open edge of the panel swells out at its widest. */
private val PanelSwell = 18.dp
private const val STAGGER_MS = 30
private const val CLOSE_VELOCITY = 900f

private val PanelFill get() = Brush.verticalGradient(
    listOf(themed(Color(0xFFFEF6EF), Color(0xFF202327)), themed(Color(0xFFFCEDE4), Color(0xFF1B1E23)), themed(Color(0xFFFBE4D8), Color(0xFF181B1F))),
)
private val SelectedFill = Brush.horizontalGradient(listOf(Color(0x40FFB12E), Color(0x1AFF5F0A)))

/**
 * The Home hamburger's menu: a glass panel with a swelling open edge slides in from the start side
 * over a veil. The saved NAS comes first (a tap opens its monitor), then the screens in groups, each
 * line arriving a beat after the one above. A tap on the veil, Back, or a swipe back towards the
 * edge closes it.
 */
@Composable
internal fun BoxScope.SideMenu(
    visible: Boolean,
    nas: SavedNas?,
    packages: List<NasPackage>?,
    current: Screen,
    onOpen: (Screen) -> Unit,
    onAccounts: () -> Unit,
    onDismiss: () -> Unit,
) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // Towards the edge the panel comes from: left, or right in right-to-left languages.
    val toEdge = if (rtl) 1 else -1
    BoxWithConstraints(Modifier.matchParentSize()) {
        val panelWidth = min(PanelMaxWidth, maxWidth * 0.84f)
        AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.matchParentSize()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(themed(Color(0x59613222), Color(0x99000000)))
                    .clickable(
                        interactionSource = null,
                        indication = null,
                        onClickLabel = stringResource(R.string.menu_close),
                        onClick = onDismiss,
                    ),
            )
        }
        AnimatedVisibility(
            visible,
            enter = slideInHorizontally(tween(380, easing = FastOutSlowInEasing)) { toEdge * it } + fadeIn(tween(220)),
            exit = slideOutHorizontally(tween(260)) { toEdge * it } + fadeOut(tween(240)),
            modifier = Modifier.align(Alignment.CenterStart).fillMaxHeight(),
        ) {
            val appear = this
            var drag by remember { mutableFloatStateOf(0f) }
            val panelPx = with(LocalDensity.current) { panelWidth.toPx() }
            val dragState = rememberDraggableState { delta ->
                drag = if (rtl) (drag + delta).coerceAtLeast(0f) else (drag + delta).coerceAtMost(0f)
            }
            GlassSurface(
                Modifier
                    .width(panelWidth)
                    .fillMaxHeight()
                    .graphicsLayer { translationX = drag }
                    .draggable(
                        dragState,
                        Orientation.Horizontal,
                        onDragStopped = { velocity ->
                            if (abs(drag) > panelPx / 3 || velocity * toEdge > CLOSE_VELOCITY) {
                                onDismiss()
                            } else {
                                animate(drag, 0f) { value, _ -> drag = value }
                            }
                        },
                    ),
                shape = PanelShape,
                fill = PanelFill,
                shadowRadius = 28.dp,
                shadowOffset = 0.dp,
                shadowAlpha = 0.45f,
            ) {
                PanelGlow()
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(start = 16.dp, end = 12.dp + PanelSwell, top = 20.dp, bottom = 24.dp),
                ) {
                    var line = 0
                    Row(Modifier.staggered(appear, line++, toEdge).padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Image(painterResource(DesignR.drawable.sol_logo_mark), contentDescription = null, modifier = Modifier.size(36.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(stringResource(R.string.app_name), style = SolarisType.Brand, color = SolarisColors.Ink)
                    }
                    Spacer(Modifier.height(18.dp))
                    if (nas != null) {
                        NasHeader(nas, onClick = { onOpen(Screen.Monitor) }, modifier = Modifier.staggered(appear, line++, toEdge))
                        Spacer(Modifier.height(8.dp))
                    }
                    MenuGroups.forEach { group ->
                        Text(
                            stringResource(group.title),
                            style = SolarisType.RowBodySmall,
                            color = SolarisColors.InkFaint,
                            modifier = Modifier
                                .staggered(appear, line++, toEdge)
                                .padding(start = 10.dp, top = 16.dp, bottom = 6.dp),
                        )
                        group.items.filter { it.screen?.availableWith(packages) ?: true }.forEach { item ->
                            MenuRow(
                                item = item,
                                selected = item.screen == current,
                                onClick = { item.screen?.let(onOpen) ?: onAccounts() },
                                modifier = Modifier.staggered(appear, line++, toEdge),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Each line slides in from the edge a beat after the one above it. */
private fun Modifier.staggered(scope: AnimatedVisibilityScope, index: Int, toEdge: Int): Modifier {
    val delay = 90 + index * STAGGER_MS
    return with(scope) {
        this@staggered.animateEnterExit(
            enter = fadeIn(tween(260, delayMillis = delay)) +
                slideInHorizontally(tween(420, delayMillis = delay, easing = FastOutSlowInEasing)) { toEdge * it / 4 },
            exit = ExitTransition.None,
        )
    }
}

/** Warm light pooling in the panel's corners, so the glass is not a flat sheet. */
@Composable
private fun BoxScope.PanelGlow() {
    Canvas(Modifier.matchParentSize()) {
        val top = Offset(size.width * 0.92f, size.height * 0.06f)
        drawCircle(
            Brush.radialGradient(listOf(SolarisColors.OrangeGlow.copy(alpha = 0.28f), Color.Transparent), center = top, radius = size.width * 0.7f),
            radius = size.width * 0.7f,
            center = top,
        )
        val bottom = Offset(size.width * 0.1f, size.height * 0.94f)
        drawCircle(
            Brush.radialGradient(listOf(Color(0xFFFFC27A).copy(alpha = 0.3f), Color.Transparent), center = bottom, radius = size.width * 0.6f),
            radius = size.width * 0.6f,
            center = bottom,
        )
    }
}

@Composable
private fun NasHeader(nas: SavedNas, onClick: () -> Unit, modifier: Modifier = Modifier) {
    GlassSurface(
        modifier.fillMaxWidth(),
        shape = SolarisShapes.Tile,
        fill = GlassDefaults.InnerFill,
        shadowRadius = 10.dp,
        shadowOffset = 4.dp,
        shadowAlpha = 0.22f,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .padding(start = 8.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(66.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.matchParentSize()) {
                    drawCircle(Brush.radialGradient(listOf(SolarisColors.OrangeGlow.copy(alpha = 0.32f), Color.Transparent)))
                }
                Image(painterResource(nasPicture(NasLook.of(nas.model, nas.bays))), contentDescription = null, modifier = Modifier.size(58.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    nas.name.ifBlank { nas.model },
                    style = SolarisType.RowTitleSmall,
                    color = SolarisColors.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    listOf(nas.model, nas.endpoint.host).filter { it.isNotBlank() }.joinToString(" · "),
                    style = SolarisType.RowBodySmall,
                    color = SolarisColors.InkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(stringResource(R.string.menu_monitor), style = SolarisType.RowBodySmall, color = SolarisColors.Orange, maxLines = 1)
            }
            RowChevron()
        }
    }
}

@Composable
private fun MenuRow(item: MenuItem, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(17.dp))
            .then(if (selected) Modifier.background(SelectedFill) else Modifier)
            .semantics { this.selected = selected }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 6.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ArtIcon(item.art, 40.dp)
        Spacer(Modifier.width(12.dp))
        Text(
            stringResource(item.label),
            style = SolarisType.RowTitleSmall,
            color = SolarisColors.Ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        RowChevron(Modifier.graphicsLayer { alpha = 0.45f })
    }
}

/**
 * The panel: square on the screen edge, round corners on the open side, and the open edge swelling
 * out in one long soft curve, widest a little above the middle.
 */
private object PanelShape : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val c = with(density) { PanelCorner.toPx() }
        val s = with(density) { PanelSwell.toPx() }
        val w = size.width
        val h = size.height
        val edge = w - s
        // Built for a panel on the left; mirrored for one on the right.
        val x: (Float) -> Float = if (layoutDirection == LayoutDirection.Rtl) { v -> w - v } else { v -> v }
        val path = Path().apply {
            moveTo(x(0f), 0f)
            lineTo(x(edge - c), 0f)
            quadraticTo(x(edge), 0f, x(edge), c)
            cubicTo(x(edge), h * 0.2f, x(w), h * 0.22f, x(w), h * 0.42f)
            cubicTo(x(w), h * 0.64f, x(edge), h * 0.72f, x(edge), h - c)
            quadraticTo(x(edge), h, x(edge - c), h)
            lineTo(x(0f), h)
            close()
        }
        return Outline.Generic(path)
    }
}
