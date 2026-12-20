package com.igprod.solaris.feature.settings.alerts

import com.igprod.solaris.core.model.LogLevel
import com.igprod.solaris.core.model.NasHealth
import com.igprod.solaris.core.model.NasNotification
import com.igprod.solaris.core.model.NasStorage
import com.igprod.solaris.core.model.StorageDrive
import com.igprod.solaris.core.model.StoragePool
import com.igprod.solaris.core.model.StorageVolume
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NasAlertsTest {

    private fun notice(time: Long, title: String) = NasNotification(app = "", title = title, body = "", level = LogLevel.Info, time = time)

    @Test
    fun onlyNewerNotificationsShowOldestFirst() {
        val list = listOf(notice(300, "c"), notice(100, "a"), notice(200, "b"), notice(250, "d"))
        assertEquals(listOf("b", "d", "c"), newSince(list, lastSeen = 150).map { it.title })
        assertTrue(newSince(list, lastSeen = 300).isEmpty())
    }

    @Test
    fun storageProblemsListWhatIsNotHealthyWorstFirstAndChangeWithTheState() {
        val healthy = storage(volumeHealth = NasHealth.Healthy, driveHealth = NasHealth.Healthy)
        assertTrue(storageProblems(healthy).isEmpty())

        val degraded = storage(volumeHealth = NasHealth.Warning, driveHealth = NasHealth.Critical, volumeStatus = "degraded")
        val problems = storageProblems(degraded)
        assertEquals(listOf(StorageProblem.Kind.Drive, StorageProblem.Kind.Volume), problems.map { it.kind })
        assertEquals("Drive 2", problems.first().name)
        assertEquals(1, problems.last().number)

        val crashed = storage(volumeHealth = NasHealth.Critical, driveHealth = NasHealth.Critical, volumeStatus = "crashed")
        assertNotEquals(problems.map { it.key }, storageProblems(crashed).map { it.key })
    }

    private fun storage(volumeHealth: NasHealth, driveHealth: NasHealth, volumeStatus: String = "normal") = NasStorage(
        pools = listOf(
            StoragePool(
                id = "reuse_1", number = 1, description = "", raid = "shr_without_disk_protect", status = "normal", health = NasHealth.Healthy,
                used = 1, total = 2, drives = emptyList(), step = "", progress = null, canScrub = false, scrubbing = "", lastScrub = 0,
            ),
        ),
        volumes = listOf(
            StorageVolume(
                id = "volume_1", number = 1, path = "/volume1", description = "", pool = "reuse_1", fileSystem = "btrfs",
                status = volumeStatus, health = volumeHealth, used = 1, total = 2, step = "", progress = null,
            ),
        ),
        drives = listOf(
            StorageDrive(
                id = "sata2", device = "/dev/sata2", name = "Drive 2", model = "", size = 1, temperature = null, status = "normal",
                health = driveHealth, smart = "normal", ssd = false, kind = "internal", pool = "reuse_1", badSectors = 0, life = null,
                canTest = true, testing = false, testProgress = null,
            ),
        ),
    )
}
