package com.igprod.solaris.core.designsystem.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.igprod.solaris.core.designsystem.icon.SolarisIcons
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType

private val DropShape = RoundedCornerShape(20.dp)
private val DropWidth = 280.dp
private val DropMaxHeight = 344.dp

/** Room around the card inside the popup window, so the window does not cut its shadow off. */
private val ShadowRoom = 16.dp

/**
 * A drop menu: a small glass card with [choices] that opens on its anchor, the layout this call sits in (a
 * [GlassCard], or a Box around one row). It drops from the anchor's end, or rises above the anchor when the screen
 * has no room below, with no veil over the screen. A long list scrolls, with the choice in use (ticked) in view.
 * [heading] says what is chosen when the anchor does not. A choice, Back or a tap outside closes it.
 */
@Composable
fun DropMenu(choices: List<MenuChoice>, onDismiss: () -> Unit, heading: String? = null) {
    val density = LocalDensity.current
    val position = remember(density) {
        with(density) { DropPosition(room = ShadowRoom.roundToPx(), margin = 8.dp.roundToPx(), inset = 6.dp.roundToPx()) }
    }
    val shown = remember { MutableTransitionState(false).apply { targetState = true } }
    val origin = TransformOrigin(if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1f else 0f, 0f)
    val inUse = choices.indexOfFirst { it.selected }
    val list = rememberLazyListState(initialFirstVisibleItemIndex = (inUse - 2).coerceAtLeast(0))
    Popup(popupPositionProvider = position, onDismissRequest = onDismiss, properties = PopupProperties(focusable = true)) {
        // A tap in the shadow's room counts as a tap outside.
        Box(Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)) {
            AnimatedVisibility(shown, enter = fadeIn(tween(140)) + scaleIn(tween(180), initialScale = 0.92f, transformOrigin = origin)) {
                GlassSurface(
                    Modifier
                        .padding(ShadowRoom)
                        .width(DropWidth)
                        .heightIn(max = DropMaxHeight)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
                    shape = DropShape,
                    fill = GlassDefaults.PaleFill,
                    shadowRadius = 14.dp,
                    shadowOffset = 5.dp,
                    shadowAlpha = 0.28f,
                ) {
                    LazyColumn(state = list, contentPadding = PaddingValues(vertical = 6.dp)) {
                        if (heading != null) {
                            item {
                                Text(
                                    heading,
                                    style = SolarisType.CardLine,
                                    color = SolarisColors.InkMuted,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 6.dp),
                                )
                            }
                        }
                        items(choices) { choice -> DropRow(choice, onDismiss) }
                    }
                }
            }
        }
    }
}

@Composable
private fun DropRow(choice: MenuChoice, onDismiss: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .selectable(selected = choice.selected, role = Role.RadioButton) {
                onDismiss()
                choice.onClick()
            }
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            choice.label,
            style = if (choice.selected) SolarisType.RowBodySmall.copy(fontWeight = FontWeight.SemiBold) else SolarisType.RowBodySmall,
            color = SolarisColors.Ink,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (choice.selected) {
            Spacer(Modifier.width(10.dp))
            Icon(SolarisIcons.Check, contentDescription = null, tint = SolarisColors.Timer, modifier = Modifier.size(16.dp, 12.5.dp))
        }
    }
}

/**
 * Puts the card under its anchor, the card's end [inset] inside the anchor's end, or above the anchor when only there
 * it fits; always [margin] inside the window. [room] is the shadow's room around the card in the popup.
 */
private class DropPosition(private val room: Int, private val margin: Int, private val inset: Int) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val width = popupContentSize.width - 2 * room
        val height = popupContentSize.height - 2 * room
        val start = if (layoutDirection == LayoutDirection.Ltr) anchorBounds.right - inset - width else anchorBounds.left + inset
        val x = start.coerceIn(margin, (windowSize.width - margin - width).coerceAtLeast(margin))
        val below = anchorBounds.bottom
        val above = anchorBounds.top - height
        val y = when {
            below + height <= windowSize.height - margin -> below
            above >= margin -> above
            else -> (windowSize.height - margin - height).coerceAtLeast(margin)
        }
        return IntOffset(x - room, y - room)
    }
}
