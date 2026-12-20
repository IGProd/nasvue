package com.igprod.solaris.core.dsm

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FirewallTest {

    private val answer = JSONObject(
        """{"name":"default",
        "global":{"policy":"none","rules":[
          {"enable":true,"name":"","port_direction":"","port_group":"all","ports":"all","protocol":"all","source_ip_group":"netmask","source_ip":"192.168.1.0/255.255.255.0","policy":"allow","log":false},
          {"enable":false,"name":"apps","port_direction":"","port_group":"service","ports":"dsm_https,smb","protocol":"tcp","source_ip_group":"geoip","source_ip":"MA,FR","policy":"allow","log":true}]},
        "eth0":{"policy":"drop","rules":[
          {"enable":true,"name":"","port_direction":"destination","port_group":"custom","ports":"22","protocol":"tcp","source_ip_group":"ip","source_ip":"10.0.0.9","policy":"drop","log":false}]}}""",
    )

    @Test
    fun answerBecomesTheProfile() {
        val profile = firewallProfileOf("default", answer)
        assertEquals(listOf("eth0", "global"), profile.adapters.map { it.adapter })
        val global = profile.rules(FIREWALL_ALL_INTERFACES)
        assertEquals(FIREWALL_NEXT, global.noMatch)
        assertEquals("192.168.1.0/255.255.255.0", global.rules[0].source)
        assertTrue(global.rules[1].apps)
        assertFalse(global.rules[1].enabled)
        assertTrue(global.rules[1].log)
        val lan = profile.rules("eth0")
        assertEquals(FIREWALL_DROP, lan.noMatch)
        assertFalse(lan.rules.single().allow)
        assertEquals("destination", lan.rules.single().portDirection)
        // An adapter the profile never had: no rules, unmatched traffic allowed.
        assertEquals(FirewallRules("vpn", emptyList(), FIREWALL_ALLOW), profile.rules(FIREWALL_VPN))
    }

    @Test
    fun onlyChangedListsAreWrittenAgain() {
        val original = firewallProfileOf("default", answer)
        val vpn = FirewallRules(FIREWALL_VPN, listOf(FirewallRule(protocol = "udp", portGroup = "custom", ports = "1194", portDirection = "destination")), FIREWALL_DROP)
        val edited = original.with(vpn).copy(name = "home")
        // DSM's own answer for the global list, with a key this app does not know: kept as it came.
        answer.getJSONObject("global").put("extra", 7)
        val json = firewallProfileJson(answer, original, edited)
        assertEquals("home", json.getString("name"))
        assertEquals(7, json.getJSONObject("global").getInt("extra"))
        val written = json.getJSONObject("vpn")
        assertEquals("drop", written.getString("policy"))
        val rule = written.getJSONArray("rules").getJSONObject(0)
        assertEquals(10, rule.length())
        assertEquals("1194", rule.getString("ports"))
        assertEquals("allow", rule.getString("policy"))
        assertEquals("all", rule.getString("source_ip"))
    }

    @Test
    fun newProfileWritesEveryList() {
        val edited = FirewallProfile("lab").with(FirewallRules("eth1", listOf(FirewallRule(allow = false)), FIREWALL_DROP))
        val json = firewallProfileJson(JSONObject(), null, edited)
        assertEquals("lab", json.getString("name"))
        assertEquals("drop", json.getJSONObject("eth1").getJSONArray("rules").getJSONObject(0).getString("policy"))
    }

    @Test
    fun portsAreCheckedAsDsmTakesThem() {
        assertEquals("22,80,443", firewallPorts(" 22, 80 ,443"))
        assertEquals("8000-8100", firewallPorts("8000 - 8100"))
        assertNull(firewallPorts("8100-8000"))
        assertNull(firewallPorts("0"))
        assertNull(firewallPorts("70000"))
        assertNull(firewallPorts("1-2-3"))
        assertNull(firewallPorts(""))
        assertNull(firewallPorts((1..16).joinToString(",")))
    }

    @Test
    fun addressesAndMasks() {
        assertTrue(isIpAddress("192.168.1.20"))
        assertTrue(isIpAddress("fe80::1"))
        assertTrue(isIpAddress("2001:db8:0:0:0:0:0:1"))
        assertFalse(isIpAddress("256.1.1.1"))
        assertFalse(isIpAddress("nas.local"))
        assertFalse(isIpAddress("1:2"))
        assertEquals("255.255.255.0", firewallMask("24"))
        assertEquals("255.255.240.0", firewallMask("/20"))
        assertEquals("255.255.255.0", firewallMask("255.255.255.0"))
        assertEquals("0.0.0.0", firewallMask("0"))
        assertNull(firewallMask("255.0.255.0"))
        assertNull(firewallMask("33"))
    }
}
