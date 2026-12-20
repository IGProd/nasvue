package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.NasConnection
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionsTest {

    @Test
    fun connectionsComeFromDsmsListWithHowLongTheyLasted() {
        val answer = JSONObject(
            """{"systime":"2026/12/7 1:05:00","total":3,"items":[
                {"who":"admin","from":"phone","type":"HTTP/HTTPS","descr":"DSM","time":"2026/12/7 0:59:30","did":"d1","pid":0,"can_be_kicked":true,"is_current_connected":true},
                {"who":"anna","from":"laptop","type":"SMB","descr":"","time":"2026/12/6 23:05:00","pid":4242,"can_be_kicked":true},
                {"who":"guest","from":"tv","protocol":"AFP","time":"soon","can_be_kicked":false}
            ]}""",
        )
        val list = connectionsOf(answer)
        assertEquals(NasConnection("admin", "phone", "HTTP/HTTPS", "DSM", 330, "d1", 0, canEnd = true, current = true), list[0])
        assertTrue(list[0].web)
        assertEquals(7_200L, list[1].seconds)
        assertEquals(4242L, list[1].pid)
        assertFalse(list[1].current)
        assertEquals("AFP", list[2].type)
        assertNull(list[2].seconds)
        assertFalse(list[2].canEnd)
        assertTrue(connectionsOf(JSONObject()).isEmpty())
    }

    @Test
    fun timesReadAsDsmsPageAndAsSeconds() {
        assertEquals(60L, connectionTime("2026/1/2 3:04:05")!! - connectionTime("2026/01/02 03:03:05")!!)
        assertEquals(1_700_000_000L, connectionTime(1_700_000_000))
        assertEquals(1_700_000_000L, connectionTime("1700000000"))
        assertNull(connectionTime(""))
        assertNull(connectionTime(null))
    }

    @Test
    fun kickSendsWebConnectionsByDeviceAndServicesByProcess() {
        val web = NasConnection("admin", "phone", "HTTP/HTTPS", "Synology Photos", 10, "d1", 0, canEnd = true, current = false)
        val smb = NasConnection("anna", "laptop", "SMB", "", 10, "", 4242, canEnd = true, current = false)
        val params = endParams(listOf(web, smb))
        assertEquals(listOf(mapOf("did" to "d1", "who" to "admin", "descr" to "Synology Photos", "from" to "phone")), params["http_conn"])
        assertEquals(listOf(mapOf("pid" to 4242L, "type" to "SMB", "who" to "anna", "from" to "laptop")), params["service_conn"])
    }
}
