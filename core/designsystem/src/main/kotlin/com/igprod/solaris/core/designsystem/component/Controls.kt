package com.igprod.solaris.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.draw.innerShadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.igprod.solaris.core.designsystem.icon.SolarisIcons
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType
import com.igprod.solaris.core.designsystem.theme.frost
import com.igprod.solaris.core.designsystem.theme.themed

/** A 48 dp touch target around a small glyph, read out as [label]. */
@Composable
fun TapTarget(onClick: () -> Unit, label: String, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick, role = Role.Button)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/** Warm orange of the selected chips and the action buttons: amber at the start, deep orange at the end. */
val OrangeFill: Brush = Brush.linearGradient(listOf(SolarisColors.ChipOrangeStart, Color(0xFFFD7411), SolarisColors.ChipOrangeEnd))

/*
 * Tab chips, measured on Files, System Monitor, Notifications, Docker and Logs: 36 dp pills 6 dp
 * apart filling the width. Each pill is its label plus the same share of the space left, so long
 * labels get long pills; [equalWidths] gives every pill the same width (Package Center, Users).
 */
private val ChipHeight = 36.dp
private val ChipGap = 6.dp
private val ChipMinPadding = 8.dp

@Composable
fun SolarisChipTabs(
    tabs: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    equalWidths: Boolean = false,
    height: Dp = ChipHeight,
    icons: List<ImageVector?> = emptyList(),
    textStyle: TextStyle = SolarisType.Chip,
) {
    Layout(
        content = {
            tabs.forEachIndexed { index, label ->
                Chip(label, icons.getOrNull(index), index == selected, height, textStyle) { onSelect(index) }
            }
        },
        modifier = modifier.fillMaxWidth().height(height).selectableGroup(),
    ) { measurables, constraints ->
        val gap = ChipGap.roundToPx()
        val count = measurables.size
        val room = constraints.maxWidth - gap * (count - 1)
        val natural = measurables.map { it.maxIntrinsicWidth(constraints.maxHeight) + 2 * ChipMinPadding.roundToPx() }
        val widths = when {
            equalWidths -> List(count) { room / count }
            natural.sum() <= room -> {
                val extra = (room - natural.sum()) / count
                natural.map { it + extra }
            }
            else -> natural.map { it * room / natural.sum() }
        }
        val placeables = measurables.mapIndexed { i, m -> m.measure(constraints.copy(minWidth = widths[i], maxWidth = widths[i])) }
        layout(constraints.maxWidth, constraints.maxHeight) {
            var x = 0
            placeables.forEach { p ->
                p.placeRelative(x, 0)
                x += p.width + gap
            }
        }
    }
}

/**
 * Filter chips in the tab chips' look at their natural widths, in a row that scrolls sideways: for
 * choices too many for the width (Package Center's categories). The row keeps room around the chips
 * for the chosen one's glow.
 */
@Composable
fun SolarisChipRow(
    chips: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = ChipHeight,
    textStyle: TextStyle = SolarisType.ChipSmall,
    sideMargin: Dp = 10.5.dp,
) {
    Row(
        modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = sideMargin, vertical = ChipGlowRoom)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(ChipGap),
    ) {
        chips.forEachIndexed { index, label ->
            Chip(label, null, index == selected, height, textStyle, padding = ChipRowPadding) { onSelect(index) }
        }
    }
}

private val ChipRowPadding = 16.dp
private val ChipGlowRoom = 8.dp

