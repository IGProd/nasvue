package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.PersonalAccount
import com.igprod.solaris.core.model.PersonalQuota
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class PersonalTest {
    @Test
    fun `reads the account as Personal shows it`() {
        val data = JSONObject(
            """{"OTP_enable":true,"OTP_enforced":false,"disallowchpasswd":true,"editable":true,
               "email":"me@example.com","fullname":"Main account","password_last_change":19475,"username":"owner"}""",
        )
        assertEquals(
            PersonalAccount(
                name = "owner",
                description = "Main account",
                email = "me@example.com",
                editable = true,
                canChangePassword = false,
                twoStep = true,
                twoStepRequired = false,
                passwordChanged = 19475,
            ),
            personalAccountOf(data),
        )
    }

    @Test
    fun `an answer without the optional fields keeps the defaults`() {
        assertEquals(PersonalAccount(name = "owner"), personalAccountOf(JSONObject("""{"username":"owner"}""")))
    }

    @Test
    fun `quotas of volumes and of the shared folders under them, as Personal's table reads them`() {
        val quota = personalQuotaOf(
            JSONObject(
                """{"items":[{"name":"1","quota":0,"used":2048.5,"children":[{"name":"share:docs","quota":10240,"used":"512"}]},
                   {"name":"X1","quota":"NotSupport","used":"NotSupport"}],"total":2}""",
            ),
        )
        assertEquals(
            listOf(
                PersonalQuota("1", share = false, limit = 0.0, used = 2048.5),
                PersonalQuota("docs", share = true, limit = 10240.0, used = 512.0),
                PersonalQuota("X1", share = false, limit = null, used = null),
            ),
            quota,
        )
    }
}
