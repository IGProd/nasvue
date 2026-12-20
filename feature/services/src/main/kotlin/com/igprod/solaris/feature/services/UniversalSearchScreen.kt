package com.igprod.solaris.feature.services

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.igprod.solaris.core.designsystem.component.ConfirmDialog
import com.igprod.solaris.core.designsystem.component.ItemCard
import com.igprod.solaris.core.designsystem.component.LoadingRows
import com.igprod.solaris.core.designsystem.component.MenuChoice
import com.igprod.solaris.core.designsystem.component.MessageCard
import com.igprod.solaris.core.designsystem.component.NoticeBar
import com.igprod.solaris.core.designsystem.component.SectionLabel
import com.igprod.solaris.core.designsystem.component.SolarisPage
import com.igprod.solaris.core.designsystem.component.failureText
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.model.Failure
import com.igprod.solaris.core.model.IndexedFolder
import com.igprod.solaris.core.model.SearchIndex
import com.igprod.solaris.core.designsystem.R as DesignR

@Composable
fun UniversalSearchRoute(
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onPackages: (() -> Unit)? = null,
    viewModel: UniversalSearchViewModel = viewModel(factory = UniversalSearchViewModel.factory(NasRepository.get(LocalContext.current))),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(viewModel, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.watch() }
    }
    UniversalSearchScreen(state, contentPadding, onBack, onPackages, viewModel, modifier)
}

@Composable
internal fun UniversalSearchScreen(
    state: UniversalSearchUiState,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onPackages: (() -> Unit)?,
    viewModel: UniversalSearchViewModel,
    modifier: Modifier = Modifier,
) {
    var asking by remember { mutableStateOf<IndexedFolder?>(null) }
    var askingAll by remember { mutableStateOf(false) }

    Box(modifier.fillMaxSize()) {
        SolarisPage(
            stringResource(R.string.indexing_title),
            onBack = onBack,
            contentPadding = contentPadding,
            menu = listOf(
                MenuChoice(stringResource(R.string.page_refresh)) { viewModel.load() },
            ),
        ) {
            val index = state.index
            when {
                index == null && state.failure == Failure.Missing -> MessageCard(
                    stringResource(R.string.indexing_missing),
                    action = onPackages?.let { stringResource(R.string.page_open_packages) },
                    onAction = { onPackages?.invoke() },
                )
                index == null && !state.loading && state.failure != null ->
                    MessageCard(failureText(state.failure), action = stringResource(DesignR.string.action_retry), onAction = viewModel::load)
                index == null -> LoadingRows(stringResource(R.string.indexing_loading))
                else -> {
                    val all = UniversalSearchViewModel.ALL in state.working
                    ItemCard(
                        art = DesignR.drawable.sol_ic_files,
                        title = statusTitle(index.status),
                        lines = listOf(pluralStringResource(R.plurals.indexing_folders, index.folders.size, index.folders.size)),
                        status = statusPill(index.status),
                        busy = all || index.indexing,
                        onClick = {},
                        pill = if (all || index.indexing || index.folders.isEmpty()) null else stringResource(R.string.indexing_all) to { askingAll = true },
                    )
                    SectionLabel(stringResource(R.string.indexing_folders_title))
                    Folders(index, state.working, onReindex = { asking = it })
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

    asking?.let { folder ->
        ConfirmDialog(
            title = stringResource(R.string.indexing_folder_title, folder.name),
            body = stringResource(R.string.indexing_body),
            confirm = stringResource(R.string.indexing_again),
            dismiss = stringResource(DesignR.string.action_cancel),
            onConfirm = {
                viewModel.reindex(folder)
                asking = null
            },
            onDismiss = { asking = null },
        )
    }
    if (askingAll) {
        ConfirmDialog(
            title = stringResource(R.string.indexing_all_title),
            body = stringResource(R.string.indexing_body),
            confirm = stringResource(R.string.indexing_all),
            dismiss = stringResource(DesignR.string.action_cancel),
            onConfirm = {
                viewModel.reindexAll()
                askingAll = false
            },
            onDismiss = { askingAll = false },
        )
    }
}

@Composable
private fun Folders(index: SearchIndex, working: Set<String>, onReindex: (IndexedFolder) -> Unit) {
    if (index.folders.isEmpty()) {
        MessageCard(stringResource(R.string.indexing_none))
        return
    }
    val separator = stringResource(R.string.page_separator)
    val all = UniversalSearchViewModel.ALL in working
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        index.folders.forEach { folder ->
            val busy = all || folder.path in working
            val reading = folder.status == "processing" || folder.status == "checking"
            ItemCard(
                art = DesignR.drawable.sol_ic_files,
                title = folder.name,
                lines = listOf(folder.path, kindsText(folder, separator)),
                status = folder.status.takeIf { it.isNotBlank() }?.let { statusPill(it) },
                busy = busy || reading,
                onClick = {},
                pill = if (busy || reading) null else stringResource(R.string.indexing_again) to { onReindex(folder) },
            )
        }
    }
}

/** What the folder's index holds besides file names, as DSM's folder settings choose it. */
@Composable
private fun kindsText(folder: IndexedFolder, separator: String): String {
    val kinds = listOfNotNull(
        stringResource(R.string.indexing_kind_documents).takeIf { folder.documents },
        stringResource(R.string.indexing_kind_photos).takeIf { folder.photos },
        stringResource(R.string.indexing_kind_music).takeIf { folder.music },
        stringResource(R.string.indexing_kind_videos).takeIf { folder.videos },
    )
    return if (kinds.isEmpty()) stringResource(R.string.indexing_kind_names) else kinds.joinToString(separator)
}

@Composable
private fun statusTitle(status: String): String = when (status) {
    "finished" -> stringResource(R.string.indexing_status_finished)
    "processing" -> stringResource(R.string.indexing_status_processing)
    "paused" -> stringResource(R.string.indexing_status_paused)
    "checking" -> stringResource(R.string.indexing_status_checking)
    "need_reindex" -> stringResource(R.string.indexing_status_need_reindex)
    "error" -> stringResource(R.string.indexing_status_error)
    else -> status.replace('_', ' ').replaceFirstChar { it.titlecase() }
}

/** A short word for an index or folder status; green when it is done or at work. */
@Composable
private fun statusPill(status: String): Pair<String, Boolean> = when (status) {
    "finished" -> stringResource(R.string.indexing_pill_finished) to true
    "processing" -> stringResource(R.string.indexing_pill_processing) to true
    "checking" -> stringResource(R.string.indexing_pill_checking) to true
    "paused" -> stringResource(R.string.indexing_pill_paused) to false
    "need_reindex" -> stringResource(R.string.indexing_pill_need_reindex) to false
    "error" -> stringResource(R.string.indexing_pill_error) to false
    else -> status.replace('_', ' ').replaceFirstChar { it.titlecase() } to false
}
