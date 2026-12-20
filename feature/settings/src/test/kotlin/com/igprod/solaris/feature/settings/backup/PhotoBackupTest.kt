package com.igprod.solaris.feature.settings.backup

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId

class PhotoBackupTest {
    private val casablanca = ZoneId.of("Africa/Casablanca")

    @Test
    fun eachPhotoGoesToItsMonth() {
        // 2026-12-04 10:00 UTC.
        assertEquals("/home/Photos/Nasvue/2026-12", monthFolder("/home/Photos/Nasvue/", 1_796_378_400_000L, casablanca))
    }

    @Test
    fun anEmptyFolderFallsBackToTheDefault() {
        assertEquals("/home/Photos/Nasvue/2026-12", monthFolder("  ", 1_796_378_400_000L, casablanca))
    }

    @Test
    fun foldersStartAtTheRootWithoutATrailingSlash() {
        assertEquals("/photo/Phone", normalFolder(" photo/Phone/ "))
        assertEquals("/home/Photos", normalFolder("/home/Photos"))
        assertEquals(PhotoBackup.DEFAULT_FOLDER, normalFolder("/"))
    }
}
