package com.igprod.solaris.feature.services

import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.igprod.solaris.core.designsystem.component.ActionPill
import com.igprod.solaris.core.designsystem.component.LoadingRows
import com.igprod.solaris.core.designsystem.component.SolarisField
import com.igprod.solaris.core.dsm.LOG_PAGE
import com.igprod.solaris.core.dsm.LogQuery
import com.igprod.solaris.core.pro.rememberProGate
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.time.LocalDate
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.igprod.solaris.core.designsystem.component.ActionSheet
import com.igprod.solaris.core.designsystem.component.ArtIcon
import com.igprod.solaris.core.designsystem.component.ConfirmDialog
import com.igprod.solaris.core.designsystem.component.GlassCard
import com.igprod.solaris.core.designsystem.component.ItemCard
import com.igprod.solaris.core.designsystem.component.MenuChoice
import com.igprod.solaris.core.designsystem.component.MessageCard
import com.igprod.solaris.core.designsystem.component.NoticeBar
import com.igprod.solaris.core.designsystem.component.ProgressLine
import com.igprod.solaris.core.designsystem.component.SheetAction
import com.igprod.solaris.core.designsystem.component.SolarisChipTabs
import com.igprod.solaris.core.designsystem.component.SolarisPage
import com.igprod.solaris.core.designsystem.component.failureText
import com.igprod.solaris.core.designsystem.format.sizeText
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType
import com.igprod.solaris.core.dsm.ContainerAction
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.dsm.PackageFeature
import com.igprod.solaris.core.dsm.UPDATABLE_TAG
import com.igprod.solaris.core.model.DockerContainer
import com.igprod.solaris.core.model.DockerImage
import com.igprod.solaris.core.model.DockerProject
import com.igprod.solaris.core.model.Failure
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import com.igprod.solaris.core.designsystem.R as DesignR

internal enum class DockerTab(val label: Int) {
    Containers(R.string.docker_tab_containers),
    Projects(R.string.docker_tab_projects),
    Images(R.string.docker_tab_images),
}

/** A question on the screen before Docker stops, deletes or updates something, or before changes are left unsaved. */
private sealed interface DockerAsk {
    data class Stop(val container: DockerContainer) : DockerAsk
    data class Delete(val container: DockerContainer) : DockerAsk
    data class StopProject(val project: DockerProject) : DockerAsk
    data class DeleteImage(val image: DockerImage, val tag: String) : DockerAsk
    data class Update(val image: DockerImage) : DockerAsk
    data class LeaveSettings(val name: String) : DockerAsk
}

internal val LogStyle = SolarisType.RowBody.copy(fontFamily = FontFamily.Monospace, fontSize = 12.5.sp, lineHeight = 16.sp)

@Composable
fun DockerRoute(
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onPackages: (() -> Unit)? = null,
    viewModel: DockerViewModel = viewModel(factory = DockerViewModel.factory(NasRepository.get(LocalContext.current))),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // The page bears the name of the package it manages, as Modules lists it: Container Manager since DSM 7.2,
    // Docker before it.
    val packages by NasRepository.get(LocalContext.current).packages.collectAsStateWithLifecycle()
    val title = packages?.firstOrNull { it.installed && it.id in PackageFeature.Docker.packages }?.name
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(viewModel, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.watch() }
    }
    // Import > From the phone: a saved image (`docker save`, .tar or .tar.gz) chosen on the phone.
    val resolver = LocalContext.current.contentResolver
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { picked ->
        picked ?: return@rememberLauncherForActivityResult
        val (name, size) = resolver.query(picked, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { row ->
            if (!row.moveToFirst()) null else (row.getString(0) ?: "image.tar") to row.getLong(1).takeIf { !row.isNull(1) && it >= 0 }
        } ?: ("image.tar" to null)
        viewModel.importImage(name, size) { resolver.openInputStream(picked) }
    }
    DockerScreen(state, contentPadding, onBack, onPackages, viewModel, modifier, title, onImport = { pickImage.launch(arrayOf("*/*")) })
}

