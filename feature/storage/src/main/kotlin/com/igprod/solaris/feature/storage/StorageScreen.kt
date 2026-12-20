package com.igprod.solaris.feature.storage

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.igprod.solaris.core.designsystem.component.ArtIcon
import com.igprod.solaris.core.designsystem.component.ConfirmDialog
import com.igprod.solaris.core.designsystem.component.GlassCard
import com.igprod.solaris.core.designsystem.component.ItemCard
import com.igprod.solaris.core.designsystem.component.SectionLabel
import com.igprod.solaris.core.designsystem.component.ListRow
import com.igprod.solaris.core.designsystem.component.LoadingRows
import com.igprod.solaris.core.designsystem.component.MenuChoice
import com.igprod.solaris.core.designsystem.component.MessageCard
import com.igprod.solaris.core.designsystem.component.NoticeBar
import com.igprod.solaris.core.designsystem.component.RingDefaults
import com.igprod.solaris.core.designsystem.component.RowDivider
import com.igprod.solaris.core.designsystem.component.SolarisFab
import com.igprod.solaris.core.designsystem.component.SolarisPage
import com.igprod.solaris.core.designsystem.component.UsageRing
import com.igprod.solaris.core.designsystem.component.failureText
import com.igprod.solaris.core.designsystem.format.SizeUnits
import com.igprod.solaris.core.designsystem.format.sizeParts
import com.igprod.solaris.core.designsystem.format.sizeText
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType
import com.igprod.solaris.core.designsystem.theme.themed
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.model.Failure
import com.igprod.solaris.core.model.ExternalDrive
import com.igprod.solaris.core.model.NasHealth
import com.igprod.solaris.core.model.NasShare
import com.igprod.solaris.core.model.NasStorage
import com.igprod.solaris.core.model.ShareSnapshot
import com.igprod.solaris.core.model.StorageDrive
import com.igprod.solaris.core.model.StoragePool
import com.igprod.solaris.core.model.StorageVolume
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import com.igprod.solaris.core.designsystem.R as DesignR

/** The lists behind the rows of the page. */
internal enum class StorageSection(@StringRes val title: Int) {
    Pools(R.string.storage_pools),
    Volumes(R.string.storage_volumes),
    Drives(R.string.storage_drives),
    Shares(R.string.shares_title),
}

/** An action that asks the owner first. */
private sealed interface StorageAsk {
    data class Scrub(val pool: StoragePool, val name: String, val start: Boolean) : StorageAsk
    data class Test(val drive: StorageDrive) : StorageAsk
}

/* Rows of the list card: 74 dp, as in the reference (sheet 1, third phone). */
private val RowHeight = 74.dp

private val HealthyGreen get() = themed(Color(0xFF2E9A34), Color(0xFF4CC95A))
private val WarningAmber get() = themed(Color(0xFFD9822B), Color(0xFFF0A04B))
private val CriticalRed get() = themed(Color(0xFFD7261E), Color(0xFFFF5A4F))

@Composable
fun StorageRoute(
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: StorageViewModel = viewModel(factory = StorageViewModel.factory(NasRepository.get(LocalContext.current))),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(viewModel, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.watch() }
    }
    StorageScreen(state, contentPadding, onBack, viewModel, modifier)
}

