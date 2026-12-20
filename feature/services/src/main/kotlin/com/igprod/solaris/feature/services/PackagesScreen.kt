package com.igprod.solaris.feature.services

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.igprod.solaris.core.designsystem.component.ActionPill
import com.igprod.solaris.core.designsystem.component.ActionSheet
import com.igprod.solaris.core.designsystem.component.ArtIcon
import com.igprod.solaris.core.designsystem.component.ConfirmDialog
import com.igprod.solaris.core.designsystem.component.DangerRed
import com.igprod.solaris.core.designsystem.component.GlassCard
import com.igprod.solaris.core.designsystem.component.LoadingRows
import com.igprod.solaris.core.designsystem.component.MenuChoice
import com.igprod.solaris.core.designsystem.component.MessageCard
import com.igprod.solaris.core.designsystem.component.NoticeBar
import com.igprod.solaris.core.designsystem.component.ProgressLine
import com.igprod.solaris.core.designsystem.component.SheetAction
import com.igprod.solaris.core.designsystem.component.SolarisChipRow
import com.igprod.solaris.core.designsystem.component.SolarisChipTabs
import com.igprod.solaris.core.designsystem.component.SolarisField
import com.igprod.solaris.core.designsystem.component.SolarisPage
import com.igprod.solaris.core.designsystem.component.failureText
import com.igprod.solaris.core.designsystem.component.packageArt
import com.igprod.solaris.core.designsystem.format.sizeText
import com.igprod.solaris.core.designsystem.icon.SolarisIcons
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.model.NasPackage
import com.igprod.solaris.core.model.PackageState
import com.igprod.solaris.core.designsystem.R as DesignR

private enum class PackageTab { All, Installed, Updates }

/** Pseudo category of the catalog's beta packages, listed last like DSM's "Beta Packages". */
private const val BETA = "beta"

/** The catalog categories of [packages], lower case and sorted by name, then [BETA] when one of them is a beta. */
internal fun categoriesOf(packages: List<NasPackage>): List<String> {
    val names = categoryNamesOf(packages)
    return packages.flatMap { item -> item.categories.map { it.trim().lowercase() } }.filter { it.isNotEmpty() && it != BETA }.distinct()
        .sortedBy { (names[it] ?: it).lowercase() } + listOfNotNull(BETA.takeIf { packages.any { it.beta } })
}

/** The names the NAS's catalog gives the categories of [packages] (DSM's Package Center shows these), by lower-case id. */
internal fun categoryNamesOf(packages: List<NasPackage>): Map<String, String> =
    packages.flatMap { it.categoryNames.entries }.associate { (id, name) -> id.trim().lowercase() to name }

internal fun NasPackage.inCategory(id: String): Boolean =
    if (id == BETA) beta else categories.any { it.trim().equals(id, ignoreCase = true) }

/** The name of a catalog category: the NAS catalog's own ([names]); without one, the ones DSM spells otherwise from resources, the rest from the id. */
@Composable
private fun categoryLabel(id: String, names: Map<String, String>): String = when (id) {
    BETA -> stringResource(R.string.packages_category_beta)
    in names -> names.getValue(id)
    "dev", "devtools", "developer", "developer_tools" -> stringResource(R.string.packages_category_dev)
    else -> id.replace('_', ' ').replace('-', ' ').trim().replaceFirstChar { it.titlecase() }
}

@Composable
fun PackagesRoute(
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onOpen: (NasPackage) -> Unit,
    modifier: Modifier = Modifier,
    /** Whether Nasvue has a screen for the package: only those show Open. */
    canOpen: (NasPackage) -> Boolean = { false },
    viewModel: PackagesViewModel = viewModel(factory = PackagesViewModel.factory(NasRepository.get(LocalContext.current))),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(viewModel, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.watch() }
    }
    PackagesScreen(state, contentPadding, onBack, onOpen, viewModel::act, viewModel::refresh, viewModel::noticeShown, modifier, canOpen)
}

