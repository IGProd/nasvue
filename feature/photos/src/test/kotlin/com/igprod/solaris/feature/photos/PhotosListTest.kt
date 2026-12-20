package com.igprod.solaris.feature.photos

import com.igprod.solaris.core.dsm.PhotoPage
import com.igprod.solaris.core.model.PhotoItem
import org.junit.Assert.assertEquals
import org.junit.Test

class PhotosListTest {

    private fun photo(id: Long) = PhotoItem(id, "IMG_$id.jpg", 1_000L, takenAt = 1_764_000_000L - id, video = false, 4032, 3024, thumb = null)

    @Test
    fun `new photos on top keep the list read so far`() {
        val shown = PhotoList(items = (10L..14L).map(::photo), next = 5, read = true)
        val fresh = PhotoPage(items = listOf(photo(8), photo(9), photo(10), photo(11)), next = 4, end = false)

        val merged = withNewest(fresh, shown)

        assertEquals(listOf(8L, 9L, 10L, 11L, 12L, 13L, 14L), merged.items.map { it.id })
        assertEquals(7, merged.next)
    }

    @Test
    fun `nothing new leaves the list as it was`() {
        val shown = PhotoList(items = (10L..14L).map(::photo), next = 5, read = true)
        val fresh = PhotoPage(items = (10L..12L).map(::photo), next = 3, end = false)

        assertEquals(shown, withNewest(fresh, shown))
    }

    @Test
    fun `a list whose top photo is gone starts again from the fresh page`() {
        val shown = PhotoList(items = (10L..14L).map(::photo), next = 5, read = true)
        val fresh = PhotoPage(items = listOf(photo(20), photo(11)), next = 2, end = true)

        val merged = withNewest(fresh, shown)

        assertEquals(listOf(20L, 11L), merged.items.map { it.id })
        assertEquals(2, merged.next)
        assertEquals(true, merged.end)
    }
}
