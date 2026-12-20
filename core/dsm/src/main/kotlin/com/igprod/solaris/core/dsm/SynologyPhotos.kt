package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.PhotoFolder
import com.igprod.solaris.core.model.PhotoGroup
import com.igprod.solaris.core.model.PhotoGroupKind
import com.igprod.solaris.core.model.PhotoItem
import com.igprod.solaris.core.model.PhotoSpace
import com.igprod.solaris.core.model.PhotoThumb
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStream

// Synology Photos' calls, as its web client sends them: values JSON-encoded, each call at the lowest version that has
// what it sends (a newer one only where the feature needs it), checked against real NASes by the mcp-synology Photos
// spec (Photos 1.3.4 and 1.9.1). The Personal Space answers under SYNO.Foto, the Shared Space under SYNO.FotoTeam,
// with the same methods; albums are personal only.

/** How Synology Photos sizes its pictures of a photo: small (grid), medium, extra large (viewer). */
enum class PhotoSize(val key: String) { Small("sm"), Medium("m"), Large("xl") }

/** What a page of photos shows: every photo, a kind of photos, a group or a folder. */
sealed interface PhotoSet {
    /** The whole library, newest first (Photos' timeline). */
    data object All : PhotoSet

    data object Videos : PhotoSet

    /** Newest additions to the library, in the order Photos indexed them. */
    data object Recent : PhotoSet

    /** Hearted photos; Photos 1.9.1 and later. */
    data object Favorites : PhotoSet

    data class Group(val group: PhotoGroup) : PhotoSet

    data class Folder(val id: Long) : PhotoSet
}

/** The categories of Synology Photos this NAS offers in [space], read from the APIs it lists. */
data class PhotoFeatures(
    val installed: Boolean,
    val shared: Boolean,
    val albums: Boolean,
    val people: Boolean,
    val places: Boolean,
    val things: Boolean,
    val tags: Boolean,
    val folders: Boolean,
    val recent: Boolean,
    val favorites: Boolean,
)

/** Synology Photos' code for "Shared Space is off, or this account has no access to it". */
const val PHOTOS_NO_SHARED_SPACE = 801

/** Synology Photos' code for "this account may not use Synology Photos" (Control Panel > Application Privileges). */
const val PHOTOS_NOT_ALLOWED = 160

/** Synology Photos' code for "no personal space: the user home service is off". */
const val PHOTOS_NO_HOME = 602

private const val ITEM = "Browse.Item"
private const val ITEM_VERSION = 2

/** Browse.Item's version with favorites and things (Photos 1.9.1). */
private const val ITEM_FAVORITES = 7
private val ItemExtras = listOf("thumbnail", "resolution")
private val CoverExtras = listOf("thumbnail")

private fun PhotoSpace.api(name: String) = (if (this == PhotoSpace.Shared) "SYNO.FotoTeam." else "SYNO.Foto.") + name

/** A value as Photos reads it: JSON, strings quoted, whatever the NAS lists as the API's format. */
private fun json(value: Any): RawParam = RawParam(
    when (value) {
        is String -> JSONObject.quote(value)
        is Collection<*> -> JSONArray(value).toString()
        else -> value.toString()
    },
)

private suspend fun DsmClient.photoCall(api: String, method: String, version: Int, params: Map<String, Any>): JSONObject =
    call(api, method, version, params.mapValues { (_, value) -> json(value) })

/** What Synology Photos offers here; Shared Space only when the NAS has it (the account's access shows on first read). */
suspend fun DsmClient.photoFeatures(space: PhotoSpace): PhotoFeatures {
    val offered = apis()
    fun has(api: String, version: Int = 1) = offered[space.api(api)]?.let { version in it.minVersion..it.maxVersion } == true
    val newestItem = offered[space.api(ITEM)]?.maxVersion ?: 0
    return PhotoFeatures(
        installed = has(ITEM, ITEM_VERSION),
        shared = offered["SYNO.FotoTeam.$ITEM"]?.let { ITEM_VERSION in it.minVersion..it.maxVersion } == true,
        albums = space == PhotoSpace.Personal && has("Browse.Album", 2),
        people = has("Browse.Person"),
        places = has("Browse.Geocoding"),
        things = has("Browse.Concept", 2) && newestItem >= ITEM_FAVORITES,
        tags = has("Browse.GeneralTag"),
        folders = has("Browse.Folder", 2),
        recent = has("Browse.RecentlyAdded"),
        favorites = newestItem >= ITEM_FAVORITES,
    )
}

/**
 * A page of [set]'s photos and videos from [offset]: Item.list where the web client's own view uses it (a folder,
 * an album, a place, a thing), list_with_filter for the rest, the one that keeps the newest-first order there.
 * The page is as long as the NAS sent; [PhotoPage.next] is where the next one starts.
 */