@Composable
internal fun PackagesScreen(
    state: PackagesUiState,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onOpen: (NasPackage) -> Unit,
    onAct: (PackageAction, NasPackage) -> Unit,
    onRefresh: () -> Unit,
    onNoticeShown: () -> Unit,
    modifier: Modifier = Modifier,
    canOpen: (NasPackage) -> Boolean = { false },
) {
    var tab by rememberSaveable { mutableIntStateOf(PackageTab.Installed.ordinal) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    // The catalog category the list shows, as DSM's Package Center offers them; null shows every one.
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    var picked by remember { mutableStateOf<NasPackage?>(null) }
    var asking by remember { mutableStateOf<Pair<PackageAction, NasPackage>?>(null) }
    val updates = state.packages.count { it.update != null }
    val inTab = remember(state.packages, tab) {
        state.packages.filter {
            when (PackageTab.entries[tab]) {
                PackageTab.All -> true
                PackageTab.Installed -> it.installed
                PackageTab.Updates -> it.update != null
            }
        }
    }
    val categories = remember(inTab) { categoriesOf(inTab) }
    val categoryNames = remember(inTab) { categoryNamesOf(inTab) }
    val chosen = category?.takeIf { it in categories }
    val shown = remember(inTab, chosen, query) {
        inTab
            .filter { chosen == null || it.inCategory(chosen) }
            .filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) || it.id.contains(query.trim(), ignoreCase = true) }
    }
    // Actions that change what runs on the NAS are asked first; starting a package is not.
    val ask: (PackageAction, NasPackage) -> Unit = { action, target ->
        if (action == PackageAction.Start) onAct(action, target) else asking = action to target
    }
    Box(modifier.fillMaxSize()) {
        SolarisPage(
            stringResource(R.string.packages_title),
            onBack,
            contentPadding = contentPadding,
            onSearch = {
                searching = !searching
                if (!searching) query = ""
            },
            menu = listOf(MenuChoice(stringResource(R.string.packages_refresh)) { onRefresh() }),
        ) {
            Spacer(Modifier.height(18.dp))
            if (searching) {
                SolarisField(
                    query,
                    { query = it },
                    label = stringResource(R.string.packages_search),
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                )
            }
            SolarisChipTabs(
                tabs = listOf(
                    stringResource(R.string.packages_tab_all),
                    stringResource(R.string.packages_tab_installed),
                    if (updates > 0) stringResource(R.string.packages_tab_updates_count, updates) else stringResource(R.string.packages_tab_updates),
                ),
                selected = tab,
                onSelect = { tab = it },
                modifier = Modifier.padding(horizontal = 10.5.dp),
                equalWidths = true,
                textStyle = SolarisType.ChipSmall,
            )
            if (categories.size > 1) {
                SolarisChipRow(
                    chips = listOf(stringResource(R.string.packages_category_all)) + categories.map { categoryLabel(it, categoryNames) },
                    selected = categories.indexOf(chosen) + 1,
                    onSelect = { category = categories.getOrNull(it - 1) },
                    modifier = Modifier.padding(top = 2.dp),
                )
                Spacer(Modifier.height(8.dp))
            } else {
                Spacer(Modifier.height(16.dp))
            }
            when {
                state.loading && state.packages.isEmpty() -> LoadingRows(stringResource(R.string.packages_loading))
                state.failure != null && state.packages.isEmpty() ->
                    MessageCard(failureText(state.failure), action = stringResource(DesignR.string.action_retry), onAction = onRefresh)
                shown.isEmpty() -> MessageCard(
                    when {
                        query.isNotBlank() -> stringResource(R.string.packages_none_found)
                        PackageTab.entries[tab] == PackageTab.Updates && state.catalog == null -> stringResource(R.string.packages_catalog_loading)
                        PackageTab.entries[tab] == PackageTab.Updates -> stringResource(R.string.packages_up_to_date)
                        PackageTab.entries[tab] == PackageTab.All && state.catalog == null -> stringResource(R.string.packages_catalog_loading)
                        else -> stringResource(R.string.packages_none)
                    },
                )
                else -> {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        shown.forEach { item ->
                            PackageRow(item, state.working[item.id], onClick = { picked = item }, pill = pillOf(item, state.working[item.id], canOpen, onOpen, ask))
                        }
                    }
                }
            }
            if (tab != PackageTab.Installed.ordinal && state.catalog == false) {
                Text(
                    stringResource(R.string.packages_catalog_failed),
                    style = SolarisType.CardLine,
                    color = SolarisColors.InkMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 14.dp),
                )
            }
            Spacer(Modifier.height(28.dp))
        }
        NoticeBar(
            state.notice?.let { noticeText(it) },
            onNoticeShown,
            Modifier.align(Alignment.BottomCenter).padding(bottom = contentPadding.calculateBottomPadding() + 12.dp),
        )
    }
    picked?.let { item ->
        ActionSheet(
            title = item.name,
            subtitle = statusText(item),
            leading = { ArtIcon(packageArt(item.id), 52.dp) },
            actions = sheetActions(item, canOpen, onOpen, ask),
            onDismiss = { picked = null },
        )
    }
    asking?.let { (action, item) ->
        // Packages that need the one to uninstall go first; the owner sees them before saying yes.
        val usedBy = if (action == PackageAction.Uninstall) dependentsOf(item.id, state.packages) else emptyList()
        ConfirmDialog(
            title = when (action) {
                PackageAction.Install -> stringResource(R.string.packages_install_title, item.name)
                PackageAction.Update -> stringResource(R.string.packages_update_title, item.name, item.update.orEmpty())
                PackageAction.Stop -> stringResource(R.string.packages_stop_title, item.name)
                PackageAction.Uninstall -> stringResource(R.string.packages_uninstall_title, item.name)
                PackageAction.Start -> item.name
            },
            body = when (action) {
                PackageAction.Install -> installBody(item, state.packages)
                PackageAction.Update -> stringResource(R.string.packages_update_body)
                PackageAction.Stop -> stringResource(R.string.packages_stop_body)
                PackageAction.Uninstall -> if (usedBy.isEmpty()) {
                    stringResource(R.string.packages_uninstall_body)
                } else {
                    pluralStringResource(R.plurals.packages_uninstall_needed_by, usedBy.size, usedBy.joinToString(", ") { it.name }, item.name) +
                        "\n\n" + stringResource(R.string.packages_uninstall_body)
                }
                PackageAction.Start -> null
            },
            confirm = when (action) {
                PackageAction.Install -> stringResource(R.string.packages_install)
                PackageAction.Update -> stringResource(R.string.packages_update)
                PackageAction.Stop -> stringResource(R.string.packages_stop)
                PackageAction.Uninstall -> if (usedBy.isEmpty()) {
                    stringResource(R.string.packages_uninstall)
                } else {
                    pluralStringResource(R.plurals.packages_uninstall_count, usedBy.size + 1, usedBy.size + 1)
                }
                PackageAction.Start -> stringResource(R.string.packages_start)
            },
            dismiss = stringResource(DesignR.string.action_cancel),
            danger = action == PackageAction.Uninstall || action == PackageAction.Stop,
            onConfirm = {
                asking = null
                onAct(action, item)
            },
            onDismiss = { asking = null },
        )
    }
}

