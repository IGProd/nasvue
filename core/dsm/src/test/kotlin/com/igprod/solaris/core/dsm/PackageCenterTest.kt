package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.PackageState
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Package Center answers, shaped as DSM 7 gives them. */
class PackageCenterTest {

    private val installed = JSONObject(
        """
        {"packages": [
          {"id": "SynologyDrive", "name": "Synology Drive Server", "version": "4.0.4-27894", "timestamp": 1,
           "additional": {"status": "stop", "startable": true, "description": "Sync and share",
                          "dsm_apps": "SYNO.SDS.CSTN.Instance SYNO.SDS.CSTN.VERSION.Instance",
                          "maintainer": "Synology Inc.", "installed_info": {"is_broken": false}}},
          {"id": "Node.js_v20", "name": "Node.js v20", "version": "20.20.2-1018",
           "additional": {"status": "running", "startable": false, "dsm_apps": ""}},
          {"id": "Broken", "name": "Broken", "version": "1.0-1",
           "additional": {"status": "stop", "installed_info": {"is_broken": true}}},
          {"id": "Busy", "name": "Busy", "version": "1.0-1", "additional": {"status": "upgrading"}},
          {"name": "No id"}
        ], "total": 5}
        """,
    )

    private val catalog = JSONObject(
        """
        {"packages": [
          {"id": "SynologyDrive", "dname": "Synology Drive Server", "version": "4.1.0-28000", "size": 1000,
           "link": "https://example.invalid/drive.spk", "md5": "aa", "category": ["productivity"], "deppkgs": null},
          {"id": "SynologyPhotos", "dname": "Synology Photos", "version": "1.7.0-1", "size": 2000, "desc": "Photos",
           "link": "https://example.invalid/photos.spk", "md5": "bb",
           "deppkgs": {"Node.js_v20": "", "SynologyApplicationService": {">=": "1.7.0-10453"}}}
        ],
        "beta_packages": [{"id": "Beta", "dname": "Beta", "version": "0.1-1", "beta": true, "link": "l", "md5": "m", "size": 1}],
        "categories": [{"id": "productivity", "dname": "Productivity", "descr": "", "isCompilation": false},
                       {"id": "backup", "dname": "Backup"}]}
        """,
    )

    @Test
    fun installedPackagesReadStateFromAdditional() {
        val packages = installedOf(installed).associateBy { it.id }
        assertEquals(4, packages.size)
        val drive = packages.getValue("SynologyDrive")
        assertEquals(PackageState.Stopped, drive.state)
        assertTrue(drive.startable)
        assertEquals(listOf("SYNO.SDS.CSTN.Instance", "SYNO.SDS.CSTN.VERSION.Instance"), drive.dsmApps)
        assertEquals("Sync and share", drive.description)
        assertEquals(PackageState.Running, packages.getValue("Node.js_v20").state)
        assertEquals(emptyList<String>(), packages.getValue("Node.js_v20").dsmApps)
        assertEquals(PackageState.Broken, packages.getValue("Broken").state)
        assertEquals(PackageState.Busy, packages.getValue("Busy").state)
    }

    @Test
    fun catalogKeepsWhatInstallingNeeds() {
        val offered = catalogOf(catalog).associateBy { it.info.id }
        assertEquals(setOf("SynologyDrive", "SynologyPhotos", "Beta"), offered.keys)
        val photos = offered.getValue("SynologyPhotos")
        assertEquals(PackageState.NotInstalled, photos.info.state)
        assertEquals(listOf("Node.js_v20", "SynologyApplicationService"), photos.info.needs)
        assertEquals("https://example.invalid/photos.spk", photos.link)
        assertEquals("bb", photos.md5)
        assertEquals(2000L, photos.size)
        assertTrue(offered.getValue("Beta").info.beta)
    }

    @Test
    fun mergeShowsUpdatesAndPackagesNotInstalled() {
        val merged = mergePackages(installedOf(installed), catalogOf(catalog)).associateBy { it.id }
        assertEquals("4.1.0-28000", merged.getValue("SynologyDrive").update)
        assertEquals(mapOf("productivity" to "Productivity"), merged.getValue("SynologyDrive").categoryNames)
        assertEquals(PackageState.Stopped, merged.getValue("SynologyDrive").state)
        assertNull(merged.getValue("Node.js_v20").update)
        assertEquals(PackageState.NotInstalled, merged.getValue("SynologyPhotos").state)
        assertEquals(6, merged.size)
    }

    @Test
    fun versionsCompareAsNumbers() {
        assertTrue(compareVersions("4.1.0-28000", "4.0.4-27894") > 0)
        assertTrue(compareVersions("1.0.10-1", "1.0.9-1") > 0)
        assertEquals(0, compareVersions("2.7.3-2721", "2.7.3-2721"))
        assertTrue(compareVersions("1.0", "1.0.1") < 0)
    }
}
