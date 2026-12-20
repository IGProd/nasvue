package com.igprod.solaris.feature.storage

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.igprod.solaris.core.designsystem.component.ActionPill
import com.igprod.solaris.core.designsystem.component.ActionSheet
import com.igprod.solaris.core.designsystem.component.ArtIcon
import com.igprod.solaris.core.designsystem.component.ConfirmDialog
import com.igprod.solaris.core.designsystem.component.GlassCard
import com.igprod.solaris.core.designsystem.component.ListRow
import com.igprod.solaris.core.designsystem.component.LoadingRows
import com.igprod.solaris.core.designsystem.component.MenuChoice
import com.igprod.solaris.core.designsystem.component.MessageCard
import com.igprod.solaris.core.designsystem.component.NoticeBar
import com.igprod.solaris.core.designsystem.component.ProgressLine
import com.igprod.solaris.core.designsystem.component.RowDivider
import com.igprod.solaris.core.designsystem.component.RowMore
import com.igprod.solaris.core.designsystem.component.SelectionBar
import com.igprod.solaris.core.designsystem.component.SelectionMark
import com.igprod.solaris.core.designsystem.component.SheetAction
import com.igprod.solaris.core.designsystem.component.SolarisChipTabs
import com.igprod.solaris.core.designsystem.component.SolarisFab
import com.igprod.solaris.core.designsystem.component.SolarisField
import com.igprod.solaris.core.designsystem.component.SolarisPage
import com.igprod.solaris.core.designsystem.format.sizeText
import com.igprod.solaris.core.designsystem.icon.SolarisIcons
import com.igprod.solaris.core.designsystem.layout.centreAt
import com.igprod.solaris.core.designsystem.layout.placeBaseline
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType
import com.igprod.solaris.core.designsystem.theme.frost
import com.igprod.solaris.core.designsystem.theme.themed
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.dsm.SEARCH_LIMIT
import com.igprod.solaris.core.model.NasFile
import com.igprod.solaris.core.model.ShareLink
import com.igprod.solaris.feature.storage.editor.EditorViewModel
import com.igprod.solaris.feature.storage.editor.TextEditorScreen
import com.igprod.solaris.feature.storage.editor.isTextName
import java.text.NumberFormat
import com.igprod.solaris.core.designsystem.R as DesignR

internal enum class FilesTab { Mine, Links, Favorites, Transfers }

/** What the Files screen asks for; the route turns each into a call of the view model, the transfers or the phone. */
internal interface FilesActions {
    fun open(folder: String?)
    fun up()
    fun refresh()
    fun more()
    fun view(file: NasFile)
    fun viewAsText(file: NasFile)
    fun openElsewhere(file: NasFile)
    fun download(file: NasFile)
    fun uploadFiles()
    fun uploadMedia()
    fun createFolder(name: String)
    fun rename(file: NasFile, name: String)
    fun delete(files: List<NasFile>)
    fun clip(files: List<NasFile>, move: Boolean)
    fun unclip()
    fun paste()
    fun share(file: NasFile)
    fun favorite(file: NasFile)
    fun unfavorite(path: String, name: String)
    fun loadLinks()
    fun loadFavorites()
    fun shareLink(link: ShareLink)
    fun copyLink(link: ShareLink)
    fun deleteLink(link: ShareLink)
    fun openTransfer(transfer: Transfer)
    fun cancelTransfer(transfer: Transfer)
    fun replaceTransfer(transfer: Transfer)
    fun clearTransfers()
    fun noticeShown()
    fun search(words: String)
    fun clearSearch()
    fun countSize(file: NasFile)
    fun sizeShown()
    fun compress(files: List<NasFile>, name: String)
    fun extract(file: NasFile, password: String?)
    fun lockedShown()
}

/** A question on the screen before something is changed on the NAS. */
private sealed interface Ask {
    data object NewFolder : Ask
    data class Rename(val file: NasFile) : Ask
    data class Delete(val files: List<NasFile>) : Ask
    data class DeleteLink(val link: ShareLink) : Ask
    data class Compress(val files: List<NasFile>) : Ask
}

/*
 * Geometry of the reference (sheet 1, fourth phone), from the bottom of the top bar: chips 17.5 dp
 * down, path strip 63 dp tall 17.5 dp under them, then 75.5 dp rows (title baseline 32.4 dp,
 * details baseline 56.6 dp, folder centred 48.4 dp from the start); the floating button sits
 * 119 dp above the navigation bar, 53.8 dp from the end.
 */
internal val FileRowHeight = 75.5.dp
internal val FileRowTextStart = 99.dp
internal val FileRowLine = SolarisType.RowBody.copy(fontSize = 16.sp, textGeometricTransform = TextGeometricTransform(0.95f))
private val PathText = SolarisType.RowBody.copy(fontSize = 17.sp, textGeometricTransform = TextGeometricTransform(0.95f))
private val TileName = SolarisType.RowTitle.copy(fontSize = 14.sp)
private val TileLine = SolarisType.RowBody.copy(fontSize = 12.sp)