@Composable
internal fun DockerScreen(
    state: DockerUiState,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onPackages: (() -> Unit)?,
    viewModel: DockerViewModel,
    modifier: Modifier = Modifier,
    title: String? = null,
    onImport: () -> Unit = {},
) {
    var tab by rememberSaveable { mutableIntStateOf(DockerTab.Containers.ordinal) }
    var container by remember { mutableStateOf<DockerContainer?>(null) }
    var project by remember { mutableStateOf<DockerProject?>(null) }
    var image by remember { mutableStateOf<DockerImage?>(null) }
    var ask by remember { mutableStateOf<DockerAsk?>(null) }
    val log = state.log
    val settings = state.settings
    // The settings as the owner changes them, from what DSM answered.
    var draft by remember(settings?.profile) { mutableStateOf(settings?.profile?.settings) }
    val leaveSettings: () -> Unit = {
        val profile = settings?.profile
        if (settings != null && profile != null && draft != profile.settings) {
            ask = DockerAsk.LeaveSettings(settings.name)
        } else {
            viewModel.closeSettings()
        }
    }
    // Beyond start and stop, Docker is Nasvue Pro (docs/PRO.md).
    val proGate = rememberProGate()
    BackHandler(enabled = log != null) { viewModel.closeLog() }
    BackHandler(enabled = settings != null && log == null) { leaveSettings() }

    Box(modifier.fillMaxSize()) {
        SolarisPage(
            log?.name ?: settings?.name ?: title ?: stringResource(R.string.docker_title),
            onBack = {
                when {
                    log != null -> viewModel.closeLog()
                    settings != null -> leaveSettings()
                    else -> onBack()
                }
            },
            contentPadding = contentPadding,
            menu = buildList {
                add(
                    MenuChoice(stringResource(R.string.docker_refresh)) {
                        when {
                            log != null -> viewModel.showLog(log.query)
                            settings != null -> viewModel.openSettings(settings.name)
                            else -> viewModel.load()
                        }
                    },
                )
                if (log == null && settings == null && state.failure == null) {
                    add(MenuChoice(stringResource(R.string.docker_import)) { proGate { onImport() } })
                }
            },
        ) {
            Spacer(Modifier.height(18.dp))
            if (log != null) {
                LogView(log, onQuery = { query -> if (query == log.query) viewModel.showLog(query) else proGate { viewModel.showLog(query) } })
            } else if (settings != null) {
                val shown = state.containers.firstOrNull { it.name == settings.name }
                ContainerSettingsView(
                    page = settings,
                    draft = draft,
                    onDraft = { draft = it },
                    running = shown?.running == true,
                    otherNames = state.containers.map { it.name }.filter { it != settings.name },
                    onStop = { shown?.let { ask = DockerAsk.Stop(it) } },
                    onRetry = { viewModel.openSettings(settings.name) },
                    onSave = { changed -> proGate { viewModel.saveSettings(changed) } },
                )
            } else {
                state.importing?.let { ImportCard(it) }
                SolarisChipTabs(
                    tabs = DockerTab.entries.map { stringResource(it.label) },
                    selected = tab,
                    onSelect = { tab = it },
                    modifier = Modifier.padding(horizontal = 10.5.dp),
                    equalWidths = true,
                    textStyle = SolarisType.ChipSmall,
                )
                Spacer(Modifier.height(16.dp))
                when {
                    state.loading && state.containers.isEmpty() -> LoadingRows(stringResource(R.string.docker_loading))
                    state.failure == Failure.Missing -> MessageCard(
                        stringResource(R.string.docker_missing),
                        action = onPackages?.let { stringResource(R.string.docker_open_packages) },
                        onAction = { onPackages?.invoke() },
                    )
                    state.failure != null && state.containers.isEmpty() ->
                        MessageCard(failureText(state.failure), action = stringResource(DesignR.string.action_retry), onAction = viewModel::load)
                    tab == DockerTab.Containers.ordinal ->
                        Containers(state, onPick = { container = it }, onStart = { viewModel.act(it, ContainerAction.Start) })
                    tab == DockerTab.Projects.ordinal -> Projects(state, onPick = { project = it }, onStart = { started -> proGate { viewModel.runProject(started, run = true) } })
                    else -> Images(state, onPick = { image = it })
                }
            }
            Spacer(Modifier.height(120.dp))
        }
        NoticeBar(
            state.notice?.let { noticeText(it) },
            viewModel::noticeShown,
            Modifier.align(Alignment.BottomCenter).padding(bottom = contentPadding.calculateBottomPadding() + 12.dp),
        )
    }

    container?.let { picked ->
        val current = state.containers.firstOrNull { it.name == picked.name } ?: picked
        ActionSheet(
            title = current.name,
            subtitle = current.image,
            leading = { ArtIcon(containerArt(current.image), 46.dp) },
            actions = buildList {
                if (current.running) {
                    add(SheetAction(stringResource(R.string.docker_restart)) { viewModel.act(current, ContainerAction.Restart) })
                    add(SheetAction(stringResource(R.string.docker_stop)) { ask = DockerAsk.Stop(current) })
                } else {
                    add(SheetAction(stringResource(R.string.docker_start)) { viewModel.act(current, ContainerAction.Start) })
                }
                add(SheetAction(stringResource(R.string.docker_logs)) { viewModel.openLog(current.name) })
                // A package keeps its own containers' settings.
                if (!current.fromPackage) add(SheetAction(stringResource(R.string.docker_settings)) { viewModel.openSettings(current.name) })
                if (!current.running && !current.fromPackage) {
                    add(SheetAction(stringResource(R.string.docker_delete), danger = true, pro = !proGate.unlocked) { proGate { ask = DockerAsk.Delete(current) } })
                }
            },
            onDismiss = { container = null },
        )
    }
    project?.let { picked ->
        val current = state.projects?.firstOrNull { it.id == picked.id } ?: picked
        ActionSheet(
            title = current.name,
            subtitle = current.path.ifBlank { null },
            leading = { ArtIcon(DesignR.drawable.sol_ic_cube_violet, 46.dp) },
            actions = listOf(
                if (current.running) {
                    SheetAction(stringResource(R.string.docker_stop), pro = !proGate.unlocked) { proGate { ask = DockerAsk.StopProject(current) } }
                } else {
                    SheetAction(stringResource(R.string.docker_start), pro = !proGate.unlocked) { proGate { viewModel.runProject(current, run = true) } }
                },
            ),
            onDismiss = { project = null },
        )
    }
    image?.let { picked ->
        ActionSheet(
            title = picked.repository,
            subtitle = picked.size?.let { sizeText(it) },
            leading = { ArtIcon(DesignR.drawable.sol_ic_layers_violet, 46.dp) },
            actions = buildList {
                if (picked.canUpdate && picked.key !in state.working) {
                    add(SheetAction(stringResource(R.string.docker_update), pro = !proGate.unlocked) { proGate { ask = DockerAsk.Update(picked) } })
                }
                picked.tags.forEach { tag ->
                    add(
                        SheetAction(stringResource(R.string.docker_delete_tag, "${picked.repository}:$tag"), danger = true, pro = !proGate.unlocked) {
                            proGate { ask = DockerAsk.DeleteImage(picked, tag) }
                        },
                    )
                }
            },
            onDismiss = { image = null },
        )
    }
    Questions(ask, viewModel, onDone = { ask = null })
}

