package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.NasHealth
import com.igprod.solaris.core.model.ScanSeverity
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityTest {

    @Test
    fun scanKeepsDsmOrderAndCountsProblems() {
        val security = securityOf(
            scan = JSONObject(
                """
                {"sysStatus":"warning","sysProgress":100,"lastScanTime":1764755281,"startTime":1764755200,"maxAlarmSeverity":"warning",
                 "items":{
                   "update":{"category":"update","progress":100,"total":4,"failSeverity":"outOfDate","fail":{"outOfDate":1,"safe":3},"runningItem":""},
                   "malware":{"category":"malware","progress":100,"total":2,"failSeverity":"safe","fail":{"safe":2},"runningItem":""},
                   "userInfo":{"category":"userInfo","progress":100,"total":5,"failSeverity":"danger","fail":{"danger":1,"warning":2,"info":1},"runningItem":""}
                 }}
                """.trimIndent(),
            ),
            autoBlock = JSONObject("""{"enable":true,"attempts":10,"within_mins":5,"enable_expire":false,"expire_day":0}"""),
            blocked = JSONObject("""{"ip_info":[{"ip":"203.0.113.9"}],"total":7}"""),
            firewall = null,
        )
        val scan = security.scan!!
        assertEquals(listOf("malware", "userInfo", "update"), scan.categories.map { it.id })
        assertFalse(scan.running)
        assertEquals(1764755281L, scan.lastScan)
        assertEquals(4, scan.problems)
        assertEquals(NasHealth.Critical, scan.health)
        assertEquals(NasHealth.Healthy, scan.categories[0].health)
        assertEquals(mapOf(ScanSeverity.OutOfDate to 1, ScanSeverity.Safe to 3), scan.categories[2].failed)
        assertEquals(NasHealth.Warning, scan.categories[2].health)
        assertEquals(true, security.autoBlock?.enabled)
        assertEquals(10, security.autoBlock?.attempts)
        assertEquals(5, security.autoBlock?.withinMinutes)
        assertEquals(7, security.blocked)
        assertNull(security.firewall)
        assertEquals(NasHealth.Critical, security.health)
    }

    @Test
    fun checksReadDsmTextsProblemsFirst() {
        val strings = stringsOf(
            """
            # Copyright
            [rules]
            rule_autoblock_enable_desc_bad	=	"Auto Block is <b>disabled</b>."
            rule_autoblock_enable_desc_good	=	"Auto Block is enabled."
            rule_autoblock_enable_purpose	=	"Auto Block blocks IP addresses with too many failed login attempts."
            rule_dsm_self_check_desc_good	=	"_OSNAME_ system files are normal."
            """.trimIndent(),
        )
        val checks = checksOf(
            JSONObject(
                """
                {"items":{
                  "a":{"id":"ruleDB.System.dsm_self_check","category":"systemCheck","severity":"danger","status":"pass","strId":"rule_dsm_self_check"},
                  "b":{"id":"ruleDB.Security.autoblock_enable","category":"securitySetting","severity":"warning","status":"fail","strId":"rule_autoblock_enable"},
                  "c":{"id":"ruleDB.User.Password.top50000StrengthCheck","category":"userInfo","severity":"risk","status":"fail","strId":""}
                }}
                """.trimIndent(),
            ),
            strings,
        )
        assertEquals(
            listOf("ruleDB.User.Password.top50000StrengthCheck", "ruleDB.Security.autoblock_enable", "ruleDB.System.dsm_self_check"),
            checks.map { it.id },
        )
        assertEquals("Top50000StrengthCheck", checks[0].text)
        assertEquals("", checks[0].purpose)
        assertEquals("Auto Block is disabled.", checks[1].text)
        assertEquals("Auto Block blocks IP addresses with too many failed login attempts.", checks[1].purpose)
        assertEquals("DSM system files are normal.", checks[2].text)
        assertTrue(checks[2].passed)
    }

    @Test
    fun blockedAddressesNewestFirst() {
        val blocked = blockedOf(
            JSONObject(
                """
                {"ip_info":[
                  {"ip":"198.51.100.7","record_date":1764700000,"expire_date":0},
                  {"ip":"203.0.113.9","record_date":1764755000,"expire_date":1764841400},
                  {"ip":""}
                ],"total":3}
                """.trimIndent(),
            ),
        )
        assertEquals(listOf("203.0.113.9", "198.51.100.7"), blocked.map { it.ip })
        assertEquals(1764841400L, blocked[0].until)
        assertNull(blocked[1].until)
    }

    @Test
    fun autoBlockRuleUsesDsmNames() {
        val params = autoBlockParams(com.igprod.solaris.core.model.AutoBlock(enabled = true, attempts = 5, withinMinutes = 10, expires = true, expireDays = 3))
        assertEquals(mapOf("enable" to true, "attempts" to 5, "within_mins" to 10, "enable_expire" to true, "expire_day" to 3), params)
    }

    @Test
    fun allowRuleNeverExpiresAndBlockRuleKeepsDays() {
        assertEquals(
            mapOf("type" to "allow", "ip" to listOf("192.0.2.4"), "block_days" to 0, "overwrite" to true),
            autoBlockRuleParams(" 192.0.2.4 ", allow = true, days = 9),
        )
        assertEquals(
            mapOf("type" to "deny", "ip" to listOf("198.51.100.7"), "block_days" to 2, "overwrite" to true),
            autoBlockRuleParams("198.51.100.7", allow = false, days = 2),
        )
    }
}
