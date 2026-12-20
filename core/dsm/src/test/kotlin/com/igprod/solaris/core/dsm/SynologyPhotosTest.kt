package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.PhotoGroupKind
import com.igprod.solaris.core.model.PhotoThumb
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Synology Photos' answers, in the shapes its web client reads (DSM 7.2, Photos 1.x). */
class SynologyPhotosTest {

    @Test
    fun `reads photos and videos with the thumbnail of their unit, not of their id`() {
        val items = photoItemsOf(
            JSONArray(
                """[
                  {"id":238228,"filename":"IMG_0412.HEIC","filesize":2097152,"folder_id":608,"indexed_time":1733400000123,
                   "owner_user_id":1,"time":1733390000,"type":"photo",
                   "additional":{"thumbnail":{"cache_key":"236492_1733400010","m":"ready","preview":"broken","sm":"ready",
                     "unit_id":236492,"xl":"ready"},"resolution":{"width":4032,"height":3024}}},
                  {"id":40798,"filename":"clip.mp4","filesize":22000,"time":1501400751,"type":"video",
                   "additional":{"thumbnail":{"cache_key":"40798_1633659232","m":"ready","sm":"ready","xl":"broken"}}},
                  {"id":7,"filename":"new.jpg","filesize":10,"time":1,"type":"photo","additional":{}},
                  {"filename":"no id"}
                ]""",
            ),
        )
        assertEquals(3, items.size)
        val photo = items[0]
        assertEquals(238228L, photo.id)
        assertEquals("IMG_0412.HEIC", photo.name)
        assertEquals(1733390000L, photo.takenAt)
        assertFalse(photo.video)
        assertEquals(4032, photo.width)
        assertEquals(PhotoThumb(236492, "236492_1733400010", large = true), photo.thumb)
        // No unit_id in the answer: the cache key starts with it.
        val video = items[1]
        assertTrue(video.video)
        assertEquals(PhotoThumb(40798, "40798_1633659232", large = false), video.thumb)
        // Still being indexed: no picture yet.
        assertNull(items[2].thumb)
    }

    @Test
    fun `reads people with their face as cover, and unnamed ones`() {
        val people = photoGroupsOf(
            PhotoGroupKind.Person,
            JSONArray(
                """[
                  {"id":12,"name":"Ann ","item_count":152,"show":true,"additional":{"thumbnail":{"cache_key":"12_1733000000","sm":"ready"}}},
                  {"id":13,"name":"","item_count":4,"show":true}
                ]""",
            ),
        )
        assertEquals("Ann", people[0].name)
        assertEquals(152, people[0].count)
        assertEquals(PhotoThumb(12, "12_1733000000", large = false, face = true), people[0].cover)
        assertEquals("", people[1].name)
        assertNull(people[1].cover)
    }

    @Test
    fun `reads albums others shared with their passphrase`() {
        val album = """[{"id":5,"name":"Trip","item_count":40,"passphrase":"EkPUCJLDI","type":"normal",
            "additional":{"thumbnail":{"cache_key":"25752_1633653385","unit_id":25752,"xl":"ready"}}}]"""
        val mine = photoGroupsOf(PhotoGroupKind.Album, JSONArray(album))
        assertNull(mine[0].passphrase)
        assertFalse(mine[0].sharedWithMe)
        val shared = photoGroupsOf(PhotoGroupKind.Album, JSONArray(album), sharedWithMe = true)
        assertEquals("EkPUCJLDI", shared[0].passphrase)
        assertTrue(shared[0].sharedWithMe)
        assertEquals(PhotoThumb(25752, "25752_1633653385", large = true), shared[0].cover)
    }

    @Test
    fun `reads a folder as its full path in the library`() {
        val folder = photoFolderOf(JSONObject("""{"id":33,"name":"/Trips/2024","parent":4,"shared":false}"""))!!
        assertEquals(33L, folder.id)
        assertEquals("2024", folder.name)
        assertEquals("/Trips/2024", folder.path)
        assertEquals("/", photoFolderOf(JSONObject("""{"id":1,"name":"/"}"""))!!.name)
        assertNull(photoFolderOf(JSONObject("""{"name":"/x"}""")))
    }
}