@Composable
fun FilesRoute(contentPadding: PaddingValues, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val transfers = remember(context) { FileTransfers.get(context) }
    val viewModel: FilesViewModel = viewModel(factory = FilesViewModel.factory(NasRepository.get(context), transfers))
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val editor: EditorViewModel = viewModel(factory = EditorViewModel.factory(NasRepository.get(context)))
    val editing by editor.uiState.collectAsStateWithLifecycle()
    val moving by transfers.transfers.collectAsStateWithLifecycle()
    val folder by rememberUpdatedState(state.folder)

    val pickFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { picked ->
        folder?.let { if (picked.isNotEmpty()) transfers.upload(picked, it) }
    }
    val pickMedia = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { picked ->
        folder?.let { if (picked.isNotEmpty()) transfers.upload(picked, it) }
    }
    val saveAs = rememberLauncherForActivityResult(SaveDocument()) { document ->
        val file = viewModel.pendingSave
        viewModel.pendingSave = null
        if (document != null && file != null) transfers.download(file, document)
    }

    // A file fetched to be opened goes to a viewer while the screen is in front.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(transfers, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            transfers.readyToOpen.collect { ready ->
                if (!context.viewFile(ready)) viewModel.tell(FilesNotice(R.string.files_no_viewer, ready.name))
            }
        }
    }
    LaunchedEffect(viewModel, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.watch() }
    }
    LaunchedEffect(state.madeLink) {
        state.madeLink?.let { link ->
            context.shareText(link.url)
            viewModel.linkShown()
        }
    }

    val actions = remember(viewModel, transfers, context) {
        object : FilesActions {
            override fun open(folder: String?) = viewModel.open(folder)
            override fun up() = viewModel.up()
            override fun refresh() = viewModel.refresh()
            override fun more() = viewModel.more()
            override fun view(file: NasFile) = if (isTextName(file.name)) editor.open(file) else transfers.open(file)
            override fun viewAsText(file: NasFile) = editor.open(file)
            override fun openElsewhere(file: NasFile) = transfers.open(file)
            override fun download(file: NasFile) {
                viewModel.pendingSave = file
                val zip = file.folder
                saveAs.launch((if (zip) "${file.name}.zip" else file.name) to (if (zip) "application/zip" else mimeOf(file.name)))
            }
            override fun uploadFiles() = pickFiles.launch(arrayOf("*/*"))
            override fun uploadMedia() = pickMedia.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
            override fun createFolder(name: String) = viewModel.createFolder(name)
            override fun rename(file: NasFile, name: String) = viewModel.rename(file, name)
            override fun delete(files: List<NasFile>) = viewModel.delete(files)
            override fun clip(files: List<NasFile>, move: Boolean) = viewModel.clip(files, move)
            override fun unclip() = viewModel.unclip()
            override fun paste() = viewModel.paste()
            override fun share(file: NasFile) = viewModel.share(file)
            override fun favorite(file: NasFile) = viewModel.favorite(file)
            override fun unfavorite(path: String, name: String) = viewModel.unfavorite(path, name)
            override fun loadLinks() = viewModel.loadLinks()
            override fun loadFavorites() = viewModel.loadFavorites()
            override fun shareLink(link: ShareLink) = context.shareText(link.url)
            override fun copyLink(link: ShareLink) {
                context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(link.name, link.url))
                // Android 13 and later show their own confirmation.
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) viewModel.tell(FilesNotice(R.string.files_link_copied))
            }
            override fun deleteLink(link: ShareLink) = viewModel.deleteLink(link)
            override fun openTransfer(transfer: Transfer) {
                when {
                    transfer.local == null -> viewModel.tell(FilesNotice(R.string.files_gone_from_phone))
                    !context.viewFile(transfer) -> viewModel.tell(FilesNotice(R.string.files_no_viewer, transfer.name))
                }
            }
            override fun cancelTransfer(transfer: Transfer) = transfers.cancel(transfer.id)
            override fun replaceTransfer(transfer: Transfer) = transfers.replace(transfer.id)
            override fun clearTransfers() = transfers.clearFinished()
            override fun noticeShown() = viewModel.noticeShown()
            override fun search(words: String) = viewModel.search(words)
            override fun clearSearch() = viewModel.clearSearch()
            override fun countSize(file: NasFile) = viewModel.countSize(file)
            override fun sizeShown() = viewModel.sizeShown()
            override fun compress(files: List<NasFile>, name: String) = viewModel.compress(files, name)
            override fun extract(file: NasFile, password: String?) = viewModel.extract(file, password)
            override fun lockedShown() = viewModel.lockedShown()
        }
    }
    // The editor takes the screen over the folder, which keeps its tab, view and search for when it closes.
    val folderView = rememberSaveableStateHolder()
    if (editing.file != null) {
        TextEditorScreen(
            editor,
            contentPadding,
            onOpenElsewhere = { transfers.open(it) },
            onClose = {
                if (editing.wrote) viewModel.refresh()
                editor.close()
            },
            modifier = modifier,
        )
    } else {
        folderView.SaveableStateProvider("files") { FilesScreen(state, moving, contentPadding, onBack, actions, modifier) }
    }
}

