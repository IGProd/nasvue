package com.igprod.solaris.core.dsm

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class PushWebhookTest {

    @Test
    fun paramsAreThoseOfDsmsCustomJsonForm() {
        val params = webhookParams("Nasvue", "https://push.example.invalid/push/abc.def", templateId = 3)
        assertEquals("custom", params["type"])
        assertEquals("Nasvue", params["provider"])
        assertEquals(443, params["port"])
        assertEquals(true, params["needssl"])
        assertEquals(3, params["template_id"])
        assertEquals("post", params["req_method"])
        assertEquals("Content-Type:application/json\r", params["req_header"])
        assertEquals("""{"text": "@@TEXT@@"}""", params["req_param"])
        assertEquals(8443, webhookParams("n", "https://h.invalid:8443/p", 1)["port"])
        assertEquals(false, webhookParams("n", "http://h.invalid/p", 1)["needssl"])
    }

    @Test
    fun newWebhooksGetTheDefaultCriticalTemplate() {
        val list = JSONObject(
            """
            {"templates": [
              {"template_id": 1, "name": "Mail", "config": {"is_default": true, "default_type": "Warning"}, "used_by": []},
              {"template_id": 4, "name": "Mine", "config": {"is_default": false}, "used_by": []},
              {"template_id": 2, "name": "Critical", "config": {"is_default": true, "default_type": "Critical"}, "used_by": []}
            ]}
            """,
        )
        assertEquals(2, defaultWebhookTemplate(list))
        assertEquals(1, defaultWebhookTemplate(JSONObject("""{"templates": []}""")))
    }

    @Test
    fun webhooksAreReadFromTheirTargetConfig() {
        val data = JSONObject(
            """
            {"list": [{"profile_id": 7, "template_id": 2, "template_name": "Critical", "target_name": "Nasvue",
              "target_type": "webhook", "target_config": {"type": "custom", "provider": "Nasvue",
              "url": "https://push.example.invalid/push/abc.def", "port": 443, "needssl": true}}]}
            """,
        )
        assertEquals(
            listOf(NasWebhook(7, "Nasvue", "custom", "https://push.example.invalid/push/abc.def", 2)),
            webhooksOf(data),
        )
    }
}
