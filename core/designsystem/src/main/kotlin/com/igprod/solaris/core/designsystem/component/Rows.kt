package com.igprod.solaris.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType

/**
 * One row of a list as the reference screens draw it: art on the start, a bold title and a lighter
 * line (or two) under it, something at the end. Positions are the measured ones: [leadingCentreX]
 * for the art, [textStart] and the two baselines for the text, [trailingCentreFromEnd] for the end.
 */
@Composable
fun ListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: AnnotatedString? = null,
    height: Dp = 74.dp,
    leadingCentreX: Dp = 46.dp,
    leadingCentreY: Dp = height / 2,
    textStart: Dp = 92.dp,
    textEnd: Dp = 44.dp,
    titleBaseline: Dp = 31.dp,
    subtitleBaseline: Dp = titleBaseline + 23.dp,
    titleStyle: TextStyle = SolarisType.RowTitle,
    subtitleStyle: TextStyle = SolarisType.RowBody,
    subtitleLines: Int = 1,
    trailingCentreFromEnd: Dp = 20.dp,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    leading: @Composable BoxScope.() -> Unit = {},
    trailing: @Composable BoxScope.() -> Unit = { RowChevron() },
) {
    Layout(
        content = {
            Box(content = leading)
            Text(title, style = titleStyle, color = SolarisColors.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = subtitleStyle,
                    color = SolarisColors.InkSecondary,
                    maxLines = subtitleLines,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(content = trailing)
        },
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .then(
                when {
                    onClick != null && onLongClick != null -> Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick, role = Role.Button)
                    onClick != null -> Modifier.clickable(onClick = onClick, role = Role.Button)
                    else -> Modifier
                },
            ),
    ) { measurables, constraints ->
        val w = constraints.maxWidth
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val textWidth = (w - textStart.roundToPx() - textEnd.roundToPx()).coerceAtLeast(0)
        val text = loose.copy(maxWidth = textWidth)
        val lead = measurables.first().measure(loose)
        val titlePlaceable = measurables[1].measure(text)
        val sub = if (subtitle != null) measurables[2].measure(text) else null
        val trail = measurables.last().measure(loose)
        layout(w, height.roundToPx()) {
            lead.placeRelative(leadingCentreX.roundToPx() - lead.width / 2, leadingCentreY.roundToPx() - lead.height / 2)
            titlePlaceable.placeRelative(textStart.roundToPx(), titleBaseline.roundToPx() - titlePlaceable[FirstBaseline])
            sub?.placeRelative(textStart.roundToPx(), subtitleBaseline.roundToPx() - sub[FirstBaseline])
            trail.placeRelative(w - trailingCentreFromEnd.roundToPx() - trail.width / 2, height.roundToPx() / 2 - trail.height / 2)
        }
    }
}

/**
 * A raster icon of the design (3D art from res/drawable-nodpi) drawn in a [size] box. The art files
 * keep a thin transparent margin, so the box is the visible icon plus that margin.
 */
@Composable
fun ArtIcon(@DrawableRes id: Int, size: Dp, modifier: Modifier = Modifier, height: Dp = size) {
    Image(
        painter = painterResource(id),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = modifier.size(size, height),
    )
}

/** A full-width glass card with the screen margins, for lists and panels. */
@Composable
fun GlassCard(modifier: Modifier = Modifier, fill: Brush = GlassDefaults.CardFill, content: @Composable BoxScope.() -> Unit) {
    GlassSurface(modifier.fillMaxWidth().padding(horizontal = ScreenMargin), fill = fill, content = content)
}

/** A glass card with one centred message, and an [action] pill under it when the owner can do something. */
@Composable
fun MessageCard(text: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}) {
    GlassCard(modifier) {
        Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text, style = SolarisType.NoticeBody, color = SolarisColors.InkSecondary, textAlign = TextAlign.Center)
            if (action != null) {
                Spacer(Modifier.height(14.dp))
                ActionPill(action, onAction)
            }
        }
    }
}