@Composable
private fun Chip(label: String, icon: ImageVector?, selected: Boolean, height: Dp, style: TextStyle, padding: Dp = 0.dp, onClick: () -> Unit) {
    val text by animateColorAsState(if (selected) Color.White else SolarisColors.Ink, label = "chipText")
    Box(
        Modifier
            .height(height)
            .then(
                if (selected) {
                    Modifier.dropShadow(CircleShape, Shadow(radius = 10.dp, color = Color(0xFFFF7A1A), offset = DpOffset(0.dp, 4.dp), alpha = 0.35f))
                } else {
                    Modifier
                },
            )
            .clip(CircleShape)
            .background(if (selected) OrangeFill else Brush.verticalGradient(listOf(SolarisColors.ChipFill, SolarisColors.ChipFill)))
            .innerShadow(CircleShape, Shadow(radius = 5.dp, color = frost(), alpha = if (selected) 0.25f else 0.55f))
            .selectable(selected = selected, onClick = onClick, role = Role.Tab),
        contentAlignment = Alignment.Center,
    ) {
        Row(Modifier.padding(horizontal = padding), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = if (selected) Color.White else SolarisColors.IconMaroon, modifier = Modifier.size(26.dp))
                Spacer(Modifier.width(14.dp))
            }
            Text(label, style = style, color = text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * − value +, in the chip capsule's look: steps a value between limits. A null [onLess] or [onMore]
 * is a limit: that button turns pale and does nothing.
 */
@Composable
fun SolarisStepper(
    value: String,
    onLess: (() -> Unit)?,
    onMore: (() -> Unit)?,
    lessLabel: String,
    moreLabel: String,
    modifier: Modifier = Modifier,
    /** The small size at the end of a [StepperRow]. */
    compact: Boolean = false,
) {
    Row(
        modifier
            .fillMaxWidth()
            .height(if (compact) 42.dp else 54.dp)
            .clip(CircleShape)
            .background(SolarisColors.ChipFill)
            .innerShadow(CircleShape, Shadow(radius = 5.dp, color = frost(), alpha = 0.55f))
            .padding(horizontal = if (compact) 5.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StepButton(SolarisIcons.Minus, lessLabel, onLess, if (compact) 32.dp else 42.dp)
        Text(
            value,
            style = if (compact) SolarisType.Value.copy(fontSize = 18.sp) else SolarisType.Value,
            color = SolarisColors.Ink,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        StepButton(SolarisIcons.Plus, moreLabel, onMore, if (compact) 32.dp else 42.dp)
    }
}

@Composable
private fun StepButton(icon: ImageVector, label: String, onClick: (() -> Unit)?, size: Dp) {
    val enabled = onClick != null
    Box(
        Modifier
            .size(size)
            .then(
                if (enabled) {
                    Modifier.dropShadow(CircleShape, Shadow(radius = 8.dp, color = Color(0xFFFF7A1A), offset = DpOffset(0.dp, 3.dp), alpha = 0.3f))
                } else {
                    Modifier
                },
            )
            .clip(CircleShape)
            .background(if (enabled) OrangeFill else SolidColor(SolarisColors.NeutralFill))
            .clickable(enabled = enabled, role = Role.Button) { onClick?.invoke() }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (enabled) Color.White else SolarisColors.InkMuted.copy(alpha = 0.45f),
            modifier = Modifier.size(15.dp),
        )
    }
}

/** Wide orange pill of the screen actions ("Add Container", "Run Backup Now"). */
@Composable
fun GradientButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leading: @Composable (() -> Unit)? = null,
    textStyle: TextStyle = SolarisType.Button,
) {
    Box(
        modifier
            .fillMaxWidth()
            .height(56.dp)
            .dropShadow(CircleShape, Shadow(radius = 14.dp, color = Color(0xFFFF7A1A), offset = DpOffset(0.dp, 6.dp), alpha = 0.4f))
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(Color(0xFFFFB12E), Color(0xFFFD8A16), Color(0xFFF2560A))))
            .innerShadow(CircleShape, Shadow(radius = 8.dp, color = Color(0xFFFFE0A0), offset = DpOffset(0.dp, 2.dp), alpha = 0.7f))
            .border(1.dp, Color.White.copy(alpha = 0.45f), CircleShape)
            .clickable(onClick = onClick, role = Role.Button),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (leading != null) {
                leading()
                Spacer(Modifier.width(16.dp))
            }
            Text(label, style = textStyle, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * Second action under a [GradientButton]: a white glass pill of the same size, its label in ink,
 * with an optional [leading] picture (a 3D icon of the app).
 */
@Composable
fun GlassButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leading: @Composable (() -> Unit)? = null,
    textStyle: TextStyle = SolarisType.Button,
) {
    Box(
        modifier
            .fillMaxWidth()
            .height(56.dp)
            .dropShadow(CircleShape, Shadow(radius = 12.dp, color = SolarisColors.GlassShadow, offset = DpOffset(0.dp, 5.dp), alpha = 0.3f))
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(themed(Color(0xFFFFFFFF), Color(0xFF2E3136)), themed(Color(0xFFFDF1EA), Color(0xFF25282C)))))
            .border(1.dp, frost(), CircleShape)
            .clickable(onClick = onClick, role = Role.Button),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (leading != null) {
                leading()
                Spacer(Modifier.width(10.dp))
            }
            Text(label, style = textStyle, color = SolarisColors.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * A quiet second action on glass panels and over pictures: see-through white with a bright rim and
 * no shadow, so it never greys what lies under it.
 */
@Composable
fun FlatGlassButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leading: @Composable (() -> Unit)? = null,
    textStyle: TextStyle = SolarisType.Button,
) {
    Box(
        modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(frost(0.78f), frost(0.46f))))
            .innerShadow(CircleShape, Shadow(radius = 6.dp, color = frost(), offset = DpOffset(0.dp, 1.dp), alpha = 0.8f))
            .border(1.2.dp, frost(0.95f), CircleShape)
            .clickable(onClick = onClick, role = Role.Button),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (leading != null) {
                leading()
                Spacer(Modifier.width(10.dp))
            }
            Text(label, style = textStyle, color = SolarisColors.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Round orange "+" button that floats over the bottom right of a list. */
@Composable
fun SolarisFab(onClick: () -> Unit, label: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(64.dp)
            .dropShadow(CircleShape, Shadow(radius = 14.dp, color = Color(0xFFFF6A10), offset = DpOffset(0.dp, 6.dp), alpha = 0.45f))
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(Color(0xFFFFA22A), Color(0xFFFF7614), Color(0xFFEC4E06))))
            .innerShadow(CircleShape, Shadow(radius = 6.dp, color = Color(0xFFFFD27A), offset = DpOffset(0.dp, 2.dp), alpha = 0.8f))
            .clickable(onClick = onClick, role = Role.Button)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(SolarisIcons.Plus, contentDescription = null, tint = Color.White, modifier = Modifier.size(25.dp))
    }
}

