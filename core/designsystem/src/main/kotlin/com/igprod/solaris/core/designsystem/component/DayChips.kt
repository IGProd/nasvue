package com.igprod.solaris.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.igprod.solaris.core.designsystem.theme.SolarisType
import java.time.DayOfWeek
import java.util.Locale
import java.time.format.TextStyle as DayNameStyle

/** The seven days, Sunday first as DSM counts them (0 to 6); a tap adds or removes one. */
@Composable
fun DayChips(chosen: Set<Int>, onToggle: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        (0..6).forEach { day ->
            val label = dayName(day, DayNameStyle.NARROW)
            val chip = Modifier.weight(1f)
            if (day in chosen) {
                GradientButton(label, { onToggle(day) }, chip, textStyle = SolarisType.ChipSmall)
            } else {
                GlassButton(label, { onToggle(day) }, chip, textStyle = SolarisType.ChipSmall)
            }
        }
    }
}

/** The name of a day as DSM counts them, 0 being Sunday, in the phone's language. */
fun dayName(day: Int, style: DayNameStyle = DayNameStyle.SHORT): String =
    DayOfWeek.of(if (day == 0) 7 else day).getDisplayName(style, Locale.getDefault())
