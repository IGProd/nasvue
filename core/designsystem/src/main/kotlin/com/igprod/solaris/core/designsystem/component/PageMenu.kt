package com.igprod.solaris.core.designsystem.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.igprod.solaris.core.designsystem.icon.SolarisIcons
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType

/** One choice of a page's ⋮ menu; [selected] marks the option in use with a tick. */
data class MenuChoice(val label: String, val selected: Boolean = false, val onClick: () -> Unit)

/**
 * The ⋮ menu of an inner page: a glass card under the button with [choices], under an optional
 * [heading]. A choice or a tap outside closes it.
 */
@Composable
fun PageMenu(choices: List<MenuChoice>, heading: String?, onDismiss: () -> Unit) {
    val offset = with(LocalDensity.current) { IntOffset(-12.dp.roundToPx(), 44.dp.roundToPx()) }
    Popup(
        alignment = Alignment.TopEnd,
        offset = offset,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true),
    ) {
        GlassSurface(Modifier.width(236.dp), shape = RoundedCornerShape(20.dp), shadowRadius = 14.dp, shadowOffset = 5.dp, shadowAlpha = 0.28f) {
            Column(Modifier.padding(vertical = 8.dp)) {
                if (heading != null) {
                    Text(
                        heading,
                        style = SolarisType.CardLine,
                        color = SolarisColors.InkMuted,
                        modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 4.dp),
                    )
                }
                choices.forEach { choice ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .semantics { selected = choice.selected }
                            .clickable(role = Role.Button) {
                                onDismiss()
                                choice.onClick()
                            }
                            .padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            choice.label,
                            style = SolarisType.RowBodySmall,
                            color = SolarisColors.Ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (choice.selected) {
                            Spacer(Modifier.width(10.dp))
                            Icon(SolarisIcons.Check, contentDescription = null, tint = SolarisColors.Timer, modifier = Modifier.size(16.dp, 12.5.dp))
                        }
                    }
                }
            }
        }
    }
}
