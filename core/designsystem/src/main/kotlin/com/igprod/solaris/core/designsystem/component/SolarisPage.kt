package com.igprod.solaris.core.designsystem.component

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.igprod.solaris.core.designsystem.R
import com.igprod.solaris.core.designsystem.icon.SolarisIcons
import com.igprod.solaris.core.designsystem.layout.placeBaseline
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType

/*
 * Top bar of the inner screens, averaged over the fourteen reference screens (they differ by a few
 * dp from one mock-up to the next): it starts 15.5 dp under the status bar like the Home header, the
 * arrow is centred 29.5 dp from the start, the title starts at 63 dp on a baseline 31 dp down, the
 * magnifier and the dots are centred 77 dp and 29.5 dp from the end.
 */
private val TopBarTop = 15.5.dp
private val TopBarHeight = 48.dp
private val GlyphCentreY = 23.dp
private val TouchTarget = 48.dp

/** Side margin of the cards and lists of the inner screens. */
val ScreenMargin = 12.dp

@Composable
fun SolarisTopBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onSearch: (() -> Unit)? = null,
    onMenu: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Box(modifier.fillMaxWidth().height(TopBarHeight)) {
        TapTarget(onBack, stringResource(R.string.action_back), Modifier.offset(x = 29.5.dp - TouchTarget / 2, y = GlyphCentreY - TouchTarget / 2)) {
            Icon(SolarisIcons.ArrowBack, contentDescription = null, tint = SolarisColors.Ink, modifier = Modifier.size(24.dp, 20.5.dp))
        }
        val endRoom = if (onSearch != null || trailing != null) 104.dp else 56.dp
        Text(
            title,
            style = SolarisType.ScreenTitle,
            color = SolarisColors.Ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .padding(start = 63.dp, end = endRoom)
                .placeBaseline(baseline = 31.dp),
        )
        if (onSearch != null) {
            TapTarget(
                onSearch,
                stringResource(R.string.action_search),
                Modifier.align(Alignment.TopEnd).offset(x = -(77.dp - TouchTarget / 2), y = GlyphCentreY - TouchTarget / 2),
            ) {
                Icon(SolarisIcons.Search, contentDescription = null, tint = SolarisColors.Ink, modifier = Modifier.size(25.dp))
            }
        }
        if (onMenu != null) {
            TapTarget(
                onMenu,
                stringResource(R.string.action_more),
                Modifier.align(Alignment.TopEnd).offset(x = -(29.5.dp - TouchTarget / 2), y = GlyphCentreY - TouchTarget / 2),
            ) {
                Icon(SolarisIcons.MoreVert, contentDescription = null, tint = SolarisColors.Ink, modifier = Modifier.size(6.4.dp, 23.4.dp))
            }
        }
        if (trailing != null) {
            Box(
                Modifier.align(Alignment.TopEnd).offset(y = GlyphCentreY - TouchTarget / 2).height(TouchTarget).padding(end = 16.dp),
                contentAlignment = Alignment.CenterEnd,
            ) { trailing() }
        }
    }
}

/**
 * Frame of an inner screen: top bar under the status bar, then [content] in one scrolling column that
 * leaves [contentPadding] free at the bottom for the navigation bar. [backdrop] scrolls with the page
 * behind it (hero art); [floating] stays put above it (floating action button). The ⋮ button shows
 * only when the page has [menu] choices (under [menuHeading]) or its own [onMenu]. [trailing] (a live
 * badge, say) sits at the end of the top bar, on pages without the magnifier and the ⋮ button.
 */
@Composable
fun SolarisPage(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
    onSearch: (() -> Unit)? = null,
    onMenu: (() -> Unit)? = null,
    menu: List<MenuChoice> = emptyList(),
    menuHeading: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    scrollState: ScrollState = rememberScrollState(),
    backdrop: @Composable BoxScope.() -> Unit = {},
    floating: @Composable BoxScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Box(modifier.fillMaxSize().innerPage()) {
        Box(Modifier.fillMaxSize().verticalScroll(scrollState)) {
            backdrop()
            Column(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(bottom = contentPadding.calculateBottomPadding()),
            ) {
                Spacer(Modifier.height(TopBarTop))
                Box {
                    SolarisTopBar(
                        title,
                        onBack,
                        onSearch = onSearch,
                        onMenu = onMenu ?: if (menu.isNotEmpty()) ({ menuOpen = true }) else null,
                        trailing = trailing,
                    )
                    if (menuOpen) PageMenu(menu, menuHeading, onDismiss = { menuOpen = false })
                }
                content()
            }
        }
        Box(Modifier.fillMaxSize().padding(bottom = contentPadding.calculateBottomPadding()), content = floating)
    }
}

/** The inner screens' page ground ([InnerPageBrush]), with the night's ember glow at the top. */
fun Modifier.innerPage(): Modifier =
    background(InnerPageBrush).then(if (SolarisColors.Dark) Modifier.drawBehind { drawEmber() } else Modifier)

/** Page ground of the inner screens: lighter and creamier than the Home page. */
val InnerPageBrush: Brush get() = Brush.verticalGradient(
    0f to SolarisColors.InnerTop,
    0.45f to SolarisColors.InnerMiddle,
    1f to SolarisColors.InnerBottom,
)

/** Distance from the top of the screen content (under the status bar) to the bottom of the top bar. */
val PageHeaderHeight = TopBarTop + TopBarHeight
