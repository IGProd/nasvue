package com.igprod.solaris.feature.storage

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.igprod.solaris.core.designsystem.component.ArtIcon
import com.igprod.solaris.core.designsystem.component.ListRow
import com.igprod.solaris.core.designsystem.component.LoadingRows
import com.igprod.solaris.core.designsystem.component.MessageCard
import com.igprod.solaris.core.designsystem.component.ProgressLine
import com.igprod.solaris.core.designsystem.component.RowDivider
import com.igprod.solaris.core.designsystem.component.RowMore
import com.igprod.solaris.core.designsystem.component.SheetAction
import com.igprod.solaris.core.designsystem.format.sizeText
import com.igprod.solaris.core.model.FavoriteFolder
import com.igprod.solaris.core.model.NasFile
import com.igprod.solaris.core.model.ShareLink
import com.igprod.solaris.core.designsystem.R as DesignR

/** One row of the Links, Favorites and Transfers lists, on the geometry of the folder rows. */
@Composable
private fun TabRow(title: String, line: String, @DrawableRes art: Int, onClick: () -> Unit, more: String) {
    ListRow(
        title = title,
        subtitle = line.takeIf { it.isNotEmpty() }?.let(::AnnotatedString),
        height = FileRowHeight,
        leadingCentreX = 48.4.dp,
        leadingCentreY = 40.dp,
        textStart = FileRowTextStart,
        titleBaseline = 32.4.dp,
        subtitleBaseline = 56.6.dp,
        subtitleStyle = FileRowLine,
        trailingCentreFromEnd = 27.5.dp,
        onClick = onClick,
        leading = { ArtIcon(art, 50.dp) },
        trailing = { RowMore(onClick, more) },
    )
}

/** The sharing links this account made. */
@Composable
internal fun LinksTab(state: FilesUiState, actions: FilesActions, onPick: (ShareLink) -> Unit) {
    val links = state.links
    when {
        links == null && state.linksFailure != null ->
            MessageCard(fileFailureText(state.linksFailure), action = stringResource(DesignR.string.action_retry), onAction = actions::loadLinks)
        links == null -> LoadingRows(stringResource(R.string.files_links_loading))
        links.isEmpty() -> MessageCard(stringResource(R.string.files_links_none))
        else -> links.forEachIndexed { index, link ->
            TabRow(link.name, linkLine(link), DesignR.drawable.sol_ic_share, onClick = { onPick(link) }, stringResource(R.string.files_more, link.name))
            if (index < links.lastIndex) RowDivider(Modifier.padding(horizontal = 4.dp))
        }
    }
}

@Composable
private fun linkLine(link: ShareLink): String {
    val expires = link.expires
    return when {
        !link.valid -> stringResource(R.string.files_link_expired)
        expires != null -> stringResource(R.string.files_link_expires, expires)
        link.password -> stringResource(R.string.files_line, link.url, stringResource(R.string.files_link_password))
        else -> link.url
    }
}

/** The favorite folders: a tap opens one in My Files. */
@Composable
internal fun FavoritesTab(state: FilesUiState, actions: FilesActions, onOpen: (String) -> Unit) {
    val favorites = state.favorites
    when {
        favorites == null && state.favoritesFailure != null ->
            MessageCard(fileFailureText(state.favoritesFailure), action = stringResource(DesignR.string.action_retry), onAction = actions::loadFavorites)
        favorites == null -> LoadingRows(stringResource(R.string.files_favorites_loading))
        favorites.isEmpty() -> MessageCard(stringResource(R.string.files_favorites_none))
        else -> favorites.forEachIndexed { index, favorite ->
            FavoriteRow(favorite, actions, onOpen)
            if (index < favorites.lastIndex) RowDivider(Modifier.padding(horizontal = 4.dp))
        }
    }
}

