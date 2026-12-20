package com.igprod.solaris.feature.photos

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.DateFormat
import android.webkit.MimeTypeMap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.igprod.solaris.core.designsystem.component.ArtIcon
import com.igprod.solaris.core.designsystem.component.ConfirmDialog
import com.igprod.solaris.core.designsystem.component.GlassCard
import com.igprod.solaris.core.designsystem.component.MessageCard
import com.igprod.solaris.core.designsystem.component.NoticeBar
import com.igprod.solaris.core.designsystem.component.PageHeaderHeight
import com.igprod.solaris.core.designsystem.component.RowChevron
import com.igprod.solaris.core.designsystem.component.ScreenMargin
import com.igprod.solaris.core.designsystem.component.SectionLabel
import com.igprod.solaris.core.designsystem.component.SelectionBar
import com.igprod.solaris.core.designsystem.component.SelectionMark
import com.igprod.solaris.core.designsystem.component.SheetAction
import com.igprod.solaris.core.designsystem.component.SolarisChipRow
import com.igprod.solaris.core.designsystem.component.SolarisChipTabs
import com.igprod.solaris.core.designsystem.component.SolarisTopBar
import com.igprod.solaris.core.designsystem.component.failureText
import com.igprod.solaris.core.designsystem.component.innerPage
import com.igprod.solaris.core.designsystem.icon.SolarisIcons
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.dsm.PHOTOS_NOT_ALLOWED
import com.igprod.solaris.core.dsm.PHOTOS_NO_HOME
import com.igprod.solaris.core.dsm.PHOTOS_NO_SHARED_SPACE
import com.igprod.solaris.core.dsm.PhotoSize
import com.igprod.solaris.core.model.Failure
import com.igprod.solaris.core.model.PhotoFolder
import com.igprod.solaris.core.model.PhotoGroup
import com.igprod.solaris.core.model.PhotoGroupKind
import com.igprod.solaris.core.model.PhotoItem
import com.igprod.solaris.core.model.PhotoSpace
import java.text.SimpleDateFormat
import java.util.Date
import java.util.TimeZone
import com.igprod.solaris.core.designsystem.R as DesignR

@Composable
fun PhotosRoute(
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onPackages: (() -> Unit)? = null,
    viewModel: PhotosViewModel = viewModel(
        factory = PhotosViewModel.factory(NasRepository.get(LocalContext.current), LocalContext.current),
    ),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(viewModel, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.watch() }
    }
    val inner = state.viewing != null || state.opened != null || (state.tab == PhotoTab.Folders && state.folder.path.size > 1)
    BackHandler(enabled = inner) { viewModel.back() }
    PhotosScreen(state, contentPadding, onBack, onPackages, viewModel, modifier)
}

