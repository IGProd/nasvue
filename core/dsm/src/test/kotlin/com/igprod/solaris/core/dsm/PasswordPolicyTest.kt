package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.PasswordRules
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class PasswordPolicyTest {

    @Test
    fun theRulesReadAsADsm74NasAnswered() {
        // The answer of a DSM 7.4 NAS on 7 Dec 2026.
        val rules = passwordRulesOf(
            JSONObject(
                """{"enable_reset_passwd_by_email":false,"password_must_change":false,"strong_password":{
                   "exclude_common_password":false,"exclude_history":false,"exclude_username":true,"history_num":1,
                   "included_numeric_char":false,"included_special_char":false,"min_length":6,"min_length_enable":true,
                   "mixed_case":false}}""",
            ),
        )
        assertEquals(PasswordRules(enabled = true, excludeName = true, minLengthOn = true, minLength = 6, historyCount = 1), rules)
    }

    @Test
    fun rulesTurnedOffGoAsAnEmptyObjectAndComeBackOff() {
        val off = passwordPolicyOf(PasswordRules(enabled = false, mixedCase = true, resetByEmail = true))
        assertEquals(emptyMap<String, Any>(), off["strong_password"])
        assertEquals(true, off["enable_reset_passwd_by_email"])
        assertFalse(passwordRulesOf(JSONObject("""{"strong_password":{}}""")).enabled)
        val on = passwordPolicyOf(PasswordRules(enabled = true, digits = true, minLengthOn = true, minLength = 10))
        assertEquals(
            mapOf(
                "exclude_username" to false, "included_numeric_char" to true, "included_special_char" to false,
                "min_length_enable" to true, "min_length" to 10, "mixed_case" to false, "exclude_common_password" to false,
                "exclude_history" to false, "history_num" to 1,
            ),
            on["strong_password"],
        )
    }
}
