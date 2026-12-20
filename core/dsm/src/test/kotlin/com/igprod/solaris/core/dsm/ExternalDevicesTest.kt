package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.ExternalDrive
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalDevicesTest {

    @Test
    fun drivesComeFromDsmsListWithTheirShare() {
        val answer = JSONObject(
            """{"devices":[
                {"dev_id":"usb1","dev_title":"USB Disk 1","dev_type":"usbDisk","producer":"Samsung ","product":"T7","total_size_mb":953869,"status":"normal","share_name":"usbshare1"},
                {"dev_id":"sata1","dev_title":"","dev_type":"eSataDisk","producer":"","product":"","total_size_mb":-1,"status":"normal"},
                {"dev_title":"no id"}
            ]}""",
        )
        val drives = externalDrivesOf(answer)
        assertEquals(
            ExternalDrive("usb1", "USB Disk 1", "Samsung T7", 953869L * 1024 * 1024, "usbDisk", "normal", "usbshare1"),
            drives[0],
        )
        assertFalse(drives[0].esata)
        assertEquals("sata1", drives[1].title)
        assertEquals(0L, drives[1].sizeBytes)
        assertTrue(drives[1].esata)
        assertEquals(2, drives.size)
        assertTrue(externalDrivesOf(JSONObject()).isEmpty())
    }
}
