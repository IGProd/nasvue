package com.igprod.solaris.core.model

/** Synology Photos' two libraries: the signed-in account's own photos, and the Shared Space of the whole NAS. */
enum class PhotoSpace { Personal, Shared }

/**
 * A picture Synology Photos made: of a photo or video ([unitId], the thumbnail's own unit), or of a person's face
 * ([face]: [unitId] is then the person's id). [cacheKey] changes when the file does; [large] says the extra large
 * picture is ready.
 */
data class PhotoThumb(val unitId: Long, val cacheKey: String, val large: Boolean, val face: Boolean = false)

/** One photo or video of Synology Photos. */
data class PhotoItem(
    val id: Long,
    val name: String,
    val size: Long,
    /** When it was taken, seconds; Synology Photos keeps the camera's own clock time, written as if it were UTC. */
    val takenAt: Long,
    val video: Boolean,
    val width: Int,
    val height: Int,
    /** Null while Synology Photos has no picture of it yet. */
    val thumb: PhotoThumb?,
)

/** What a group of photos is in Synology Photos. */
enum class PhotoGroupKind { Album, Person, Place, Thing, Tag }

/** An album, a person, a place, a thing or a tag of Synology Photos, with its photo count and cover. */
data class PhotoGroup(
    val kind: PhotoGroupKind,
    val id: Long,
    val name: String,
    val count: Int,
    val cover: PhotoThumb?,
    /** An album shared with this account by someone else opens with its link's passphrase. */
    val passphrase: String? = null,
    /** An album someone shared with this account (shown with a badge). */
    val sharedWithMe: Boolean = false,
)

/** A folder of Synology Photos' folder view: [path] from the library's top ("/Trips/2024"). */
data class PhotoFolder(val id: Long, val path: String, val cover: PhotoThumb?) {
    val name: String get() = path.substringAfterLast('/').ifEmpty { path }
}
