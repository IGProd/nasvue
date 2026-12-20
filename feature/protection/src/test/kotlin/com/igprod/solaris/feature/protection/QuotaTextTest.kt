package com.igprod.solaris.feature.protection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuotaTextTest {

    @Test
    fun aLimitTypedInGigabytesGoesToDsmInMegabytes() {
        assertEquals(51_200L, quotaMegabytes("50"))
        assertEquals(1_536L, quotaMegabytes("1.5"))
        assertEquals(1_536L, quotaMegabytes(" 1,5 "))
        // Empty is no limit, as 0 is for DSM.
        assertEquals(0L, quotaMegabytes(""))
        assertEquals(0L, quotaMegabytes("0"))
        assertNull(quotaMegabytes("."))
        assertNull(quotaMegabytes("1.2.3"))
    }
}
