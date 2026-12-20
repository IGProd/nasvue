package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.CpuLoad
import com.igprod.solaris.core.model.DriveActivity
import com.igprod.solaris.core.model.NasLook
import com.igprod.solaris.core.model.NasHealth
import com.igprod.solaris.core.model.UpdateState
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.net.URL

/** Answers of a real DS720+ on DSM 7.4.1 (identifiers removed), mapped to what the dashboard shows. */
class NasOverviewTest {

    private fun data(name: String) = JSONObject(javaClass.getResource("/ds720/$name.json")!!.readText())

    @Test
    fun overviewOfRealAnswers() {
        val status = overviewOf(data("system_info"), data("system_health"), data("utilization"), data("storage"), data("update"))
        assertEquals("MYNAS", status.name)
        assertEquals("DS720+", status.model)
        assertEquals("DSM 7.4.1 Update 2", status.osVersion)
        // DSM health widget: rule "storage_is_attention" of type 1 is "Warning", never "Healthy".
        assertEquals(NasHealth.Warning, status.health)
        assertEquals("storage_is_attention", status.healthRule)
        assertEquals(33 + 3 + 11, status.cpuPercent)
        assertEquals(39, status.ramPercent)
        // (1 714 557 870 080 + 553 020 137 472) / (1 915 211 816 960 + 955 443 662 848)
        assertEquals(79, status.storagePercent)
        assertEquals(52, status.temperatureCelsius)
        assertEquals(1L * 3600 + 26 * 60 + 56, status.uptimeSeconds)
        assertEquals(UpdateState.UpToDate, status.update)
        assertEquals(2, status.bays)
        assertEquals(NasLook.TwoBayTrays, status.look)
    }

    @Test
    fun liveSampleOfRealAnswer() {
        val sample = liveSampleOf(data("utilization"))
        assertEquals(33 + 3 + 11, sample.cpuPercent)
        assertEquals(39, sample.ramPercent)
        // This answer was read without its network part: no traffic, rather than a failure.
        assertEquals(0L, sample.receivedPerSecond)
        assertEquals(0L, sample.sentPerSecond)
    }

    @Test
    fun liveSampleTakesTheTotalOfAllInterfaces() {
        val usage = JSONObject(
            """
            {"cpu": {"user_load": 5, "system_load": 2, "other_load": 1}, "memory": {"real_usage": 61},
             "network": [{"device": "eth0", "rx": 100, "tx": 50}, {"device": "total", "rx": 245760, "tx": 10240}]}
            """.trimIndent(),
        )
        val sample = liveSampleOf(usage)
        assertEquals(8, sample.cpuPercent)
        assertEquals(61, sample.ramPercent)
        assertEquals(245_760L, sample.receivedPerSecond)
        assertEquals(10_240L, sample.sentPerSecond)
    }

    @Test
    fun liveSampleReadsEveryResourceOfAFullAnswer() {
        // DS720+ on DSM 7.4.1, two drives, two volumes, two network ports.
        val sample = liveSampleOf(data("utilization_full"))
        assertEquals(4 + 2 + 2, sample.cpuPercent)
        assertEquals(CpuLoad(4, 2, 2, 0.53f, 0.84f, 0.95f), sample.cpu)
        assertEquals(35, sample.ramPercent)
        assertEquals(6_291_456L * 1_024, sample.memory.installedBytes)
        assertEquals(5_914_756L * 1_024, sample.memory.totalBytes)
        assertEquals((5_914_756L - 268_504 - 3_515_716 - 13_300) * 1_024, sample.memory.usedBytes)
        assertEquals(11, sample.memory.swapPercent)
        assertEquals(626_636L, sample.receivedPerSecond)
        assertEquals(40_804L, sample.sentPerSecond)
        assertEquals(listOf("eth0", "eth1"), sample.interfaces.map { it.name })
        assertEquals(1, sample.diskPercent)
        assertEquals(64_170L, sample.diskReadPerSecond)
        assertEquals(887_978L, sample.diskWritePerSecond)
        assertEquals(DriveActivity("Drive 1", 3, 64_170, 856_576), sample.drives.first())
        assertEquals(listOf("volume1", "volume2"), sample.volumes.map { it.name })
        assertEquals(1_796_236_273L, sample.takenAt)
    }

    @Test
    fun healthFollowsTheDsmRuleType() {
        fun health(type: Int?) = overviewOf(
            null,
            JSONObject().put("hostname", "NAS").apply { if (type != null) put("rule", JSONObject().put("id", "x").put("type", type)) },
            null,
            null,
            null,
        ).health
        assertEquals(NasHealth.Critical, health(0))
        assertEquals(NasHealth.Warning, health(1))
        assertEquals(NasHealth.Healthy, health(2))
        assertEquals(NasHealth.Healthy, health(null))
    }

    @Test
    fun withoutHealthWidgetTheVolumesDecide() {
        val storage = data("storage")
        assertEquals(NasHealth.Warning, overviewOf(null, null, null, storage, null).health)
        storage.getJSONArray("volumes").getJSONObject(0).put("status", "crashed")
        assertEquals(NasHealth.Critical, overviewOf(null, null, null, storage, null).health)
    }

