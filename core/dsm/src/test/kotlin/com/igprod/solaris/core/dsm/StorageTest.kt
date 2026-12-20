package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.NasHealth
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StorageTest {

    /** The parts of a load_info answer the app reads; values made up, shapes from DSM 7.2. */
    private val answer = JSONObject(
        """{
        "storagePools":[{"id":"reuse_1","num_id":1,"desc":"","device_type":"shr_with_1_disk_protect","raidType":"single",
          "deploy_path":"","disks":["sata1","sata2"],"size":{"total":"7991698423808","used":"5000000000000"},
          "space_status":{"summary_status":"normal","show_attention":false,"show_danger":false},
          "progress":{"percent":"-1","step":"none"},"data_scrubbing":{"can_do_manual":true,"can_do_schedule":true},
          "scrubbingStatus":"no_action","last_done_time":1730000000}],
        "volumes":[{"id":"volume_1","num_id":1,"vol_path":"/volume1","pool_path":"reuse_1","fs_type":"btrfs","description":"",
          "size":{"total":"7680000000000","used":"4000000000000"},"summary_status":"degraded","status":"degraded",
          "progress":{"percent":"40","step":"data_scrubbing"}}],
        "disks":[
          {"id":"sata2","num_id":2,"name":"Drive 2","longName":"Drive 2","device":"/dev/sata2","model":"HAT3300-4T ","size_total":"4000787030016",
           "temp":36,"overview_status":"normal","smart_status":"normal","isSsd":false,"diskType":"SATA","used_by":"reuse_1","unc":3,
           "remain_life":{"trustable":true,"value":-1},"smart_test_support":true,"smart_testing":true,"testing_progress":"30%","container":{"order":0,"type":"internal"}},
          {"id":"sata1","num_id":1,"name":"Drive 1","device":"/dev/sata1","model":"HAT3300-4T","size_total":"4000787030016",
           "temp":34,"overview_status":"normal","smart_status":"normal","isSsd":false,"diskType":"SATA","used_by":"reuse_1","unc":0,
           "remain_life":-1,"smart_test_support":true,"smart_testing":false,"hide_info":["temp"],"container":{"order":0,"type":"internal"}},
          {"id":"nvme0n1","num_id":1,"name":"M.2 Drive 1","device":"/dev/nvme0n1","size_total":"500107862016","temp":41,
           "overview_status":"crashed","smart_status":"normal","isSsd":true,"diskType":"NVMe","used_by":"","remain_life":{"trustable":true,"value":92},
           "container":{"order":1,"type":"internal"}}
        ],
        "hotSpares":[],"ssdCaches":[{}]
        }""",
    )

    @Test
    fun poolsKeepTheirRaidAndScrubbing() {
        val pool = storageOf(answer).pools.single()
        assertEquals("reuse_1", pool.id)
        assertEquals("shr_with_1_disk_protect", pool.raid)
        assertEquals(NasHealth.Healthy, pool.health)
        assertEquals(listOf("sata1", "sata2"), pool.drives)
        assertEquals(5_000_000_000_000L, pool.used)
        assertTrue(pool.canScrub)
        assertFalse(pool.busy)
        assertNull(pool.progress)
        assertEquals(1_730_000_000L, pool.lastScrub)
        assertEquals("SYNO.Storage.CGI.Pool", scrubbingApi(pool))
        assertEquals("SYNO.Storage.CGI.Volume", scrubbingApi(pool.copy(deployPath = "volume_1")))
    }

    @Test
    fun volumesTakeTheirStepAndHealth() {
        val volume = storageOf(answer).volumes.single()
        assertEquals("/volume1", volume.path)
        assertEquals(NasHealth.Warning, volume.health)
        assertTrue(volume.busy)
        assertEquals(0.4f, volume.progress!!, 0.001f)
    }

    @Test
    fun drivesComeInBayOrderWithWhatTheyHide() {
        val storage = storageOf(answer)
        assertEquals(listOf("sata1", "sata2", "nvme0n1"), storage.drives.map { it.id })
        val (first, second, cache) = storage.drives
        assertNull(first.temperature)
        assertEquals(NasHealth.Healthy, first.health)
        assertNull(first.life)
        assertEquals(36, second.temperature)
        assertEquals(NasHealth.Warning, second.health)
        assertTrue(second.testing)
        assertEquals(0.3f, second.testProgress!!, 0.001f)
        assertEquals(92, cache.life)
        assertEquals(NasHealth.Critical, cache.health)
        assertEquals(NasHealth.Critical, storage.health)
        assertTrue(storage.busy)
        assertEquals(1, storage.caches)
        assertEquals(7_680_000_000_000L, storage.total)
    }

    @Test
    fun statusWordsReadAsHealth() {
        assertEquals(NasHealth.Healthy, healthOf("normal"))
        assertEquals(NasHealth.Healthy, healthOf("not_use"))
        assertEquals(NasHealth.Warning, healthOf("access_err"))
        assertEquals(NasHealth.Warning, healthOf("degraded"))
        assertEquals(NasHealth.Critical, healthOf("crashed"))
        assertEquals(NasHealth.Critical, healthOf("failing"))
        assertNull(fractionOf(""))
        assertEquals(1f, fractionOf("100 %")!!, 0f)
    }
}
