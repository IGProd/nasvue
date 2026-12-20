package com.igprod.solaris

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ScopedStoresTest {
    class Probe : ViewModel() {
        var cleared = false

        override fun onCleared() {
            cleared = true
        }
    }

    private fun ScopedStores.probe(group: String, key: String): Probe =
        ViewModelProvider(get(group, key), ViewModelProvider.NewInstanceFactory())[Probe::class.java]

    @Test
    fun clearEndsTheViewModelsOfItsKey() {
        val stores = ScopedStores()
        val first = stores.probe("onboarding", "1-SignIn")

        stores.clear("onboarding", "1-SignIn")

        assertTrue(first.cleared)
        assertNotSame(first, stores.probe("onboarding", "1-SignIn"))
    }

    @Test
    fun clearLeavesTheKeyThatCameAfter() {
        val stores = ScopedStores()
        val before = stores.probe("onboarding", "1-SignIn")
        val after = stores.probe("onboarding", "2-SignIn")

        stores.clear("onboarding", "1-SignIn")

        assertTrue(before.cleared)
        assertFalse(after.cleared)
    }
}
