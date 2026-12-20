package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.LogKind
import com.igprod.solaris.core.model.PhotoGroupKind
import com.igprod.solaris.core.model.PhotoSpace
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.json.JSONObject
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.time.LocalDate

class DemoNasTest {

    private suspend fun signedIn() = DsmClient(DemoNas.endpoint).apply {
        login(DsmLogin(DemoNas.ACCOUNT, DemoNas.PASSWORD, "test phone"))
    }

    @Test
    fun theDemoNasSignsInAndShowsItsSamples() = runTest {
        val client = signedIn()
        assertTrue(DemoNas.endpoint.isDemo)
        assertEquals("demo", client.session?.sid)
        val status = client.overview()
        assertEquals("HomeVault", status.name)
        assertEquals("DS224+", status.model)
    }

    @Test
    fun theMainPagesReadTheirSamples() = runTest {
        val client = signedIn()
        assertEquals(6, client.installedPackages().size)
        assertEquals(5, client.shares().size)
        assertEquals(5, client.users().size)
        assertEquals(3, client.groups().size)
        assertEquals(3, client.scheduledTasks().size)
        assertEquals(4, client.containers().size)
        assertEquals(2, client.backupTasks().size)
        assertEquals(SshService(enabled = true, port = DEFAULT_SSH_PORT), client.sshService())
        assertEquals(3, client.notifications(null).size)
        assertEquals(4, client.sharedFolders().size)
        client.listFolder("/photo", 0, 100)
        // One pool per drive, each holding the volume of its number (the demo had none, and two "Volume 0").
        val storage = client.storage()
        assertEquals(2, storage.pools.size)
        assertEquals(listOf(1, 2), storage.volumes.map { it.number })
        assertTrue(storage.volumes.all { volume -> storage.pools.any { it.id == volume.pool } })
        assertTrue(storage.drives.all { drive -> storage.pools.any { it.id == drive.pool } })
        client.security()
        client.network()
        assertEquals(6, client.systemLogs(LogKind.entries.first()).entries.size)
        assertTrue(client.liveSample().cpuPercent in 1..100)
        assertEquals(60, client.usageHistory(HistoryResource.Cpu, HistoryRange.entries.first()).lines.first().size)
        assertTrue(client.usageHistoryKept())
    }

    @Test
    fun photosShowTheDemoLibraryWithItsPictures() = runTest {
        val client = signedIn()
        val features = client.photoFeatures(PhotoSpace.Personal)
        assertTrue(features.installed && features.albums && features.places && features.things && features.tags && features.folders)
        // Photos of places and things only: no People page, and no Shared Space.
        assertFalse(features.people)
        assertFalse(features.shared)
        val all = client.photos(PhotoSpace.Personal, PhotoSet.All, 0, 100).items
        assertEquals(16, all.size)
        assertEquals(all.sortedByDescending { it.takenAt }, all)
        assertTrue(client.photos(PhotoSpace.Personal, PhotoSet.Videos, 0, 100).items.isEmpty())
        assertEquals(6, client.photos(PhotoSpace.Personal, PhotoSet.Favorites, 0, 100).items.size)
        val first = client.photos(PhotoSpace.Personal, PhotoSet.All, 0, 10)
        assertEquals(10, first.items.size)
        assertFalse(first.end)
        assertEquals(6, client.photos(PhotoSpace.Personal, PhotoSet.All, first.next, 10).items.size)
        // Each album, place, thing and tag shows its own photos.
        for (kind in listOf(PhotoGroupKind.Album, PhotoGroupKind.Place, PhotoGroupKind.Thing, PhotoGroupKind.Tag)) {
            val groups = client.photoGroups(PhotoSpace.Personal, kind, 0, 50)
            assertTrue(groups.isNotEmpty())
            groups.forEach { group ->
                assertEquals(group.name, group.count, client.photos(PhotoSpace.Personal, PhotoSet.Group(group), 0, 100).items.size)
            }
        }
        val root = client.photoRootFolder(PhotoSpace.Personal)
        assertEquals(listOf("/MobileBackup", "/Travel"), client.photoFolders(PhotoSpace.Personal, root.id, 0, 50).map { it.path })
        assertEquals(4, client.photos(PhotoSpace.Personal, PhotoSet.Folder(2), 0, 100).items.size)
        // Every photo has its picture, a WebP file.
        all.forEach { item ->
            val picture = ByteArrayOutputStream().also { client.photoThumbnail(PhotoSpace.Personal, item.thumb!!, PhotoSize.Small, it) }.toByteArray()
            assertEquals(item.name, "WEBP", String(picture, 8, 4, Charsets.US_ASCII))
        }
    }

