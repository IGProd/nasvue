package com.igprod.solaris.core.designsystem.component

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The figure next to a live chart: the exact reading its line last reached, never a value in between. */
class LiveReadingTest {

    private val times = listOf(1_000L, 5_000L, 9_000L)
    private val values = listOf(10f, 50f, 90f)

    @Test
    fun beforeTheFirstReadingShowsTheFirst() {
        assertEquals(10f, readingAt(times, values, 0))
    }

    @Test
    fun betweenTwoReadingsShowsTheOneReached() {
        assertEquals(10f, readingAt(times, values, 4_999))
        assertEquals(50f, readingAt(times, values, 5_000))
        assertEquals(50f, readingAt(times, values, 8_999))
    }

    @Test
    fun afterTheLastReadingShowsTheLast() {
        assertEquals(90f, readingAt(times, values, 20_000))
    }

    @Test
    fun noReadingsNoFigure() {
        assertNull(readingAt(emptyList(), emptyList(), 0))
    }

    @Test
    fun listsOfDifferentLengthsPairTheNewest() {
        // A reading came in between the two lists being read: the newest of each go together.
        assertEquals(90f, readingAt(listOf(5_000L, 9_000L), values, 9_500))
        assertEquals(50f, readingAt(listOf(5_000L, 9_000L), values, 6_000))
    }
}