@Composable
internal fun StorageScreen(
    state: StorageUiState,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    viewModel: StorageViewModel,
    modifier: Modifier = Modifier,
) {
    var section by rememberSaveable { mutableStateOf<StorageSection?>(null) }
    var asking by remember { mutableStateOf<StorageAsk?>(null) }
    var shareShown by remember { mutableStateOf<NasShare?>(null) }
    var shareAsk by remember { mutableStateOf<ShareAsk?>(null) }
    // The shared folder whose snapshots show, over the shared folders.
    var snapshotsOf by rememberSaveable { mutableStateOf<String?>(null) }
    var snapshotShown by remember { mutableStateOf<ShareSnapshot?>(null) }
    var snapshotAsk by remember { mutableStateOf<SnapshotAsk?>(null) }
    val snapshotShare = snapshotsOf?.let { name -> state.shares?.firstOrNull { it.name == name } }
    BackHandler(enabled = section != null) { section = null }
    BackHandler(enabled = snapshotShare != null) { snapshotsOf = null }
    LaunchedEffect(snapshotsOf) { snapshotsOf?.let(viewModel::openSnapshots) }
    val storage = state.storage
    val menu = listOf(MenuChoice(stringResource(R.string.storage_refresh)) { viewModel.load() })

    Box(modifier.fillMaxSize()) {
        val shown = section
        if (shown == null || storage == null) {
            SolarisPage(stringResource(R.string.storage_title), onBack, contentPadding = contentPadding, menu = menu) {
                when {
                    storage != null -> {
                        Overview(storage, state.shares, state.sharesFailure != null, onOpen = { section = it })
                        state.externalDrives?.takeIf { it.isNotEmpty() }?.let { drives ->
                            ExternalDrives(drives, state.working, onEject = viewModel::eject)
                        }
                    }
                    state.loading -> LoadingRows(stringResource(R.string.storage_loading))
                    else -> MessageCard(
                        failureText(state.failure ?: Failure.Unknown),
                        action = stringResource(DesignR.string.action_retry),
                        onAction = viewModel::load,
                    )
                }
            }
        } else if (shown == StorageSection.Shares && snapshotShare != null) {
            SolarisPage(
                stringResource(R.string.snapshots_title, snapshotShare.name),
                onBack = { snapshotsOf = null },
                contentPadding = contentPadding,
                menu = listOf(MenuChoice(stringResource(R.string.storage_refresh)) { viewModel.openSnapshots(snapshotShare.name) }),
                floating = {
                    SolarisFab(
                        onClick = { snapshotAsk = SnapshotAsk.Take },
                        label = stringResource(R.string.snapshots_take),
                        modifier = Modifier.align(Alignment.BottomEnd).offset(x = -(53.8.dp - 32.dp), y = -(119.dp - 32.dp)),
                    )
                },
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Snapshots(
                        snapshotShare,
                        state,
                        onVisible = { viewModel.showSnapshots(snapshotShare.name, it) },
                        onOpen = { snapshotShown = it },
                        onRetry = { viewModel.openSnapshots(snapshotShare.name) },
                    )
                }
                Spacer(Modifier.height(120.dp))
            }
        } else {
            SolarisPage(
                stringResource(shown.title),
                onBack = { section = null },
                contentPadding = contentPadding,
                menu = menu,
                floating = {
                    // New shared folders come from the round + button, where Users and Files keep theirs.
                    if (shown == StorageSection.Shares) {
                        SolarisFab(
                            onClick = { shareAsk = ShareAsk.New },
                            label = stringResource(R.string.shares_new),
                            modifier = Modifier.align(Alignment.BottomEnd).offset(x = -(53.8.dp - 32.dp), y = -(119.dp - 32.dp)),
                        )
                    }
                },
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when (shown) {
                        StorageSection.Pools -> Pools(storage, state.working) { pool, name, start -> asking = StorageAsk.Scrub(pool, name, start) }
                        StorageSection.Volumes -> Volumes(storage)
                        StorageSection.Shares -> Shares(state, onOpen = { shareShown = it })
                        StorageSection.Drives -> Drives(
                            storage,
                            state.working,
                            onTest = { asking = StorageAsk.Test(it) },
                            onStop = { viewModel.test(it, start = false) },
                        )
                    }
                }
                Spacer(Modifier.height(120.dp))
            }
        }
        NoticeBar(
            state.notice?.let { notice ->
                notice.failure?.let { stringResource(notice.text, notice.subject, failureText(it)) } ?: stringResource(notice.text, notice.subject)
            },
            viewModel::noticeShown,
            Modifier.align(Alignment.BottomCenter).padding(bottom = contentPadding.calculateBottomPadding() + 12.dp),
        )
    }

    when (val ask = asking) {
        is StorageAsk.Scrub -> ConfirmDialog(
            title = stringResource(if (ask.start) R.string.storage_scrub_title else R.string.storage_scrub_stop_title, ask.name),
            body = stringResource(if (ask.start) R.string.storage_scrub_body else R.string.storage_scrub_stop_body),
            confirm = stringResource(if (ask.start) R.string.storage_scrub_run else R.string.storage_scrub_stop),
            dismiss = stringResource(DesignR.string.action_cancel),
            onConfirm = {
                viewModel.scrub(ask.pool, ask.start, ask.name)
                asking = null
            },
            onDismiss = { asking = null },
            danger = !ask.start,
        )
        is StorageAsk.Test -> ConfirmDialog(
            title = stringResource(R.string.storage_test_title, ask.drive.name),
            body = stringResource(R.string.storage_test_body),
            confirm = stringResource(R.string.storage_test),
            dismiss = stringResource(DesignR.string.action_cancel),
            onConfirm = {
                viewModel.test(ask.drive, start = true)
                asking = null
            },
            onDismiss = { asking = null },
        )
        null -> Unit
    }

    shareShown?.let { share ->
        ShareSheet(
            share,
            onEdit = { shareAsk = ShareAsk.Edit(share) },
            onEmptyBin = { shareAsk = ShareAsk.EmptyBin(share) },
            onDelete = { viewModel.reviewDelete(share) },
            onDismiss = { shareShown = null },
            onUnlock = { shareAsk = ShareAsk.Unlock(share) },
            onLock = { viewModel.reviewLock(share) },
            onSnapshots = { snapshotsOf = share.name },
        )
    }
    snapshotShare?.let { share ->
        snapshotShown?.let { snapshot ->
            SnapshotSheet(
                share,
                snapshot,
                onEdit = { snapshotAsk = SnapshotAsk.Edit(snapshot) },
                onDelete = { snapshotAsk = SnapshotAsk.Delete(snapshot) },
                onDismiss = { snapshotShown = null },
            )
        }
        when (val ask = snapshotAsk) {
            SnapshotAsk.Take, is SnapshotAsk.Edit -> {
                val editing = (ask as? SnapshotAsk.Edit)?.snapshot
                SnapshotDialog(
                    share,
                    editing,
                    onSave = { description, lock ->
                        if (editing != null) viewModel.saveSnapshot(share.name, editing, description, lock) else viewModel.takeSnapshot(share.name, description, lock)
                        snapshotAsk = null
                    },
                    onDismiss = { snapshotAsk = null },
                )
            }
            is SnapshotAsk.Delete -> DeleteSnapshotDialog(
                ask.snapshot,
                onDelete = {
                    viewModel.deleteSnapshot(share.name, ask.snapshot)
                    snapshotAsk = null
                },
                onDismiss = { snapshotAsk = null },
            )
            null -> Unit
        }
    }
    when (val ask = shareAsk) {
        is ShareAsk.EmptyBin -> ConfirmDialog(
            title = stringResource(R.string.shares_empty_bin_title, ask.share.name),
            body = stringResource(R.string.shares_empty_bin_body),
            confirm = stringResource(R.string.shares_empty_bin),
            dismiss = stringResource(DesignR.string.action_cancel),
            danger = true,
            onConfirm = {
                viewModel.emptyRecycleBin(ask.share)
                shareAsk = null
            },
            onDismiss = { shareAsk = null },
        )
        is ShareAsk.Unlock -> UnlockShareDialog(
            ask.share,
            onUnlock = { password ->
                viewModel.unlockShare(ask.share, password)
                shareAsk = null
            },
            onDismiss = { shareAsk = null },
        )
        is ShareAsk.Edit, ShareAsk.New -> {
            val editing = (ask as? ShareAsk.Edit)?.share
            ShareDialog(
                share = editing,
                volumes = storage?.volumes.orEmpty(),
                onSave = { edit ->
                    if (editing != null) viewModel.reviewChange(editing, edit) else viewModel.createShare(edit)
                    shareAsk = null
                },
                onDismiss = { shareAsk = null },
            )
        }
        null -> Unit
    }
    state.shareReview?.let { review ->
        ShareReviewDialog(
            review,
            onSave = { review.edit?.let { viewModel.saveShare(review.share, it) } },
            onDelete = { password -> viewModel.deleteShare(review.share, password) },
            onDone = viewModel::reviewShown,
            onLock = { viewModel.lockShare(review.share) },
        )
    }
}

