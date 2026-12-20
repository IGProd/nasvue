package com.igprod.solaris.core.dsm

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkTest {

    @Test
    fun answersBecomeTheNetwork() {
        val network = networkOf(
            interfaces = dataObject(
                JSONObject(
                    """{"success":true,"data":[
                    {"ifname":"eth0","type":"lan","status":"connected","ip":"10.0.0.5","mask":"255.255.255.0","speed":1000,"use_dhcp":true},
                    {"ifname":"eth1","type":"lan","status":"disconnected","ip":"","speed":-1,"use_dhcp":true},{"type":"lan"}]}""",
                ),
            ),
            quickConnect = JSONObject("""{"enabled":true,"server_alias":"example-nas"}"""),
            ddns = JSONObject("""{"records":[{"hostname":"nas.example.net","provider":"Synology","status":"service_ddns_normal","enable":true}],"next_update_time":"x"}"""),
            firewall = JSONObject("""{"enable_firewall":false,"profile_name":"default"}"""),
            proxy = JSONObject("""{"entries":[{},{}]}"""),
            vpn = null,
        )
        assertEquals(listOf("eth0", "eth1"), network.interfaces.map { it.name })
        assertTrue(network.connected)
        assertEquals(1000, network.interfaces[0].speedMbps)
        assertEquals(0, network.interfaces[1].speedMbps)
        assertEquals(true, network.quickConnect)
        assertEquals("example-nas", network.quickConnectId)
        assertTrue(network.ddns!!.single().working)
        assertEquals(false, network.firewall)
        assertEquals(2, network.proxyRules)
        assertNull(network.vpn)
    }

    @Test
    fun partsTheNasKeepsStayUnknown() {
        // VPN Server gives the protocol's number and, in login_time, how long the client has been connected.
        val network = networkOf(
            JSONObject().put(LIST_DATA, org.json.JSONArray()),
            JSONObject(),
            null,
            JSONObject(),
            null,
            JSONObject("""{"items":[{"id":"3","user":"ana","ip_from":"203.0.113.9","ip_as":"10.8.0.2","prtltype":3,"login_time":3725}],"total":1}"""),
            JSONObject("""{"openvpn":{"serv_enable":true,"serv_run":true,"serv_ip":"10.8.0.1","con_count":1},"pkg":{"active":true}}"""),
        )
        assertFalse(network.connected)
        assertNull(network.quickConnect)
        assertNull(network.ddns)
        assertNull(network.firewall)
        assertNull(network.proxyRules)
        assertEquals("OpenVPN", network.vpn!!.single().protocol)
        assertEquals(3725L, network.vpn!!.single().seconds)
        assertEquals(1, network.vpnProtocols!!.single().clients)
    }

    @Test
    fun `providers are keyed by id and no name shows twice`() {
        fun provider(id: String, provider: String, registrable: Boolean = false) =
            JSONObject().put("id", id).put("provider", provider).put("registrable", registrable)
        val providers = ddnsProvidersOf(
            listOf(
                provider("Synology", "Synology", registrable = true),
                provider("NoIP.com", "NoIP.com"),
                provider("Cloudflare", "Cloudflare"),
                provider("NoIP.com", "NoIP.com"),
                provider("USER_home", "USER_home"),
                provider("Cloudflare_v6", "Cloudflare"),
            ),
        )
        assertEquals(
            listOf("*home", "Cloudflare (Cloudflare)", "Cloudflare (Cloudflare_v6)", "No-IP.com", "Synology"),
            providers.map { it.name },
        )
        assertEquals(listOf("USER_home", "Cloudflare", "Cloudflare_v6", "NoIP.com", "Synology"), providers.map { it.id })
        assertTrue(providers.single { it.id == "Synology" }.registrable)
    }
}