suspend fun DsmClient.photos(space: PhotoSpace, set: PhotoSet, offset: Int, limit: Int): PhotoPage {
    val newest = mapOf("sort_by" to "takentime", "sort_direction" to "desc")
    val page = mapOf("offset" to offset, "limit" to limit, "additional" to ItemExtras)
    val api = space.api(ITEM)
    val answer = when (set) {
        PhotoSet.All -> photoCall(api, "list_with_filter", ITEM_VERSION, page + newest)
        // Photos' type filter: -1 photos, -2 videos.
        PhotoSet.Videos -> photoCall(api, "list_with_filter", ITEM_VERSION, page + newest + ("item_type" to listOf(-2)))
        PhotoSet.Favorites -> photoCall(api, "list_with_filter", ITEM_FAVORITES, page + newest + ("favorite" to listOf(true)))
        PhotoSet.Recent -> photoCall(space.api("Browse.RecentlyAdded"), "list", 1, page)
        is PhotoSet.Folder -> photoCall(api, "list", ITEM_VERSION, page + newest + ("folder_id" to set.id))
        is PhotoSet.Group -> {
            val group = set.group
            when (group.kind) {
                PhotoGroupKind.Album -> {
                    val album = group.passphrase?.let { "passphrase" to it } ?: ("album_id" to group.id)
                    photoCall(api, "list", ITEM_VERSION, page + newest + album)
                }
                PhotoGroupKind.Place -> photoCall(api, "list", ITEM_VERSION, page + newest + ("geocoding_id" to group.id))
                PhotoGroupKind.Thing -> photoCall(api, "list", ITEM_FAVORITES, page + newest + ("concept_id" to group.id))
                PhotoGroupKind.Person -> photoCall(
                    api,
                    "list_with_filter",
                    ITEM_VERSION,
                    page + newest + mapOf("person" to listOf(group.id), "person_policy" to "or"),
                )
                PhotoGroupKind.Tag -> photoCall(
                    api,
                    "list_with_filter",
                    ITEM_VERSION,
                    page + newest + mapOf("general_tag" to listOf(group.id), "general_tag_policy" to "or"),
                )
            }
        }
    }
    val list = answer.optJSONArray("list")
    val items = photoItemsOf(list)
    // Videos: the type filter of an older Photos may let photos through; the page still moves on by what the NAS sent.
    return PhotoPage(if (set == PhotoSet.Videos) items.filter { it.video } else items, offset + (list?.length() ?: 0), (list?.length() ?: 0) < limit)
}

/** A page of photos, where the next page starts, and whether this was the last one. */
data class PhotoPage(val items: List<PhotoItem>, val next: Int, val end: Boolean)

/** A page of [kind]'s groups in [space] from [offset]; [sharedWithMe] lists the albums others shared with this account. */
suspend fun DsmClient.photoGroups(
    space: PhotoSpace,
    kind: PhotoGroupKind,
    offset: Int,
    limit: Int,
    sharedWithMe: Boolean = false,
): List<PhotoGroup> {
    val page = mapOf("offset" to offset, "limit" to limit, "additional" to CoverExtras)
    val answer = when (kind) {
        PhotoGroupKind.Album ->
            if (sharedWithMe) {
                photoCall("SYNO.Foto.Sharing.Misc", "list_shared_with_me_album", 2, page)
            } else {
                photoCall("SYNO.Foto.Browse.Album", "list", 2, page)
            }
        // show_more adds the people with few photos, as Photos' own People page does.
        PhotoGroupKind.Person -> photoCall(space.api("Browse.Person"), "list", 1, page + mapOf("show_more" to true, "show_hidden" to false))
        PhotoGroupKind.Place -> photoCall(space.api("Browse.Geocoding"), "list", 1, page)
        PhotoGroupKind.Thing -> photoCall(space.api("Browse.Concept"), "list", 2, page + ("show_hidden" to false))
        PhotoGroupKind.Tag -> photoCall(space.api("Browse.GeneralTag"), "list", 1, page)
    }
    return photoGroupsOf(kind, answer.optJSONArray("list"), sharedWithMe)
}

/** The top folder of [space]'s library: Folder.get with id 0 in the Personal Space; the Shared Space's is folder 1. */
suspend fun DsmClient.photoRootFolder(space: PhotoSpace): PhotoFolder =
    if (space == PhotoSpace.Shared) {
        PhotoFolder(1, "/", null)
    } else {
        photoFolderOf(photoCall(space.api("Browse.Folder"), "get", 2, mapOf("id" to 0)).optJSONObject("folder"))
            ?: throw DsmError.NotDsm("no folder in the answer")
    }

