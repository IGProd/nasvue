package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.AntivirusSettings
import com.igprod.solaris.core.model.DhcpClient
import com.igprod.solaris.core.model.DhcpReservation
import com.igprod.solaris.core.model.DhcpSubnet
import com.igprod.solaris.core.model.DnsRecord
import com.igprod.solaris.core.model.DnsZone
import com.igprod.solaris.core.model.IndexedFolder
import com.igprod.solaris.core.model.QuarantinedFile
import com.igprod.solaris.core.model.VpnKind
import com.igprod.solaris.core.model.VpnProtocol
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The answers of the package pages, in the shapes the packages' own pages read (numbers come as text too). */
class PackagePagesTest {
    @Test
    fun `reads a scan in progress as Antivirus's Overview does`() {
        val state = antivirusStateOf(
            JSONObject(
                """{"sysStatus":"scanning","scanRoundIndex":"2","scanRoundTotal":"2","scanFileCountTotal":"1000",
                   "scan":{"scanned":"500","processed":"1","failed":"0"},"procFailCount":0,"releaseDate":"2026-12-4 21:05",
                   "updaterStatus":"normal","quarantineCount":3,"licenceType":"Free","licenceExpire":"Unknown",
                   "downloadSizeNow":"0","downloadSizeTotal":"0",
                   "button":{"isPaused":false,"isPauseDisabled":false,"isStopDisabled":false}}""",
            ),
        )
        assertTrue(state.scanning)
        assertFalse(state.canScan)
        assertEquals(500L, state.scanned)
        assertEquals(1L, state.handled)
        assertEquals("2026-12-4 21:05", state.definitions)
        assertEquals(3, state.quarantined)
        // Round 2 of 2, half of its files: three quarters of the whole scan.
        assertEquals(0.75f, state.progress!!, 0.001f)
    }

    @Test
    fun `unknown definitions and a quiet NAS`() {
        val state = antivirusStateOf(JSONObject("""{"sysStatus":"secure","releaseDate":"Unknown","updaterStatus":"obsolete"}"""))
        assertNull(state.definitions)
        assertTrue(state.definitionsOld)
        assertTrue(state.canScan)
        assertNull(state.progress)
    }

    @Test
    fun `a finished scan blocks new scans only when the licence ran out`() {
        assertFalse(antivirusStateOf(JSONObject("""{"sysStatus":"completed","licenceExpire":"0"}""")).canScan)
        assertTrue(antivirusStateOf(JSONObject("""{"sysStatus":"completed","licenceExpire":"120"}""")).canScan)
    }

    @Test
    fun `quarantined files show at their shared folder path`() {
        val files = quarantinedOf(
            JSONArray(
                """[{"originalPath":"/volume1/docs/a.exe","volumePath":"/volume1","sharePath":"","threat":"Eicar","quarantineTime":"2026-12-5 07:00:00","renamedName":"q1"},
                   {"originalPath":"/volume1/docs/b.exe","volumePath":"/volume1/docs","sharePath":"/docs","threat":"Win.Test","quarantineTime":"2026-12-5 07:01:00"}]""",
            ),
        )
        assertEquals(
            listOf(
                QuarantinedFile("/volume1/docs/a.exe", "Eicar", "2026-12-5 07:00:00", name = "q1", volume = "/volume1"),
                QuarantinedFile("/docs/b.exe", "Win.Test", "2026-12-5 07:01:00", volume = "/volume1/docs"),
            ),
            files,
        )
    }

    @Test
    fun `antivirus settings`() {
        assertEquals(
            AntivirusSettings(virusAction = "do_nothing", allowList = true, listedTypesOnly = false, smartScan = true, updateFirst = true),
            antivirusSettingsOf(
                JSONObject("""{"enableWhitelist":true,"virusAction":"do_nothing","scanExtensionOnly":false,"smartScan":true,"updateBeforeScan":true}"""),
            ),
        )
    }

    @Test
    fun `vpn protocols, a stopped one without range or clients`() {
        val protocols = vpnProtocolsOf(
            JSONObject(
                """{"pptp":{"serv_enable":false,"serv_run":false,"serv_ip":"10.0.0.1","con_count":0},
                   "openvpn":{"serv_enable":true,"serv_run":true,"serv_ip":"10.8.0.1","con_count":2},
                   "pkg":{"active":true}}""",
            ),
        )
        assertEquals(
            listOf(
                VpnProtocol(VpnKind.OpenVPN, enabled = true, running = true, clients = 2, range = "10.8.0.0 – 10.8.0.255"),
                VpnProtocol(VpnKind.PPTP, enabled = false, running = false, clients = 0, range = ""),
            ),
            protocols,
        )
    }

    @Test
    fun `vpn protocol names from VPN Server's numbers`() {
        assertEquals("OpenVPN", vpnProtocolName("3"))
        assertEquals("L2TP/IPsec", vpnProtocolName("2"))
        assertEquals("PPTP", vpnProtocolName("pptp"))
        assertEquals("WireGuard", vpnProtocolName("WireGuard"))
        assertEquals(VpnKind.OpenVPN, VpnKind.of(3))
        assertNull(VpnKind.of(0))
    }