@Composable
internal fun PhotosScreen(
    state: PhotosUiState,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onPackages: (() -> Unit)?,
    viewModel: PhotosViewModel,
    modifier: Modifier = Modifier,
) {
    val back = { if (!viewModel.back()) onBack() }
    val saveAs = rememberLauncherForActivityResult(SaveDocument()) { target ->
        val item = viewModel.pendingSave
        viewModel.pendingSave = null
        if (target != null && item != null) viewModel.save(item, target)
    }
    val saveInFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        val items = viewModel.pendingSaveAll
        viewModel.pendingSaveAll = null
        if (tree != null && items != null) viewModel.saveAll(items, tree)
    }
    var deleting by remember { mutableStateOf<List<PhotoItem>?>(null) }
    val context = LocalContext.current
    LaunchedEffect(state.share) {
        state.share?.let { uris ->
            shareCopies(context, uris)
            viewModel.shareShown()
        }
    }
    Box(modifier.fillMaxSize().innerPage()) {
        val opened = state.opened
        val failure = state.failure
        val bottom = contentPadding.calculateBottomPadding()
        when {
            failure != null && state.features == null -> Frame(stringResource(R.string.photos_title), back, bottom) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Problem(failure, onRetry = viewModel::start, onPackages = onPackages)
                }
            }
            opened != null -> PhotoGrid(
                state = state,
                title = opened.name.ifEmpty { stringResource(R.string.photos_unnamed) },
                onBack = back,
                bottom = bottom,
                header = { item(span = { GridItemSpan(maxLineSpan) }) { GroupHeading(opened) } },
                viewModel = viewModel,
            )
            state.tab == PhotoTab.Folders -> PhotoGrid(
                state = state,
                title = stringResource(R.string.photos_title),
                onBack = back,
                bottom = bottom,
                top = true,
                header = { folderRows(state.folder.path, state.folder.folders, state.space, viewModel) },
                viewModel = viewModel,
            )
            state.tab in GroupTabs -> GroupGrid(state, back, bottom, viewModel)
            else -> PhotoGrid(state, stringResource(R.string.photos_title), back, bottom, viewModel, top = true)
        }
        state.viewing?.let { index ->
            PhotoViewer(
                state = state,
                start = index,
                onPage = viewModel::viewed,
                onClose = viewModel::closeViewer,
                onPlay = viewModel::playVideo,
                onSave = { item ->
                    viewModel.pendingSave = item
                    saveAs.launch(item.name to mimeOf(item.name))
                },
                onShare = { item -> viewModel.share(listOf(item)) },
                onDelete = { item -> deleting = listOf(item) },
                bottom = bottom,
            )
        }
        if (state.selected.isNotEmpty() && state.viewing == null) {
            SelectionBar(
                count = state.selected.size,
                onClose = viewModel::clearSelection,
                onSelectAll = viewModel::selectAll,
                actions = listOf(
                    SheetAction(stringResource(R.string.photos_share)) { viewModel.share(viewModel.selectedItems()) },
                    SheetAction(stringResource(R.string.photos_save_short)) {
                        viewModel.pendingSaveAll = viewModel.selectedItems()
                        saveInFolder.launch(null)
                    },
                    SheetAction(stringResource(R.string.photos_delete), danger = true) { deleting = viewModel.selectedItems() },
                ),
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = bottom + 12.dp),
            )
        }
        deleting?.let { items ->
            ConfirmDialog(
                title = if (items.size == 1) {
                    stringResource(if (items.first().video) R.string.photos_delete_video_title else R.string.photos_delete_photo_title)
                } else {
                    pluralStringResource(R.plurals.photos_delete_title, items.size, items.size)
                },
                body = stringResource(R.string.photos_delete_body),
                confirm = stringResource(R.string.photos_delete),
                dismiss = stringResource(DesignR.string.action_cancel),
                onConfirm = {
                    viewModel.delete(items)
                    deleting = null
                },
                onDismiss = { deleting = null },
                danger = true,
            )
        }
        NoticeBar(
            state.notice?.let { noticeText(it) },
            viewModel::noticeShown,
            Modifier.align(Alignment.BottomCenter).padding(bottom = bottom + 12.dp),
        )
    }
}

/** The page's grid: the top bar (and on the first level the space and category choices), then [content]. */
@Composable
private fun Frame(
    title: String,
    onBack: () -> Unit,
    bottom: androidx.compose.ui.unit.Dp,
    columns: GridCells = GridCells.Fixed(1),
    gridState: LazyGridState = rememberLazyGridState(),
    top: @Composable (() -> Unit)? = null,
    content: LazyGridScope.() -> Unit,
) {
    LazyVerticalGrid(
        columns = columns,
        state = gridState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = bottom + 96.dp),
        horizontalArrangement = Arrangement.spacedBy(TileGap),
        verticalArrangement = Arrangement.spacedBy(TileGap),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }, contentType = "header") {
            Column(Modifier.fillMaxWidth().statusBarsPadding()) {
                Spacer(Modifier.height(PageHeaderHeight - TopBarHeight))
                SolarisTopBar(title, onBack)
                top?.invoke()
            }
        }
        content()
    }
}

/** Personal or Shared Space (when this account has it), then the categories. */
@Composable
private fun Choices(state: PhotosUiState, viewModel: PhotosViewModel) {
    Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        if (state.features?.shared == true) {
            SolarisChipTabs(
                listOf(stringResource(R.string.photos_space_personal), stringResource(R.string.photos_space_shared)),
                selected = if (state.space == PhotoSpace.Shared) 1 else 0,
                onSelect = { viewModel.selectSpace(if (it == 1) PhotoSpace.Shared else PhotoSpace.Personal) },
                modifier = Modifier.padding(horizontal = ScreenMargin + 8.dp, vertical = 4.dp),
                equalWidths = true,
            )
        }
        val tabs = state.tabs
        SolarisChipRow(
            tabs.map { stringResource(it.label) },
            selected = tabs.indexOf(state.tab).coerceAtLeast(0),
            onSelect = { viewModel.selectTab(tabs[it]) },
        )
    }
}