@Composable
private fun Containers(state: DockerUiState, onPick: (DockerContainer) -> Unit, onStart: (DockerContainer) -> Unit) {
    val containers = state.containers
    if (containers.isEmpty()) {
        MessageCard(stringResource(R.string.docker_none_containers))
        return
    }
    val running = containers.count { it.running }
    Text(
        stringResource(R.string.docker_summary, running, containers.size - running),
        style = SolarisType.ReadingLabel,
        color = SolarisColors.InkSecondary,
        modifier = Modifier.padding(start = 14.dp, bottom = 10.dp),
    )
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        containers.sortedBy { it.name.lowercase() }.forEach { item ->
            val busy = item.name in state.working
            ItemCard(
                art = containerArt(item.image),
                title = item.name,
                lines = listOf(item.image, usageLine(item)),
                status = statusLabel(item.status) to item.running,
                busy = busy,
                onClick = { onPick(item) },
                pill = if (!item.running && !busy) stringResource(R.string.docker_start) to { onStart(item) } else null,
            )
        }
    }
}

@Composable
private fun Projects(state: DockerUiState, onPick: (DockerProject) -> Unit, onStart: (DockerProject) -> Unit) {
    val projects = state.projects
    when {
        projects == null -> LoadingRows(stringResource(R.string.docker_loading))
        projects.isEmpty() -> MessageCard(stringResource(R.string.docker_none_projects))
        else -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            projects.forEach { item ->
                val busy = item.id in state.working
                ItemCard(
                    art = DesignR.drawable.sol_ic_cube_violet,
                    title = item.name,
                    lines = listOf(pluralStringResource(R.plurals.docker_project_containers, item.containers, item.containers), item.path),
                    status = statusLabel(item.status) to item.running,
                    busy = busy,
                    onClick = { onPick(item) },
                    pill = if (!item.running && !busy) stringResource(R.string.docker_start) to { onStart(item) } else null,
                )
            }
        }
    }
}

