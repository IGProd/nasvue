package com.igprod.solaris.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/**
 * The colours of one theme, named by role. [LightPalette] is the day look of the Home screen; [DarkPalette] is its night twin: graphite
 * grounds, solid cards lit from above, the same orange.
 */
@Immutable
data class SolarisPalette(
    val dark: Boolean,
    val pageTop: Color,
    val pageMiddle: Color,
    val pageBottom: Color,
    val ink: Color,
    val inkSecondary: Color,
    val inkNav: Color,
    val inkMuted: Color,
    /** Notes, hints and placeholders: quieter than [inkMuted], yet 4.5:1 or more on the page and cards. */
    val inkFaint: Color,
    val orange: Color,
    val orangeGlow: Color,
    val fabTop: Color,
    val fabMiddle: Color,
    val fabBottom: Color,
    val layersTop: Color,
    val iconMaroon: Color,
    val iconBurnt: Color,
    val healthy: Color,
    val healthyDotLight: Color,
    val healthyDotDark: Color,
    val badgeRed: Color,
    val thermometer: Color,
    val timer: Color,
    val glassTopStart: Color,
    val glassBottomEnd: Color,
    val tileTopStart: Color,
    val tileBottomEnd: Color,
    val paleStart: Color,
    val paleEnd: Color,
    val innerFillStart: Color,
    val innerFillEnd: Color,
    val barFill: Color,
    val rimTop: Color,
    val rimBottom: Color,
    val glassShadow: Color,
    val divider: Color,
    val innerTop: Color,
    val innerMiddle: Color,
    val innerBottom: Color,
    val chipFill: Color,
    val positive: Color,
    val positiveFill: Color,
    val neutralFill: Color,
    val download: Color,
    val upload: Color,
)

val LightPalette = SolarisPalette(
    dark = false,
    // Page ground: blush pink-cream at the top, warm peach lower down.
    pageTop = Color(0xFFFAE7EE),
    pageMiddle = Color(0xFFFCE6E2),
    pageBottom = Color(0xFFFDE7DA),
    ink = Color(0xFF0E0C0C),
    inkSecondary = Color(0xFF1A1630),
    inkNav = Color(0xFF16100F),
    inkMuted = Color(0xFF2B2532),
    inkFaint = Color(0xB32B2532),
    // Brand orange (selected navigation, centre button, accents).
    orange = Color(0xFFFF5F0A),
    orangeGlow = Color(0xFFFF7A1A),
    fabTop = Color(0xFFFDBE33),
    fabMiddle = Color(0xFFFF8A1E),
    fabBottom = Color(0xFFE9470B),
    layersTop = Color(0xFFFFE3A0),
    // Line icons.
    iconMaroon = Color(0xFF5E1A0B),
    iconBurnt = Color(0xFFD35E25),
    // Status.
    healthy = Color(0xFF0E8F1E),
    healthyDotLight = Color(0xFF6ADB3C),
    healthyDotDark = Color(0xFF239E1A),
    badgeRed = Color(0xFFF5221C),
    thermometer = Color(0xFFF2241C),
    timer = Color(0xFFFF900D),
    // Frosted glass surfaces (cards, tiles, bottom bar). Pale and inner fills: sheet 2's whiter glass.
    glassTopStart = Color(0xFFFDF3E8),
    glassBottomEnd = Color(0xFFFCE2D9),
    tileTopStart = Color(0xFFFDF4E9),
    tileBottomEnd = Color(0xFFFBE6D9),
    paleStart = Color(0xFFFDF4EC),
    paleEnd = Color(0xFFFCECE6),
    innerFillStart = Color(0xFFFEFCF9),
    innerFillEnd = Color(0xFFFCF0EB),
    barFill = Color(0xFFFDF0E4),
    rimTop = Color(0xF2FFFFFF),
    rimBottom = Color(0x99FFFFFF),
    glassShadow = Color(0xFFE29A80),
    divider = Color(0xFFF3D6C8),
    // Inner screens: lighter cream-peach page (sheets 1 to 4), tab chips, pills.
    innerTop = Color(0xFFFDF5EF),
    innerMiddle = Color(0xFFFDEFE6),
    innerBottom = Color(0xFFFCEBE0),
    chipFill = Color(0xFFF8E3DE),
    positive = Color(0xFF1E9E2A),
    positiveFill = Color(0xFFDDF2D2),
    neutralFill = Color(0xFFEDE3E1),
    download = Color(0xFF21AF26),
    upload = Color(0xFFFE343B),
)