/** A grid of photos with a heading for each day (Photos' own times: the camera's clock), paged as it scrolls. */
@Composable
private fun PhotoGrid(
    state: PhotosUiState,
    title: String,
    onBack: () -> Unit,
    bottom: androidx.compose.ui.unit.Dp,
    viewModel: PhotosViewModel,
    top: Boolean = false,
    header: LazyGridScope.() -> Unit = {},
) {
    val list = state.shown
    val days = state.tab != PhotoTab.Recent || state.opened != null
    val cells = rememberCells(list.items, days)
    val gridState = remember(state.space, state.tab, state.opened, state.folder.path.lastOrNull()) { LazyGridState() }
    val onMore by rememberUpdatedState(viewModel::more)
    LaunchedEffect(gridState) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index to gridState.layoutInfo.totalItemsCount }
            .collect { (last, total) -> if (last != null && last >= total - LOAD_AHEAD) onMore() }
    }
    Frame(title, onBack, bottom, GridCells.Adaptive(TileMin), gridState, top = if (top) ({ Choices(state, viewModel) }) else null) {
        header()
        when {
            list.items.isEmpty() && list.failure != null && !list.loading -> item(span = { GridItemSpan(maxLineSpan) }) {
                Problem(list.failure, onRetry = viewModel::refresh, onPackages = null)
            }
            list.items.isEmpty() && (list.loading || !list.read) -> items(SKELETON_TILES, contentType = { "skeleton" }) {
                Box(Modifier.aspectRatio(1f).background(SolarisColors.NeutralFill))
            }
            list.items.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                MessageCard(stringResource(emptyText(state)), Modifier.padding(horizontal = ScreenMargin, vertical = 8.dp))
            }
            else -> cells.forEach { cell ->
                when (cell) {
                    is Cell.Day -> item(key = "day${cell.day}", span = { GridItemSpan(maxLineSpan) }, contentType = "day") {
                        DayHeading(cell.day)
                    }
                    is Cell.Photo -> item(key = list.items[cell.index].id, contentType = "photo") {
                        val item = list.items[cell.index]
                        val selecting = state.selected.isNotEmpty()
                        PhotoTile(
                            state.space,
                            item,
                            mark = if (selecting) item.id in state.selected else null,
                            onClick = { if (selecting) viewModel.toggle(item) else viewModel.view(cell.index) },
                            onLongClick = { viewModel.toggle(item) },
                        )
                    }
                }
            }
        }
    }
}

private sealed interface Cell {
    data class Day(val day: Long) : Cell

    data class Photo(val index: Int) : Cell
}

/** The grid's cells: each photo, after its day's heading when the list is by date. */
@Composable
private fun rememberCells(items: List<PhotoItem>, days: Boolean): List<Cell> = remember(items, days) {
    buildList {
        var day = Long.MIN_VALUE
        items.forEachIndexed { index, item ->
            val itemDay = Math.floorDiv(item.takenAt, SECONDS_PER_DAY)
            if (days && itemDay != day) {
                day = itemDay
                add(Cell.Day(itemDay))
            }
            add(Cell.Photo(index))
        }
    }
}

@Composable
private fun DayHeading(day: Long) {
    Text(
        dayText(day),
        style = SolarisType.SectionLabel,
        color = SolarisColors.InkSecondary,
        modifier = Modifier.padding(start = ScreenMargin + 6.dp, end = ScreenMargin, top = 16.dp, bottom = 6.dp),
    )
}

/** Today, yesterday, a day of this year with its week day, or a day of another year. */
@Composable
private fun dayText(day: Long): String {
    val now = System.currentTimeMillis()
    val today = Math.floorDiv(now + TimeZone.getDefault().getOffset(now), MILLIS_PER_DAY)
    return when (day) {
        today -> stringResource(R.string.photos_today)
        today - 1 -> stringResource(R.string.photos_yesterday)
        else -> {
            val locale = LocalLocale.current.platformLocale
            val thisYear = utcYear(today * MILLIS_PER_DAY) == utcYear(day * MILLIS_PER_DAY)
            val pattern = DateFormat.getBestDateTimePattern(locale, if (thisYear) "EEEdMMM" else "EEEdMMMyyyy")
            SimpleDateFormat(pattern, locale).apply { timeZone = UTC }.format(Date(day * MILLIS_PER_DAY))
        }
    }
}