/**
 * The page: health and usage in one card, then the rows that open the pools, the volumes and the
 * drives, and the shared folders ([shares] null until read, [sharesFailed] when the read failed).
 */
@Composable
private fun Overview(storage: NasStorage, shares: List<NasShare>?, sharesFailed: Boolean, onOpen: (StorageSection) -> Unit) {
    Spacer(Modifier.height(6.dp))
    Summary(storage)
    Spacer(Modifier.height(12.dp))
    GlassCard {
        Column {
            val dot = stringResource(R.string.storage_separator)
            val spaces = (storage.pools.map { it.health } + storage.volumes.map { it.health }).maxOrNull() ?: NasHealth.Healthy
            val drives = storage.drives.map { it.health }.maxOrNull() ?: NasHealth.Healthy
            ListRow(
                title = stringResource(R.string.storage_pools),
                subtitle = buildAnnotatedString {
                    append(pluralStringResource(R.plurals.storage_pool_count, storage.pools.size, storage.pools.size))
                    append(dot)
                    withStyle(SpanStyle(color = healthColour(spaces))) { append(healthWord(spaces)) }
                },
                height = RowHeight,
                leadingCentreX = 36.75.dp,
                leadingCentreY = 42.dp,
                titleBaseline = 32.dp,
                subtitleBaseline = 55.dp,
                trailingCentreFromEnd = 19.75.dp,
                onClick = { onOpen(StorageSection.Pools) },
                leading = { ArtIcon(DesignR.drawable.sol_ic_storage, 53.dp, height = 54.dp) },
            )
            RowDivider()
            ListRow(
                title = stringResource(R.string.storage_volumes),
                subtitle = buildAnnotatedString {
                    append(pluralStringResource(R.plurals.storage_volume_count, storage.volumes.size, storage.volumes.size))
                    append(dot)
                    append(stringResource(R.string.storage_size_used, sizeText(storage.used)))
                },
                height = RowHeight,
                leadingCentreX = 38.15.dp,
                leadingCentreY = 40.3.dp,
                titleBaseline = 31.dp,
                subtitleBaseline = 54.dp,
                trailingCentreFromEnd = 19.75.dp,
                onClick = { onOpen(StorageSection.Volumes) },
                leading = { ArtIcon(DesignR.drawable.sol_ic_volumes, 57.dp, height = 52.dp) },
            )
            RowDivider()
            ListRow(
                title = stringResource(R.string.storage_drives),
                subtitle = buildAnnotatedString {
                    append(pluralStringResource(R.plurals.storage_drive_count, storage.drives.size, storage.drives.size))
                    append(dot)
                    if (drives == NasHealth.Healthy) {
                        append(stringResource(R.string.storage_drives_normal))
                    } else {
                        withStyle(SpanStyle(color = healthColour(drives))) { append(stringResource(R.string.storage_drives_check)) }
                    }
                },
                height = RowHeight,
                leadingCentreX = 41.15.dp,
                leadingCentreY = 40.9.dp,
                titleBaseline = 31.dp,
                subtitleBaseline = 55.dp,
                trailingCentreFromEnd = 19.75.dp,
                onClick = { onOpen(StorageSection.Drives) },
                leading = { ArtIcon(DesignR.drawable.sol_ic_drives, 59.dp, height = 55.dp) },
            )
            RowDivider()
            ListRow(
                title = stringResource(R.string.shares_title),
                subtitle = buildAnnotatedString {
                    when {
                        shares != null -> append(pluralStringResource(R.plurals.shares_count, shares.size, shares.size))
                        sharesFailed -> append(stringResource(R.string.shares_not_read))
                        else -> append(stringResource(R.string.shares_reading))
                    }
                },
                height = RowHeight,
                leadingCentreX = 39.dp,
                leadingCentreY = 41.dp,
                titleBaseline = 31.dp,
                subtitleBaseline = 55.dp,
                trailingCentreFromEnd = 19.75.dp,
                onClick = { onOpen(StorageSection.Shares) },
                leading = { ArtIcon(DesignR.drawable.sol_ic_files, 55.dp, height = 50.dp) },
            )
        }
    }
    Spacer(Modifier.height(16.dp))
}

