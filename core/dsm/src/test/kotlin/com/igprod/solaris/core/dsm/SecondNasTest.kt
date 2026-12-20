package com.igprod.solaris.core.dsm

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The first NAS is free and a second one is Nasvue Pro; the demo NAS never counts, and never adds one for free. */
class SecondNasTest {

    private val home = DsmEndpoint("192.168.1.20", 5001, https = true)
    private val office = DsmEndpoint("office.example.com", 5001, https = true)

    private fun saved(id: String, endpoint: DsmEndpoint, account: String = "admin") =
        SavedNas(id, endpoint, account, name = id, model = "DS224+", bays = 2, certificateSha256 = null)

    private val demo = saved("demo", DemoNas.endpoint, DemoNas.ACCOUNT)
    private val first = saved("home", home)

    @Test
    fun theFirstNasIsFreeEvenAfterTheDemo() {
        assertFalse(secondNas(emptyList(), home, "admin", replacing = null))
        assertFalse(secondNas(listOf(demo), home, "admin", replacing = null))
        // The demo changed into the one real NAS.
        assertFalse(secondNas(listOf(demo), home, "admin", replacing = demo.id))
    }

    @Test
    fun anotherNasBesideARealOneIsPro() {
        assertTrue(secondNas(listOf(first), office, "admin", replacing = null))
        assertTrue(secondNas(listOf(demo, first), office, "admin", replacing = null))
        // The same NAS with another account is one more NAS on the phone.
        assertTrue(secondNas(listOf(first), home, "sara", replacing = null))
    }

    @Test
    fun theDemoChangedIntoASecondNasIsPro() {
        assertTrue(secondNas(listOf(demo, first), office, "admin", replacing = demo.id))
    }

    @Test
    fun changingOrSigningInAgainToTheSavedNasAddsNone() {
        assertFalse(secondNas(listOf(first), office, "admin", replacing = first.id))
        assertFalse(secondNas(listOf(demo, first), home, "ADMIN", replacing = null))
        assertFalse(secondNas(listOf(first), DemoNas.endpoint, DemoNas.ACCOUNT, replacing = null))
    }
}