private fun utcYear(millis: Long): Int = java.util.Calendar.getInstance(UTC).apply { timeInMillis = millis }.get(java.util.Calendar.YEAR)

/** A photo of the grid; a long press chooses it, and while photos are chosen [mark] shows whether it is. */
@Composable
private fun PhotoTile(space: PhotoSpace, item: PhotoItem, mark: Boolean?, onClick: () -> Unit, onLongClick: () -> Unit) {
    val inset by animateDpAsState(if (mark == true) 10.dp else 0.dp, label = "chosen")
    Box(
        Modifier
            .aspectRatio(1f)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .semantics {
                contentDescription = item.name
                if (mark != null) selected = mark
            },
    ) {
        // A chosen photo draws smaller, with round corners, its video mark with it.
        Box(Modifier.fillMaxSize().padding(inset).clip(RoundedCornerShape(inset))) {
            PhotoPicture(space, item.thumb, PhotoSize.Medium, Modifier.fillMaxSize())
            if (item.video) {
                Box(
                    Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(28.dp)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.45f)))),
                )
                Icon(SolarisIcons.Play, stringResource(R.string.photos_video), tint = Color.White, modifier = Modifier.align(Alignment.BottomStart).padding(6.dp).size(14.dp))
            }
        }
        if (mark != null) SelectionMark(mark, Modifier.align(Alignment.TopStart).padding(6.dp))
    }
}

/** Albums, people, places, things or tags of the space shown. */
@Composable
private fun GroupGrid(state: PhotosUiState, onBack: () -> Unit, bottom: androidx.compose.ui.unit.Dp, viewModel: PhotosViewModel) {
    val list = state.groups[state.tab] ?: GroupList()
    val people = state.tab == PhotoTab.People
    val gridState = remember(state.space, state.tab) { LazyGridState() }
    val onMore by rememberUpdatedState(viewModel::moreGroups)
    LaunchedEffect(gridState) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index to gridState.layoutInfo.totalItemsCount }
            .collect { (last, total) -> if (last != null && last >= total - LOAD_AHEAD) onMore() }
    }
    val columns = GridCells.Adaptive(if (people) PersonMin else CardMin)
    Frame(stringResource(R.string.photos_title), onBack, bottom, columns, gridState, top = { Choices(state, viewModel) }) {
        when {
            list.groups.isEmpty() && list.sharedWithMe.isEmpty() && list.failure != null && !list.loading ->
                item(span = { GridItemSpan(maxLineSpan) }) { Problem(list.failure, onRetry = viewModel::refresh, onPackages = null) }
            list.groups.isEmpty() && list.sharedWithMe.isEmpty() && (list.loading || !list.read) -> items(SKELETON_CARDS, contentType = { "skeleton" }) {
                GroupSkeleton(round = people)
            }
            list.groups.isEmpty() && list.sharedWithMe.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                MessageCard(stringResource(emptyText(state)), Modifier.padding(horizontal = ScreenMargin, vertical = 8.dp))
            }
            else -> {
                if (list.sharedWithMe.isNotEmpty() && list.groups.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) { SectionLabel(stringResource(R.string.photos_my_albums)) }
                }
                itemsIndexed(list.groups, key = { _, group -> "g${group.id}" }) { _, group ->
                    if (people) PersonCard(state.space, group) { viewModel.open(group) } else GroupCard(state.space, group) { viewModel.open(group) }
                }
                if (list.sharedWithMe.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) { SectionLabel(stringResource(R.string.photos_shared_with_me)) }
                    itemsIndexed(list.sharedWithMe, key = { _, group -> "s${group.id}" }) { _, group ->
                        GroupCard(state.space, group) { viewModel.open(group) }
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupCard(space: PhotoSpace, group: PhotoGroup, onClick: () -> Unit) {
    Column(
        Modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 6.dp),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(18.dp))) {
            if (group.cover != null) {
                PhotoPicture(space, group.cover, PhotoSize.Medium, Modifier.fillMaxSize())
            } else {
                Box(Modifier.fillMaxSize().background(SolarisColors.NeutralFill), contentAlignment = Alignment.Center) {
                    ArtIcon(if (group.kind == PhotoGroupKind.Tag) DesignR.drawable.sol_ic_layers_orange else DesignR.drawable.sol_ic_photos, 44.dp)
                }
            }
        }
        Text(
            group.name.ifEmpty { stringResource(R.string.photos_unnamed) },
            style = SolarisType.RowTitleSmall,
            color = SolarisColors.Ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 4.dp, top = 8.dp),
        )
        Text(countText(group.count), style = SolarisType.RowMeta, color = SolarisColors.InkMuted, modifier = Modifier.padding(start = 4.dp, top = 1.dp))
    }
}

