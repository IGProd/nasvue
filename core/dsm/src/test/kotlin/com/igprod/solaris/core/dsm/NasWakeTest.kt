package com.igprod.solaris.core.dsm

import org.json.JSONArray
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NasWakeTest {

    @Test
    fun macAddressesAreReadOnceEachInDsmsForm() {
        val ports = JSONArray(
            """[{"id":"eth0","mac":"00:11:32:aa:bb:cc"},{"id":"eth1","mac":"00-11-32-AA-BB-CD"},
               {"id":"ovs_eth0","mac":"00:11:32:AA:BB:CC"},{"id":"pppoe","mac":""},{"id":"lo","mac":"00:00:00:00:00:00"}]""",
        )
        assertEquals(listOf("00:11:32:AA:BB:CC", "00:11:32:AA:BB:CD"), macsOf(ports))
        assertNull(normalizedMac("00:11:32:AA:BB"))
        assertNull(normalizedMac("00:11:32:AA:BB:CG"))
    }

    @Test
    fun magicPacketIsSixFfThenTheMacSixteenTimes() {
        val packet = magicPacket("00:11:32:AA:BB:CC")
        assertEquals(102, packet.size)
        assertArrayEquals(ByteArray(6) { 0xFF.toByte() }, packet.copyOfRange(0, 6))
        val mac = byteArrayOf(0x00, 0x11, 0x32, 0xAA.toByte(), 0xBB.toByte(), 0xCC.toByte())
        (0 until 16).forEach { assertArrayEquals(mac, packet.copyOfRange(6 + it * 6, 12 + it * 6)) }
    }

    @Test
    fun broadcastAddressOfTheNetwork() {
        val home = byteArrayOf(192.toByte(), 168.toByte(), 1, 37)
        assertArrayEquals(byteArrayOf(192.toByte(), 168.toByte(), 1, 255.toByte()), broadcastOf(home, 24))
        assertArrayEquals(byteArrayOf(10, 0, 3, 255.toByte()), broadcastOf(byteArrayOf(10, 0, 2, 9), 23))
        // A single host or a point-to-point link has no broadcast address.
        assertNull(broadcastOf(home, 32))
        assertNull(broadcastOf(home, 31))
    }
}
