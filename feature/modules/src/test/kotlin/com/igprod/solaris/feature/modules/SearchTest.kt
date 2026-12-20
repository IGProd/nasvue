package com.igprod.solaris.feature.modules

import org.junit.Assert.assertEquals
import org.junit.Test

class SearchTest {

    private fun entry(title: String, place: String, words: String, kind: SearchKind = SearchKind.Solaris) =
        SearchEntry(title, place, art = 0, kind = kind, words = words, target = SearchTarget.Place(SearchPlace.Storage))

    private val entries = listOf(
        entry("Storage health", "Storage", "space, capacity"),
        entry("Hard drive tools", "Apps", "disk", SearchKind.App),
        entry("Drives", "Storage", "disks, HDD, SSD, temperature"),
        entry("Data scrubbing", "Storage", "check, repair, RAID"),
        entry("Shared folders", "Storage", "recycle bin, encryption"),
    )

    @Test
    fun titlesThatStartWithTheWordComeFirst() {
        assertEquals(listOf("Drives", "Hard drive tools"), entries.search("dri", null).map { it.title })
    }

    @Test
    fun everyWordMustBeFound() {
        assertEquals(listOf("Drives"), entries.search("Disks  TEMP", null).map { it.title })
        assertEquals(listOf("Data scrubbing"), entries.search("raid", SearchKind.Solaris).map { it.title })
        assertEquals(emptyList<String>(), entries.search("raid", SearchKind.App).map { it.title })
    }

    @Test
    fun noWordsListEverythingOfTheKind() {
        assertEquals(5, entries.search("  ", null).size)
        assertEquals(listOf("Hard drive tools"), entries.search("", SearchKind.App).map { it.title })
    }
}
