package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.SessionRules
import com.igprod.solaris.core.model.SignInSettings
import com.igprod.solaris.core.model.TwoFactorMember
import com.igprod.solaris.core.model.TwoFactorScope
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class SignInTest {

    @Test
    fun theSettingsReadAsADsm74NasAnswered() {
        // The answers of a DSM 7.4 NAS on 7 Dec 2026; its mail settings did not answer.
        val settings = signInSettingsOf(
            enforce = JSONObject("""{"otp_enforce_option":"custom"}"""),
            adaptive = JSONObject("""{"group_list":"","type":"admin","user_list":""}"""),
            session = JSONObject(
                """{"allow_2fa_device_lost_option":true,"allow_stay_signed_in_option":true,"allow_trust_device_2fa_option":true,
                   "csp_header_option":true,"enable_csrf_protection":true,"restart_clean_session":true,"skip_ip_checking":false,
                   "timeout":15}""",
            ),
            mail = null,
            otp = JSONObject("""{"otp_set":false}"""),
        )
        assertEquals(
            SignInSettings(twoFactor = TwoFactorScope.Chosen, adaptiveMfa = true, session = SessionRules(), mailOn = null, ownTwoFactor = false),
            settings,
        )
    }

    @Test
    fun whatIsSavedReadsBackTheSame() {
        TwoFactorScope.entries.forEach { assertEquals(it, scopeOf(enforceOptionOf(it))) }
        val rules = SessionRules(logoutMinutes = 240, staySignedIn = false, trustDevices = false, skipIpCheck = true, csp = false)
        assertEquals(rules, sessionRulesOf(JSONObject(sessionParamsOf(rules))))
    }

    @Test
    fun theListKeepsDsmsIds() {
        val members = membersOf(
            JSONObject("""{"data":[{"desc":"","id":"1027","is_enforced":true,"name":"nadia"}],"total":1}"""),
            group = false,
        )
        assertEquals(listOf(TwoFactorMember("1027", "nadia", group = false, enforced = true)), members)
    }
}
