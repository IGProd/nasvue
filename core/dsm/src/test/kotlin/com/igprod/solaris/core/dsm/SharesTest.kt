package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.NasShare
import com.igprod.solaris.core.model.ShareEdit
import com.igprod.solaris.core.model.ShareNote
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SharesTest {

    @Test
    fun listReadsDsmNamesAndSortsByName() {
        val shares = sharesOf(
            JSONObject(
                """
                {"shares":[
                  {"name":"video","vol_path":"/volume1","desc":"Films","hidden":true,"hide_unreadable":true,
                   "enable_recycle_bin":true,"recycle_bin_admin_only":true,"enable_share_cow":true,"enable_share_compress":false,
                   "encryption":2,"share_quota_status":"v2","quota_value":51200,"share_quota_used":1024,"is_share_moving":false},
                  {"name":"Backup","vol_path":"/volume2","desc":"","encryption":1,"is_usb_share":true,"is_force_readonly":true},
                  {"vol_path":"/volume1","desc":"no name"}
                ]}
                """.trimIndent(),
            ).optJSONArray("shares"),
        )
        assertEquals(listOf("Backup", "video"), shares.map { it.name })
        val video = shares[1]
        assertEquals("Films", video.description)
        assertEquals("/volume1", video.volume)
        assertTrue(video.hidden && video.hideUnreadable && video.recycleBin && video.recycleBinAdminOnly)
        assertTrue(video.encrypted)
        assertFalse(video.locked)
        assertEquals(true, video.checksum)
        assertEquals(false, video.compression)
        assertEquals(51_200L, video.quotaMb)
        assertEquals(1_024L, video.usedMb)
        val backup = shares[0]
        assertTrue(backup.locked && backup.external && backup.readOnly)
        // No Btrfs fields and no quota: DSM tells nothing, which is not "off".
        assertNull(backup.checksum)
        assertNull(backup.quotaMb)
        assertNull(backup.usedMb)
    }

    @Test
    fun newFolderSendsEverySettingAndNeverAnAdminOnlyBinThatIsOff() {
        val info = createInfo(ShareEdit(name = "media", description = "Photos", volume = "/volume1", recycleBin = false, recycleBinAdminOnly = true, checksum = true, quotaMb = 0))
        assertEquals("media", info["name"])
        assertEquals("/volume1", info["vol_path"])
        assertEquals("Photos", info["desc"])
        assertEquals(false, info["enable_recycle_bin"])
        assertEquals(false, info["recycle_bin_admin_only"])
        assertEquals(true, info["enable_share_cow"])
        assertFalse("enable_share_compress" in info)
        assertEquals(0L, info["share_quota"])
        assertEquals("", info["name_org"])
    }

    @Test
    fun changeSendsOnlyWhatChangedWithTheOldName() {
        val share = NasShare(name = "video", description = "Films", volume = "/volume1", recycleBin = true, recycleBinAdminOnly = true, checksum = true, quotaMb = 0)
        val edit = ShareEdit(name = "movies", description = "Films", volume = "/volume1", hidden = true, recycleBin = true, recycleBinAdminOnly = true, checksum = true, quotaMb = 0)
        val info = changeInfo(share, edit)
        assertEquals(setOf("name", "vol_path", "desc", "hidden", "name_org"), info.keys)
        assertEquals("movies", info["name"])
        assertEquals("video", info["name_org"])
        assertEquals(true, info["hidden"])

        val bin = changeInfo(share, edit.copy(name = "video", hidden = false, recycleBin = false, quotaMb = 2_048))
        assertEquals(false, bin["enable_recycle_bin"])
        assertEquals(false, bin["recycle_bin_admin_only"])
        assertEquals(2_048L, bin["share_quota"])
    }

    @Test
    fun reasonsKeepTheirNames() {
        val notes = notesOf(
            JSONObject(
                """
                {"warning_package":["ContainerManager","SynologyPhotos"],"warning_homes":["homes"],
                 "warning_disable_service":[{"share":"video","services":["smb","afp"]}],"other":1}
                """.trimIndent(),
            ),
        )
        assertEquals(
            listOf(
                ShareNote("warning_disable_service", listOf("smb", "afp")),
                ShareNote("warning_homes", listOf("homes")),
                ShareNote("warning_package", listOf("ContainerManager", "SynologyPhotos")),
            ),
            notes,
        )
        val hard = feasibilityOf(JSONObject("""{"video":["snapshot_replication"]}"""), "hard")
        assertEquals(listOf(ShareNote("hard", listOf("video", "snapshot_replication"))), hard)
    }
}
