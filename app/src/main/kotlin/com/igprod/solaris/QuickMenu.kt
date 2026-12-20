package com.igprod.solaris

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.igprod.solaris.core.designsystem.component.ArtIcon
import com.igprod.solaris.core.designsystem.component.CheckBadge
import com.igprod.solaris.core.designsystem.component.GlassDefaults
import com.igprod.solaris.core.designsystem.component.GlassSurface
import com.igprod.solaris.core.designsystem.component.QuickPanelShape
import com.igprod.solaris.core.designsystem.component.quickPanelBottom
import com.igprod.solaris.core.designsystem.icon.SolarisIcons
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisShapes
import com.igprod.solaris.core.designsystem.theme.SolarisType
import com.igprod.solaris.core.designsystem.theme.themed
import com.igprod.solaris.core.model.NasPackage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.igprod.solaris.core.designsystem.R as DesignR

/** How long the panel takes to slide down into the disc; the disc leaves the Quick place after it. */
internal const val QUICK_CLOSE_MS = 260

private class QuickItem(val screen: Screen, @DrawableRes val art: Int, @StringRes val label: Int)

/** Every place the owner can put in Quick access, in the order the panel and its editor show them. */
private val QuickItems = listOf(
    QuickItem(Screen.Files, DesignR.drawable.sol_ic_files, R.string.quick_files),
    QuickItem(Screen.Storage, DesignR.drawable.sol_ic_storage, R.string.quick_storage),
    QuickItem(Screen.Docker, DesignR.drawable.sol_ic_docker, R.string.quick_docker),
    QuickItem(Screen.Backup, DesignR.drawable.sol_ic_backup, R.string.quick_backup),
    QuickItem(Screen.Security, DesignR.drawable.sol_ic_security, R.string.quick_security),
    QuickItem(Screen.Network, DesignR.drawable.sol_ic_network, R.string.quick_network),
    QuickItem(Screen.Packages, DesignR.drawable.sol_ic_packages, R.string.menu_packages),
    QuickItem(Screen.Users, DesignR.drawable.sol_ic_users, R.string.menu_users),
    QuickItem(Screen.Tasks, DesignR.drawable.sol_ic_tasks, R.string.quick_tasks),
    QuickItem(Screen.Monitor, DesignR.drawable.sol_ic_chart, R.string.quick_monitor),
    QuickItem(Screen.Logs, DesignR.drawable.sol_ic_logs, R.string.menu_logs),
    QuickItem(Screen.Downloads, DesignR.drawable.sol_ic_download_station, R.string.menu_downloads),
    QuickItem(Screen.Photos, DesignR.drawable.sol_ic_photos, R.string.quick_photos),
    QuickItem(Screen.Terminal, DesignR.drawable.sol_ic_terminal, R.string.menu_terminal),
    QuickItem(Screen.Notifications, DesignR.drawable.sol_ic_bell, R.string.menu_notifications),
    QuickItem(Screen.QuickConnect, DesignR.drawable.sol_ic_quickconnect, R.string.quick_quickconnect),
    QuickItem(Screen.Vpn, DesignR.drawable.sol_ic_lan, R.string.quick_vpn),
)

/**
 * The centre place of the bar: a glass panel of the shortcuts the owner picked, over a light
 * veil; a tap outside, or on the Quick place again, slides it down into the disc. Its pencil switches it to the
 * editor, where a tap puts a place in or takes it out.
 */
