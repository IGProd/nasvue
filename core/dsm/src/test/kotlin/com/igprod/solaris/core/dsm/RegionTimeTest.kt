package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.TimeZoneChoice
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RegionTimeTest {

    @Test
    fun timeZonesKeepDsmsOrderAndLabels() {
        val zones = JSONArray(
            """[{"value":"Midway","offset":-39600,"display":"(GMT-11:00) Midway Island, Samoa"},
               {"value":"Casablanca","offset":3600,"display":"(GMT+01:00) Casablanca"},
               {"value":"","display":"(GMT) nothing"},{"value":"Bare"}]""",
        )
        assertEquals(
            listOf(
                TimeZoneChoice("Midway", "(GMT-11:00) Midway Island, Samoa"),
                TimeZoneChoice("Casablanca", "(GMT+01:00) Casablanca"),
                TimeZoneChoice("Bare", "Bare"),
            ),
            timeZonesOf(zones),
        )
        assertTrue(timeZonesOf(null).isEmpty())
    }
}