/** Control Panel > External Devices: each drive plugged in, with Eject. */
@Composable
private fun ExternalDrives(drives: List<ExternalDrive>, working: Set<String>, onEject: (ExternalDrive) -> Unit) {
    val dot = stringResource(R.string.storage_separator)
    SectionLabel(stringResource(R.string.storage_external))
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        drives.forEach { drive ->
            val busy = drive.key in working
            ItemCard(
                art = DesignR.drawable.sol_ic_drives,
                title = drive.title,
                lines = listOfNotNull(
                    listOf(drive.product, sizeText(drive.sizeBytes)).filter { it.isNotBlank() }.joinToString(dot),
                    drive.share.ifEmpty { null }?.let { stringResource(R.string.storage_external_share, it) },
                ),
                status = null,
                busy = busy,
                onClick = {},
                pill = if (busy) null else stringResource(R.string.storage_eject) to { onEject(drive) },
            )
        }
    }
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun Pools(storage: NasStorage, working: Set<String>, onScrub: (StoragePool, String, Boolean) -> Unit) {
    if (storage.pools.isEmpty()) {
        MessageCard(stringResource(R.string.storage_no_pools))
        return
    }
    val dot = stringResource(R.string.storage_separator)
    storage.pools.forEach { pool ->
        val name = poolName(pool)
        val busy = pool.key in working
        val drives = pool.drives.mapNotNull { storage.drive(it)?.name }
            .ifEmpty { storage.drives.filter { it.pool == pool.id }.map { it.name } }
        ItemCard(
            art = DesignR.drawable.sol_ic_storage,
            title = name,
            lines = listOf(
                raidName(pool.raid) + dot + stringResource(R.string.storage_used_of, sizeText(pool.used), sizeText(pool.total)),
                drives.joinToString(", "),
                scrubLine(pool),
            ),
            status = statusWord(pool.status, pool.health) to (pool.health == NasHealth.Healthy),
            busy = busy || (pool.busy && pool.progress == null),
            onClick = {},
            pill = when {
                busy -> null
                pool.scrubbingRunning -> stringResource(R.string.storage_scrub_stop) to { onScrub(pool, name, false) }
                pool.canScrub && !pool.busy -> stringResource(R.string.storage_scrub) to { onScrub(pool, name, true) }
                else -> null
            },
            progress = pool.progress.takeIf { pool.busy },
        )
    }
}