    @Test
    fun updateStates() {
        fun update(json: String) = overviewOf(null, null, null, null, JSONObject(json))
        assertEquals(UpdateState.Available, update("""{"update":{"available":true,"version":"DSM 7.4.2-91000"}}""").update)
        assertEquals("DSM 7.4.2-91000", update("""{"update":{"available":true,"version":"DSM 7.4.2-91000"}}""").updateVersion)
        assertEquals(UpdateState.Unknown, update("""{"update":{"available":false,"rss_result":"failed"}}""").update)
        assertEquals(UpdateState.Unknown, overviewOf(null, null, null, null, null).update)
    }

    @Test
    fun versionAndUptimeText() {
        assertEquals("DSM 7.4.1 Update 2", displayVersion("DSM 7.4.1-90080 Update 2"))
        assertEquals("DSM 7.2.2", displayVersion("DSM 7.2.2-72806"))
        assertEquals("DSM 6.2.4 Update 7", displayVersion("DSM 6.2.4-25556 Update 7"))
        assertEquals(30L * 86_400 + 5, uptimeSeconds("720:0:5"))
        assertEquals(86_400L + 7_200 + 180 + 4, uptimeSeconds("1:2:3:4"))
        assertEquals(0L, uptimeSeconds("soon"))
    }

    @Test
    fun looksFromModelNames() {
        assertEquals(NasLook.OneBayBlack, NasLook.of("DS124"))
        assertEquals(NasLook.OneBayWhite, NasLook.of("DS120j"))
        assertEquals(NasLook.TwoBayBlack, NasLook.of("DS224+"))
        assertEquals(NasLook.TwoBayTrays, NasLook.of("DS720+"))
        assertEquals(NasLook.TwoBayWhite, NasLook.of("ds223j"))
        assertEquals(NasLook.FourBayTrays, NasLook.of("DS923+"))
        assertEquals(NasLook.FourBayGrille, NasLook.of("DS420j"))
        assertEquals(NasLook.FiveBayTrays, NasLook.of("DS1522+"))
        assertEquals(NasLook.SixBayTopBar, NasLook.of("DS1621+"))
        assertEquals(NasLook.EightBayTopBar, NasLook.of("DS1821+"))
        assertEquals(NasLook.TwelveBayTower, NasLook.of("DS3622xs+"))
        assertEquals(NasLook.Rack2U8Bay, NasLook.of("RS1221+"))
        assertEquals(NasLook.Rack2U12Bay, NasLook.of("SA3410"))
        assertEquals(NasLook.DvaFourBay, NasLook.of("DVA3221"))
        assertEquals(NasLook.RackBezel4U, NasLook.of("HD6500"))
        // A model the table does not know yet: its series, and DSM's own bay count when it gave one.
        assertEquals(NasLook.FourBayTrays, NasLook.of("DS-unknown", bays = 4))
        assertEquals(NasLook.TwoBayTrays, NasLook.of("DS727+"))
        assertEquals(NasLook.Rack1U4Bay, NasLook.of("RS829+"))
    }

    @Test
    fun ssdpFindsSynologyNasOnly() {
        val xml = javaClass.getResource("/ds720/ssdp_desc.xml")!!.readText()
        val location = URL("http://192.168.1.50:18500/ssdp/desc-DSM-eth0.xml")
        assertEquals(FoundNas("MYNAS", "DS720+", "192.168.1.50", 18500), parseDescription(xml, location))
        assertEquals(18501, parseDescription(xml, location)?.httpsPort)
        val router = xml.replace("<modelType>NAS</modelType>", "<modelType>Router</modelType>")
            .replace("Synology NAS", "Synology Router")
        assertNull(parseDescription(router, location))
        assertNull(parseDescription(xml.replace("Synology", "Other"), location))
        val answer = "HTTP/1.1 200 OK\r\nCACHE-CONTROL: max-age=1800\r\nLocation: http://192.168.1.50:18500/ssdp/desc-DSM-eth0.xml\r\n\r\n"
        assertEquals("http://192.168.1.50:18500/ssdp/desc-DSM-eth0.xml", ssdpLocation(answer))
    }

    @Test
    fun dsmErrorCodes() {
        assertEquals(DsmError.OtpRequired::class, DsmError.auth(403)::class)
        assertEquals(DsmError.OtpWrong::class, DsmError.auth(404)::class)
        assertEquals(DsmError.WrongCredentials::class, DsmError.auth(400)::class)
        assertEquals(DsmError.IpBlocked::class, DsmError.auth(407)::class)
        assertEquals(DsmError.SessionExpired::class, DsmError.common("SYNO.Core.System", 119)::class)
        assertEquals(DsmError.NotAllowed::class, DsmError.common("SYNO.Core.System", 105)::class)
    }

    @Test
    fun requestValues() {
        assertEquals("\"storage\"", encodeValue("storage", json = true))
        assertEquals("true", encodeValue(true, json = true))
        assertEquals("[\"a\",\"b\"]", encodeValue(listOf("a", "b"), json = true))
        assertEquals("a,b", encodeValue(listOf("a", "b"), json = false))
        val apis = parseApiInfo(
            JSONObject("""{"SYNO.Core.System":{"maxVersion":3,"minVersion":1,"path":"entry.cgi","requestFormat":"JSON"}}"""),
        )
        assertEquals(DsmApi("SYNO.Core.System", "entry.cgi", 1, 3, jsonRequests = true), apis["SYNO.Core.System"])
    }
}
