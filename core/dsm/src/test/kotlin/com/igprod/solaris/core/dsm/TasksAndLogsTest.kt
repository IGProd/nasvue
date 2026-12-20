package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.LogLevel
import com.igprod.solaris.core.model.TaskEnd
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TasksAndLogsTest {

    @Test
    fun tasksKeepTheirOwnerAndKind() {
        val tasks = tasksOf(
            JSONArray(
                """[{"action":"Run: rsync -aP /volume1/a/ /volume1/b/","can_delete":true,"can_edit":true,"can_run":true,"enable":false,
                "id":13,"name":"Sync folders","next_trigger_time":"2024-09-09 12:26","owner":"root","real_owner":"root","type":"script"},
                {"name":"On boot","type":"event_script","enable":true,"owner":"admin","id":2},{"id":4}]""",
            ),
        )
        assertEquals(2, tasks.size)
        assertEquals(13, tasks[0].id)
        assertFalse(tasks[0].enabled)
        assertEquals("2024-09-09 12:26", tasks[0].next)
        assertFalse(tasks[0].event)
        assertTrue(tasks[1].event)
        assertEquals("admin", tasks[1].realOwner)
    }

    @Test
    fun runsComeNewestFirst() {
        val answer = dataObject(
            JSONObject(
                """{"success":true,"data":[
                {"exit_code":0,"exit_type":"normal","start_time":"2024-06-01 00:00:01","stop_time":"2024-06-01 00:00:02","timestamp":"1717192801"},
                {"exit_code":127,"exit_type":"by_signal","start_time":"2024-09-11 00:00:01","stop_time":"2024-09-11 00:00:06","timestamp":"1726005601"},
                {"exit_type":"running","start_time":"2024-09-12 00:00:01","stop_time":"","timestamp":"1726092001"}]}""",
            ),
        )
        val runs = runsOf(answer.optJSONArray(LIST_DATA))
        assertEquals(listOf(TaskEnd.Running, TaskEnd.Signal, TaskEnd.Normal), runs.map { it.end })
        assertNull(runs[0].code)
        assertEquals(127, runs[1].code)
    }

    @Test
    fun dataObjectsStayAsTheyAre() {
        assertEquals("x", dataObject(JSONObject("""{"success":true,"data":{"a":"x"}}""")).optString("a"))
        assertEquals(0, dataObject(JSONObject("""{"success":true}""")).length())
    }

    @Test
    fun downloadsTakeWhatTheyTransferred() {
        val tasks = downloadsOf(
            JSONArray(
                """[{"id":"dbid_12","title":"ubuntu.iso","size":4000,"status":2,"type":"bt","username":"anna",
                "additional":{"detail":{"destination":"downloads/iso"},"transfer":{"size_downloaded":1000,"speed_download":250,"speed_upload":10}}},
                {"id":"dbid_13","title":"x","size":0,"status":105},{"id":"dbid_14","title":"y","size":10,"status":8},{"title":"no id"}]""",
            ),
        )
        assertEquals(3, tasks.size)
        assertEquals(0.25f, tasks[0].progress!!, 0.0001f)
        assertEquals("downloads/iso", tasks[0].destination)
        assertEquals(com.igprod.solaris.core.model.DownloadStatus.Downloading, tasks[0].status)
        assertEquals(com.igprod.solaris.core.model.DownloadStatus.Error, tasks[1].status)
        assertNull(tasks[1].progress)
        assertTrue(tasks[2].done)
        assertEquals(250L, speedsOf(JSONObject("""{"download_rate":250,"upload_rate":10}""")).down)
    }

    @Test
    fun logLinesTakeTheirLevel() {
        val page = logPageOf(
            JSONObject(
                """{"items":[
                {"logtype":"System","level":"err","time":"2025/06/15 10:38:55","who":"SYSTEM","descr":"Volume 1 degraded. "},
                {"logtype":"Connection","level":"warn","time":"2025/06/15 10:30:00","who":"admin","descr":"Failed to sign in"},
                {"logtype":"filestation","time":"2025/06/15 10:00:00","ip":"10.0.0.2","username":"anna","cmd":"upload","filesize":"2048","descr":"/home/a.txt","isdir":false}
                ],"total":321}""",
            ),
        )
        assertEquals(321, page.total)
        assertEquals(listOf(LogLevel.Error, LogLevel.Warning, LogLevel.Info), page.entries.map { it.level })
        assertEquals("Volume 1 degraded.", page.entries[0].text)
        assertEquals("anna", page.entries[2].who)
        assertEquals(2048L, page.entries[2].size)
        assertEquals("upload", page.entries[2].command)
        assertNull(page.entries[0].size)
    }
}