@Composable
internal fun FilesScreen(
    state: FilesUiState,
    transfers: List<Transfer>,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    actions: FilesActions,
    modifier: Modifier = Modifier,
) {
    var tab by rememberSaveable { mutableIntStateOf(FilesTab.Mine.ordinal) }
    var grid by rememberSaveable { mutableStateOf(false) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var picked by remember { mutableStateOf<NasFile?>(null) }
    var pickedLink by remember { mutableStateOf<ShareLink?>(null) }
    var pickedTransfer by remember { mutableStateOf<Transfer?>(null) }
    var adding by remember { mutableStateOf(false) }
    var ask by remember { mutableStateOf<Ask?>(null) }
    val current = FilesTab.entries[tab]
    val inside = state.folder != null
    // Files chosen together (a long press starts it): inside a folder only, as shared folders are not changed here.
    var marked by remember(state.folder) { mutableStateOf(emptySet<String>()) }
    val shown = remember(state.files, query) {
        if (query.isBlank()) state.files else state.files.filter { it.name.contains(query.trim(), ignoreCase = true) }
    }
    val markedFiles = shown.filter { it.path in marked }
    val selecting = current == FilesTab.Mine && markedFiles.isNotEmpty()
    // The transfers pill or a transfer notification asked for the Transfers tab.
    val transfersAsked by FilesStart.transfersAsked.collectAsStateWithLifecycle()
    LaunchedEffect(transfersAsked) {
        if (transfersAsked && FilesStart.take()) tab = FilesTab.Transfers.ordinal
    }
    val showMine: (String?) -> Unit = { folder ->
        tab = FilesTab.Mine.ordinal
        query = ""
        actions.open(folder)
    }

    BackHandler(enabled = current == FilesTab.Mine && inside) { actions.up() }
    BackHandler(enabled = selecting) { marked = emptySet() }
    LaunchedEffect(current) {
        when (current) {
            FilesTab.Links -> if (state.links == null) actions.loadLinks()
            FilesTab.Favorites -> if (state.favorites == null) actions.loadFavorites()
            else -> Unit
        }
    }

    Box(modifier.fillMaxSize()) {
        SolarisPage(
            stringResource(R.string.files_title),
            onBack = { if (current == FilesTab.Mine && inside) actions.up() else onBack() },
            contentPadding = contentPadding,
            onSearch = if (current == FilesTab.Mine) {
                {
                    searching = !searching
                    if (!searching) {
                        query = ""
                        actions.clearSearch()
                    }
                }
            } else {
                null
            },
            menu = menuOf(current, inside, actions, onNewFolder = { ask = Ask.NewFolder }),
            floating = {
                if (selecting) {
                    SelectionBar(
                        count = markedFiles.size,
                        onClose = { marked = emptySet() },
                        onSelectAll = { marked = shown.map { it.path }.toSet() },
                        actions = buildList {
                            add(SheetAction(stringResource(R.string.files_bar_copy)) {
                                actions.clip(markedFiles, move = false)
                                marked = emptySet()
                            })
                            add(SheetAction(stringResource(R.string.files_bar_move)) {
                                actions.clip(markedFiles, move = true)
                                marked = emptySet()
                            })
                            add(SheetAction(stringResource(R.string.files_bar_zip)) { ask = Ask.Compress(markedFiles) })
                            add(SheetAction(stringResource(R.string.files_delete), danger = true) { ask = Ask.Delete(markedFiles) })
                            markedFiles.singleOrNull()?.let { one -> add(SheetAction(stringResource(R.string.files_bar_more)) { picked = one }) }
                        },
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
                    )
                } else if (current == FilesTab.Mine && inside && state.clip == null) {
                    SolarisFab(
                        onClick = { adding = true },
                        label = stringResource(R.string.files_upload),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = -(53.8.dp - 32.dp), y = -(119.dp - 32.dp)),
                    )
                }
            },
        ) {
            Spacer(Modifier.height(17.5.dp))
            if (searching && current == FilesTab.Mine) {
                SolarisField(
                    query,
                    {
                        query = it
                        if (it.isBlank()) actions.clearSearch()
                    },
                    label = stringResource(R.string.files_search),
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                    onDone = { actions.search(query) },
                )
                // The field filters what is listed; DSM searches the folders below, or every shared folder at the top.
                if (query.isNotBlank() && state.search?.words != query.trim()) {
                    ActionPill(
                        stringResource(if (inside) R.string.files_search_below else R.string.files_search_shares),
                        { actions.search(query) },
                        Modifier.padding(start = 16.dp, bottom = 14.dp),
                    )
                }
            }
            SolarisChipTabs(
                tabs = listOf(
                    stringResource(R.string.files_tab_mine),
                    stringResource(R.string.files_tab_links),
                    stringResource(R.string.files_tab_favorites),
                    stringResource(R.string.files_tab_transfers),
                ),
                selected = tab,
                onSelect = { tab = it },
                modifier = Modifier.padding(start = 11.dp, end = 11.5.dp),
            )
            Spacer(Modifier.height(17.5.dp))
            when (current) {
                FilesTab.Mine -> MineTab(
                    state,
                    query,
                    shown,
                    grid,
                    onGrid = { grid = it },
                    actions,
                    onPick = { picked = it },
                    onOpen = { query = "" },
                    marked = if (selecting) marked else emptySet(),
                    onMark = if (inside) ({ file -> marked = if (file.path in marked) marked - file.path else marked + file.path }) else null,
                )
                FilesTab.Links -> LinksTab(state, actions, onPick = { pickedLink = it })
                FilesTab.Favorites -> FavoritesTab(state, actions, onOpen = { showMine(it) })
                FilesTab.Transfers -> TransfersTab(transfers, onPick = { pickedTransfer = it })
            }
            Spacer(Modifier.height(120.dp))
        }
        NoticeBar(
            state.notice?.let { noticeText(it) },
            actions::noticeShown,
            Modifier.align(Alignment.BottomCenter).padding(bottom = contentPadding.calculateBottomPadding() + 12.dp),
        )
    }

    picked?.let { file ->
        val atRoot = state.folder == null
        ActionSheet(
            title = file.name,
            subtitle = fileLine(file).ifEmpty { null },
            leading = { ArtIcon(fileArt(file), 52.dp) },
            actions = fileActions(file, atRoot, favorite = state.favorites.orEmpty().any { it.path == file.path }, actions, ask = { ask = it }),
            onDismiss = { picked = null },
        )
    }
    pickedLink?.let { link ->
        ActionSheet(
            title = link.name,
            subtitle = link.url,
            leading = { ArtIcon(DesignR.drawable.sol_ic_share, 52.dp) },
            actions = listOf(
                SheetAction(stringResource(R.string.files_link_share)) { actions.shareLink(link) },
                SheetAction(stringResource(R.string.files_link_copy)) { actions.copyLink(link) },
                SheetAction(stringResource(R.string.files_link_show)) { showMine(link.path.substringBeforeLast('/').ifEmpty { null }) },
                SheetAction(stringResource(R.string.files_link_delete), danger = true) { ask = Ask.DeleteLink(link) },
            ),
            onDismiss = { pickedLink = null },
        )
    }
    pickedTransfer?.let { transfer ->
        ActionSheet(
            title = transfer.name,
            subtitle = transferLine(transfer),
            leading = { ArtIcon(transferArt(transfer), 52.dp) },
            actions = transferActions(transfer, actions, onShow = { showMine(it) }),
            onDismiss = { pickedTransfer = null },
        )
    }
    if (adding) {
        val folder = state.folder
        ActionSheet(
            title = stringResource(R.string.files_add_title, folder?.substringAfterLast('/').orEmpty()),
            actions = listOf(
                SheetAction(stringResource(R.string.files_upload_files)) { actions.uploadFiles() },
                SheetAction(stringResource(R.string.files_upload_media)) { actions.uploadMedia() },
                SheetAction(stringResource(R.string.files_new_folder)) { ask = Ask.NewFolder },
            ),
            onDismiss = { adding = false },
        )
    }
    when (val question = ask) {
        Ask.NewFolder -> NameDialog(
            title = stringResource(R.string.files_new_folder),
            confirm = stringResource(R.string.files_create),
            initial = "",
            onConfirm = {
                actions.createFolder(it)
                ask = null
            },
            onDismiss = { ask = null },
        )
        is Ask.Rename -> NameDialog(
            title = stringResource(R.string.files_rename_title, question.file.name),
            confirm = stringResource(R.string.files_rename),
            initial = question.file.name,
            onConfirm = {
                actions.rename(question.file, it)
                ask = null
            },
            onDismiss = { ask = null },
        )
        is Ask.Delete -> ConfirmDialog(
            title = question.files.singleOrNull()?.let { stringResource(R.string.files_delete_title, it.name) }
                ?: pluralStringResource(R.plurals.files_delete_many_title, question.files.size, question.files.size),
            body = stringResource(
                when {
                    question.files.size > 1 -> R.string.files_delete_many_body
                    question.files.first().folder -> R.string.files_delete_folder_body
                    else -> R.string.files_delete_file_body
                },
            ),
            confirm = stringResource(R.string.files_delete),
            dismiss = stringResource(DesignR.string.action_cancel),
            onConfirm = {
                actions.delete(question.files)
                marked = emptySet()
                ask = null
            },
            onDismiss = { ask = null },
            danger = true,
        )
        is Ask.DeleteLink -> ConfirmDialog(
            title = stringResource(R.string.files_link_delete_title, question.link.name),
            body = stringResource(R.string.files_link_delete_body),
            confirm = stringResource(R.string.files_delete),
            dismiss = stringResource(DesignR.string.action_cancel),
            onConfirm = {
                actions.deleteLink(question.link)
                ask = null
            },
            onDismiss = { ask = null },
            danger = true,
        )
        is Ask.Compress -> NameDialog(
            title = stringResource(R.string.files_compress),
            confirm = stringResource(R.string.files_compress_confirm),
            initial = zipName(question.files, state.folder, state.files),
            onConfirm = {
                actions.compress(question.files, it)
                marked = emptySet()
                ask = null
            },
            onDismiss = { ask = null },
        )
        null -> Unit
    }
    state.size?.let { count -> SizeDialog(count, actions) }
    state.locked?.let { locked -> PasswordDialog(locked, actions) }
}