@Composable
private fun Volumes(storage: NasStorage) {
    if (storage.volumes.isEmpty()) {
        MessageCard(stringResource(R.string.storage_no_volumes))
        return
    }
    val dot = stringResource(R.string.storage_separator)
    storage.volumes.forEach { volume ->
        val pool = storage.pool(volume.pool)
        ItemCard(
            art = DesignR.drawable.sol_ic_volumes,
            title = volumeName(volume),
            lines = listOf(
                listOfNotNull(volume.path.ifEmpty { null }, fileSystemName(volume.fileSystem), pool?.let { poolName(it) }).joinToString(dot),
                stringResource(R.string.storage_used_of_percent, sizeText(volume.used), sizeText(volume.total), percent(volume.used, volume.total)),
            ),
            status = statusWord(volume.status, volume.health) to (volume.health == NasHealth.Healthy),
            busy = volume.busy && volume.progress == null,
            onClick = {},
            progress = volume.progress.takeIf { volume.busy },
        )
    }
}

@Composable
private fun Drives(storage: NasStorage, working: Set<String>, onTest: (StorageDrive) -> Unit, onStop: (StorageDrive) -> Unit) {
    if (storage.drives.isEmpty()) {
        MessageCard(stringResource(R.string.storage_no_drives))
        return
    }
    val dot = stringResource(R.string.storage_separator)
    storage.drives.forEach { drive ->
        val busy = drive.key in working
        val pool = storage.pool(drive.pool)
        ItemCard(
            art = DesignR.drawable.sol_ic_drives,
            title = drive.name,
            lines = listOf(
                listOf(drive.model, sizeText(drive.size)).filter { it.isNotBlank() }.joinToString(dot),
                listOfNotNull(
                    drive.temperature?.let { stringResource(R.string.storage_temperature, it) },
                    listOf(drive.kind, stringResource(if (drive.ssd) R.string.storage_ssd else R.string.storage_hdd)).filter { it.isNotBlank() }.joinToString(" "),
                    pool?.let { poolName(it) } ?: stringResource(R.string.storage_no_pool).takeIf { drive.pool.isEmpty() },
                ).joinToString(dot),
                listOfNotNull(
                    drive.badSectors.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.storage_bad_sectors, it, it) },
                    drive.life?.let { stringResource(R.string.storage_life, it) },
                    stringResource(R.string.storage_testing).takeIf { drive.testing },
                ).joinToString(dot),
            ),
            status = statusWord(drive.status, drive.health) to (drive.health == NasHealth.Healthy),
            busy = busy || (drive.testing && drive.testProgress == null),
            onClick = {},
            pill = when {
                busy -> null
                drive.testing -> stringResource(R.string.storage_test_stop) to { onStop(drive) }
                drive.canTest -> stringResource(R.string.storage_test) to { onTest(drive) }
                else -> null
            },
            progress = drive.testProgress.takeIf { drive.testing },
        )
    }
}

