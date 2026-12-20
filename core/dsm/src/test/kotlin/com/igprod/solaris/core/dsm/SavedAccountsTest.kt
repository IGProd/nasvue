package com.igprod.solaris.core.dsm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The list of saved NAS as the store keeps it: every field back, broken entries skipped. */
class SavedAccountsTest {

    private val office = SavedNas(
        id = "a1",
        endpoint = DsmEndpoint("nas.example.test", 5001, https = true),
        account = "owner",
        name = "Office",
        model = "DS923+",
        bays = 4,
        certificateSha256 = "ab12",
    )
    private val home = SavedNas(
        id = "b2",
        endpoint = DsmEndpoint("10.0.0.20", 5000, https = false),
        account = "admin",
        name = "",
        model = "",
        bays = 0,
        certificateSha256 = null,
    )

    @Test
    fun everyFieldComesBack() {
        assertEquals(listOf(office, home), decodeAccounts(encodeAccounts(listOf(office, home))))
    }

    @Test
    fun noCertificateStaysNull() {
        assertNull(decodeAccounts(encodeAccounts(listOf(home))).single().certificateSha256)
    }

    @Test
    fun entriesWithoutIdAddressOrAccountAreSkipped() {
        val text = """[{"id":"","host":"h","account":"a"},{"id":"x","host":"","account":"a"},{"id":"y","host":"h"},{"id":"z","host":"h","account":"a"}]"""
        assertEquals(listOf("z"), decodeAccounts(text).map { it.id })
    }

    @Test
    fun unreadableTextGivesNoNas() {
        assertTrue(decodeAccounts("not json").isEmpty())
        assertTrue(decodeAccounts("{}").isEmpty())
    }
}
