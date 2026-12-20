package com.igprod.solaris.feature.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SettingsSectionsTest {

    private val web = "SYNO.Core.Web.DSM"
    private val discovery = "SYNO.Core.FileServ.ServiceDiscovery"

    private fun setting(id: String): Setting = SettingSections.flatMap { it.settings }.first { it.id == id }

    @Test
    fun bonjoursSwitchesShowOnlyWhileBonjourIsOn() {
        val timeMachine = setting("time_machine_smb")
        val on = mapOf(web to mapOf<String, Any?>("enable_avahi" to true), discovery to mapOf<String, Any?>("enable_smb_time_machine" to false))
        val off = on + (web to mapOf<String, Any?>("enable_avahi" to false))
        assertTrue(timeMachine.shown(on))
        assertFalse(timeMachine.shown(off))
        // A NAS whose answer lacks Bonjour's switch still shows the setting it has.
        assertTrue(timeMachine.shown(mapOf(discovery to mapOf<String, Any?>("enable_smb_time_machine" to false))))
        assertFalse(timeMachine.shown(mapOf(web to mapOf<String, Any?>("enable_avahi" to true))))
    }

    @Test
    fun timeMachineOverSmbAlsoSetsSmbUpAsDsmDoes() {
        val also = (setting("time_machine_smb") as SwitchSetting).alsoWhenOn!!
        assertEquals("SYNO.Core.FileServ.SMB", also.api)
        assertEquals("enable_samba", also.onlyIf)
        assertEquals(3, also.changes["smb_max_protocol"])
        assertEquals(true, also.changes["enable_smb2_leases"])
    }

    @Test
    fun everySettingHasOneId() {
        val ids = SettingSections.flatMap { it.settings }.map { it.id } + WakeOnLan.id + AutoUpdate.id
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun dsmUpdatesOfferDsmsChoicesInItsOrderAndReadARealAnswer() {
        assertEquals(listOf("hotfix-security", "hotfix", "notify"), AutoUpdate.choices.map { it.first })
        // A real DSM 7 NAS answered this, plus a schedule object, which the form values leave out.
        val nas = mapOf(AutoUpdate.api to mapOf<String, Any?>("autoupdate_type" to "notify", "smart_nano_enabled" to true))
        assertTrue(AutoUpdate.shown(nas))
        assertEquals("notify", AutoUpdate.value(nas))
        assertFalse(AutoUpdate.shown(mapOf()))
    }

    @Test
    fun theConfigurationBackupIsNamedAfterTheNasAndTheDay() {
        val day = LocalDate.of(2026, 12, 7)
        assertEquals("HomeVault_20261207.dss", configFileName("HomeVault", day))
        assertEquals("My_NAS_20261207.dss", configFileName("My NAS", day))
        assertEquals("NAS_20261207.dss", configFileName(null, day))
    }
}
