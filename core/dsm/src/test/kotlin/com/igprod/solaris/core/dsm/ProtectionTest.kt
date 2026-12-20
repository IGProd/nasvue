package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.DosProtection
import com.igprod.solaris.core.model.LockRule
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtectionTest {

    @Test
    fun accountProtectionReadsAndSavesTheFieldsOfDsmsForm() {
        val read = accountProtectionOf(
            JSONObject(
                """{"enabled":true,"untrust_try":10,"untrust_minute":1,"untrust_lock":30,"trust_try":30,"trust_minute":1,"trust_lock":30}""",
            ),
        )
        assertTrue(read.enabled)
        assertEquals(LockRule(10, 1, 30), read.untrusted)
        assertEquals(LockRule(30, 1, 30), read.trusted)
        val sent = accountProtectionParams(read.copy(enabled = false, untrusted = LockRule(5, 2, 60)))
        assertEquals(
            mapOf(
                "enabled" to false,
                "untrust_try" to 5,
                "untrust_minute" to 2,
                "untrust_lock" to 60,
                "trust_try" to 30,
                "trust_minute" to 1,
                "trust_lock" to 30,
            ),
            sent,
        )
    }

    @Test
    fun lockedClientsComeFromBothListsNewestFirst() {
        val untrusted = JSONObject(
            """{"total":1,"users":[{"uid":1026,"name":"anna","time":1765000000,"ip":"<a>","agent":"Chrome"}]}""",
        )
        val trusted = JSONObject(
            """{"total":2,"devices":[{"id":"c-1","name":"Office PC","time":1765100000,"ip":"<b>","agent":""},{"id":"","name":"no id"}]}""",
        )
        val locked = lockedOf(untrusted, trusted)
        assertEquals(listOf("c-1", "1026"), locked.map { it.id })
        assertTrue(locked[0].trusted)
        assertFalse(locked[1].trusted)
        assertEquals("anna", locked[1].name)
        assertEquals(1765000000L, locked[1].since)
        assertEquals("Chrome", locked[1].agent)
        assertTrue(lockedOf(JSONObject(), JSONObject()).isEmpty())
    }

    @Test
    fun dosProtectionIsTheListDsmAnswers() {
        val answer = JSONObject().put(
            LIST_DATA,
            JSONArray("""[{"adapter":"eth0","dos_protect_enable":true},{"adapter":"eth1","dos_protect_enable":false},{"adapter":""}]"""),
        )
        assertEquals(listOf(DosProtection("eth0", true), DosProtection("eth1", false)), dosOf(answer))
        assertTrue(dosOf(JSONObject()).isEmpty())
        assertNull(dosOf(JSONObject()).firstOrNull())
    }
}
