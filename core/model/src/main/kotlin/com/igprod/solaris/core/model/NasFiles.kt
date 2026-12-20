package com.igprod.solaris.core.model

/** A file or folder on the NAS as File Station lists it; [path] starts at its shared folder ("/photo/2024"). */
data class NasFile(
    val path: String,
    val name: String,
    val folder: Boolean,
    /** Bytes, for a file. */
    val size: Long? = null,
    /** Last change, in epoch milliseconds. */
    val modified: Long? = null,
    /** For a shared folder: the bytes free on its volume, and the volume's size. */
    val free: Long? = null,
    val capacity: Long? = null,
)

/** Part of a folder: [files] in File Station's order (folders first, then by name), out of [total]. */
data class FolderPage(val files: List<NasFile>, val total: Int)

/** What a folder holds, all levels down, as File Station's Properties counts it. */
data class FolderSize(val bytes: Long, val files: Long, val folders: Long)

/** A link that hands a file or folder to whoever has it (File Station sharing). */
data class ShareLink(
    val id: String,
    val url: String,
    val path: String,
    val name: String,
    val folder: Boolean,
    /** When it stops working, as DSM writes it; null when it never does. */
    val expires: String?,
    val password: Boolean,
    /** False once DSM marks it expired or broken. */
    val valid: Boolean,
)

/** A folder kept in File Station's favorites; [broken] once the folder is gone. */
data class FavoriteFolder(val path: String, val name: String, val broken: Boolean)
