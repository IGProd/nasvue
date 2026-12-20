package com.igprod.solaris.feature.services

import com.igprod.solaris.core.model.NasPackage
import com.igprod.solaris.core.model.PackageState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PackageCategoriesTest {

    private fun item(id: String, vararg categories: String, beta: Boolean = false) =
        NasPackage(id, id, "", "1.0", PackageState.NotInstalled, beta = beta, categories = categories.toList())

    @Test
    fun categoriesAreSortedOnceWithBetaLast() {
        val packages = listOf(item("drive", "Productivity", "backup"), item("plex", "multimedia", beta = true), item("hb", "backup "))
        assertEquals(listOf("backup", "multimedia", "productivity", "beta"), categoriesOf(packages))
        assertEquals(emptyList<String>(), categoriesOf(listOf(item("bare"))))
    }

    @Test
    fun categoriesTakeTheCatalogNames() {
        val packages = listOf(
            item("plex", "multimedia").copy(categoryNames = mapOf("multimedia" to "Multimédia")),
            item("hb", "Backup").copy(categoryNames = mapOf("Backup" to "Sauvegarde")),
        )
        // By name: "Multimédia" before "Sauvegarde", though "backup" comes first by id.
        assertEquals(listOf("multimedia", "backup"), categoriesOf(packages))
        assertEquals(mapOf("multimedia" to "Multimédia", "backup" to "Sauvegarde"), categoryNamesOf(packages))
    }

    @Test
    fun packagesMatchTheirCategory() {
        assertTrue(item("drive", "Productivity").inCategory("productivity"))
        assertFalse(item("drive", "Productivity").inCategory("backup"))
        assertTrue(item("plex", beta = true).inCategory("beta"))
    }
}