@Composable
private fun PersonCard(space: PhotoSpace, group: PhotoGroup, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PhotoPicture(space, group.cover, PhotoSize.Small, Modifier.size(FaceSize).clip(CircleShape))
        Text(
            group.name.ifEmpty { stringResource(R.string.photos_unnamed) },
            style = SolarisType.RowTitleSmall,
            color = if (group.name.isEmpty()) SolarisColors.InkMuted else SolarisColors.Ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp),
        )
        Text(countText(group.count), style = SolarisType.RowMeta, color = SolarisColors.InkMuted)
    }
}

@Composable
private fun GroupSkeleton(round: Boolean) {
    Column(Modifier.padding(6.dp), horizontalAlignment = if (round) Alignment.CenterHorizontally else Alignment.Start) {
        Box(
            (if (round) Modifier.size(FaceSize).clip(CircleShape) else Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(18.dp)))
                .background(SolarisColors.NeutralFill),
        )
        Box(Modifier.padding(top = 10.dp).width(72.dp).height(10.dp).clip(RoundedCornerShape(5.dp)).background(SolarisColors.NeutralFill))
    }
}

/** An opened album, person, place, thing or tag: its photo count above its photos. */
@Composable
private fun GroupHeading(group: PhotoGroup) {
    Text(
        countText(group.count),
        style = SolarisType.RowMeta,
        color = SolarisColors.InkMuted,
        modifier = Modifier.padding(start = ScreenMargin + 6.dp, top = 2.dp, bottom = 8.dp),
    )
}

/** The folder view's path and the folders inside the one shown, as rows above its photos. */
private fun LazyGridScope.folderRows(path: List<PhotoFolder>, folders: List<PhotoFolder>, space: PhotoSpace, viewModel: PhotosViewModel) {
    item(span = { GridItemSpan(maxLineSpan) }) {
        val names = path.drop(1).map { it.name }
        SectionLabel((listOf(stringResource(R.string.photos_folders_top)) + names).joinToString("  ›  "))
    }
    folders.forEach { folder ->
        item(key = "f${folder.id}", span = { GridItemSpan(maxLineSpan) }, contentType = "folder") {
            FolderRow(space, folder) { viewModel.openFolder(folder) }
        }
    }
}

@Composable
private fun FolderRow(space: PhotoSpace, folder: PhotoFolder, onClick: () -> Unit) {
    GlassCard(Modifier.padding(horizontal = ScreenMargin, vertical = 3.dp).clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick)) {
        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(46.dp).clip(RoundedCornerShape(12.dp))) {
                if (folder.cover != null) {
                    PhotoPicture(space, folder.cover, PhotoSize.Small, Modifier.fillMaxSize())
                } else {
                    Box(Modifier.fillMaxSize().background(SolarisColors.NeutralFill), contentAlignment = Alignment.Center) {
                        ArtIcon(DesignR.drawable.sol_ic_files, 30.dp)
                    }
                }
            }
            Text(
                folder.name,
                style = SolarisType.RowTitle,
                color = SolarisColors.Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
            )
            RowChevron()
        }
    }
}

