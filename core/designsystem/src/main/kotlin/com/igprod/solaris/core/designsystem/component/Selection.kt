package com.igprod.solaris.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.igprod.solaris.core.designsystem.R
import com.igprod.solaris.core.designsystem.icon.SolarisIcons
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType

/**
 * The bar of a multiple choice (files, photos): how many are chosen, a way out, "Select all", and what can be done with
 * all of them at once ([actions]; a [SheetAction.danger] one is red). It floats above the app's bar while the choice lasts.
 */
@Composable
fun SelectionBar(
    count: Int,
    onClose: () -> Unit,
    actions: List<SheetAction>,
    modifier: Modifier = Modifier,
    onSelectAll: (() -> Unit)? = null,
) {
    GlassSurface(modifier.fillMaxWidth().padding(horizontal = ScreenMargin), shape = RoundedCornerShape(28.dp)) {
        Column(Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 2.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TapTarget(onClose, stringResource(R.string.selection_close)) {
                    Icon(SolarisIcons.Close, contentDescription = null, tint = SolarisColors.Ink, modifier = Modifier.size(15.dp))
                }
                Text(
                    pluralStringResource(R.plurals.selection_count, count, count),
                    style = SolarisType.RowTitle,
                    color = SolarisColors.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (onSelectAll != null) {
                    Text(
                        stringResource(R.string.selection_all),
                        style = SolarisType.Pill,
                        color = SolarisColors.Orange,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClick = onSelectAll)
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                    )
                }
            }
            Row(Modifier.fillMaxWidth().padding(start = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                actions.forEach { action ->
                    Box(
                        Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(CircleShape)
                            .background(SolarisColors.NeutralFill)
                            .clickable(role = Role.Button, onClick = action.onClick),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            action.label,
                            style = SolarisType.Pill,
                            color = if (action.danger) DangerRed else SolarisColors.Ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

/** The mark of a chosen tile or row: the green tick, or an empty ring while others are being chosen. */
@Composable
fun SelectionMark(selected: Boolean, modifier: Modifier = Modifier) {
    if (selected) {
        CheckBadge(modifier.size(24.dp))
    } else {
        Box(
            modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.22f))
                .border(2.dp, Color.White, CircleShape),
        )
    }
}