@Composable
private fun poolName(pool: StoragePool): String = named(stringResource(R.string.storage_pool_name, pool.number), pool.description)

@Composable
internal fun volumeName(volume: StorageVolume): String = named(stringResource(R.string.storage_volume_name, volume.number), volume.description)

@Composable
private fun named(name: String, description: String): String =
    if (description.isBlank()) name else stringResource(R.string.storage_named, name, description)

/** DSM's RAID words as Storage Manager writes them. */
@Composable
private fun raidName(raid: String): String = when (raid) {
    "basic" -> stringResource(R.string.storage_raid_basic)
    "raid_linear" -> stringResource(R.string.storage_raid_jbod)
    "shr_without_disk_protect" -> stringResource(R.string.storage_raid_shr_unprotected)
    "shr_with_1_disk_protect", "shr" -> stringResource(R.string.storage_raid_shr)
    "shr_with_2_disk_protect", "shr_2" -> stringResource(R.string.storage_raid_shr2)
    else -> if (raid.startsWith("raid_")) stringResource(R.string.storage_raid, raid.removePrefix("raid_").uppercase(Locale.ROOT)) else humanised(raid)
}

private fun fileSystemName(fileSystem: String): String? = when (fileSystem) {
    "" -> null
    "btrfs" -> "Btrfs"
    else -> fileSystem
}

