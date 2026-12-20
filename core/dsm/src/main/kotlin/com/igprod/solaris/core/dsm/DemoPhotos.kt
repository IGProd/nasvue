package com.igprod.solaris.core.dsm

import org.json.JSONArray
import org.json.JSONObject

/**
 * Synology Photos on the demo NAS ([DemoNas]): sixteen photos of places and things, with their albums, places, things,
 * tags and folders. Each call is answered from this library as Photos answers it (see SynologyPhotos.kt), so an album
 * or a place shows its own photos. No people, so no People page, and no Shared Space: [DemoNas] leaves those APIs out.
 * The pictures are bundled WebP files (`src/main/resources/demo/photos/<picture>.webp`), one per photo for every size.
 */
internal object DemoPhotos {

    private enum class Shape(val width: Int, val height: Int) { Wide(4_032, 3_024), Tall(3_024, 4_032), Square(3_024, 3_024) }

    private class Photo(
        val id: Long,
        val picture: String,
        val shape: Shape,
        /** When it was taken, in seconds since 1970. */
        val taken: Long,
        val folder: Long,
        val place: Long? = null,
        val things: List<Long> = emptyList(),
        val albums: List<Long> = emptyList(),
        val tags: List<Long> = emptyList(),
        val favorite: Boolean = false,
    )

    /** A folder of the library; its name is its full path, as Photos names it. */
    private class Folder(val id: Long, val name: String, val parent: Long?)

    private val places = mapOf(
        1L to "Agadir",
        2L to "Chefchaouen",
        3L to "Imlil",
        4L to "Aït Benhaddou",
        5L to "Merzouga",
        6L to "Marrakech",
        7L to "London",
    )
    private val things = mapOf(
        1L to "Beach",
        2L to "Mountain",
        3L to "Flower",
        4L to "Cat",
        5L to "Food",
        6L to "Sunset",
        7L to "City",
        8L to "Tree",
        9L to "Desert",
        10L to "Computer",
    )
    private val albums = mapOf(1L to "Summer in Agadir", 2L to "Morocco road trip", 3L to "Garden", 4L to "Work trip")
    private val tags = mapOf(1L to "Holiday", 2L to "Home", 3L to "Food")
    private val folders = listOf(
        Folder(1, "/", null),
        Folder(2, "/MobileBackup", 1),
        Folder(3, "/Travel", 1),
        Folder(4, "/Travel/Morocco", 3),
        Folder(5, "/Travel/London", 3),
    )

    // A few days with several photos each, so the timeline's days fill their rows as a real library's do.
    private val library = listOf(
        Photo(1, "beach-agadir", Shape.Wide, 1_786_729_320, 4, 1, listOf(1), listOf(1), listOf(1), favorite = true),
        Photo(2, "sunset-palms", Shape.Tall, 1_786_737_480, 4, 1, listOf(6, 8), listOf(1), listOf(1), favorite = true),
        Photo(3, "blue-alley", Shape.Tall, 1_793_610_900, 4, 2, listOf(7), listOf(2), listOf(1)),
        Photo(4, "blue-door", Shape.Tall, 1_793_611_860, 4, 2, listOf(7), listOf(2), listOf(1)),
        Photo(5, "cat-stairs", Shape.Tall, 1_793_612_880, 4, 2, listOf(4), listOf(2), listOf(1), favorite = true),
        Photo(6, "desert-dunes", Shape.Wide, 1_793_862_300, 4, 5, listOf(9), listOf(2), listOf(1), favorite = true),
        Photo(7, "atlas-snow", Shape.Wide, 1_793_882_400, 4, 3, listOf(2), listOf(2), listOf(1)),
        Photo(8, "kasbah", Shape.Wide, 1_793_898_600, 4, 4, listOf(6, 2), listOf(2), listOf(1)),
        Photo(9, "roses", Shape.Square, 1_795_942_200, 2, 6, listOf(3), listOf(3), listOf(2), favorite = true),
        Photo(10, "lemon-tree", Shape.Tall, 1_795_942_920, 2, 6, listOf(8), listOf(3), listOf(2)),
        Photo(11, "garden-path", Shape.Wide, 1_795_948_200, 2, 6, listOf(3, 8), listOf(3), listOf(2)),
        Photo(12, "tagine", Shape.Wide, 1_795_958_400, 2, 6, listOf(5), tags = listOf(2, 3)),
        // A photo without a place: the phone had no location for it.
        Photo(13, "train-window", Shape.Wide, 1_796_283_600, 5, albums = listOf(4)),
        Photo(14, "coffee-table", Shape.Square, 1_796_289_300, 5, 7, listOf(5), listOf(4), listOf(3)),
        Photo(15, "laptop-desk", Shape.Wide, 1_796_292_300, 5, 7, listOf(10), listOf(4)),
        Photo(16, "city-night", Shape.Wide, 1_796_318_400, 5, 7, listOf(7), listOf(4), favorite = true),
    ).sortedByDescending { it.taken }

