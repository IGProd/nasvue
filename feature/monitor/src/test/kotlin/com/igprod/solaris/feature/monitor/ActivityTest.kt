package com.igprod.solaris.feature.monitor

import com.igprod.solaris.core.dsm.ActionJournal
import com.igprod.solaris.core.dsm.LiveHistory
import com.igprod.solaris.core.dsm.LiveReading
import com.igprod.solaris.core.model.LiveSample
import com.igprod.solaris.core.model.LogEntry
import com.igprod.solaris.core.model.LogLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class ActivityTest {

    @Test
    fun readingsBecomeGaugesAndCurves() {
        val sample = LiveSample(cpuPercent = 10, ramPercent = 20, receivedPerSecond = 2_097_152, sentPerSecond = 1_048_576, diskPercent = 30)
        val state = activityOf(LiveHistory(readings = listOf(LiveReading(sample, at = 1))), null)
        assertEquals(10, state.cpuPercent)
        assertEquals(30, state.diskPercent)
        assertEquals(2.0, state.downloadMbs, 0.0001)
        assertEquals(listOf(1f), state.downloadHistory)
        assertEquals(listOf(0.5f), state.uploadHistory)
        assertNull(state.events)
    }

    @Test
    fun logLinesBecomeEvents() {
        val upload = LogEntry(time = "2026/12/03 10:28:01", level = LogLevel.Info, who = "ana", text = "/photo/Trip/IMG_1.jpg", command = "upload").fileEvent()
        assertEquals(EventKind.Upload, upload.kind)
        assertEquals("Upload IMG_1.jpg", upload.title)
        assertEquals("/photo/Trip • ana", upload.detail)
        assertEquals(LocalDateTime.of(2026, 12, 3, 10, 28, 1), upload.at)
        val signIn = LogEntry(time = "bad", level = LogLevel.Info, who = "ana", text = "User [ana] signed in to [DSM]", ip = "10.0.0.4").connectionEvent()
        assertEquals("User ana signed in to DSM", signIn.title)
        assertEquals("ana • 10.0.0.4", signIn.detail)
        assertNull(signIn.at)
    }

    @Test
    fun ownActionsJoinLogLinesNewestFirst() {
        val log = ActivityEvent(EventKind.Login, "User ana signed in", "", LocalDateTime.of(2026, 12, 4, 9, 0))
        val refused = ActionJournal.Entry(1, "Docker Container: start", "plex", ok = false, at = LocalDateTime.of(2026, 12, 4, 10, 0))
        val merged = mergeEvents(listOf(log), listOf(refused))!!
        assertEquals(listOf(EventKind.Action, EventKind.Login), merged.map { it.kind })
        assertTrue(merged.first().failed)
        assertEquals(listOf(EventKind.Action), mergeEvents(null, listOf(refused))!!.map { it.kind })
        assertNull(mergeEvents(null, emptyList()))
    }

    @Test
    fun anUploadLogCenterWroteShowsOnce() {
        val nasLine = ActivityEvent(EventKind.Upload, "Upload IMG_1.jpg", "/photo • ana", LocalDateTime.of(2026, 12, 4, 10, 1))
        val ours = ActionJournal.Entry(2, "Upload IMG_1.jpg", "/photo", ok = true, at = LocalDateTime.of(2026, 12, 4, 10, 0))
        assertEquals(listOf(EventKind.Upload), mergeEvents(listOf(nasLine), listOf(ours))!!.map { it.kind })
        val later = ours.copy(at = LocalDateTime.of(2026, 12, 4, 11, 0))
        assertEquals(2, mergeEvents(listOf(nasLine), listOf(later))!!.size)
    }
}