@Composable
private fun PackageRow(item: NasPackage, work: PackageWork?, onClick: () -> Unit, pill: Pair<String, () -> Unit>?) {
    GlassCard {
        Column(
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .padding(start = 12.dp, end = 14.dp, top = 14.dp, bottom = 14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ArtIcon(packageArt(item.id), 58.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(item.name, style = SolarisType.NoticeTitle, color = SolarisColors.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (item.description.isNotBlank()) {
                        Spacer(Modifier.height(3.dp))
                        Text(
                            item.description,
                            style = SolarisType.NoticeBody,
                            color = SolarisColors.InkSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(5.dp))
                    StatusLine(item, work)
                }
                if (pill != null) {
                    Spacer(Modifier.width(10.dp))
                    ActionPill(pill.first, pill.second)
                }
            }
            if (work != null) {
                Spacer(Modifier.height(12.dp))
                ProgressLine(if (work.step == PackageWork.Step.Downloading) work.fraction else null)
            }
        }
    }
}

@Composable
private fun StatusLine(item: NasPackage, work: PackageWork?) {
    val style = SolarisType.NoticeBody.copy(fontWeight = FontWeight.SemiBold)
    when {
        work != null -> Text(workText(work), style = style, color = SolarisColors.Orange, maxLines = 1)
        item.state == PackageState.NotInstalled -> Text(
            listOfNotNull(item.downloadBytes?.let { sizeText(it) }, stringResource(R.string.packages_beta).takeIf { item.beta }).joinToString(" · "),
            style = style,
            color = SolarisColors.InkMuted,
            maxLines = 1,
        )
        item.state == PackageState.Broken -> Text(stringResource(R.string.packages_broken), style = style, color = DangerRed, maxLines = 1)
        else -> Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(SolarisIcons.Check, contentDescription = null, tint = SolarisColors.Positive, modifier = Modifier.size(12.dp, 9.5.dp))
            Spacer(Modifier.width(5.dp))
            Text(
                buildString {
                    append(stringResource(R.string.packages_installed_version, item.version))
                    if (item.startable) {
                        append(" · ")
                        append(stringResource(if (item.state == PackageState.Running) R.string.packages_running else R.string.packages_stopped))
                    }
                },
                style = style,
                color = SolarisColors.Positive,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
    }
    val update = item.update
    if (work == null && update != null) {
        Text(
            stringResource(R.string.packages_update_available, update),
            style = style,
            color = SolarisColors.Orange,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}


/** The pill at the end of a row: the action the owner most likely wants. */
@Composable
private fun pillOf(
    item: NasPackage,
    work: PackageWork?,
    canOpen: (NasPackage) -> Boolean,
    onOpen: (NasPackage) -> Unit,
    ask: (PackageAction, NasPackage) -> Unit,
): Pair<String, () -> Unit>? = when {
    work != null -> null
    item.state == PackageState.NotInstalled -> stringResource(R.string.packages_install) to { ask(PackageAction.Install, item) }
    item.update != null -> stringResource(R.string.packages_update) to { ask(PackageAction.Update, item) }
    item.startable && item.state == PackageState.Stopped -> stringResource(R.string.packages_start) to { ask(PackageAction.Start, item) }
    canOpen(item) -> stringResource(R.string.packages_open) to { onOpen(item) }
    else -> null
}

@Composable
private fun sheetActions(
    item: NasPackage,
    canOpen: (NasPackage) -> Boolean,
    onOpen: (NasPackage) -> Unit,
    ask: (PackageAction, NasPackage) -> Unit,
): List<SheetAction> = buildList {
    if (item.installed && canOpen(item)) add(SheetAction(stringResource(R.string.packages_open)) { onOpen(item) })
    if (item.installed && item.startable && item.state == PackageState.Stopped) add(SheetAction(stringResource(R.string.packages_start)) { ask(PackageAction.Start, item) })
    if (item.installed && item.startable && item.state == PackageState.Running) add(SheetAction(stringResource(R.string.packages_stop), danger = true) { ask(PackageAction.Stop, item) })
    item.update?.let { update -> add(SheetAction(stringResource(R.string.packages_update_to, update)) { ask(PackageAction.Update, item) }) }
    if (!item.installed) add(SheetAction(stringResource(R.string.packages_install)) { ask(PackageAction.Install, item) })
    if (item.installed) add(SheetAction(stringResource(R.string.packages_uninstall), danger = true) { ask(PackageAction.Uninstall, item) })
}

@Composable
private fun statusText(item: NasPackage): String = when (item.state) {
    PackageState.NotInstalled -> listOfNotNull(
        stringResource(R.string.packages_catalog_version, item.version),
        item.downloadBytes?.let { sizeText(it) },
        item.maintainer.ifBlank { null },
    ).joinToString(" · ")
    PackageState.Running -> stringResource(R.string.packages_sheet_running, item.version)
    PackageState.Stopped -> stringResource(R.string.packages_sheet_stopped, item.version)
    PackageState.Broken -> stringResource(R.string.packages_broken)
    PackageState.Busy -> stringResource(R.string.packages_busy)
}

@Composable
private fun installBody(item: NasPackage, packages: List<NasPackage>): String {
    val installedIds = packages.filter { it.installed }.mapTo(HashSet()) { it.id }
    val extra = item.needs.filter { it !in installedIds }.map { id -> packages.firstOrNull { it.id == id }?.name ?: id }
    val size = item.downloadBytes?.let { sizeText(it) }
    val base = if (size != null) stringResource(R.string.packages_install_body_size, size) else stringResource(R.string.packages_install_body)
    return if (extra.isEmpty()) base else base + "\n\n" + stringResource(R.string.packages_install_needs, extra.joinToString(", "))
}

@Composable
private fun workText(work: PackageWork): String = when (work.step) {
    PackageWork.Step.Downloading -> work.fraction?.let { stringResource(R.string.packages_downloading_percent, (it * 100).toInt()) }
        ?: stringResource(R.string.packages_downloading)
    PackageWork.Step.Installing -> stringResource(R.string.packages_installing)
    PackageWork.Step.Updating -> stringResource(R.string.packages_updating)
    PackageWork.Step.Starting -> stringResource(R.string.packages_starting)
    PackageWork.Step.Stopping -> stringResource(R.string.packages_stopping)
    PackageWork.Step.Removing -> stringResource(R.string.packages_removing)
}

@Composable
private fun noticeText(notice: PackageNotice): String {
    notice.failure?.let { return stringResource(R.string.packages_failed, notice.name, failureText(it)) }
    return when (notice.action) {
        PackageAction.Start -> stringResource(R.string.packages_started, notice.name)
        PackageAction.Stop -> stringResource(R.string.packages_was_stopped, notice.name)
        PackageAction.Install -> stringResource(R.string.packages_was_installed, notice.name)
        PackageAction.Update -> stringResource(R.string.packages_was_updated, notice.name)
        PackageAction.Uninstall -> stringResource(R.string.packages_was_uninstalled, notice.name)
    }
}
