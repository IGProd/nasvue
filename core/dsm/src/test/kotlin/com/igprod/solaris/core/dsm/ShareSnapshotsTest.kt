package com.igprod.solaris.core.dsm

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class ShareSnapshotsTest {

    @Test
    fun aSnapshotsNameSaysWhenItWasTakenWhereTheNasIs() {
        // DSM's name holds the NAS's local time and its offset, as DSM's page reads it (GMTToTimeStamp).
        assertEquals(Instant.parse("2022-07-17T05:30:01Z").toEpochMilli(), snapshotTime("GMT+01-2022.07.17-06.30.01"))
        assertEquals(Instant.parse("2022-07-17T00:00:02Z").toEpochMilli(), snapshotTime("GMT-2022.07.17-00.00.02"))
        assertEquals(Instant.parse("2026-12-06T21:30:00Z").toEpochMilli(), snapshotTime("GMT+0530-2026.12.07-03.00.00"))
        assertEquals(Instant.parse("2026-12-07T11:00:00Z").toEpochMilli(), snapshotTime("GMT-08-2026.12.07-03.00.00"))
        assertNull(snapshotTime("manual snapshot"))
        assertNull(snapshotTime("GMT+01-2026.13.07-03.00.00"))
    }

    @Test
    fun theListIsNewestFirstWithItsDescriptionLockAndSchedule() {
        // The shape a DSM 7.4 NAS answered on 7 Dec 2026 (list v2 with desc, lock and schedule_snapshot).
        val snapshots = snapshotsOf(
            JSONObject(
                """
                {"snapshots":[
                  {"desc":"Scheduled snapshot","lock":false,"schedule_snapshot":true,"time":"GMT+01-2022.07.17-06.30.01"},
                  {"desc":"Before the move","lock":true,"schedule_snapshot":false,"time":"GMT+01-2022.07.24-06.30.02"},
                  {"desc":"no name"}
                ],"total":3}
                """.trimIndent(),
            ).optJSONArray("snapshots"),
        )
        assertEquals(listOf("GMT+01-2022.07.24-06.30.02", "GMT+01-2022.07.17-06.30.01"), snapshots.map { it.name })
        val byHand = snapshots[0]
        assertEquals("Before the move", byHand.description)
        assertTrue(byHand.locked)
        assertFalse(byHand.scheduled)
        assertTrue(snapshots[1].scheduled && !snapshots[1].locked)
    }

    @Test
    fun aFailedDeletionGivesDsmsErrorOfTheFirstSnapshotKept() {
        // DSM's page shows one {snapshot: error} line per snapshot it could not delete.
        assertEquals(3330, deleteErrorOf(JSONArray("""[{"GMT+01-2022.07.17-06.30.01": 3330}, {"GMT+01-2022.07.24-06.30.02": 3331}]""")))
        assertEquals(0, deleteErrorOf(JSONArray("""[{"GMT+01-2022.07.17-06.30.01": "busy"}]""")))
    }

    @Test
    fun aFolderOnBtrfsOffersSnapshotsUnlessItsVolumeCrashed() {
        val shares = sharesOf(
            JSONArray(
                """[{"name":"photo","support_snapshot":true},{"name":"usb","support_snapshot":false},
                   {"name":"old","support_snapshot":true,"volume_crashed":true}]""",
            ),
        )
        assertEquals(listOf("old" to false, "photo" to true, "usb" to false), shares.map { it.name to it.snapshots })
    }
}