@Composable
internal fun BoxScope.QuickMenu(visible: Boolean, packages: List<NasPackage>?, onOpen: (Screen) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val picked by QuickPicks.picked(context).collectAsState()
    val available = QuickItems.filter { it.screen.availableWith(packages) }
    var editing by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(visible) { if (!visible) editing = false }
    AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut(tween(QUICK_CLOSE_MS)), modifier = Modifier.matchParentSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(themed(Color(0x40613222), Color(0x80000000)))
                .clickable(interactionSource = null, indication = null, onClick = onDismiss),
        )
    }
    AnimatedVisibility(
        visible,
        enter = fadeIn() + slideInVertically { it / 3 },
        exit = fadeOut(tween(QUICK_CLOSE_MS)) + slideOutVertically(tween(QUICK_CLOSE_MS)) { it / 2 },
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(start = 12.dp, end = 12.dp, bottom = quickPanelBottom()),
    ) {
        GlassSurface(Modifier.fillMaxWidth(), shape = QuickPanelShape) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (editing) pluralStringResource(R.plurals.quick_edit_title, QuickPicks.MAX, QuickPicks.MAX) else stringResource(R.string.quick_title),
                        style = SolarisType.CardTitle,
                        color = SolarisColors.Ink,
                        modifier = Modifier.weight(1f),
                    )
                    HeaderButton(editing, onClick = { editing = !editing })
                }
                Spacer(Modifier.height(10.dp))
                if (editing) {
                    Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                        Tiles(available) { item ->
                            val on = item.screen in picked
                            QuickTile(item, picked = on, onClick = {
                                val next = when {
                                    on -> picked - item.screen
                                    picked.size < QuickPicks.MAX -> picked + item.screen
                                    else -> picked
                                }
                                // The catalog's order, whatever the order of the taps.
                                QuickPicks.save(context, QuickItems.map { it.screen }.filter { it in next })
                            })
                        }
                    }
                } else {
                    val shown = available.filter { it.screen in picked }
                    if (shown.isEmpty()) {
                        Text(stringResource(R.string.quick_none), style = SolarisType.RowBody, color = SolarisColors.InkMuted)
                        Spacer(Modifier.height(10.dp))
                    } else {
                        Tiles(shown) { item -> QuickTile(item, onClick = { onOpen(item.screen) }) }
                    }
                }
            }
        }
    }
}

/** The pencil that opens the editor, or the tick that closes it. */
@Composable
private fun HeaderButton(editing: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (editing) SolarisIcons.Check else SolarisIcons.Pencil,
            contentDescription = stringResource(if (editing) R.string.quick_done else R.string.quick_edit),
            tint = if (editing) SolarisColors.Orange else SolarisColors.InkMuted,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** [items] three to a row. */
@Composable
private fun Tiles(items: List<QuickItem>, tile: @Composable (QuickItem) -> Unit) {
    items.chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { item -> Box(Modifier.weight(1f)) { tile(item) } }
            // A short last row keeps the tiles' width.
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
        Spacer(Modifier.height(10.dp))
    }
}

/** A shortcut; in the editor ([picked] given) a picked one carries a tick and the others fade. */
@Composable
private fun QuickTile(item: QuickItem, onClick: () -> Unit, picked: Boolean? = null) {
    Box {
        GlassSurface(
            Modifier
                .fillMaxWidth()
                .height(96.dp)
                .alpha(if (picked == false) 0.45f else 1f),
            shape = SolarisShapes.Tile,
            fill = GlassDefaults.TileFill,
            shadowRadius = 10.dp,
            shadowOffset = 4.dp,
            shadowAlpha = 0.22f,
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .semantics { if (picked != null) selected = picked }
                    .clickable(onClick = onClick, role = if (picked == null) Role.Button else Role.Checkbox),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                ArtIcon(item.art, 50.dp)
                Spacer(Modifier.height(6.dp))
                Text(stringResource(item.label), style = SolarisType.TileLabel, color = SolarisColors.Ink, maxLines = 1)
            }
        }
        if (picked == true) CheckBadge(Modifier.align(Alignment.TopEnd).padding(6.dp).size(22.dp))
    }
}

/** The places the owner put in Quick access, in the catalog's order (the owner picks them). */
internal object QuickPicks {
    private const val PREFS = "quick_menu"
    private const val KEY = "picked"

    /** Most places the panel holds: three rows of three. */
    const val MAX = 9

    /** Before the owner picks: the panel's first places. */
    private val Default = listOf(Screen.Files, Screen.Storage, Screen.Docker, Screen.Backup, Screen.Security, Screen.Network)

    @Volatile
    private var state: MutableStateFlow<List<Screen>>? = null

    fun picked(context: Context): StateFlow<List<Screen>> = flow(context).asStateFlow()

    fun save(context: Context, screens: List<Screen>) {
        val kept = screens.distinct().take(MAX)
        prefs(context).edit { putString(KEY, kept.joinToString(",") { it.name }) }
        flow(context).value = kept
    }

    private fun flow(context: Context): MutableStateFlow<List<Screen>> = state ?: synchronized(this) {
        state ?: MutableStateFlow(read(context)).also { state = it }
    }

    private fun read(context: Context): List<Screen> = prefs(context).getString(KEY, null)?.let(::decodeQuickPicks) ?: Default

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

/** The saved picks: names this version does not know are dropped. */
internal fun decodeQuickPicks(text: String): List<Screen> =
    text.split(',').mapNotNull { name -> Screen.entries.firstOrNull { it.name == name.trim() } }
