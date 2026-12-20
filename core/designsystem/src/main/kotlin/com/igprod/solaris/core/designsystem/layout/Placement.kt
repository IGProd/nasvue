package com.igprod.solaris.core.designsystem.layout

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Places a text so its first baseline sits [baseline] below the top of its slot and its start [x]
 * from the slot's start. The design references are measured this way (text start, baseline).
 */
fun Modifier.placeBaseline(x: Dp = 0.dp, baseline: Dp): Modifier = layout { measurable, constraints ->
    val dx = x.roundToPx()
    // The text starts dx in, so it has dx less room: long text ends at the edge instead of past it.
    val room = if (constraints.hasBoundedWidth) (constraints.maxWidth - dx).coerceAtLeast(0) else constraints.maxWidth
    val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0, maxWidth = room))
    val first = placeable[FirstBaseline]
    val top = if (first == AlignmentLine.Unspecified) 0 else baseline.roundToPx() - first
    layout(placeable.width, placeable.height) {
        placeable.placeRelative(dx, top)
    }
}

/**
 * Places the content so its centre sits at ([x], [y]) from the start and top of its slot (the slot
 * keeps the content's size, so it takes no room of its own in a Box).
 */
fun Modifier.centreAt(x: Dp, y: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    layout(placeable.width, placeable.height) {
        placeable.placeRelative(x.roundToPx() - placeable.width / 2, y.roundToPx() - placeable.height / 2)
    }
}