/** What a folder holds, all levels down, once DSM has counted it; closing it stops a count still running. */
@Composable
private fun SizeDialog(count: SizeCount, actions: FilesActions) {
    val size = count.size
    val failure = count.failure
    ConfirmDialog(
        title = count.file.name,
        body = when {
            failure != null -> stringResource(R.string.files_size_failed, fileFailureText(failure))
            size == null -> stringResource(R.string.files_size_counting)
            else -> {
                val numbers = NumberFormat.getIntegerInstance()
                stringResource(
                    R.string.files_size_line,
                    sizeText(size.bytes),
                    pluralStringResource(R.plurals.files_size_files, size.files.pluralCount(), numbers.format(size.files)),
                    pluralStringResource(R.plurals.files_size_folders, size.folders.pluralCount(), numbers.format(size.folders)),
                )
            }
        },
        confirm = stringResource(R.string.shares_close),
        dismiss = null,
        onConfirm = actions::sizeShown,
        onDismiss = actions::sizeShown,
    )
}

private fun Long.pluralCount(): Int = coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

/** The password of a locked archive, asked when DSM refuses to extract it without one. */
@Composable
private fun PasswordDialog(locked: LockedArchive, actions: FilesActions) {
    var password by remember(locked) { mutableStateOf("") }
    val extract = { if (password.isNotEmpty()) actions.extract(locked.file, password) }
    ConfirmDialog(
        title = stringResource(R.string.files_password_title, locked.file.name),
        body = stringResource(if (locked.wrong) R.string.files_password_wrong else R.string.files_password_body),
        confirm = stringResource(R.string.files_extract_confirm),
        dismiss = stringResource(DesignR.string.action_cancel),
        onConfirm = extract,
        onDismiss = actions::lockedShown,
    ) {
        SolarisField(password, { password = it }, label = stringResource(R.string.files_password), password = true, onDone = extract)
    }
}