@Composable
private fun scrubLine(pool: StoragePool): String = when {
    pool.scrubbingRunning -> stringResource(R.string.storage_scrub_running)
    pool.lastScrub > 0 -> stringResource(R.string.storage_scrub_last, DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(pool.lastScrub * 1_000)))
    pool.canScrub -> stringResource(R.string.storage_scrub_never)
    else -> ""
}

/** DSM's word for a state; "normal" (or none) reads as the health it stands for. */
@Composable
private fun statusWord(status: String, health: NasHealth): String =
    if (status.isEmpty() || status.equals("normal", ignoreCase = true)) healthWord(health) else humanised(status)

@Composable
private fun healthWord(health: NasHealth): String = stringResource(
    when (health) {
        NasHealth.Healthy -> R.string.storage_healthy
        NasHealth.Warning -> R.string.storage_status_warning
        NasHealth.Critical -> R.string.storage_status_critical
    },
)

private fun healthColour(health: NasHealth): Color = when (health) {
    NasHealth.Healthy -> HealthyGreen
    NasHealth.Warning -> WarningAmber
    NasHealth.Critical -> CriticalRed
}

/** "data_scrubbing" as "Data scrubbing". */
private fun humanised(word: String): String = word.replace('_', ' ').trim().replaceFirstChar { it.titlecase(Locale.getDefault()) }

private fun percent(used: Long, total: Long): Int = if (total > 0) ((used * 100 + total / 2) / total).toInt().coerceIn(0, 100) else 0

/**
 * Health and usage in one card, all drawn by the page (no picture): Home's storage ring with the share
 * used, the health word in its colour, the space used of the total and the space free, then one line
 * on the state of the pools, the volumes and the drives.
 */
@Composable
private fun Summary(storage: NasStorage) {
    val health = storage.health
    val percent = percent(storage.used, storage.total)
    GlassCard {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                UsageRing(percent / 100f, RingDefaults.Storage, Modifier.size(112.dp), strokeWidth = 11.dp, glowRadius = 4.dp) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.storage_percent, percent), style = SolarisType.GaugeValue, color = SolarisColors.Ink)
                        Text(stringResource(R.string.storage_ring_used), style = SolarisType.CardLine, color = SolarisColors.InkSecondary)
                    }
                }
                Spacer(Modifier.width(18.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(9.dp).clip(CircleShape).background(healthColour(health)))
                        Spacer(Modifier.width(7.dp))
                        Text(healthWord(health), style = SolarisType.TileTitle, color = healthColour(health), maxLines = 1)
                    }
                    Spacer(Modifier.height(4.dp))
                    val (number, unit) = sizeParts(storage.used)
                    Text(
                        buildAnnotatedString {
                            append(number)
                            withStyle(SpanStyle(fontSize = SolarisType.MetricValue.fontSize * 0.6f)) {
                                append(" ")
                                append(stringResource(SizeUnits[unit]))
                            }
                        },
                        style = SolarisType.MetricValue,
                        color = SolarisColors.Ink,
                        maxLines = 1,
                    )
                    Text(
                        stringResource(R.string.storage_of, sizeText(storage.total)),
                        style = SolarisType.TileValue,
                        color = SolarisColors.InkSecondary,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.storage_free_size, sizeText((storage.total - storage.used).coerceAtLeast(0L))),
                        style = SolarisType.TileMeta,
                        color = SolarisColors.InkMuted,
                        maxLines = 1,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(SolarisColors.Divider.copy(alpha = 0.8f)))
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                ArtIcon(if (health == NasHealth.Healthy) DesignR.drawable.sol_ic_check_green else DesignR.drawable.sol_ic_warning, 22.dp)
                Spacer(Modifier.width(10.dp))
                Text(
                    stringResource(if (health == NasHealth.Healthy) R.string.storage_healthy_body else R.string.storage_attention_body),
                    style = SolarisType.RowBodySmall,
                    color = SolarisColors.InkSecondary,
                )
            }
        }
    }
}
