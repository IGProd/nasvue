package com.igprod.solaris.feature.protection

import androidx.activity.compose.LocalActivity
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.igprod.solaris.core.designsystem.component.ActionPill
import com.igprod.solaris.core.designsystem.component.ArtIcon
import com.igprod.solaris.core.designsystem.component.GlassCard
import com.igprod.solaris.core.designsystem.component.GlassSurface
import com.igprod.solaris.core.designsystem.component.LiquidButton
import com.igprod.solaris.core.designsystem.component.NoticeBar
import com.igprod.solaris.core.designsystem.component.ScreenMargin
import com.igprod.solaris.core.designsystem.component.SectionLabel
import com.igprod.solaris.core.designsystem.component.SolarisPage
import com.igprod.solaris.core.designsystem.icon.SolarisIcons
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisShapes
import com.igprod.solaris.core.designsystem.theme.SolarisType
import com.igprod.solaris.core.designsystem.theme.themed
import com.igprod.solaris.core.pro.Plan
import com.igprod.solaris.core.pro.ProNote
import com.igprod.solaris.core.pro.ProState
import com.igprod.solaris.core.pro.ProStore
import com.igprod.solaris.core.designsystem.R as DesignR

/** One tile of the page: its art, a short title and one short line. */
private data class ProFeature(@DrawableRes val art: Int, @StringRes val title: Int, @StringRes val body: Int)

/** What Pro adds, in the order the page lists it (docs/PRO.md). Since 0.4.1 no plan shows ads. */
private val ProFeatures = listOf(
    ProFeature(DesignR.drawable.sol_ic_layers_violet, R.string.pro_feature_nas, R.string.pro_feature_nas_body),
    ProFeature(DesignR.drawable.sol_ic_docker, R.string.pro_feature_docker, R.string.pro_feature_docker_body),
    ProFeature(DesignR.drawable.sol_ic_firewall, R.string.pro_feature_editors, R.string.pro_feature_editors_body),
    ProFeature(DesignR.drawable.sol_ic_tasks, R.string.pro_feature_tasks, R.string.pro_feature_tasks_body),
    ProFeature(DesignR.drawable.sol_ic_logs, R.string.pro_feature_logs, R.string.pro_feature_logs_body),
    ProFeature(DesignR.drawable.sol_ic_users, R.string.pro_feature_permissions, R.string.pro_feature_permissions_body),
    ProFeature(DesignR.drawable.sol_ic_bell, R.string.pro_feature_alerts, R.string.pro_feature_alerts_body),
    ProFeature(DesignR.drawable.sol_ic_power, R.string.pro_feature_power, R.string.pro_feature_power_body),
    ProFeature(DesignR.drawable.sol_ic_terminal, R.string.pro_feature_terminal, R.string.pro_feature_terminal_body),
    ProFeature(DesignR.drawable.sol_ic_chart, R.string.pro_feature_history, R.string.pro_feature_history_body),
    ProFeature(DesignR.drawable.sol_ic_photos, R.string.pro_feature_backup, R.string.pro_feature_backup_body),
    ProFeature(DesignR.drawable.sol_ic_packages, R.string.pro_feature_next, R.string.pro_feature_next_body),
)

private val Promises = listOf(R.string.pro_promise_lifetime, R.string.pro_promise_no_subscription)

/** Nasvue Pro: what it adds, Google Play's price, buy once, restore on another phone of the same Play account. */
@Composable
fun ProRoute(contentPadding: PaddingValues, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val store = remember(context) { ProStore.get(context) }
    val state by store.state.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    LaunchedEffect(store) { store.refresh() }
    ProScreen(
        state,
        contentPadding,
        onBack,
        onBuy = { activity?.let(store::buy) },
        onRestore = store::refresh,
        onNoteShown = store::noteShown,
        modifier = modifier,
    )
}