/** A page of the folders in [parent], by name. */
suspend fun DsmClient.photoFolders(space: PhotoSpace, parent: Long, offset: Int, limit: Int): List<PhotoFolder> {
    val params = mapOf(
        "id" to parent,
        "offset" to offset,
        "limit" to limit,
        "sort_by" to "filename",
        "sort_direction" to "asc",
        "additional" to CoverExtras,
    )
    return photoCall(space.api("Browse.Folder"), "list", 2, params).optJSONArray("list").objects().mapNotNull(::photoFolderOf)
}

/** Writes Synology Photos' picture of [thumb] in [size] to [sink] (JPEG). A person's picture is the face Photos found. */
suspend fun DsmClient.photoThumbnail(space: PhotoSpace, thumb: PhotoThumb, size: PhotoSize, sink: OutputStream) {
    val params = mapOf(
        "id" to thumb.unitId,
        "cache_key" to thumb.cacheKey,
        "type" to if (thumb.face) "person" else "unit",
        "size" to size.key,
    )
    fetch(space.api("Thumbnail"), "get", 2, params.mapValues { (_, value) -> json(value) }, sink)
}

/**
 * Deletes the photos and videos [ids] of [space]: Photos takes them off its library and moves their files to the recycle
 * bin of their shared folder (the home's in the Personal Space) when that folder keeps one. The web client's call: the
 * ids as one JSON list.
 */
suspend fun DsmClient.deletePhotos(space: PhotoSpace, ids: Collection<Long>) {
    photoCall(space.api(ITEM), "delete", ITEM_VERSION, mapOf("id" to ids.toList()))
}

/** Writes the original file of [item] to [sink]; [progress] gets the bytes received. */
suspend fun DsmClient.downloadPhoto(space: PhotoSpace, item: PhotoItem, sink: OutputStream, progress: (Long) -> Unit = {}): Long {
    val params = mapOf("item_id" to listOf(item.id), "force_download" to true)
    return fetch(space.api("Download"), "download", 1, params.mapValues { (_, value) -> json(value) }, sink, progress)
}

internal fun photoItemsOf(list: JSONArray?): List<PhotoItem> = list.objects().mapNotNull { item ->
    val id = item.optLong("id", -1).takeIf { it >= 0 } ?: return@mapNotNull null
    val extras = item.optJSONObject("additional")
    val resolution = extras?.optJSONObject("resolution")
    PhotoItem(
        id = id,
        name = item.optString("filename"),
        size = item.optLong("filesize"),
        takenAt = item.optLong("time"),
        video = item.optString("type") == "video",
        width = resolution?.optInt("width") ?: 0,
        height = resolution?.optInt("height") ?: 0,
        thumb = thumbOf(extras?.optJSONObject("thumbnail"), fallbackUnit = id),
    )
}

internal fun photoGroupsOf(kind: PhotoGroupKind, list: JSONArray?, sharedWithMe: Boolean = false): List<PhotoGroup> =
    list.objects().mapNotNull { group ->
        val id = group.optLong("id", -1).takeIf { it >= 0 } ?: return@mapNotNull null
        val thumbnail = group.optJSONObject("additional")?.optJSONObject("thumbnail")
        PhotoGroup(
            kind = kind,
            id = id,
            name = group.optString("name").trim(),
            count = group.optInt("item_count"),
            // A person's picture is the face itself: Photos draws it from the person's id.
            cover = if (kind == PhotoGroupKind.Person) {
                thumbnail?.optString("cache_key")?.takeIf(String::isNotBlank)?.let { PhotoThumb(id, it, large = false, face = true) }
            } else {
                thumbOf(thumbnail, fallbackUnit = null)
            },
            passphrase = group.optString("passphrase").takeIf { sharedWithMe && it.isNotBlank() },
            sharedWithMe = sharedWithMe,
        )
    }

internal fun photoFolderOf(folder: JSONObject?): PhotoFolder? {
    folder ?: return null
    val id = folder.optLong("id", -1).takeIf { it >= 0 } ?: return null
    return PhotoFolder(id, folder.optString("name").ifEmpty { "/" }, thumbOf(folder.optJSONObject("additional")?.optJSONObject("thumbnail"), null))
}

/**
 * The picture Photos made of a photo: it belongs to the thumbnail's unit_id, which on newer libraries often differs from
 * the item's id; the cache key starts with the unit's id when the answer leaves unit_id out.
 */
private fun thumbOf(thumbnail: JSONObject?, fallbackUnit: Long?): PhotoThumb? {
    thumbnail ?: return null
    val key = thumbnail.optString("cache_key").takeIf(String::isNotBlank) ?: return null
    val unit = thumbnail.optLong("unit_id", -1).takeIf { it >= 0 }
        ?: key.substringBefore('_').toLongOrNull()
        ?: fallbackUnit
        ?: return null
    return PhotoThumb(unit, key, large = thumbnail.optString("xl") == "ready")
}

private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