    @Test
    fun textFilesOpenAndSaveInTheDemo() = runTest {
        val client = signedIn()
        val listed = client.listFolder("/photo", 0, 100).files.first { it.name == "compose.yaml" }
        val info = client.fileInfo(listed.path)!!
        assertEquals(listed.size, info.size)
        val bytes = ByteArrayOutputStream().also { client.download(listed.path, it) }.toByteArray()
        assertEquals(listed.size, bytes.size.toLong())
        assertTrue(String(bytes).startsWith("# A small web site"))
        assertNull(client.fileInfo("/photo/none.txt"))
        // A save answers as done and changes nothing, as every change of the demo does.
        client.upload("/photo", "compose.yaml", bytes.size.toLong(), overwrite = true, source = bytes.inputStream())
        assertTrue(runCatching { client.download("/photo/Garden.jpg", ByteArrayOutputStream()) }.exceptionOrNull() is DsmError.Unsupported)
    }

    @Test
    fun changesSucceedAndReadsWithoutSampleFailAsMissingApis() = runTest {
        val client = signedIn()
        assertEquals(0, client.call("SYNO.Core.Share", "delete", 1).length())
        assertTrue(runCatching { client.call("SYNO.Demo.Nothing", "list", 1) }.exceptionOrNull() is DsmError.Unsupported)
        val answers = client.compound(listOf(DsmCall("SYNO.Core.System", "info", 1), DsmCall("SYNO.Demo.Nothing", "get", 1)))
        assertEquals("DS224+", answers[0].getOrThrow().optString("model"))
        assertTrue(answers[1].isFailure)
    }

    @Test
    fun theDemosDatesMoveWithTheCalendar() {
        // A year after the samples' day: events move by as many days; the DSM build's date and other numbers stay.
        val sample = JSONObject(
            """{"next_trigger_time": "2026-12-08 04:00", "items": [{"time": "2026/12/7 10:30:00"}], "lastScanTime": 1796403600,
               "firmware_date": "2026/11/20", "size_total": 1796403600, "name": "Budget 2026.xlsx",
               "snapshots": [{"time": "GMT+01-2026.12.07-03.00.01"}]}""",
        )
        DemoDates.shift(sample, 365)
        assertEquals("2027-12-08 04:00", sample.getString("next_trigger_time"))
        assertEquals("GMT+01-2027.12.07-03.00.01", sample.getJSONArray("snapshots").getJSONObject(0).getString("time"))
        assertEquals("2027/12/7 10:30:00", sample.getJSONArray("items").getJSONObject(0).getString("time"))
        assertEquals(1796403600L + 365 * 86_400, sample.getLong("lastScanTime"))
        assertEquals("2026/11/20", sample.getString("firmware_date"))
        assertEquals(1796403600L, sample.getLong("size_total"))
        assertEquals("Budget 2026.xlsx", sample.getString("name"))
    }

    @Test
    fun theDemosNextRunsAreAheadOfToday() = runTest {
        // On 7 Dec 2026 the samples' next runs (6 Dec) had already gone by.
        val client = signedIn()
        val next = client.scheduledTasks().map { it.next } + client.backupTasks().map { it.nextTime }
        val today = LocalDate.now()
        for (text in next.filter(String::isNotBlank)) {
            assertTrue(text, LocalDate.parse(text.take(10).replace('/', '-')).isAfter(today))
        }
        assertEquals(3, next.count(String::isNotBlank))
    }

    @Test
    fun theDemoSearchesCountsZipsAndExtracts() = runTest {
        val client = signedIn()
        var found = emptyList<String>()
        var done = false
        client.searchFiles(listOf("/homes", "/photo"), "notes") { files, finished ->
            found = files.map { it.name }
            done = finished
        }
        assertTrue(done)
        assertEquals(listOf("Notes.txt", "Meeting notes.docx"), found)
        assertTrue(client.folderSize(listOf("/photo")).bytes > 0)
        // Both run as DSM tasks the demo ends at once.
        client.compressFiles(listOf("/photo/Garden.jpg"), "/photo/Garden.zip")
        client.extractArchive("/homes/demo/Archives/Photos 2025.zip", "/homes/demo/Archives", subfolder = true)
    }
}
