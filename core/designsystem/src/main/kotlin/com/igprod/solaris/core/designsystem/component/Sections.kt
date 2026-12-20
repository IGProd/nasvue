package com.igprod.solaris.core.designsystem.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType

/*
 * The rows of the settings-like pages (Settings, Users, Docker, Tasks…): a muted label over a glass
 * card of rows, each row an action, a switch or a value to choose. One look for every such page.
 */

private val RowTitleStyle = SolarisType.RowTitleSmall.copy(fontWeight = FontWeight.SemiBold)

/** The muted label over a card of rows. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = SolarisType.SectionLabel,
        color = SolarisColors.InkMuted,
        modifier = modifier.padding(start = 26.dp, end = 26.dp, top = 22.dp, bottom = 10.dp),
    )
}

/** A row that leads somewhere or does something; red when it removes or stops something. */
@Composable
fun LinkRow(title: String, danger: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .alpha(if (enabled) 1f else 0.45f)
            .padding(start = 18.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = RowTitleStyle, color = if (danger) DangerRed else SolarisColors.Ink, modifier = Modifier.weight(1f))
        RowChevron()
    }
}

/** A row with an on/off switch, dimmed while [busy] (DSM is saving it). */
@Composable
fun ToggleRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, body: String? = null, busy: Boolean = false) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .padding(start = 18.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowText(title, body, Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        SolarisSwitch(checked, onCheckedChange = { if (!busy) onCheckedChange(it) }, modifier = Modifier.alpha(if (busy) 0.5f else 1f))
    }
}

/** A row with its [value] at the end; a tap opens the choice. */
@Composable
fun ValueRow(title: String, value: String, onClick: () -> Unit, body: String? = null, busy: Boolean = false) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clickable(enabled = !busy, role = Role.Button, onClick = onClick)
            .padding(start = 18.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowText(title, body, Modifier.weight(1f))
        Spacer(Modifier.width(10.dp))
        Text(
            value,
            style = SolarisType.CardLine.copy(fontWeight = FontWeight.SemiBold),
            color = if (busy) SolarisColors.InkMuted else SolarisColors.Orange,
            maxLines = 1,
        )
        Spacer(Modifier.width(8.dp))
        RowChevron()
    }
}

/** A row with a small number field at its end; [onValueChange] gets digits only, at most [digits] of them. */
@Composable
fun NumberRow(title: String, value: String, onValueChange: (String) -> Unit, body: String? = null, digits: Int = 5) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .padding(start = 18.dp, end = 14.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowText(title, body, Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        NumberBox(value, onValueChange, title, digits)
    }
}

/** A row with a small − value + stepper at its end (an hour, a minute); a null [onLess] or [onMore] is a limit. */
@Composable
fun StepperRow(title: String, value: String, onLess: (() -> Unit)?, onMore: (() -> Unit)?, lessLabel: String, moreLabel: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .padding(start = 18.dp, end = 14.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowText(title, null, Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        SolarisStepper(value, onLess, onMore, lessLabel, moreLabel, Modifier.width(136.dp), compact = true)
    }
}

@Composable
private fun RowText(title: String, body: String?, modifier: Modifier) {
    Column(modifier) {
        Text(title, style = RowTitleStyle, color = SolarisColors.Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (body != null) {
            Spacer(Modifier.height(2.dp))
            Text(body, style = SolarisType.CardLine, color = SolarisColors.InkSecondary)
        }
    }
}
