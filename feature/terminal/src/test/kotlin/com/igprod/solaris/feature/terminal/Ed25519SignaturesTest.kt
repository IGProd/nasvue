package com.igprod.solaris.feature.terminal

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.PublicKey
import java.security.Security
import java.security.Signature

class Ed25519SignaturesTest {

    /**
     * A key class of its own, as the SSH library's Ed25519 key is when the phone's key factories refuse a NAS's
     * ssh-ed25519 host key (the phone's Ed25519 signatures then refuse it too). Nasvue's provider checks it. (The
     * JVM's own provider takes such keys, so the provider is named here.)
     */
    @Test
    fun hostKeysInTheSshLibrarysKeyClassAreChecked() {
        val pair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
        val data = "exchange hash".toByteArray()
        val signature = Signature.getInstance("Ed25519").run {
            initSign(pair.private)
            update(data)
            sign()
        }
        val libraryKey = ForeignKey(pair.public.encoded)

        Ed25519Signatures.install()
        Ed25519Signatures.install()
        assertEquals(1, Security.getProviders().count { it.name == Ed25519Signatures.NAME })
        fun verifies(signed: ByteArray, sig: ByteArray) = Signature.getInstance("Ed25519", Ed25519Signatures.NAME).run {
            initVerify(libraryKey)
            update(signed)
            verify(sig)
        }
        assertTrue(verifies(data, signature))
        assertFalse(verifies("another hash".toByteArray(), signature))
        assertFalse(verifies(data, signature.copyOf().also { it[0] = (it[0] + 1).toByte() }))
    }

    @Test
    fun rawKeyIsTheLast32BytesOfAnEd25519KeyOnly() {
        val ed = KeyPairGenerator.getInstance("Ed25519").generateKeyPair().public
        assertArrayEquals(ed.encoded.copyOfRange(12, 44), Ed25519Signatures.raw(ed))
        val rsa = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair().public
        assertNull(Ed25519Signatures.raw(rsa))
    }

    /** An X.509 Ed25519 key in a class no provider knows. */
    private class ForeignKey(private val bytes: ByteArray) : PublicKey {
        override fun getAlgorithm() = "Ed25519"

        override fun getFormat() = "X.509"

        override fun getEncoded(): ByteArray = bytes.copyOf()
    }
}
