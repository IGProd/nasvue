package com.igprod.solaris.core.designsystem.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

/** Material's colours from a Solaris palette, for the few Material parts the app draws. */
private fun colorSchemeOf(palette: SolarisPalette): ColorScheme {
    val scheme = if (palette.dark) darkColorScheme() else lightColorScheme()
    return scheme.copy(
        primary = palette.orange,
        onPrimary = SolarisColors.GlassRim,
        secondary = palette.fabTop,
        background = palette.pageBottom,
        onBackground = palette.ink,
        surface = palette.glassTopStart,
        onSurface = palette.ink,
        onSurfaceVariant = palette.inkSecondary,
        outline = palette.divider,
        error = palette.badgeRed,
    )
}

object SolarisShapes {
    val Card = RoundedCornerShape(21.dp)
    val Tile = RoundedCornerShape(18.dp)
}

private val MaterialShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = SolarisShapes.Tile,
    large = SolarisShapes.Card,
    extraLarge = RoundedCornerShape(28.dp),
)

/** The Solaris theme of [SolarisColors.palette]; the activity picks the palette before it composes. */
@Composable
fun SolarisTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = colorSchemeOf(SolarisColors.palette),
        typography = SolarisTypography,
        shapes = MaterialShapes,
        content = content,
    )
}