/** A free name for the zip of [files] in [folder]: the file's or the folder's name, numbered when [here] has it. */
internal fun zipName(files: List<NasFile>, folder: String?, here: List<NasFile>): String {
    val one = files.singleOrNull()
    val base = when {
        one == null -> folder?.substringAfterLast('/')?.ifEmpty { null } ?: files.first().name.substringBeforeLast('.')
        one.folder -> one.name
        else -> one.name.substringBeforeLast('.').ifEmpty { one.name }
    }
    val taken = here.map { it.name.lowercase() }.toSet()
    return generateSequence(1) { it + 1 }.map { n -> if (n == 1) "$base.zip" else "$base $n.zip" }.first { it.lowercase() !in taken }
}

@Composable
private fun menuOf(tab: FilesTab, inside: Boolean, actions: FilesActions, onNewFolder: () -> Unit): List<MenuChoice> = when (tab) {
    FilesTab.Mine -> buildList {
        add(MenuChoice(stringResource(R.string.files_refresh)) { actions.refresh() })
        if (inside) add(MenuChoice(stringResource(R.string.files_new_folder), onClick = onNewFolder))
    }
    FilesTab.Links -> listOf(MenuChoice(stringResource(R.string.files_refresh)) { actions.loadLinks() })
    FilesTab.Favorites -> listOf(MenuChoice(stringResource(R.string.files_refresh)) { actions.loadFavorites() })
    FilesTab.Transfers -> listOf(MenuChoice(stringResource(R.string.files_transfers_clear)) { actions.clearTransfers() })
}