@Composable
private fun Images(state: DockerUiState, onPick: (DockerImage) -> Unit) {
    val images = state.images
    when {
        images == null -> LoadingRows(stringResource(R.string.docker_loading))
        images.isEmpty() -> MessageCard(stringResource(R.string.docker_none_images))
        else -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            images.forEach { item ->
                val size = item.size?.let { sizeText(it) }
                val updating = item.key in state.updating
                val fraction = state.updating[item.key]
                ItemCard(
                    art = DesignR.drawable.sol_ic_layers_violet,
                    title = item.repository,
                    lines = listOf(listOfNotNull(item.tags.joinToString(", ").ifEmpty { null }, size).joinToString(" · ")),
                    status = when {
                        updating && fraction != null -> stringResource(R.string.docker_updating_share, (fraction * 100).toInt()) to true
                        updating -> stringResource(R.string.docker_updating) to true
                        item.canUpdate -> stringResource(R.string.docker_image_update) to true
                        else -> null
                    },
                    busy = item.key in state.working,
                    progress = if (updating) fraction else null,
                    // An image without a tag has nothing to delete it by.
                    onClick = { if (item.tags.isNotEmpty()) onPick(item) },
                )
            }
        }
    }
}

/** Which lines of the log show: both streams, the container's output, or its errors. */
private enum class LogStream(@StringRes val label: Int, val value: String) {
    All(R.string.docker_log_all, ""),
    Output(R.string.docker_log_output, "stdout"),
    Errors(R.string.docker_log_errors, "stderr"),
}

/** How far back the log goes: any day, today, or the last 7 or 30 days. */
private enum class LogDays(@StringRes val label: Int, val days: Long?) {
    Any(R.string.docker_log_any_day, null),
    Today(R.string.docker_log_today, 1),
    Week(R.string.docker_log_week, 7),
    Month(R.string.docker_log_month, 30),
    ;

    /** The first day it shows (`yyyy-MM-dd`), or empty for any day. */
    fun from(): String = days?.let { LocalDate.now().minusDays(it - 1).toString() }.orEmpty()
}

/**
 * A container's log one page at a time, newest lines first, as DSM shows it (standard error in red),
 * with a search, a stream filter and a date filter. A skeleton holds the place while a page loads.
 */
