package com.igprod.solaris.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.igprod.solaris.core.designsystem.R

/** Inter (SIL OFL 1.1, docs/licenses/Inter-OFL.txt): text cut for small sizes, Display cut for titles and numbers. */
val InterFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

val InterDisplayFamily = FontFamily(
    Font(R.font.inter_display_semibold, FontWeight.SemiBold),
    Font(R.font.inter_display_bold, FontWeight.Bold),
    Font(R.font.inter_display_extrabold, FontWeight.ExtraBold),
)

private val Trim = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.None,
)

/**
 * Text is drawn at this share of the reference sizes: the owner found them a little big on the phone
 * (3 Dec 2026). The phone's own text size setting still applies on top.
 */
private const val TextScale = 0.92f

/**
 * [narrow] squeezes the glyphs horizontally: the reference lettering is heavier and narrower than
 * Inter at the same height (an SF Pro look), so sizes follow the reference heights and [narrow]
 * brings the widths back to the reference.
 */
private fun style(family: FontFamily, weight: FontWeight, size: Float, narrow: Float = 1f, lineHeight: Float = 0f) = TextStyle(
    fontFamily = family,
    fontWeight = weight,
    fontSize = (size * TextScale).sp,
    lineHeight = if (lineHeight > 0f) (lineHeight * TextScale).sp else 1.2.em,
    lineHeightStyle = Trim,
    textGeometricTransform = if (narrow != 1f) TextGeometricTransform(scaleX = narrow) else null,
)

/** Solaris text styles, fitted to the lettering of the reference sheets (360 dp wide screen). */
object SolarisType {
    val Brand = style(InterDisplayFamily, FontWeight.ExtraBold, 26.5f, 0.95f)
    val HeroTitle = style(InterDisplayFamily, FontWeight.ExtraBold, 24.8f, 0.995f)
    val HeroStatus = style(InterFamily, FontWeight.Bold, 19f, 0.92f)
    val HeroMeta = style(InterFamily, FontWeight.SemiBold, 14.5f, 0.96f)
    val SectionTitle = style(InterDisplayFamily, FontWeight.ExtraBold, 20f, 0.97f)
    val RingValue = style(InterDisplayFamily, FontWeight.ExtraBold, 26.35f)
    val RingUnit = style(InterDisplayFamily, FontWeight.ExtraBold, 20f)
    val RingLabel = style(InterFamily, FontWeight.Bold, 14.6f, 0.98f)
    val StatValue = style(InterDisplayFamily, FontWeight.ExtraBold, 20.3f, 0.975f)
    val StatLabel = style(InterFamily, FontWeight.Medium, 13.75f, 0.99f)
    val TileLabel = style(InterFamily, FontWeight.Bold, 14.4f, 0.98f)
    val TileLabelQuiet = style(InterFamily, FontWeight.Medium, 13.5f)
    val NavLabel = style(InterFamily, FontWeight.SemiBold, 13.25f, 0.98f)
    val Badge = style(InterFamily, FontWeight.Bold, 10.5f)

    // Inner screens (sheets 1 to 4): the lettering there is larger and narrower than on Home.
    val ScreenTitle = style(InterDisplayFamily, FontWeight.Bold, 25.5f, 0.9f)
    val PageTitle = style(InterDisplayFamily, FontWeight.ExtraBold, 29.9f, 0.912f)
    val PageSubtitle = style(InterFamily, FontWeight.Medium, 17.6f, 0.965f)
    val StatusTitle = style(InterDisplayFamily, FontWeight.ExtraBold, 29.4f, 0.89f)
    val StatusBody = style(InterFamily, FontWeight.Medium, 17.5f, 0.84f, lineHeight = 19.5f)
    val CardTitle = style(InterFamily, FontWeight.Bold, 21f, 0.9f)
    val RowTitle = style(InterFamily, FontWeight.Bold, 21f, 0.86f)
    val RowBody = style(InterFamily, FontWeight.Medium, 17.4f, 0.87f, lineHeight = 18.5f)
    val RowMeta = style(InterFamily, FontWeight.Medium, 16.4f, 0.86f)
    val Chip = style(InterFamily, FontWeight.Medium, 17f, 0.84f)
    val Section = style(InterFamily, FontWeight.Bold, 18.5f, 0.88f)
    val BigValue = style(InterDisplayFamily, FontWeight.ExtraBold, 31.5f, 0.92f)
    val Value = style(InterDisplayFamily, FontWeight.Bold, 22f, 0.9f)
    val Button = style(InterDisplayFamily, FontWeight.Bold, 23f, 0.9f)
    val Pill = style(InterFamily, FontWeight.Medium, 16.5f, 0.86f)
    val ModuleLabel = style(InterFamily, FontWeight.Bold, 16.2f, 0.9f)
    val BannerTitle = style(InterDisplayFamily, FontWeight.Bold, 20.4f, 0.85f)
    val BannerBody = style(InterFamily, FontWeight.Medium, 13.8f, 0.88f)