/** Why the page shows nothing: Photos' own reasons in its words, else the app's. */
@Composable
private fun Problem(failure: Failure, onRetry: () -> Unit, onPackages: (() -> Unit)?) {
    val modifier = Modifier.padding(horizontal = ScreenMargin, vertical = 8.dp)
    when {
        failure == Failure.Missing -> MessageCard(
            stringResource(R.string.photos_missing),
            modifier,
            action = onPackages?.let { stringResource(R.string.photos_open_packages) },
            onAction = { onPackages?.invoke() },
        )
        failure is Failure.Refused && failure.code == PHOTOS_NOT_ALLOWED -> MessageCard(stringResource(R.string.photos_not_allowed), modifier)
        failure is Failure.Refused && failure.code == PHOTOS_NO_HOME -> MessageCard(stringResource(R.string.photos_no_home), modifier)
        failure is Failure.Refused && failure.code == PHOTOS_NO_SHARED_SPACE -> MessageCard(stringResource(R.string.photos_no_shared_space), modifier)
        else -> MessageCard(failureText(failure), modifier, action = stringResource(DesignR.string.action_retry), onAction = onRetry)
    }
}

private fun emptyText(state: PhotosUiState): Int = when {
    state.opened != null -> R.string.photos_none
    else -> when (state.tab) {
        PhotoTab.Videos -> R.string.photos_none_videos
        PhotoTab.Favorites -> R.string.photos_none_favorites
        PhotoTab.Albums -> R.string.photos_none_albums
        PhotoTab.People -> R.string.photos_none_people
        PhotoTab.Places -> R.string.photos_none_places
        PhotoTab.Things -> R.string.photos_none_things
        PhotoTab.Tags -> R.string.photos_none_tags
        PhotoTab.Folders -> R.string.photos_none_folder
        else -> R.string.photos_none
    }
}

@Composable
private fun countText(count: Int): String =
    pluralStringResource(R.plurals.photos_count, count, count)

@Composable
private fun noticeText(notice: PhotosNotice): String {
    val text = stringResource(notice.text, notice.name)
    return notice.failure?.let { "$text: ${failureText(it)}" } ?: text
}

private val PhotoTab.label: Int
    get() = when (this) {
        PhotoTab.Photos -> R.string.photos_tab_photos
        PhotoTab.Albums -> R.string.photos_tab_albums
        PhotoTab.People -> R.string.photos_tab_people
        PhotoTab.Places -> R.string.photos_tab_places
        PhotoTab.Things -> R.string.photos_tab_things
        PhotoTab.Tags -> R.string.photos_tab_tags
        PhotoTab.Folders -> R.string.photos_tab_folders
        PhotoTab.Videos -> R.string.photos_tab_videos
        PhotoTab.Recent -> R.string.photos_tab_recent
        PhotoTab.Favorites -> R.string.photos_tab_favorites
    }

private val GroupTabs = setOf(PhotoTab.Albums, PhotoTab.People, PhotoTab.Places, PhotoTab.Things, PhotoTab.Tags)

/** Android's "save as": the owner picks where a photo's original goes. */
private class SaveDocument : ActivityResultContract<Pair<String, String>, Uri?>() {
    override fun createIntent(context: Context, input: Pair<String, String>): Intent =
        Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType(input.second)
            .putExtra(Intent.EXTRA_TITLE, input.first)

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? = intent?.data?.takeIf { resultCode == Activity.RESULT_OK }
}

/** Hands the copies at [uris] to the app the owner picks: one with its own type, several as photos, videos or files. */
private fun shareCopies(context: Context, uris: List<Uri>) {
    if (uris.isEmpty()) return
    val types = uris.map { context.contentResolver.getType(it) ?: "*/*" }.distinct()
    val type = types.singleOrNull() ?: types.map { it.substringBefore('/') }.distinct().singleOrNull()?.let { "$it/*" } ?: "*/*"
    val send = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.first())
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
    }
    send.setType(type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(null, uris.first()).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
    context.startActivity(Intent.createChooser(send, null))
}

internal fun mimeOf(name: String): String =
    MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase()) ?: "application/octet-stream"

private val UTC: TimeZone = TimeZone.getTimeZone("UTC")
private const val SECONDS_PER_DAY = 86_400L
private const val MILLIS_PER_DAY = 86_400_000L

/** Height of [SolarisTopBar], under the page header's top margin. */
private val TopBarHeight = 48.dp
private val TileGap = 2.dp
private val TileMin = 86.dp
private val CardMin = 150.dp
private val PersonMin = 100.dp
private val FaceSize = 84.dp

/** The next page is asked for this many cells before the end of the grid. */
private const val LOAD_AHEAD = 40
private const val SKELETON_TILES = 24
private const val SKELETON_CARDS = 6