@Composable
private fun FavoriteRow(favorite: FavoriteFolder, actions: FilesActions, onOpen: (String) -> Unit) {
    ListRow(
        title = favorite.name,
        subtitle = AnnotatedString(if (favorite.broken) stringResource(R.string.files_favorite_broken) else favorite.path.removePrefix("/")),
        height = FileRowHeight,
        leadingCentreX = 48.4.dp,
        leadingCentreY = 40.dp,
        textStart = FileRowTextStart,
        titleBaseline = 32.4.dp,
        subtitleBaseline = 56.6.dp,
        subtitleStyle = FileRowLine,
        trailingCentreFromEnd = 27.5.dp,
        onClick = { if (!favorite.broken) onOpen(favorite.path) },
        leading = { FileArtIcon(NasFile(favorite.path, favorite.name, folder = true)) },
        trailing = {
            RowMore({ actions.unfavorite(favorite.path, favorite.name) }, stringResource(R.string.files_unfavorite))
        },
    )
}

/** Uploads and downloads, the newest first, with their progress. */
@Composable
internal fun TransfersTab(transfers: List<Transfer>, onPick: (Transfer) -> Unit) {
    if (transfers.isEmpty()) {
        MessageCard(stringResource(R.string.files_transfers_none))
        return
    }
    val newestFirst = transfers.asReversed()
    newestFirst.forEachIndexed { index, transfer ->
        Column {
            TabRow(
                transfer.name,
                transferLine(transfer),
                transferArt(transfer),
                onClick = { onPick(transfer) },
                stringResource(R.string.files_more, transfer.name),
            )
            if (transfer.state == TransferState.Running) {
                ProgressLine(transfer.fraction, Modifier.padding(start = FileRowTextStart, end = 24.dp, bottom = 12.dp))
            }
        }
        if (index < newestFirst.lastIndex) RowDivider(Modifier.padding(horizontal = 4.dp))
    }
}

/** How much of the file has come, 0..1, when its size is known. */
private val Transfer.fraction: Float?
    get() = size?.takeIf { it > 0 }?.let { (done.toFloat() / it).coerceIn(0f, 1f) }

@DrawableRes
internal fun transferArt(transfer: Transfer): Int =
    if (transfer.kind == TransferKind.Upload) DesignR.drawable.sol_ic_cloud_upload else DesignR.drawable.sol_ic_download_station

@Composable
internal fun transferLine(transfer: Transfer): String {
    val folder = transfer.nasPath.removePrefix("/").ifEmpty { "/" }
    val size = transfer.size
    val amount = if (size != null && size > 0) {
        stringResource(R.string.files_transfer_part, sizeText(transfer.done), sizeText(size))
    } else {
        sizeText(transfer.done)
    }
    return when (val state = transfer.state) {
        TransferState.Waiting -> stringResource(R.string.files_transfer_waiting)
        TransferState.Running ->
            if (transfer.kind == TransferKind.Upload) {
                stringResource(R.string.files_transfer_uploading, folder, amount)
            } else {
                stringResource(R.string.files_transfer_downloading, amount)
            }
        TransferState.Done -> when (transfer.kind) {
            TransferKind.Upload -> stringResource(R.string.files_transfer_uploaded, folder)
            TransferKind.Download -> stringResource(R.string.files_transfer_saved)
            TransferKind.Open -> stringResource(R.string.files_transfer_ready)
        }
        TransferState.Exists -> stringResource(R.string.files_transfer_exists, folder)
        is TransferState.Failed -> fileFailureText(state.failure)
        TransferState.Cancelled -> stringResource(R.string.files_transfer_cancelled)
    }
}

/** What the owner can do with a transfer: stop it, replace the NAS file, open what came, see where it went. */
@Composable
internal fun transferActions(transfer: Transfer, actions: FilesActions, onShow: (String) -> Unit): List<SheetAction> = buildList {
    when (transfer.state) {
        TransferState.Waiting, TransferState.Running ->
            add(SheetAction(stringResource(R.string.files_transfer_cancel), danger = true) { actions.cancelTransfer(transfer) })
        TransferState.Exists ->
            add(SheetAction(stringResource(R.string.files_transfer_replace), danger = true) { actions.replaceTransfer(transfer) })
        TransferState.Done ->
            if (transfer.kind != TransferKind.Upload) add(SheetAction(stringResource(R.string.files_open)) { actions.openTransfer(transfer) })
        else -> Unit
    }
    val folder = if (transfer.kind == TransferKind.Upload) transfer.nasPath else transfer.nasPath.substringBeforeLast('/')
    if (folder.isNotEmpty()) add(SheetAction(stringResource(R.string.files_link_show)) { onShow(folder) })
}