    @Test
    fun `storage reports with their week days`() {
        val reports = storageReportsOf(
            JSONArray(
                """[{"id":1,"profile_name":"Weekly","status":"success","enable_schedule":true,"week_day":"0100010","hour":3,"minute":30,"link":"/report/1"},
                   {"id":2,"profile_name":"Now","status":"collect_data","enable_schedule":false,"week_day":["0","0","0","0","0","0","1"],"hour":0,"minute":0,"link":""}]""",
            ),
        )
        assertEquals(listOf(1, 5), reports[0].days)
        assertTrue(reports[0].ready)
        assertFalse(reports[0].running)
        assertEquals(listOf(6), reports[1].days)
        assertTrue(reports[1].running)
        assertFalse(reports[1].ready)
    }

    @Test
    fun `search index with each folder's status`() {
        val index = searchIndexOf(
            JSONObject("""{"status":"processing","items":[{"name":"docs","group":false,"text":"processing"}]}"""),
            JSONObject(
                """{"folder":[{"path":"/docs","name":"docs","document":true,"photo":false,"audio":false,"video":true,
                   "additional":{"status":{"text":"processing"}}}]}""",
            ),
        )
        assertEquals("processing", index.status)
        assertEquals(
            listOf(IndexedFolder("/docs", "docs", "processing", documents = true, photos = false, music = false, videos = true)),
            index.folders,
        )
    }

    @Test
    fun `dhcp server with its range, leases and reservations`() {
        val item = dhcpInterfaceOf(
            "eth0",
            JSONObject(
                """{"ipv4":{"enable":true,"pdns":"192.168.1.2","sdns":"","subnetList":[{"startip":"192.168.1.100",
                   "endip":"192.168.1.200","netmask":"255.255.255.0","gateway":"192.168.1.1","activated":true,"leasetime":86400}]}}""",
            ),
            JSONObject("""{"clientList":{"ipv4":[{"clid":"aa:bb:cc:dd:ee:01","ip":"192.168.1.120","hostname":"laptop","expire":"0,5,30"}]}}"""),
            JSONObject("""{"reservationList":{"ipv4":[{"mac":"aa:bb:cc:dd:ee:02","ip":"192.168.1.50","hostname":"printer"}]}}"""),
        )
        assertTrue(item.enabled)
        assertEquals("192.168.1.2", item.primaryDns)
        assertEquals("", item.secondaryDns)
        assertEquals(DhcpSubnet("192.168.1.100", "192.168.1.200", "255.255.255.0", "192.168.1.1", active = true, leaseSeconds = 86_400), item.subnets.single())
        assertEquals(DhcpClient("aa:bb:cc:dd:ee:01", "192.168.1.120", "laptop", "0,5,30"), item.clients.single())
        assertEquals(DhcpReservation("aa:bb:cc:dd:ee:02", "192.168.1.50", "printer"), item.reservations.single())
    }

    @Test
    fun `dhcp server without a range nor lists`() {
        val item = dhcpInterfaceOf("bond0", JSONObject("""{"ipv4":{"enable":false}}"""), null, null)
        assertFalse(item.enabled)
        assertTrue(item.subnets.isEmpty())
        assertTrue(item.clients.isEmpty())
        assertTrue(item.reservations.isEmpty())
    }

    @Test
    fun `dns zones with the resolution service and its forwarders`() {
        val server = dnsServerOf(
            JSONObject(
                """{"items":[{"zone_name":"example.lan","zone_type":"master","domain_name":"example.lan","zone_enable":true,
                   "domain_type":"forward","is_readonly":false},{"zone_name":"1.168.192.in-addr.arpa","zone_type":"slave",
                   "domain_name":"1.168.192.in-addr.arpa","zone_enable":false,"domain_type":"reverse","is_readonly":true}]}""",
            ),
            JSONObject("""{"resolve_enable":true,"forward_enable":true,"forwarder1":"1.1.1.1","forwarder2":""}"""),
        )
        assertEquals(true, server.resolution)
        assertTrue(server.forwarding)
        assertEquals(listOf("1.1.1.1"), server.forwarders)
        assertEquals(
            listOf(
                DnsZone("example.lan", "master", "example.lan", enabled = true, domainType = "forward", readOnly = false),
                DnsZone("1.168.192.in-addr.arpa", "slave", "1.168.192.in-addr.arpa", enabled = false, domainType = "reverse", readOnly = true),
            ),
            server.zones,
        )
    }

    @Test
    fun `dns zones without the resolution settings`() {
        val server = dnsServerOf(JSONObject("""{"items":[]}"""), null)
        assertNull(server.resolution)
        assertFalse(server.forwarding)
        assertTrue(server.forwarders.isEmpty())
        assertTrue(server.zones.isEmpty())
    }

    @Test
    fun `dns records as the record list gives them`() {
        val records = dnsRecordsOf(
            JSONObject(
                """{"items":[{"rr_owner":"nas.example.lan.","rr_ttl":"86400","rr_type":"A","rr_info":"192.168.1.10",
                   "full_record":"nas.example.lan.\t86400\tA\t192.168.1.10"}],"total":1}""",
            ),
        )
        assertEquals(listOf(DnsRecord("nas.example.lan.", "86400", "A", "192.168.1.10", "nas.example.lan.\t86400\tA\t192.168.1.10")), records)
    }
}