/** My Files: the shared folders, or the folder opened, with what runs on the NAS for it. */
@Composable
private fun MineTab(
    state: FilesUiState,
    query: String,
    shown: List<NasFile>,
    grid: Boolean,
    onGrid: (Boolean) -> Unit,
    actions: FilesActions,
    onPick: (NasFile) -> Unit,
    onOpen: () -> Unit,
    marked: Set<String>,
    onMark: ((NasFile) -> Unit)?,
) {
    val folder = state.folder
    PathStrip(folder, grid, onGrid, onHome = { if (folder != null) actions.open(null) })
    state.clip?.let { clip ->
        val here = folder != null && clip.files.none { folder == it.path.substringBeforeLast('/') || folder == it.path || folder.startsWith(it.path + "/") }
        ClipCard(clip, here, actions)
    }
    state.tasks.forEach { TaskCard(it) }
    val selecting = marked.isNotEmpty()
    val open: (NasFile) -> Unit = { file ->
        if (file.folder) {
            onOpen()
            actions.open(file.path)
        } else {
            actions.view(file)
        }
    }
    Spacer(Modifier.height(8.dp))
    state.search?.let { search ->
        SearchResults(search, folder, open, onPick)
        return
    }
    when {
        state.loading && state.files.isEmpty() -> LoadingRows(stringResource(R.string.files_loading))
        state.failure != null && state.files.isEmpty() ->
            MessageCard(fileFailureText(state.failure), action = stringResource(DesignR.string.action_retry), onAction = actions::refresh)
        state.files.isEmpty() -> MessageCard(stringResource(if (folder == null) R.string.files_no_shares else R.string.files_empty))
        shown.isEmpty() -> MessageCard(stringResource(R.string.files_none_found, query.trim()))
        grid -> FileGrid(shown, onOpen = { if (selecting && onMark != null) onMark(it) else open(it) }, onPick = onPick, marked = marked, onMark = onMark)
        else -> shown.forEachIndexed { index, file ->
            FileRow(
                file,
                onClick = { if (selecting && onMark != null) onMark(file) else open(file) },
                onMore = { onPick(file) },
                onLongClick = onMark?.let { mark -> { mark(file) } },
                mark = if (selecting) file.path in marked else null,
            )
            if (index < shown.lastIndex) RowDivider(Modifier.padding(horizontal = 4.dp))
        }
    }
    val left = state.total - state.files.size
    if (folder != null && left > 0 && state.files.isNotEmpty()) {
        Box(Modifier.fillMaxWidth().padding(top = 16.dp), contentAlignment = Alignment.Center) {
            if (state.loadingMore) {
                Text(stringResource(R.string.files_loading_more), style = SolarisType.CardLine, color = SolarisColors.InkMuted)
            } else {
                ActionPill(stringResource(R.string.files_show_more, NumberFormat.getIntegerInstance().format(left)), actions::more)
            }
        }
    }
}

/**
 * What a search of the NAS found, each entry with the folder it is in (from the folder searched, [folder]) and its size
 * or date, then how the search stands.
 */
@Composable
private fun SearchResults(search: FileSearch, folder: String?, onOpen: (NasFile) -> Unit, onPick: (NasFile) -> Unit) {
    val failure = search.failure
    when {
        failure != null && search.files.isEmpty() -> MessageCard(stringResource(R.string.files_search_failed, fileFailureText(failure)))
        search.files.isEmpty() && search.finished -> MessageCard(stringResource(R.string.files_search_none, search.words))
        search.files.isEmpty() -> LoadingRows(stringResource(R.string.files_searching))
        else -> search.files.forEachIndexed { index, file ->
            val parent = file.path.substringBeforeLast('/')
            val where = when {
                folder == null -> parent
                parent == folder -> folder.substringAfterLast('/')
                else -> parent.removePrefix("$folder/")
            }
            FileRow(
                file,
                onClick = { onOpen(file) },
                onMore = { onPick(file) },
                line = listOf(where, file.size?.let { sizeText(it) } ?: fileLine(file)).filter { it.isNotEmpty() }.joinToString(" · "),
            )
            if (index < search.files.lastIndex) RowDivider(Modifier.padding(horizontal = 4.dp))
        }
    }
    val state = when {
        search.files.isEmpty() -> null
        !search.finished -> stringResource(R.string.files_searching)
        search.files.size >= SEARCH_LIMIT -> stringResource(R.string.files_search_limit, NumberFormat.getIntegerInstance().format(SEARCH_LIMIT))
        else -> null
    }
    state?.let {
        Box(Modifier.fillMaxWidth().padding(top = 16.dp), contentAlignment = Alignment.Center) {
            Text(it, style = SolarisType.CardLine, color = SolarisColors.InkMuted)
        }
    }
}

@Composable
private fun FileRow(
    file: NasFile,
    onClick: () -> Unit,
    onMore: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    mark: Boolean? = null,
    line: String? = null,
) {
    val shown = line ?: fileLine(file)
    ListRow(
        title = file.name,
        subtitle = shown.takeIf { it.isNotEmpty() }?.let(::AnnotatedString),
        height = FileRowHeight,
        leadingCentreX = 48.4.dp,
        leadingCentreY = 40.dp,
        textStart = FileRowTextStart,
        titleBaseline = 32.4.dp,
        subtitleBaseline = 56.6.dp,
        subtitleStyle = FileRowLine,
        trailingCentreFromEnd = 27.5.dp,
        onClick = onClick,
        onLongClick = onLongClick,
        leading = { FileArtIcon(file) },
        trailing = {
            if (mark != null) SelectionMark(mark) else RowMore(onMore, stringResource(R.string.files_more, file.name))
        },
    )
}

