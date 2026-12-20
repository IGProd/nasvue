package com.igprod.solaris.feature.storage

import android.webkit.MimeTypeMap
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.igprod.solaris.core.designsystem.component.failureText
import com.igprod.solaris.core.dsm.WRONG_ARCHIVE_PASSWORD
import com.igprod.solaris.core.model.Failure
import com.igprod.solaris.core.model.NasFile
import com.igprod.solaris.core.designsystem.R as DesignR

private val Pictures = setOf(
    "jpg", "jpeg", "png", "gif", "webp", "heic", "heif", "avif", "bmp", "tif", "tiff", "svg",
    "raw", "dng", "cr2", "cr3", "nef", "arw", "orf", "rw2",
)
private val Videos = setOf("mp4", "m4v", "mkv", "mov", "avi", "wmv", "webm", "mts", "m2ts", "ts", "3gp", "flv", "mpg", "mpeg", "vob")
private val Sounds = setOf("mp3", "flac", "wav", "aac", "m4a", "ogg", "opus", "wma", "aif", "aiff", "alac", "ape", "dsf")
private val Archives = setOf("zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz", "zst", "iso", "dmg")

/** The archives File Station's Extract opens. */
private val Extractable = setOf("zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "tbz", "tbz2", "xz", "txz")

private val NasFile.extension: String get() = name.substringAfterLast('.', "").lowercase()

/** Whether File Station can extract [file]. */
internal fun canExtract(file: NasFile): Boolean = !file.folder && file.extension in Extractable

/** The picture of a file or folder in the lists: folders, then pictures, videos, sound, archives, documents. */
@DrawableRes
internal fun fileArt(file: NasFile): Int = when {
    file.folder -> DesignR.drawable.sol_ic_files
    file.extension in Pictures -> DesignR.drawable.sol_ic_photos
    file.extension in Videos -> DesignR.drawable.sol_ic_video
    file.extension in Sounds -> DesignR.drawable.sol_ic_music
    file.extension in Archives -> DesignR.drawable.sol_ic_archive
    else -> DesignR.drawable.sol_ic_document
}

/** The MIME type of a file by its name, for the phone's viewers and the save dialog. */
internal fun mimeOf(name: String): String =
    MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase()) ?: "application/octet-stream"

/** What went wrong with a file, in File Station's own terms when DSM gave one of its codes. */
@Composable
internal fun fileFailureText(failure: Failure): String = when (failure) {
    is Failure.Refused -> when (failure.code) {
        407 -> failureText(Failure.Denied)
        408 -> stringResource(R.string.files_error_gone)
        411 -> stringResource(R.string.files_error_read_only)
        414, 1003 -> stringResource(R.string.files_error_exists)
        415 -> stringResource(R.string.files_error_quota)
        416 -> stringResource(R.string.files_error_full)
        418, 419, 420, 1301 -> stringResource(R.string.files_error_name)
        421 -> stringResource(R.string.files_error_busy)
        1004 -> stringResource(R.string.files_error_kind)
        1006, 1007 -> stringResource(R.string.files_error_fat)
        1400, 1402, 1404 -> stringResource(R.string.files_error_archive)
        1401 -> stringResource(R.string.files_error_not_archive)
        WRONG_ARCHIVE_PASSWORD -> stringResource(R.string.files_password_wrong)
        2001 -> stringResource(R.string.files_error_too_many_links)
        else -> failureText(failure)
    }
    else -> failureText(failure)
}
