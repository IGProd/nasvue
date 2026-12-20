package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.FolderSize
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FileStationTest {

    @Test
    fun sharedFoldersKeepTheirVolumeSpace() {
        val shares = filesOf(
            JSONArray(
                """[{"isdir":true,"name":"photo","path":"/photo","additional":{"real_path":"/volume1/photo",
                "volume_status":{"freespace":1500000000000,"totalspace":3800000000000,"readonly":false}}}]""",
            ),
        )
        val photo = shares.single()
        assertEquals("/photo", photo.path)
        assertTrue(photo.folder)
        assertNull(photo.size)
        assertEquals(1_500_000_000_000L, photo.free)
        assertEquals(3_800_000_000_000L, photo.capacity)
    }

    @Test
    fun filesHaveSizeAndTimeInMilliseconds() {
        val files = filesOf(
            JSONArray(
                """[{"isdir":true,"name":"2024","path":"/photo/2024","additional":{"size":4096,"time":{"mtime":1700000000}}},
                {"isdir":false,"name":"beach.jpg","path":"/photo/beach.jpg","additional":{"size":2048,"time":{"mtime":1700000100}}},
                {"isdir":false,"name":"","path":"/photo/no name.txt"},
                {"isdir":false,"name":"lost"}]""",
            ),
        )
        assertEquals(3, files.size)
        // A folder's size is the size of its directory entry, which says nothing.
        assertNull(files[0].size)
        assertEquals(1_700_000_000_000L, files[0].modified)
        assertEquals(2048L, files[1].size)
        assertEquals("no name.txt", files[2].name)
        assertNull(files[2].modified)
    }

    @Test
    fun linksKeepOnlyUsableOnes() {
        val links = linksOf(
            JSONArray(
                """[{"id":"a1","url":"https://nas.example/sharing/a1","path":"/photo/beach.jpg","name":"beach.jpg",
                "isFolder":false,"date_expired":"","has_password":true,"status":"valid"},
                {"id":"b2","url":"https://nas.example/sharing/b2","path":"/docs","isFolder":true,"date_expired":"2026-12-31","status":"expired"},
                {"id":"c3","path":"/nothing"}]""",
            ),
        )
        assertEquals(2, links.size)
        assertTrue(links[0].password)
        assertNull(links[0].expires)
        assertTrue(links[0].valid)
        assertEquals("docs", links[1].name)
        assertEquals("2026-12-31", links[1].expires)
        assertFalse(links[1].valid)
    }

    @Test
    fun favoritesKnowBrokenOnes() {
        val favorites = favoritesOf(
            JSONArray("""[{"path":"/photo/2024","name":"Holidays","status":"valid"},{"path":"/gone","status":"broken"}]"""),
        )
        assertEquals("Holidays", favorites[0].name)
        assertFalse(favorites[0].broken)
        assertEquals("gone", favorites[1].name)
        assertTrue(favorites[1].broken)
    }

    @Test
    fun taskProgressStaysInRange() {
        assertEquals(0.5f, taskProgress(JSONObject("""{"progress":0.5,"finished":false}""")))
        assertEquals(1f, taskProgress(JSONObject("""{"progress":1.7}""")))
        assertNull(taskProgress(JSONObject("""{"finished":true}""")))
    }

    @Test
    fun folderSizeReadsDsmsCount() {
        val size = folderSizeOf(JSONObject("""{"finished":true,"num_dir":3,"num_file":41,"total_size":5368709120}"""))
        assertEquals(FolderSize(bytes = 5_368_709_120L, files = 41, folders = 3), size)
    }
}
