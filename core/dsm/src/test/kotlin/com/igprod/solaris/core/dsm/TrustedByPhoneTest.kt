package com.igprod.solaris.core.dsm

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A NAS saved with a certificate the phone trusted by itself (public CA, nothing pinned) that now shows one the phone
 * does not trust is a change: the sign-in shows the red warning, not the first-time question (MITM on a NAS reached
 * through a public domain, security self-assessment of 13 Dec 2026).
 */
class TrustedByPhoneTest {

    private val public = DsmEndpoint("nas.example.com", 443, https = true)

    private fun saved(endpoint: DsmEndpoint, pin: String? = null) =
        SavedNas("id", endpoint, "admin", name = "nas", model = "DS224+", bays = 2, certificateSha256 = pin)

    @Test
    fun aNasTrustedByThePhoneIsAChange() {
        assertTrue(listOf(saved(public)).trustedByPhoneAt(public))
        // Host names are not case-sensitive.
        assertTrue(listOf(saved(public)).trustedByPhoneAt(public.copy(host = "NAS.Example.com")))
    }

    @Test
    fun aNewOrPinnedNasIsNot() {
        // Nothing saved there: the first-time question.
        assertFalse(emptyList<SavedNas>().trustedByPhoneAt(public))
        assertFalse(listOf(saved(public.copy(port = 5001))).trustedByPhoneAt(public))
        assertFalse(listOf(saved(public.copy(host = "other.example.com"))).trustedByPhoneAt(public))
        // A pinned certificate: DsmClient reports its change itself.
        assertFalse(listOf(saved(public, pin = "ab".repeat(32))).trustedByPhoneAt(public))
        // HTTP has no certificate.
        assertFalse(listOf(saved(public.copy(https = false))).trustedByPhoneAt(public.copy(https = false)))
    }
}