@Composable
private fun LogView(log: DockerLog, onQuery: (LogQuery) -> Unit) {
    val query by rememberUpdatedState(log.query)
    val ask by rememberUpdatedState(onQuery)
    var words by rememberSaveable(log.name) { mutableStateOf(log.query.keyword) }
    // The search starts a moment after the owner stops typing.
    LaunchedEffect(words) {
        if (words.trim() == query.keyword) return@LaunchedEffect
        delay(SEARCH_PAUSE_MS)
        ask(query.copy(keyword = words.trim(), page = 0))
    }
    val inset = Modifier.padding(horizontal = 10.5.dp)
    SolarisField(
        words,
        { words = it },
        stringResource(R.string.docker_log_search),
        inset,
        placeholder = stringResource(R.string.docker_log_search_hint),
    )
    Spacer(Modifier.height(10.dp))
    SolarisChipTabs(
        tabs = LogStream.entries.map { stringResource(it.label) },
        selected = LogStream.entries.indexOfFirst { it.value == log.query.stream }.coerceAtLeast(0),
        onSelect = { onQuery(log.query.copy(stream = LogStream.entries[it].value, page = 0)) },
        modifier = inset,
        equalWidths = true,
        textStyle = SolarisType.ChipSmall,
    )
    Spacer(Modifier.height(8.dp))
    SolarisChipTabs(
        tabs = LogDays.entries.map { stringResource(it.label) },
        selected = LogDays.entries.indexOfFirst { it.from() == log.query.from }.coerceAtLeast(0),
        onSelect = { onQuery(log.query.copy(from = LogDays.entries[it].from(), to = "", page = 0)) },
        modifier = inset,
        equalWidths = true,
        textStyle = SolarisType.ChipSmall,
    )
    Spacer(Modifier.height(12.dp))
    val lines = log.lines
    when {
        lines == null && log.failure != null -> MessageCard(
            failureText(log.failure),
            action = stringResource(DesignR.string.action_retry),
            onAction = { onQuery(log.query) },
        )
        lines == null -> LogSkeleton()
        lines.isEmpty() -> MessageCard(
            stringResource(if (log.query.copy(page = 0) == LogQuery()) R.string.docker_log_empty else R.string.docker_log_none_found),
        )
        else -> {
            LogPages(log, onQuery)
            Spacer(Modifier.height(10.dp))
            val shown = remember(lines) { lines.map { logTime(it.time) to it } }
            GlassCard {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    shown.forEach { (time, line) ->
                        Column {
                            if (time.isNotEmpty()) Text(time, style = SolarisType.ReadingLabel, color = SolarisColors.InkMuted)
                            Text(line.text, style = LogStyle, color = if (line.error) SolarisColors.BadgeRed else SolarisColors.Ink)
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            LogPages(log, onQuery)
        }
    }
}

/** Where the page shown sits in the log, with the newer and older pages. */
@Composable
private fun LogPages(log: DockerLog, onQuery: (LogQuery) -> Unit) {
    val page = log.query.page
    val first = page * LOG_PAGE + 1
    val last = page * LOG_PAGE + log.lines.orEmpty().size
    val numbers = remember { NumberFormat.getIntegerInstance() }
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(R.string.docker_log_range, numbers.format(first), numbers.format(last), numbers.format(maxOf(log.total, last))),
            style = SolarisType.ReadingLabel,
            color = SolarisColors.InkMuted,
            modifier = Modifier.weight(1f),
        )
        if (page > 0) {
            ActionPill(stringResource(R.string.docker_log_newer), onClick = { onQuery(log.query.copy(page = page - 1)) })
        }
        if (last < log.total) {
            Spacer(Modifier.width(8.dp))
            ActionPill(stringResource(R.string.docker_log_older), onClick = { onQuery(log.query.copy(page = page + 1)) })
        }
    }
}

/** Grey lines in the shape of a log page, pulsing while the page loads. */
@Composable
private fun LogSkeleton() {
    val pulse by rememberInfiniteTransition(label = "logSkeleton").animateFloat(
        0.45f,
        1f,
        infiniteRepeatable(tween(750), RepeatMode.Reverse),
        label = "logSkeletonPulse",
    )
    val reading = stringResource(R.string.docker_log_loading)
    GlassCard(Modifier.semantics { contentDescription = reading }) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(14.dp)
                .graphicsLayer { alpha = pulse },
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            repeat(SKELETON_LINES) { index ->
                SkeletonBar(0.28f, 8.dp)
                SkeletonBar(if (index % 3 == 1) 0.6f else 0.92f, 11.dp)
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun SkeletonBar(width: Float, height: Dp) {
    Box(
        Modifier
            .fillMaxWidth(width)
            .height(height)
            .clip(CircleShape)
            .background(SolarisColors.InkMuted.copy(alpha = 0.2f)),
    )
}

private const val SEARCH_PAUSE_MS = 450L
private const val SKELETON_LINES = 8

@Composable
private fun Questions(ask: DockerAsk?, viewModel: DockerViewModel, onDone: () -> Unit) {
    val cancel = stringResource(DesignR.string.action_cancel)
    when (ask) {
        is DockerAsk.Stop -> ConfirmDialog(
            title = stringResource(R.string.docker_stop_title, ask.container.name),
            body = stringResource(R.string.docker_stop_body),
            confirm = stringResource(R.string.docker_stop),
            dismiss = cancel,
            onConfirm = {
                viewModel.act(ask.container, ContainerAction.Stop)
                onDone()
            },
            onDismiss = onDone,
        )
        is DockerAsk.Delete -> ConfirmDialog(
            title = stringResource(R.string.docker_delete_title, ask.container.name),
            body = stringResource(R.string.docker_delete_body),
            confirm = stringResource(R.string.docker_delete),
            dismiss = cancel,
            onConfirm = {
                viewModel.delete(ask.container)
                onDone()
            },
            onDismiss = onDone,
            danger = true,
        )
        is DockerAsk.StopProject -> ConfirmDialog(
            title = stringResource(R.string.docker_stop_title, ask.project.name),
            body = stringResource(R.string.docker_stop_project_body),
            confirm = stringResource(R.string.docker_stop),
            dismiss = cancel,
            onConfirm = {
                viewModel.runProject(ask.project, run = false)
                onDone()
            },
            onDismiss = onDone,
        )
        is DockerAsk.DeleteImage -> ConfirmDialog(
            title = stringResource(R.string.docker_delete_title, "${ask.image.repository}:${ask.tag}"),
            body = stringResource(R.string.docker_delete_image_body),
            confirm = stringResource(R.string.docker_delete),
            dismiss = cancel,
            onConfirm = {
                viewModel.deleteImage(ask.image, ask.tag)
                onDone()
            },
            onDismiss = onDone,
            danger = true,
        )
        // Container Manager's own notes before an update.
        is DockerAsk.Update -> ConfirmDialog(
            title = stringResource(R.string.docker_update_title, "${ask.image.repository}:$UPDATABLE_TAG"),
            body = stringResource(R.string.docker_update_body),
            confirm = stringResource(R.string.docker_update),
            dismiss = cancel,
            onConfirm = {
                viewModel.updateImage(ask.image)
                onDone()
            },
            onDismiss = onDone,
        )
        is DockerAsk.LeaveSettings -> ConfirmDialog(
            title = stringResource(R.string.docker_leave_title),
            body = stringResource(R.string.docker_leave_body, ask.name),
            confirm = stringResource(R.string.docker_leave),
            dismiss = cancel,
            onConfirm = {
                viewModel.closeSettings()
                onDone()
            },
            onDismiss = onDone,
        )
        null -> Unit
    }
}

/** An image file on its way from the phone, then while Docker loads it. */
@Composable
private fun ImportCard(import: DockerImport) {
    GlassCard(Modifier.padding(bottom = 14.dp)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp)) {
            Text(import.name, style = SolarisType.RowTitleSmall, color = SolarisColors.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            val size = import.size
            Text(
                when {
                    import.loading -> stringResource(R.string.docker_import_loading)
                    size != null -> stringResource(R.string.docker_import_sending, sizeText(import.sent), sizeText(size))
                    else -> stringResource(R.string.docker_import_sending_plain, sizeText(import.sent))
                },
                style = SolarisType.CardLine,
                color = SolarisColors.InkSecondary,
            )
            Spacer(Modifier.height(10.dp))
            ProgressLine(if (import.loading || size == null || size == 0L) null else import.sent.toFloat() / size)
        }
    }
}

@Composable
private fun usageLine(container: DockerContainer): String {
    val cpu = container.cpu
    val memory = container.memory
    return when {
        container.running && cpu != null && memory != null ->
            stringResource(R.string.docker_usage, String.format(LocalLocale.current.platformLocale, "%.1f%%", cpu), sizeText(memory))
        container.fromPackage -> stringResource(R.string.docker_from_package)
        else -> ""
    }
}

/** DSM's word for a container's or a project's state, in the app's words. */
@Composable
private fun statusLabel(status: String): String = when (status.lowercase()) {
    "running" -> stringResource(R.string.docker_status_running)
    "", "stopped", "exited", "dead" -> stringResource(R.string.docker_status_stopped)
    "restarting" -> stringResource(R.string.docker_status_restarting)
    "paused" -> stringResource(R.string.docker_status_paused)
    "created" -> stringResource(R.string.docker_status_created)
    "error" -> stringResource(R.string.docker_status_error)
    "building" -> stringResource(R.string.docker_status_building)
    else -> status.replaceFirstChar { it.titlecase() }
}

@Composable
private fun noticeText(notice: DockerNotice): String {
    val failure = notice.failure ?: return stringResource(notice.text, notice.subject)
    return stringResource(notice.text, notice.subject, failureText(failure))
}

/** The app's art for the well-known images, Docker's for the rest. */
internal fun containerArt(image: String): Int {
    val name = image.substringAfterLast('/').substringBefore(':').substringBefore('@').lowercase()
    return when {
        name.startsWith("nginx") -> DesignR.drawable.sol_ic_nginx
        name.startsWith("postgres") -> DesignR.drawable.sol_ic_postgres
        name.startsWith("redis") -> DesignR.drawable.sol_ic_redis
        name.startsWith("cloudflared") -> DesignR.drawable.sol_ic_cloudflared
        else -> DesignR.drawable.sol_ic_docker
    }
}

/** Docker writes times in UTC ("2025-06-15T10:38:55.1Z"); the owner reads them in their own zone. */
internal fun logTime(text: String): String {
    if (text.length < 19 || text[10] != 'T') return text
    val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
    if (text.endsWith("Z")) parser.timeZone = TimeZone.getTimeZone("UTC")
    val date = runCatching { parser.parse(text.substring(0, 19)) }.getOrNull() ?: return text
    return SimpleDateFormat("d MMM HH:mm:ss", Locale.getDefault()).format(date)
}
