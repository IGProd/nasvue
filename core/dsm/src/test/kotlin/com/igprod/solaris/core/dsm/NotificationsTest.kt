package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.LogLevel
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationsTest {

    private val load = JSONObject(
        """{"items":[
        {"className":"SYNO.SDS.StorageManager.Instance","title":"StorageManager:volume_degraded",
         "msg":["{\"%VOLUME%\":\"%POOL% volume\",\"%POOL%\":\"Pool 1\",\"%HOSTNAME%\":\"nas\"}"],"time":1733000000},
        {"className":"","title":"dsmnotify:system_up","msg":[],"time":1733100000,"level":"NOTIFICATION_INFO"}],"total":2}""",
    )

    private val strings = JSONObject(
        """{"StorageManager:volume_degraded":{"title":"%VOLUME% degraded",
        "msg":"%VOLUME% on %HOSTNAME% is degraded.<br>Repair it&nbsp;now &amp; <b>soon</b>.","level":"NOTIFICATION_WARN"}}""",
    )

    @Test
    fun keysBecomeTheirTextsNewestFirst() {
        val list = notificationsOf(load, strings)
        assertEquals(listOf(1_733_100_000L, 1_733_000_000L), list.map { it.time })
        assertEquals("System up", list[0].title)
        assertEquals(LogLevel.Info, list[0].level)
        assertEquals("Pool 1 volume degraded", list[1].title)
        assertEquals("Pool 1 volume on nas is degraded. Repair it now & soon.", list[1].body)
        assertEquals(LogLevel.Warning, list[1].level)
    }

    @Test
    fun withoutTextsKeysStayReadable() {
        val list = notificationsOf(load, null)
        assertEquals("Volume degraded", list[1].title)
        assertEquals("", list[1].body)
        assertEquals(LogLevel.Error, notifyLevelOf("NOTIFICATION_CRITICAL"))
    }
}
