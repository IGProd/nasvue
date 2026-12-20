package com.igprod.solaris.feature.monitor

import org.junit.Assert.assertEquals
import org.junit.Test

class HistoryPointsTest {
    @Test
    fun shortLinesStayAsTheyAre() {
        val values = listOf(1f, 2f, 3f)
        assertEquals(values, averagedDown(values, 240))
    }

    @Test
    fun aWeekOfFiveMinuteReadingsIsAveragedInEqualRuns() {
        val values = List(2016) { i -> (i % 2) * 10f }

        val shown = averagedDown(values, 240)

        assertEquals(240, shown.size)
        // Each run holds 8 or 9 readings of 0 and 10 in turn, so each average is about 5.
        shown.forEach { assertEquals(5f, it, 0.6f) }
    }
}