    /** The `data` of Photos' [api] [method] for [form], or null when the library has no answer for that call. */
    fun data(api: String, method: String, form: Map<String, String>): JSONObject? {
        if (!api.startsWith(PERSONAL)) return null
        val call = "${api.removePrefix(PERSONAL)}.$method"
        val photos = when (call) {
            // -2 is Photos' filter for videos: the demo library has none.
            "Browse.Item.list_with_filter" -> library.filter { photo ->
                form["item_type"]?.contains("-2") != true &&
                    (form["favorite"] == null || photo.favorite) &&
                    form.ids("general_tag").let { wanted -> wanted.isEmpty() || photo.tags.any(wanted::contains) }
            }
            "Browse.Item.list" -> library.filter { photo ->
                val album = form.id("album_id")
                val place = form.id("geocoding_id")
                val thing = form.id("concept_id")
                val folder = form.id("folder_id")
                when {
                    album != null -> album in photo.albums
                    place != null -> place == photo.place
                    thing != null -> thing in photo.things
                    folder != null -> folder == photo.folder
                    else -> false
                }
            }
            // Newest additions first: the library was indexed in the order the photos were taken.
            "Browse.RecentlyAdded.list" -> library
            else -> null
        }
        if (photos != null) return page(form, photos.map(::item))
        val groups: List<JSONObject>? = when (call) {
            "Browse.Album.list" -> groups(albums) { it.albums }
            "Browse.Geocoding.list" -> groups(places) { listOfNotNull(it.place) }
            "Browse.Concept.list" -> groups(things) { it.things }
            "Browse.GeneralTag.list" -> groups(tags) { it.tags }
            "Sharing.Misc.list_shared_with_me_album" -> emptyList()
            else -> null
        }
        if (groups != null) return page(form, groups)
        return when (call) {
            // Id 0 is the library's top, as Photos reads it.
            "Browse.Folder.get" -> folders.find { it.id == form.id("id")?.takeIf { id -> id > 0 } ?: ROOT }
                ?.let { JSONObject().put("folder", folder(it)) }
            "Browse.Folder.list" -> page(form, folders.filter { it.parent == form.id("id") }.sortedBy { it.name }.map(::folder))
            else -> null
        }
    }

    /** The bundled picture of the photo whose thumbnail [form] asks for, the same file for every size. */
    fun picture(api: String, method: String, form: Map<String, String>): ByteArray? {
        if (api != "${PERSONAL}Thumbnail" || method != "get") return null
        val photo = library.find { it.id == form.id("id") } ?: return null
        return DemoPhotos::class.java.getResourceAsStream("/demo/photos/${photo.picture}.webp")?.use { it.readBytes() }
    }

    private fun item(photo: Photo): JSONObject = JSONObject()
        .put("id", photo.id)
        .put("filename", "IMG_%04d.JPG".format(FIRST_FILE + photo.id * FILE_STEP))
        .put("filesize", SMALLEST_FILE + photo.id * FILE_STEP * FILE_GROWTH)
        .put("time", photo.taken)
        .put("type", "photo")
        .put("folder_id", photo.folder)
        .put("additional", JSONObject().put("thumbnail", thumbnail(photo)).put("resolution", JSONObject().put("width", photo.shape.width).put("height", photo.shape.height)))

    /** Photos' note of a photo's pictures: all made, under a key that starts with the photo's unit. */
    private fun thumbnail(photo: Photo): JSONObject = JSONObject()
        .put("cache_key", "${photo.id}_${photo.taken}")
        .put("unit_id", photo.id)
        .put("sm", "ready")
        .put("m", "ready")
        .put("xl", "ready")

    /** The groups of [names] that have photos, newest first, each with its count and its newest photo as cover. */
    private fun groups(names: Map<Long, String>, of: (Photo) -> List<Long>): List<JSONObject> =
        names.mapNotNull { (id, name) ->
            val photos = library.filter { id in of(it) }
            photos.firstOrNull()?.let { newest ->
                newest to JSONObject()
                    .put("id", id)
                    .put("name", name)
                    .put("item_count", photos.size)
                    .put("additional", JSONObject().put("thumbnail", thumbnail(newest)))
            }
        }.sortedByDescending { (newest, _) -> newest.taken }.map { it.second }

    /** A folder with its newest photo, from it or the folders inside it, as cover. */
    private fun folder(folder: Folder): JSONObject {
        val inside = folders.filter { it.name == folder.name || it.name.startsWith(folder.name.trimEnd('/') + "/") }.map { it.id }
        val answer = JSONObject().put("id", folder.id).put("name", folder.name)
        folder.parent?.let { answer.put("parent", it) }
        library.firstOrNull { it.folder in inside }?.let { answer.put("additional", JSONObject().put("thumbnail", thumbnail(it))) }
        return answer
    }

    /** The part of [list] that [form]'s offset and limit ask for, as Photos lists it. */
    private fun page(form: Map<String, String>, list: List<JSONObject>): JSONObject {
        val offset = form["offset"]?.toIntOrNull()?.coerceAtLeast(0) ?: 0
        val limit = form["limit"]?.toIntOrNull()?.coerceAtLeast(0) ?: list.size
        return JSONObject().put("list", JSONArray(list.drop(offset).take(limit)))
    }

    /** The number [form] sends as [key] (Photos' values are JSON: a number stays bare). */
    private fun Map<String, String>.id(key: String): Long? = get(key)?.toLongOrNull()

    /** The numbers of a JSON list [form] sends as [key], such as `[3]`. */
    private fun Map<String, String>.ids(key: String): List<Long> =
        get(key)?.trim('[', ']')?.split(',')?.mapNotNull { it.trim().toLongOrNull() }.orEmpty()

    private const val PERSONAL = "SYNO.Foto."
    private const val ROOT = 1L
    private const val FIRST_FILE = 2_040
    private const val FILE_STEP = 7
    private const val SMALLEST_FILE = 2_400_000L
    private const val FILE_GROWTH = 13_337
}
