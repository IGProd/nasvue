package com.igprod.solaris.feature.home

import org.junit.Assert.assertEquals
import org.junit.Test

class QuickShortcutsTest {
    @Test
    fun savedPicksComeBackInOrder() {
        assertEquals(listOf(QuickAction.Logs, QuickAction.Files), decodeQuick("Logs, Files,More,Gone"))
    }

    @Test
    fun aPickOfAPackageTheNasLacksStaysHidden() {
        assertEquals(listOf(QuickAction.Files, QuickAction.More), quickActions(emptyList(), listOf(QuickAction.Docker, QuickAction.Files)))
    }

    @Test
    fun withoutPicksHomeShowsThreePlacesTheNasHas() {
        assertEquals(
            listOf(QuickAction.Files, QuickAction.Storage, QuickAction.Security, QuickAction.More),
            quickActions(emptyList()),
        )
    }
}
