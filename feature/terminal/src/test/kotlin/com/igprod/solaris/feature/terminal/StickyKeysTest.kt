package com.igprod.solaris.feature.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StickyKeysTest {
    @Test
    fun ctrlAndAltGiveLibvtermsModifierBits() {
        val keys = StickyKeys()
        assertEquals(0, keys.mask())

        keys.ctrl = true
        assertEquals(4, keys.mask())
        assertTrue(keys.isCtrlActive())

        keys.alt = true
        assertEquals(6, keys.mask())
        assertTrue(keys.isAltActive())
        assertFalse(keys.isShiftActive())
    }

    @Test
    fun theNextKeyLetsThemGo() {
        val keys = StickyKeys()
        keys.ctrl = true
        keys.alt = true

        keys.clearTransients()

        assertEquals(0, keys.mask())
        assertFalse(keys.isCtrlActive())
        assertFalse(keys.isAltActive())
    }
}
