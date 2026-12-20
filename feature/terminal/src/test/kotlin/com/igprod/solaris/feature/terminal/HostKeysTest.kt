package com.igprod.solaris.feature.terminal

import kotlinx.coroutines.test.runTest
import org.connectbot.sshlib.PublicKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HostKeysTest {
    private val nasKey = PublicKey("ssh-ed25519", byteArrayOf(0x00, 0x0b, 0x7f, -0x01))
    private val otherKey = PublicKey("ssh-ed25519", byteArrayOf(0x01, 0x02))

    @Test
    fun keysAreKeptAsTypeAndHex() {
        assertEquals("ssh-ed25519 000b7fff", keyText(nasKey))
    }

    @Test
    fun eachNasAddressAndPortHasItsOwnKey() {
        assertEquals("nas-1|192.0.2.10|22", HostKeys.place("nas-1", "192.0.2.10", 22))
    }

    @Test
    fun theTrustedKeyConnectsWithoutAsking() = runTest {
        val asked = mutableListOf<HostKeyCheck>()
        val verifier = AskingVerifier(keyText(nasKey), ask = { asked += it; false }, keep = { error("kept again") })

        assertTrue(verifier.verify(nasKey))
        assertTrue(asked.isEmpty())
    }

    @Test
    fun aFirstKeyIsAskedAboutThenKept() = runTest {
        val asked = mutableListOf<HostKeyCheck>()
        var kept: PublicKey? = null
        val verifier = AskingVerifier(null, ask = { asked += it; true }, keep = { kept = it })

        assertTrue(verifier.verify(nasKey))
        assertEquals(1, asked.size)
        assertFalse(asked.single().changed)
        assertEquals("ssh-ed25519", asked.single().type)
        assertTrue(asked.single().fingerprint.startsWith("SHA256:"))
        assertEquals(nasKey, kept)
    }

    @Test
    fun aChangedKeyWarnsAndARefusalKeepsNothing() = runTest {
        val asked = mutableListOf<HostKeyCheck>()
        var kept: PublicKey? = null
        val verifier = AskingVerifier(keyText(nasKey), ask = { asked += it; false }, keep = { kept = it })

        assertFalse(verifier.verify(otherKey))
        assertTrue(asked.single().changed)
        assertNull(kept)
    }
}