val DarkPalette = SolarisPalette(
    dark = true,
    // Graphite ground, a breath of blue so the orange glows (the plum-brown night was dull).
    pageTop = Color(0xFF131418),
    pageMiddle = Color(0xFF101114),
    pageBottom = Color(0xFF0D0E11),
    ink = Color(0xFFF5F5F7),
    inkSecondary = Color(0xFFD5D7DE),
    inkNav = Color(0xFFECEDF1),
    // Grey text stays readable at night: muted 7:1 or more, faint 4.5:1 or more on the page and cards.
    inkMuted = Color(0xFFAEB1BB),
    inkFaint = Color(0xFF8E919C),
    orange = Color(0xFFFF6B1A),
    orangeGlow = Color(0xFFFF8A33),
    fabTop = Color(0xFFFDBE33),
    fabMiddle = Color(0xFFFF8A1E),
    fabBottom = Color(0xFFE9470B),
    layersTop = Color(0xFFFFD27A),
    iconMaroon = Color(0xFFF2B59A),
    iconBurnt = Color(0xFFFF8A4C),
    healthy = Color(0xFF3CCB52),
    healthyDotLight = Color(0xFF7BE64C),
    healthyDotDark = Color(0xFF34C02A),
    badgeRed = Color(0xFFFF5147),
    thermometer = Color(0xFFFF4A3D),
    timer = Color(0xFFFFA42E),
    // Solid lifted cards, not glass: a step lighter than the page, lit from above (GlassSurface).
    glassTopStart = Color(0xFF1D1F24),
    glassBottomEnd = Color(0xFF16171B),
    tileTopStart = Color(0xFF1F2126),
    tileBottomEnd = Color(0xFF17181C),
    paleStart = Color(0xFF1C1E23),
    paleEnd = Color(0xFF16171B),
    innerFillStart = Color(0xFF25272D),
    innerFillEnd = Color(0xFF1E2025),
    barFill = Color(0xFF18191D),
    rimTop = Color(0x24FFFFFF),
    rimBottom = Color(0x0AFFFFFF),
    glassShadow = Color(0xFF000000),
    divider = Color(0xFF2A2C32),
    innerTop = Color(0xFF131418),
    innerMiddle = Color(0xFF0F1013),
    innerBottom = Color(0xFF0D0E11),
    chipFill = Color(0xFF23252B),
    positive = Color(0xFF45C553),
    positiveFill = Color(0xFF15301D),
    neutralFill = Color(0xFF272930),
    download = Color(0xFF3FD14A),
    upload = Color(0xFFFF5A60),
)

/**
 * Solaris colours by role, from the palette in use. [palette] is snapshot state: composition and
 * drawing that read a colour follow a theme change. Set it with [SolarisTheme]'s caller, never
 * while composing.
 */
object SolarisColors {
    var palette: SolarisPalette by mutableStateOf(LightPalette)

    val PageTop get() = palette.pageTop
    val PageMiddle get() = palette.pageMiddle
    val PageBottom get() = palette.pageBottom

    // Text.
    val Ink get() = palette.ink
    val InkSecondary get() = palette.inkSecondary
    val InkNav get() = palette.inkNav
    val InkMuted get() = palette.inkMuted
    val InkFaint get() = palette.inkFaint

    // Brand orange.
    val Orange get() = palette.orange
    val OrangeGlow get() = palette.orangeGlow
    val FabTop get() = palette.fabTop
    val FabMiddle get() = palette.fabMiddle
    val FabBottom get() = palette.fabBottom
    val LayersTop get() = palette.layersTop

    // Line icons.
    val IconMaroon get() = palette.iconMaroon
    val IconBurnt get() = palette.iconBurnt

    // Status.
    val Healthy get() = palette.healthy
    val HealthyDotLight get() = palette.healthyDotLight
    val HealthyDotDark get() = palette.healthyDotDark
    val BadgeRed get() = palette.badgeRed
    val Thermometer get() = palette.thermometer
    val Timer get() = palette.timer

    // Glass surfaces.
    val GlassTopStart get() = palette.glassTopStart
    val GlassBottomEnd get() = palette.glassBottomEnd
    val TileTopStart get() = palette.tileTopStart
    val TileBottomEnd get() = palette.tileBottomEnd
    val PaleStart get() = palette.paleStart
    val PaleEnd get() = palette.paleEnd
    val InnerFillStart get() = palette.innerFillStart
    val InnerFillEnd get() = palette.innerFillEnd
    val BarFill get() = palette.barFill

    /** Pure white in both themes: text on orange, highlights. Glass rims use [RimTop] and [RimBottom]. */
    val GlassRim = Color(0xFFFFFFFF)
    val RimTop get() = palette.rimTop
    val RimBottom get() = palette.rimBottom
    val GlassShadow get() = palette.glassShadow
    val Divider get() = palette.divider

    // Inner screens.
    val InnerTop get() = palette.innerTop
    val InnerMiddle get() = palette.innerMiddle
    val InnerBottom get() = palette.innerBottom
    val ChipFill get() = palette.chipFill
    val ChipOrangeStart = Color(0xFFFD9E2A)
    val ChipOrangeEnd = Color(0xFFF15A02)
    val Positive get() = palette.positive
    val PositiveFill get() = palette.positiveFill
    val NeutralFill get() = palette.neutralFill
    val Download get() = palette.download
    val Upload get() = palette.upload

    val Dark: Boolean get() = palette.dark
}

/** [light] in the light theme, [dark] in the dark one: for a colour a screen keeps of its own. */
fun themed(light: Color, dark: Color): Color = if (SolarisColors.Dark) dark else light

/**
 * White frost of glass surfaces (rims, sheens, frosted fills): [alpha] of white in the light theme;
 * in the dark one a sixth of it, so it stays faint on smoked glass.
 */
fun frost(alpha: Float = 1f): Color = Color.White.copy(alpha = if (SolarisColors.Dark) alpha / 6f else alpha)
