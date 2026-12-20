package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.DsmUpdateOffer
import com.igprod.solaris.core.model.DsmUpdatePatch
import com.igprod.solaris.core.model.DsmUpdateRestart
import com.igprod.solaris.core.model.DsmUpdateStage
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DsmUpdatesTest {

    private val offered = DsmUpdateOffer(update = "DSM 7.4.1-90080 Update 3")

    @Test
    fun aNasWithNothingNewIsUpToDate() {
        // A DSM 7.4.1 NAS answered these (check v3 and basic_status).
        val offer = offerOf(JSONObject("""{"promotion":{"available":false,"rss_result":"success"},"update":{"available":false,"rss_result":"success"}}"""))
        assertEquals(DsmUpdateOffer(), offer)
        assertEquals(DsmUpdateStage.UpToDate, dsmUpdateOf(JSONObject("""{"allow_upgrade":true,"status":"none"}"""), null, offer).stage)
    }

    @Test
    fun theUpdateOfThisVersionComesBeforeANewVersion() {
        val offer = offerOf(
            JSONObject(
                """{"update":{"available":true,"version":"DSM 7.4.1-90080 Update 3"},
                "promotion":{"available":true,"version":"DSM 7.5-91000"}}""",
            ),
        )
        assertEquals("DSM 7.4.1-90080 Update 3", offer.next)
        assertEquals("update", offer.target)
        assertEquals("promotion", DsmUpdateOffer(promotion = "DSM 7.5-91000").target)
        val update = dsmUpdateOf(JSONObject("""{"status":"none"}"""), null, offer)
        assertEquals(DsmUpdateStage.Available, update.stage)
        assertEquals("DSM 7.4.1-90080 Update 3", update.version)
    }

    @Test
    fun dsmsStatusSaysWhereTheUpdateIs() {
        val downloading = dsmUpdateOf(JSONObject("""{"status":"downloading","target":"update"}"""), JSONObject("""{"status":"downloading","percent":42}"""), offered)
        assertEquals(DsmUpdateStage.Downloading, downloading.stage)
        assertEquals(42, downloading.percent)

        val failed = dsmUpdateOf(JSONObject("""{"status":"downloading"}"""), JSONObject("""{"status":"failed","percent":10}"""), offered)
        assertEquals(DsmUpdateStage.Available, failed.stage)
        assertTrue(failed.failed)

        val ready = dsmUpdateOf(
            JSONObject(
                """{"status":"ready_upgrade","target":"update","patch_info":{"buildnumber":90080,"smallfixnumber":3,
                "upgradetype":"smallupdate","reboot":"now","restart_all":false,"restart_some":false}}""",
            ),
            null,
            offered,
        )
        assertEquals(DsmUpdateStage.Downloaded, ready.stage)
        assertEquals(DsmUpdatePatch(build = 90080, nano = 3, newVersion = false, rebootNow = true), ready.patch)

        assertEquals(DsmUpdateStage.Installing, dsmUpdateOf(JSONObject("""{"status":"upgrading"}"""), null, offered).stage)

        val full = dsmUpdateOf(JSONObject("""{"status":"system_busy","reason":"no enough volume space.","require_volume_size":1200}"""), null, offered)
        assertEquals(DsmUpdateStage.Busy, full.stage)
        assertEquals(1200L, full.needsMegabytes)
        assertNull(dsmUpdateOf(JSONObject("""{"status":"system_busy","reason":"other"}"""), null, offered).needsMegabytes)
    }

    @Test
    fun aHardCheckStopsTheUpdateAndASoftOneListsWhatStops() {
        val hard = updateCheckOf(
            JSONObject(
                """{"check_type":"hard","upgrade":{"check_msg":["{\"task\":\"Hyper Backup\",\"task_i18n\":\"backup:running\"}",
                "app:storage_pool_repairing"]}}""",
            ),
            null,
            null,
            DsmUpdatePatch(90080, 3, newVersion = false),
        )
        assertFalse(hard.canInstall)
        assertEquals(listOf("Hyper Backup", "Storage pool repairing"), hard.running)
        assertTrue(hard.stopping.isEmpty())

        val soft = updateCheckOf(
            JSONObject("""{"check_type":"soft","poweroff":{"check_msg":["Download Station"]}}"""),
            null,
            null,
            DsmUpdatePatch(90080, 3, newVersion = false, restartSome = true, restartPackages = listOf("Synology Photos")),
        )
        assertTrue(soft.canInstall)
        assertEquals(listOf("Download Station"), soft.stopping)
        assertEquals(DsmUpdateRestart.SomeServices, soft.restart)
        assertEquals(listOf("Synology Photos"), soft.restarting)
    }

    @Test
    fun aNewVersionAsksItsEulaAndDsmsPrecheckCanStopIt() {
        val eula = updateCheckOf(
            JSONObject("""{"allow_upgrade":true,"status":"none"}"""),
            null,
            JSONObject("""{"eulacheck":true,"eulacheck_content":"<p>Terms &amp; conditions</p><ul><li>One</li></ul>"}"""),
            DsmUpdatePatch(91000, 0, newVersion = true),
        )
        assertTrue(eula.canInstall)
        assertEquals("Terms & conditions\n• One", eula.terms)
        assertEquals(DsmUpdateRestart.Reboot, eula.restart)

        val stopped = updateCheckOf(
            null,
            null,
            JSONObject("""{"precheck":true,"precheck_info":{"can_continue":false,"message":"Remove the old package first.<br>"}}"""),
            null,
        )
        assertFalse(stopped.canInstall)
        assertEquals("Remove the old package first.", stopped.reason)

        val note = updateCheckOf(null, null, JSONObject("""{"precheck":true,"precheck_info":{"can_continue":true,"message":"Photos moves to a new library."}}"""), null)
        assertTrue(note.canInstall)
        assertEquals("Photos moves to a new library.", note.note)
    }

    @Test
    fun driveFirmwareMakesASmallUpdateRestartTheNas() {
        val patch = DsmUpdatePatch(90080, 3, newVersion = false, restartAll = true)
        // check_having_upgradeable_drives answers a bare true or false, kept under VALUE_DATA.
        val drives = dataObject(JSONObject("""{"data":true,"success":true}"""))
        assertEquals(DsmUpdateRestart.Reboot, updateCheckOf(null, drives, null, patch).restart)
        assertEquals(DsmUpdateRestart.AllServices, updateCheckOf(null, dataObject(JSONObject("""{"data":false,"success":true}""")), null, patch).restart)
        assertEquals(DsmUpdateRestart.None, updateCheckOf(null, null, null, DsmUpdatePatch(90080, 3, newVersion = false)).restart)
    }
}
