package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.CertificateService
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CertificatesTest {

    @Test
    fun listPutsTheDefaultFirstAndKeepsServices() {
        val list = certificatesOf(
            JSONObject(
                """
                {"certificates":[
                  {"id":"aBc","desc":"","is_default":false,"is_broken":false,"renewable":false,
                   "issuer":{"common_name":"Synology Inc. CA","organization":"Synology Inc."},
                   "subject":{"common_name":"synology","sub_alt_name":["synology"]},
                   "valid_till":"Dec 31 23:59:59 2027 GMT","self_signed_cacrt_info":{"issuer":{}},"services":[]},
                  {"id":"xYz","desc":"Web","is_default":true,"is_broken":false,"renewable":true,
                   "issuer":{"common_name":"R11","organization":"Let's Encrypt"},
                   "subject":{"common_name":"nas.example.com","sub_alt_name":["nas.example.com","*.nas.example.com"]},
                   "valid_till":"Mar  4 08:12:01 2027 GMT",
                   "services":[{"display_name":"DSM Desktop Service","service":"default","subscriber":"system","isPkg":false}]}
                ]}
                """.trimIndent(),
            ),
        )
        assertEquals(listOf("xYz", "aBc"), list.map { it.id })
        val web = list[0]
        assertTrue(web.isDefault)
        assertTrue(web.letsEncrypt)
        assertTrue(web.canRenew)
        assertEquals(listOf("*.nas.example.com"), web.alternativeNames)
        assertEquals(1804147921L, web.expires)
        assertEquals("system_default", web.services.single().key)
        assertEquals("DSM Desktop Service", web.services.single().name)
        val own = list[1]
        assertTrue(own.selfSigned)
        assertTrue(own.canRenew)
        assertFalse(own.letsEncrypt)
        assertEquals(emptyList<String>(), own.alternativeNames)
    }

    @Test
    fun unreadableDateIsNull() {
        assertNull(certificateDate("soon"))
    }

    @Test
    fun letsEncryptJoinsTheAliasesLikeDsm() {
        assertEquals(
            mapOf("desc" to "Home", "as_default" to true, "domain_name" to "nas.example.com;*.nas.example.com", "email" to "me@example.com"),
            letsEncryptParams(" nas.example.com ", listOf("*.nas.example.com", " "), "me@example.com", "Home", asDefault = true, replacing = null),
        )
        assertEquals("old", letsEncryptParams("a.example", emptyList(), "e@x", "", asDefault = false, replacing = "old")["id"])
    }

    @Test
    fun serviceChangeSendsDsmDescriptionBack() {
        val service = CertificateService("DSM", "system_default", """{"service":"default","subscriber":"system"}""")
        val setting = serviceSetting(service, from = "old", to = "new")
        assertEquals("old", setting["old_id"])
        assertEquals("new", setting["id"])
        assertEquals("default", (setting["service"] as JSONObject).getString("service"))
    }
}
