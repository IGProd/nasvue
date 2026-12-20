package com.igprod.solaris.core.dsm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ActionJournalTest {

    @Test
    fun writesAreTold() {
        assertEquals("start", writeVerb("start", emptyMap()))
        assertEquals("set config", writeVerb("set_config", emptyMap()))
        assertEquals("apply", writeVerb("notify", mapOf("action" to "apply")))
        assertNull(writeVerb("get", emptyMap()))
        assertNull(writeVerb("list", mapOf("action" to "load")))
    }

    @Test
    fun areaAndDetailRead() {
        assertEquals("Docker Container", areaOf("SYNO.Docker.Container"))
        assertEquals("Package Control", areaOf("SYNO.Core.Package.Control"))
        assertEquals("Region NTP", areaOf("SYNO.Core.Region.NTP"))
        assertEquals("plex", detailOf(mapOf("name" to "plex", "password" to "secret")))
        assertEquals("a, b", detailOf(mapOf("path" to listOf("a", "b"))))
        assertEquals("", detailOf(mapOf("passwd" to "secret", "poweron_tasks" to RawParam("[]"))))
    }
}