/** The folder art of the reference is wider than tall; the other pictures are square. */
@Composable
internal fun FileArtIcon(file: NasFile, scale: Float = 1f) {
    if (file.folder) ArtIcon(fileArt(file), 59.dp * scale, height = 52.dp * scale) else ArtIcon(fileArt(file), 50.dp * scale)
}

/**
 * The grid view: three tiles a row; a long press chooses a tile (inside a folder, [onMark]) or opens its actions (the
 * shared folders).
 */
@Composable
private fun FileGrid(
    files: List<NasFile>,
    onOpen: (NasFile) -> Unit,
    onPick: (NasFile) -> Unit,
    marked: Set<String>,
    onMark: ((NasFile) -> Unit)?,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        files.chunked(GRID_COLUMNS).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { file ->
                    val more = stringResource(R.string.files_more, file.name)
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .combinedClickable(
                                onClick = { onOpen(file) },
                                onLongClick = { if (onMark != null) onMark(file) else onPick(file) },
                                onLongClickLabel = more,
                            )
                            .padding(horizontal = 6.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(Modifier.size(66.dp), contentAlignment = Alignment.Center) {
                            FileArtIcon(file, scale = 1.1f)
                            if (marked.isNotEmpty()) SelectionMark(file.path in marked, Modifier.align(Alignment.TopEnd))
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            file.name,
                            style = TileName,
                            color = SolarisColors.Ink,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                        Text(fileLine(file), style = TileLine, color = SolarisColors.InkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                repeat(GRID_COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

private const val GRID_COLUMNS = 3

/** Size and date of a file, date of a folder, free space of a shared folder. */
@Composable
internal fun fileLine(file: NasFile): String {
    val free = file.free
    val capacity = file.capacity
    if (free != null && capacity != null) return stringResource(R.string.files_free_of, sizeText(free), sizeText(capacity))
    val date = file.modified?.let {
        DateUtils.getRelativeTimeSpanString(it, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE).toString()
    }
    val size = file.size?.let { sizeText(it) }
    return when {
        size != null && date != null -> stringResource(R.string.files_line, size, date)
        else -> size ?: date.orEmpty()
    }
}

@Composable
private fun fileActions(
    file: NasFile,
    atRoot: Boolean,
    favorite: Boolean,
    actions: FilesActions,
    ask: (Ask) -> Unit,
): List<SheetAction> = buildList {
    add(SheetAction(stringResource(R.string.files_open)) { if (file.folder) actions.open(file.path) else actions.view(file) })
    if (!file.folder) {
        // A text file opens in Nasvue's editor; any other file can be read as text, and a text file in the phone's apps.
        if (isTextName(file.name)) {
            add(SheetAction(stringResource(R.string.files_open_elsewhere)) { actions.openElsewhere(file) })
        } else {
            add(SheetAction(stringResource(R.string.files_open_as_text)) { actions.viewAsText(file) })
        }
    }
    add(SheetAction(stringResource(if (file.folder) R.string.files_download_zip else R.string.files_download)) { actions.download(file) })
    add(SheetAction(stringResource(R.string.files_share_link)) { actions.share(file) })
    if (file.folder) {
        add(
            SheetAction(stringResource(if (favorite) R.string.files_unfavorite else R.string.files_favorite)) {
                if (favorite) actions.unfavorite(file.path, file.name) else actions.favorite(file)
            },
        )
        add(SheetAction(stringResource(R.string.files_size)) { actions.countSize(file) })
    }
    // Zips are made from the selection bar (a long press), for one file or many.
    if (!atRoot && canExtract(file)) add(SheetAction(stringResource(R.string.files_extract)) { actions.extract(file, null) })
    // Shared folders themselves are made, renamed and removed in Control Panel, not in File Station.
    if (!atRoot) {
        add(SheetAction(stringResource(R.string.files_rename)) { ask(Ask.Rename(file)) })
        add(SheetAction(stringResource(R.string.files_copy_to)) { actions.clip(listOf(file), move = false) })
        add(SheetAction(stringResource(R.string.files_move_to)) { actions.clip(listOf(file), move = true) })
        add(SheetAction(stringResource(R.string.files_delete), danger = true) { ask(Ask.Delete(listOf(file))) })
    }
}

/** Files picked to copy or move: the owner opens the folder they go to, then confirms. */
@Composable
private fun ClipCard(clip: Clip, here: Boolean, actions: FilesActions) {
    val name = clip.files.singleOrNull()?.name ?: clip.files.size.toString()
    GlassCard(Modifier.padding(top = 12.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text(
                stringResource(if (clip.move) R.string.files_clip_move else R.string.files_clip_copy, name),
                style = SolarisType.CardLine,
                color = SolarisColors.InkSecondary,
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (here) ActionPill(stringResource(if (clip.move) R.string.files_move_here else R.string.files_copy_here), actions::paste)
                ActionPill(stringResource(DesignR.string.action_cancel), actions::unclip)
            }
        }
    }
}

@Composable
private fun TaskCard(task: FileTask) {
    GlassCard(Modifier.padding(top = 10.dp)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(
                stringResource(
                    when (task.kind) {
                        TaskKind.Delete -> R.string.files_task_delete
                        TaskKind.Copy -> R.string.files_task_copy
                        TaskKind.Move -> R.string.files_task_move
                        TaskKind.Compress -> R.string.files_task_compress
                        TaskKind.Extract -> R.string.files_task_extract
                    },
                    task.label,
                ),
                style = SolarisType.CardLine,
                color = SolarisColors.InkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(10.dp))
            ProgressLine(task.progress)
        }
    }
}

/** A name to type: a new folder, or the new name of a file. */
@Composable
private fun NameDialog(title: String, confirm: String, initial: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(initial) }
    ConfirmDialog(
        title = title,
        body = null,
        confirm = confirm,
        dismiss = stringResource(DesignR.string.action_cancel),
        onConfirm = { if (name.isNotBlank()) onConfirm(name) },
        onDismiss = onDismiss,
    ) {
        SolarisField(name, { name = it }, label = stringResource(R.string.files_name), onDone = { if (name.isNotBlank()) onConfirm(name) })
    }
}

@Composable
private fun noticeText(notice: FilesNotice): String {
    val failure = notice.failure ?: return stringResource(notice.text, notice.subject)
    return stringResource(notice.text, notice.subject, fileFailureText(failure))
}

/** The strip under the chips: the shared folders button, the folder shown, grid and list switches. */
@Composable
private fun PathStrip(folder: String?, grid: Boolean, onGrid: (Boolean) -> Unit, onHome: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(63.dp)
            .background(Brush.verticalGradient(listOf(themed(Color(0xFFFCEDE6), Color(0xFF222529)), themed(Color(0xFFFBEBE3), Color(0xFF1E2126))))),
    ) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(frost(0.6f)))
        Box(
            Modifier
                .offset(x = 10.dp, y = 13.dp)
                .size(43.dp, 34.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(themed(Color(0xFFF2DFDA), Color(0xFF2E3135)))
                .clickable(role = Role.Button, onClick = onHome),
        ) {
            Icon(
                SolarisIcons.House,
                contentDescription = stringResource(R.string.files_home),
                tint = themed(Color(0xFF5A292A), Color(0xFFF2B59A)),
                modifier = Modifier.centreAt(22.7.dp, 16.1.dp).size(25.6.dp, 23.8.dp),
            )
        }
        Text(
            folder?.removePrefix("/")?.replace("/", " › ") ?: stringResource(R.string.files_home),
            style = PathText,
            color = SolarisColors.Ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(end = 112.dp).placeBaseline(x = 64.dp, baseline = 36.dp),
        )
        ViewSwitch(
            selected = grid,
            onClick = { onGrid(true) },
            label = stringResource(R.string.files_view_grid),
            modifier = Modifier.align(Alignment.TopEnd).offset(x = -63.dp, y = 13.5.dp),
        ) { tint -> Icon(SolarisIcons.Grid, null, tint = tint, modifier = Modifier.size(23.dp)) }
        ViewSwitch(
            selected = !grid,
            onClick = { onGrid(false) },
            label = stringResource(R.string.files_view_list),
            modifier = Modifier.align(Alignment.TopEnd).offset(x = -13.dp, y = 13.5.dp),
        ) { tint -> Icon(SolarisIcons.Menu, null, tint = tint, modifier = Modifier.size(19.5.dp, 15.5.dp)) }
    }
}

@Composable
private fun ViewSwitch(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    glyph: @Composable (Color) -> Unit,
) {
    val shape = RoundedCornerShape(11.dp)
    Box(
        modifier
            .size(40.dp, 33.5.dp)
            .clip(shape)
            .background(
                if (selected) {
                    Brush.verticalGradient(listOf(Color(0xFFFEA32D), Color(0xFFFA4E2E)))
                } else {
                    Brush.verticalGradient(listOf(themed(Color(0xFFF9E1D8), Color(0xFF2C2F34)), themed(Color(0xFFF5D9CD), Color(0xFF272A2E))))
                },
            )
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        glyph(if (selected) Color.White else themed(Color(0xFF3D1914), Color(0xFFF2D6CC)))
    }
}

/** Asks where to save a file; the name it suggests and its MIME type come with each launch. */
private class SaveDocument : ActivityResultContract<Pair<String, String>, Uri?>() {
    override fun createIntent(context: Context, input: Pair<String, String>): Intent =
        Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType(input.second)
            .putExtra(Intent.EXTRA_TITLE, input.first)

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? = intent?.data?.takeIf { resultCode == Activity.RESULT_OK }
}

/** Hands a file on the phone to an app that shows it; false when the phone has none. */
internal fun Context.viewFile(transfer: Transfer): Boolean {
    val local = transfer.local ?: return false
    val intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(local, mimeOf(transfer.name))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    return try {
        startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}

private fun Context.shareText(text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    startActivity(Intent.createChooser(send, null))
}