@Composable
internal fun ProScreen(
    state: ProState,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onBuy: () -> Unit,
    onRestore: () -> Unit,
    onNoteShown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pro = state.plan == Plan.Pro
    Box(modifier.fillMaxSize()) {
        SolarisPage(
            stringResource(R.string.pro_title),
            onBack,
            contentPadding = contentPadding,
            // The purchase stays in reach above the bar while the features scroll.
            floating = {
                if (!pro) {
                    val label = state.price?.let { stringResource(R.string.pro_buy_price, it) } ?: stringResource(R.string.pro_buy)
                    LiquidButton(
                        label,
                        onClick = onBuy,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(start = ScreenMargin, end = ScreenMargin, bottom = 8.dp),
                    )
                }
            },
        ) {
            Spacer(Modifier.height(6.dp))
            Hero(pro, trialDays = if (state.plan == Plan.Trial) state.trialDays else 0)
            SectionLabel(stringResource(R.string.pro_section_features))
            FeatureGrid()
            if (!pro) {
                Spacer(Modifier.height(20.dp))
                ActionPill(stringResource(R.string.pro_restore), onRestore, Modifier.align(Alignment.CenterHorizontally))
                if (state.plan == Plan.Checking) {
                    Text(
                        stringResource(R.string.pro_checking),
                        style = SolarisType.TileMeta,
                        color = SolarisColors.InkSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    )
                }
            }
            Text(
                stringResource(R.string.pro_terms),
                style = SolarisType.NoticeTime,
                color = SolarisColors.InkMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = ScreenMargin + 18.dp, vertical = 16.dp),
            )
            // The end of the page scrolls clear of the buy button.
            if (!pro) Spacer(Modifier.height(BuyLift))
        }
        NoticeBar(
            state.note?.let { stringResource(it.text) },
            onNoteShown,
            Modifier.align(Alignment.BottomCenter).padding(bottom = contentPadding.calculateBottomPadding() + 12.dp + if (pro) 0.dp else BuyLift),
            millis = 6_000,
        )
    }
}

/** The room the floating buy button takes: its height and the gaps round it. */
private val BuyLift = 76.dp

/**
 * The crown in a warm glow, the headline, one line, and the three promises of the purchase. During the free trial
 * ([trialDays] left) the headline counts the days.
 */
@Composable
private fun Hero(pro: Boolean, trialDays: Int) {
    GlassCard {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val glow = SolarisColors.OrangeGlow
            ArtIcon(
                DesignR.drawable.sol_ic_crown,
                64.dp,
                Modifier.drawBehind {
                    drawCircle(Brush.radialGradient(listOf(glow.copy(alpha = 0.42f), Color.Transparent), radius = size.minDimension), radius = size.minDimension)
                },
            )
            Spacer(Modifier.height(12.dp))
            val trial = !pro && trialDays > 0
            Text(
                when {
                    pro -> stringResource(R.string.pro_owned_title)
                    trial -> pluralStringResource(R.plurals.pro_trial_title, trialDays, trialDays)
                    else -> stringResource(R.string.pro_headline)
                },
                style = SolarisType.SectionTitle,
                color = SolarisColors.Ink,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(
                    when {
                        pro -> R.string.pro_owned_body
                        trial -> R.string.pro_trial_body
                        else -> R.string.pro_subtitle
                    },
                ),
                style = SolarisType.TileValue,
                color = SolarisColors.InkSecondary,
                textAlign = TextAlign.Center,
            )
            if (!pro) {
                Spacer(Modifier.height(14.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Promises.forEach { Promise(stringResource(it)) }
                }
            }
        }
    }
}

/** A small pill with a tick: "Lifetime", "No subscription". */
@Composable
private fun Promise(text: String) {
    Row(
        Modifier
            .height(26.dp)
            .clip(CircleShape)
            .background(themed(Color(0x1FFF7A1A), Color(0x29FF8A3A)))
            .padding(start = 6.dp, end = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(14.dp).clip(CircleShape).background(Brush.verticalGradient(listOf(SolarisColors.FabTop, SolarisColors.FabBottom))),
            contentAlignment = Alignment.Center,
        ) {
            Icon(SolarisIcons.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(7.dp))
        }
        Spacer(Modifier.width(5.dp))
        Text(text, style = SolarisType.TileMeta, color = SolarisColors.Ink, maxLines = 1)
    }
}

/** The features two by two; the tiles of a row share its height. */
@Composable
private fun FeatureGrid() {
    Column(Modifier.padding(horizontal = ScreenMargin), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ProFeatures.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { FeatureTile(it, Modifier.weight(1f).fillMaxHeight()) }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun FeatureTile(feature: ProFeature, modifier: Modifier = Modifier) {
    GlassSurface(modifier, shape = SolarisShapes.Tile, shadowRadius = 10.dp, shadowOffset = 4.dp, shadowAlpha = 0.18f) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 12.dp)) {
            ArtIcon(feature.art, 34.dp)
            Spacer(Modifier.height(9.dp))
            Text(
                stringResource(feature.title),
                style = SolarisType.TileTitle,
                color = SolarisColors.Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                stringResource(feature.body),
                style = SolarisType.CardLine,
                color = SolarisColors.InkSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private val ProNote.text: Int
    get() = when (this) {
        ProNote.Pending -> R.string.pro_note_pending
        ProNote.Unavailable -> R.string.pro_note_unavailable
        ProNote.Failed -> R.string.pro_note_failed
        ProNote.Thanks -> R.string.pro_note_thanks
    }
