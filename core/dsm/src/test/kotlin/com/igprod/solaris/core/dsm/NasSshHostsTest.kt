package com.igprod.solaris.core.dsm

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Removing a NAS left the SSH key trusted for it, with its address and port, in the terminal's file (14 Dec 2026):
 * removing now forgets the keys of that NAS, and only those. Keys an earlier version left behind go at the next start.
 */
class NasSshHostsTest {

    @Test
    fun eachNasAddressAndPortHasItsOwnPlace() {
        assertEquals("nas-1|192.0.2.10|22", NasSshHosts.place("nas-1", "192.0.2.10", 22))
    }

    @Test
    fun removingANasForgetsOnlyItsKeys() {
        val places = listOf("nas-1|192.0.2.10|22", "nas-1|nas.example.com|22022", "nas-10|192.0.2.10|22", "nas-2|192.0.2.11|22")
        assertEquals(listOf("nas-1|192.0.2.10|22", "nas-1|nas.example.com|22022"), NasSshHosts.placesOf("nas-1", places))
        assertEquals(emptyList<String>(), NasSshHosts.placesOf("nas-3", places))
    }

    @Test
    fun keysOfNasNoLongerSavedAreFound() {
        val places = listOf("nas-1|192.0.2.10|22", "gone|127.0.0.1|22022", "nas-10|192.0.2.10|22")
        assertEquals(listOf("gone|127.0.0.1|22022"), NasSshHosts.placesNotOf(listOf("nas-1", "nas-10"), places))
        assertEquals(places, NasSshHosts.placesNotOf(emptyList(), places))
    }
}
