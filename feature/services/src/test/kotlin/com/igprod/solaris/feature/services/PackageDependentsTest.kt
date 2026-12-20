package com.igprod.solaris.feature.services

import com.igprod.solaris.core.model.NasPackage
import com.igprod.solaris.core.model.PackageState
import org.junit.Assert.assertEquals
import org.junit.Test

class PackageDependentsTest {
    private fun pkg(id: String, vararg needs: String, state: PackageState = PackageState.Running) =
        NasPackage(id, id, "", "1", state, needs = needs.toList())

    @Test
    fun aPackageGoesAfterEveryPackageThatNeedsIt() {
        val installed = listOf(
            pkg("Node.js_v20"),
            pkg("SynologyDrive", "Node.js_v20"),
            pkg("SynologyPhotos", "Node.js_v20", "SynologyDrive"),
            pkg("TextEditor"),
        )
        assertEquals(listOf("SynologyPhotos", "SynologyDrive"), dependentsOf("Node.js_v20", installed).map { it.id })
    }

    @Test
    fun catalogPackagesAndUnrelatedOnesStay() {
        val packages = listOf(pkg("Node.js_v20"), pkg("WebStation", "Node.js_v20", state = PackageState.NotInstalled), pkg("TextEditor"))
        assertEquals(emptyList<String>(), dependentsOf("Node.js_v20", packages).map { it.id })
    }
}
