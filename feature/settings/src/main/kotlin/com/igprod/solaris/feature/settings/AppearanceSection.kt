package com.igprod.solaris.feature.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.igprod.solaris.core.designsystem.component.SectionLabel
import com.igprod.solaris.core.designsystem.component.SolarisChipTabs
import com.igprod.solaris.core.designsystem.component.SolarisStepper
import com.igprod.solaris.core.designsystem.theme.AppearanceStore
import com.igprod.solaris.core.designsystem.theme.LocalLargestSize
import com.igprod.solaris.core.designsystem.theme.SIZE_MIN
import com.igprod.solaris.core.designsystem.theme.SIZE_STEP
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType
import com.igprod.solaris.core.designsystem.theme.ThemeChoice

/** Settings > Appearance: light, dark or as the phone is set, and the size of text, icons and spacing. */
@Composable
internal fun AppearanceSection() {
    val context = LocalContext.current
    val appearance by AppearanceStore.appearance(context).collectAsStateWithLifecycle()
    val chips = Modifier.padding(horizontal = 10.5.dp)

    SectionLabel(stringResource(R.string.settings_section_appearance))
    Label(stringResource(R.string.settings_theme))
    SolarisChipTabs(
        tabs = listOf(
            stringResource(R.string.settings_theme_system),
            stringResource(R.string.settings_theme_light),
            stringResource(R.string.settings_theme_dark),
        ),
        selected = appearance.theme.ordinal,
        onSelect = { AppearanceStore.save(context, appearance.copy(theme = ThemeChoice.entries[it])) },
        modifier = chips,
        equalWidths = true,
        textStyle = SolarisType.ChipSmall,
    )
    Spacer(Modifier.height(14.dp))
    Label(stringResource(R.string.settings_size))
    // − and + stop at what this screen keeps inside the cards (LocalLargestSize).
    val largest = LocalLargestSize.current
    val size = appearance.size.coerceIn(SIZE_MIN, largest)
    val resize: (Int) -> Unit = { AppearanceStore.save(context, appearance.copy(size = it)) }
    SolarisStepper(
        value = "$size%",
        onLess = if (size > SIZE_MIN) ({ resize(size - SIZE_STEP) }) else null,
        onMore = if (size < largest) ({ resize(size + SIZE_STEP) }) else null,
        lessLabel = stringResource(R.string.settings_size_smaller),
        moreLabel = stringResource(R.string.settings_size_bigger),
        modifier = chips,
    )
    Spacer(Modifier.height(8.dp))
    Text(
        stringResource(R.string.settings_size_hint, largest),
        style = SolarisType.ReadingLabel,
        color = SolarisColors.InkSecondary,
        modifier = Modifier.padding(horizontal = 14.dp),
    )
}

@Composable
private fun Label(text: String) {
    Text(text, style = SolarisType.ReadingLabel, color = SolarisColors.InkMuted, modifier = Modifier.padding(start = 26.dp, bottom = 8.dp))
}
