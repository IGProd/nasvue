package com.igprod.solaris.core.dsm

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UsageHistoryTest {
    @Test
    fun cpuStacksDsmsThreeLoads() {
        val data = JSONObject(
            """{"data_size":3,"time":1764800000,"interval":300,
               "cpu":{"user_load":[10,20,70],"system_load":[5,5,30],"other_load":[1,0,10]}}""",
        )

        val history = usageHistoryOf(HistoryResource.Cpu, data)

        assertEquals(listOf(listOf(16f, 25f, 100f)), history.lines)
        assertEquals(1_764_800_000L, history.endSeconds)
        assertEquals(300L, history.intervalSeconds)
    }

    @Test
    fun networkAddsUpTheInterfacesAndOddValuesCountZero() {
        val data = JSONObject(
            """{"data_size":2,"time":1764800000,"interval":1800,"network":[
               {"device":"eth0","rx":[100,200],"tx":[10,"x"]},
               {"device":"eth1","rx":[1,2],"tx":[null,20]}]}""",
        )

        val history = usageHistoryOf(HistoryResource.Network, data)

        assertEquals(listOf(listOf(101f, 202f), listOf(10f, 20f)), history.lines)
    }

    @Test
    fun noDataMeansAnEmptyHistory() {
        val data = JSONObject("""{"data_size":0,"memory":{"real_usage":[40,41]}}""")

        assertTrue(usageHistoryOf(HistoryResource.Memory, data).isEmpty)
    }
}
