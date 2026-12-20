package com.igprod.solaris.core.dsm

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * An address pasted from a browser ("https://nas.example.com:5001/") failed before reaching anything, with
 * "Sign-in failed. Try again." (13 Dec 2026): the sign-in now keeps its host, and takes its scheme and port.
 */
class TypedAddressTest {

    @Test
    fun aPastedAddressGivesItsHostSchemeAndPort() {
        assertEquals(TypedAddress("nas.example.com", https = true, port = 443), typedAddress("https://nas.example.com:443/"))
        assertEquals(TypedAddress("nas.example.com", https = true), typedAddress(" HTTPS://nas.example.com/webman/index.cgi "))
        assertEquals(TypedAddress("192.168.1.20", https = false, port = 5000), typedAddress("http://192.168.1.20:5000"))
        assertEquals(TypedAddress("nas.example.com", port = 5001), typedAddress("nas.example.com:5001"))
        assertEquals(TypedAddress("fe80::1", https = true, port = 5001), typedAddress("https://[fe80::1]:5001/"))
    }

    @Test
    fun aHostOrAddressComesBackAsTyped() {
        assertEquals(TypedAddress("nas.example.com"), typedAddress("nas.example.com"))
        assertEquals(TypedAddress("192.168.1.20"), typedAddress(" 192.168.1.20 "))
        assertEquals(TypedAddress("fe80::1"), typedAddress("fe80::1"))
        assertEquals(TypedAddress("nas.example.com"), typedAddress("nas.example.com/"))
    }
}
