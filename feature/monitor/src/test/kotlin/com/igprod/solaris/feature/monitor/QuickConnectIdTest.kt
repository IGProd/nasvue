package com.igprod.solaris.feature.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuickConnectIdTest {

    @Test
    fun idsThatDsmTakes() {
        listOf("home-nas", "Nas2", "a1", "x".repeat(32)).forEach { assertNull(it, quickConnectIdProblem(it, current = "old")) }
    }

    @Test
    fun idsThatDsmRefuses() {
        listOf("", "a", "1nas", "-nas", "nas-", "my nas", "nas_1", "x".repeat(33)).forEach {
            assertEquals(it, R.string.network_quickconnect_id_rules, quickConnectIdProblem(it, current = "old"))
        }
    }

    @Test
    fun theSameIdIsNoChange() {
        assertEquals(R.string.network_quickconnect_id_same, quickConnectIdProblem("home-nas", current = "home-nas"))
    }
}
