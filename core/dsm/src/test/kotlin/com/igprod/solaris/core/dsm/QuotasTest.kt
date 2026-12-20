package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.NasQuota
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class QuotasTest {

    @Test
    fun anAccountsQuotasAreByFolderWhereTheVolumeTakesThem() {
        // The shape a DSM 7.4 NAS answered on 7 Dec 2026 (get v1 with support_share_quota), names changed.
        val quotas = quotasOf(
            JSONObject(
                """
                {"user_quota":[
                  {"volume":"/volume1","quota_status":"v1","deduped":false,"support_share_quota":true,"shares":[
                    {"name":"video","description":"","quota":51200,"used":20480,"group_limit":0},
                    {"name":"Docs","description":"Papers","quota":0,"used":12,"group_limit":10240}]},
                  {"volume":"/volume2","quota_status":"v1","deduped":false,"support_share_quota":false,"quota":0,"used":300},
                  {"volume":"/volume3","quota_status":"incompatible","support_share_quota":true,"shares":[{"name":"usb","quota":0,"used":0}]}
                ]}
                """.trimIndent(),
            ).optJSONArray("user_quota"),
        )
        assertEquals(
            listOf(
                NasQuota("Docs", "/volume1", limitMb = 0, usedMb = 12, groupLimitMb = 10_240),
                NasQuota("video", "/volume1", limitMb = 51_200, usedMb = 20_480),
                NasQuota(null, "/volume2", limitMb = 0, usedMb = 300),
                NasQuota("usb", "/volume3", off = true),
            ),
            quotas,
        )
    }

    @Test
    fun aGroupsQuotasHaveNoUse() {
        val quotas = quotasOf(
            JSONObject(
                """{"group_quota":[{"volume":"/volume1","quota_status":"v1","support_share_quota":true,
                    "shares":[{"name":"photo","description":"","quota":1024}]}]}""",
            ).optJSONArray("group_quota"),
        )
        assertEquals(listOf(NasQuota("photo", "/volume1", limitMb = 1_024)), quotas)
    }
}
