package com.igprod.solaris.core.designsystem.format

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.util.Locale

/** Transfer rates read as DSM writes them: 1024-based units, three digits at most, a decimal under ten. */
class RatePartsTest {

    private lateinit var saved: Locale

    @Before
    fun useEnglishDigits() {
        saved = Locale.getDefault()
        Locale.setDefault(Locale.US)
    }

    @After
    fun restoreLocale() = Locale.setDefault(saved)

    @Test
    fun bytesStayWhole() = assertEquals("512" to 0, rateParts(512))

    @Test
    fun fourDigitsMoveToTheNextUnit() = assertEquals("1.0" to 1, rateParts(1_000))

    @Test
    fun underTenKeepsOneDecimal() = assertEquals("1.5" to 1, rateParts(1_536))

    @Test
    fun tenAndMoreAreWhole() = assertEquals("977" to 1, rateParts(1_000_000))

    @Test
    fun megabytes() = assertEquals("12" to 2, rateParts(12L * 1_024 * 1_024))

    @Test
    fun gigabytesAreTheLargestUnit() = assertEquals("2048" to 3, rateParts(2_048L * 1_024 * 1_024 * 1_024))

    @Test
    fun negativeReadsAsNothing() = assertEquals("0" to 0, rateParts(-5))
}
