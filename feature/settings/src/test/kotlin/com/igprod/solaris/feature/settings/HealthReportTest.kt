package com.igprod.solaris.feature.settings

import com.igprod.solaris.core.model.NasHealth
import com.igprod.solaris.core.model.NasStatus
import com.igprod.solaris.core.model.NasStorage
import com.igprod.solaris.core.model.StorageDrive
import com.igprod.solaris.core.model.StoragePool
import com.igprod.solaris.core.model.StorageVolume
import com.igprod.solaris.core.model.UpdateState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class HealthReportTest {

    private val status = NasStatus(
        name = "Home-NAS-7",
        model = "DS920+",
        osVersion = "DSM 7.2.2 Update 3",
        health = NasHealth.Warning,
        cpuPercent = 12,
        ramPercent = 45,
        storagePercent = 63,
        temperatureCelsius = 41,
        uptimeSeconds = 3 * 86_400L + 5 * 3_600L,
        update = UpdateState.Available,
        updateVersion = "7.2.3",
    )

    @Test
    fun reportSaysWhatMattersAndNotTheNasName() {
        val storage = NasStorage(
            pools = listOf(
                StoragePool(
                    id = "reuse_1", number = 1, description = "", raid = "shr_without_disk_protect", status = "degraded",
                    health = NasHealth.Warning, used = 1, total = 2, drives = emptyList(), step = "", progress = null,
                    canScrub = false, scrubbing = "", lastScrub = 0,
                ),
            ),
            volumes = listOf(
                StorageVolume(
                    id = "volume_1", number = 1, path = "/volume1", description = "", pool = "reuse_1", fileSystem = "btrfs",
                    status = "normal", health = NasHealth.Healthy, used = 1, total = 2, step = "", progress = null,
                ),
            ),
            drives = listOf(
                StorageDrive(
                    id = "sata1", device = "/dev/sata1", name = "Drive 1", model = "WD40EFRX", size = 4_000_000_000_000, temperature = 38,
                    status = "normal", health = NasHealth.Critical, smart = "failing", ssd = false, kind = "internal", pool = "reuse_1",
                    badSectors = 12, life = null, canTest = true, testing = false, testProgress = null,
                ),
            ),
        )
        val report = healthReport(status, storage, LocalDateTime.of(2026, 12, 4, 9, 30))
        assertTrue(report.startsWith("Nasvue health report, 2026-12-04 09:30"))
        assertTrue("Model: DS920+" in report)
        assertTrue("Up for: 3 d 5 h" in report)
        assertTrue("available (7.2.3)" in report)
        assertTrue("- Pool 1 (shr without disk protect): degraded, Warning" in report)
        assertTrue("SMART failing" in report && "12 bad sectors" in report && "38 °C" in report)
        assertFalse("Home-NAS-7" in report)
    }

    @Test
    fun reportWithoutStorageSaysSo() {
        assertTrue("Storage: could not be read." in healthReport(status, null, LocalDateTime.of(2026, 12, 4, 9, 30)))
    }
}