/** Soft status pill ("Active" on green, "Disabled" on grey). */
@Composable
fun StatusPill(label: String, positive: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier
            .height(30.dp)
            .clip(CircleShape)
            .background(if (positive) SolarisColors.PositiveFill else SolarisColors.NeutralFill)
            .padding(horizontal = 15.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = SolarisType.Pill, color = if (positive) SolarisColors.Positive else SolarisColors.InkMuted, maxLines = 1)
    }
}

/** Light orange action pill of the package rows ("Open", "Install"). */
@Composable
fun ActionPill(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .height(34.dp)
            .dropShadow(CircleShape, Shadow(radius = 6.dp, color = themed(Color(0xFFFFA070), Color.Black), offset = DpOffset(0.dp, 2.dp), alpha = 0.25f))
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(themed(Color(0xFFFFE3CF), Color(0xFF4A2C1F)), themed(Color(0xFFFED3B8), Color(0xFF3F2418)))))
            .border(1.dp, frost(0.7f), CircleShape)
            .clickable(onClick = onClick, role = Role.Button)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = SolarisType.Value.copy(fontSize = SolarisType.Pill.fontSize * 1.1f), color = themed(Color(0xFFF2560A), Color(0xFFFF9A5C)), maxLines = 1)
    }
}

/** Green on/off switch of the scheduled tasks. */
@Composable
fun SolarisSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val knob by animateDpAsState(if (checked) 24.dp else 2.dp, label = "switchKnob")
    val track by animateColorAsState(if (checked) Color(0xFF3DB83A) else themed(Color(0xFFD9D3D3), Color(0xFF3F4347)), label = "switchTrack")
    Box(
        modifier
            .size(50.dp, 28.dp)
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(track.copy(alpha = 0.85f), track)))
            .innerShadow(CircleShape, Shadow(radius = 3.dp, color = Color.Black, offset = DpOffset(0.dp, 1.dp), alpha = 0.18f))
            .toggleable(value = checked, onValueChange = onCheckedChange, role = Role.Switch),
    ) {
        Box(
            Modifier
                .offset { IntOffset(knob.roundToPx(), 2.dp.roundToPx()) }
                .size(24.dp)
                .dropShadow(CircleShape, Shadow(radius = 3.dp, color = Color.Black, offset = DpOffset(0.dp, 1.dp), alpha = 0.25f))
                .clip(CircleShape)
                .background(Brush.verticalGradient(listOf(Color.White, Color(0xFFF1EEEE)))),
        )
    }
}

/** Chevron at the end of a navigable row. */
@Composable
fun RowChevron(modifier: Modifier = Modifier) {
    Icon(SolarisIcons.ChevronRight, contentDescription = null, tint = SolarisColors.Ink, modifier = modifier.size(9.5.dp, 17.dp))
}

/** Overflow dots at the end of a row (a 48 dp target around a 6.4 x 23.4 dp glyph). */
@Composable
fun RowMore(onClick: () -> Unit, label: String, modifier: Modifier = Modifier) {
    TapTarget(onClick, label, modifier) {
        Icon(SolarisIcons.MoreVert, contentDescription = null, tint = SolarisColors.Ink, modifier = Modifier.size(5.8.dp, 21.dp))
    }
}

/** Thin line between the rows of a card. */
@Composable
fun RowDivider(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(SolarisColors.Divider.copy(alpha = 0.8f)))
}