    // System Monitor (sheet 2): smaller chip labels, chart cards, stat tiles and transfer rates.
    val ChipSmall = style(InterFamily, FontWeight.Medium, 15f, 0.89f)
    val MetricTitle = style(InterFamily, FontWeight.Bold, 16.8f, 0.95f)
    val MetricValue = style(InterDisplayFamily, FontWeight.ExtraBold, 32.5f, 0.9f)
    val ReadingValue = style(InterFamily, FontWeight.Bold, 19.8f, 0.93f)
    val ReadingLabel = style(InterFamily, FontWeight.Medium, 14.7f, 0.95f)
    val RateLabel = style(InterFamily, FontWeight.Medium, 17.1f, 0.88f)

    // Network (sheet 2): compact hero status, the two link tiles and the one-card-per-row list.
    val StatusTitleCompact = style(InterDisplayFamily, FontWeight.ExtraBold, 26.5f, 0.87f)
    val StatusBodyCompact = style(InterFamily, FontWeight.Medium, 13.4f, 0.99f, lineHeight = 17f)
    val TileTitle = style(InterFamily, FontWeight.Bold, 17.3f, 0.88f)
    val TileValue = style(InterFamily, FontWeight.Medium, 15.5f, 0.92f)
    val TileMeta = style(InterFamily, FontWeight.Medium, 13.8f, 0.92f)
    val RowTitleSmall = style(InterFamily, FontWeight.Bold, 17.6f, 0.9f)
    val RowBodySmall = style(InterFamily, FontWeight.Medium, 14.1f, 0.95f)

    // Notifications (sheet 2): day headers and notification cards.
    val SectionLabel = style(InterFamily, FontWeight.Bold, 16.8f, 0.84f)
    val NoticeTitle = style(InterFamily, FontWeight.Bold, 17.5f, 0.85f)
    // Tabular figures: the reference digits are wider than Inter's own, so addresses and sizes keep
    // the reference line breaks.
    val NoticeBody = style(InterFamily, FontWeight.Medium, 13.4f, 0.9f, lineHeight = 18.3f).copy(fontFeatureSettings = "tnum")
    val NoticeTime = style(InterFamily, FontWeight.Medium, 12.8f)

    // Activity (sheet 2): card headings, small gauge rings and the recent activity rows.
    val CardHeading = style(InterFamily, FontWeight.Bold, 19.5f, 0.917f)
    val CardLine = style(InterFamily, FontWeight.Medium, 13.4f, 0.93f)
    val GaugeLabel = style(InterFamily, FontWeight.Bold, 14.5f, 0.92f)
    val GaugeValue = style(InterDisplayFamily, FontWeight.ExtraBold, 21.3f, 0.931f)
    val EventTitle = style(InterFamily, FontWeight.Bold, 14.4f, 0.93f)
}

internal val SolarisTypography = Typography(
    headlineSmall = SolarisType.HeroTitle,
    titleLarge = SolarisType.SectionTitle,
    titleMedium = SolarisType.HeroStatus,
    bodyLarge = style(InterFamily, FontWeight.Normal, 16f),
    bodyMedium = SolarisType.StatLabel,
    labelLarge = SolarisType.TileLabel,
    labelMedium = SolarisType.NavLabel,
)
