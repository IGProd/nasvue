package com.igprod.solaris.core.dsm

import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

private const val PROVIDER = "SYNO.Core.Notification.Push.Webhook.Provider"
private const val TEMPLATE = "SYNO.Core.Notification.Advance.FilterSettings.Template"

/** DSM's body for a custom JSON webhook: it puts the notification's text in place of `@@TEXT@@`. */
internal const val WEBHOOK_BODY = """{"text": "@@TEXT@@"}"""

/** A webhook DSM sends its notifications to (Control Panel, Notification, Webhooks). */
data class NasWebhook(
    val profileId: Int,
    /** The name DSM shows for it. */
    val name: String,
    /** `custom`, `chat`, `teams`, `line` or `sms`. */
    val type: String,
    val url: String,
    /** The rules template: which events it gets. */
    val templateId: Int,
)

/** The NAS's webhooks. */
suspend fun DsmClient.webhooks(): List<NasWebhook> = webhooksOf(call(PROVIDER, "list", 2))

/**
 * Adds a custom webhook named [name] that POSTs DSM's notifications to [url] as JSON `{"text": ...}`, with the rules
 * template DSM's own form gives a new webhook. Answers it as DSM lists it (the `create` answer carries no id).
 */
suspend fun DsmClient.createWebhook(name: String, url: String): NasWebhook? {
    val template = defaultWebhookTemplate(call(TEMPLATE, "list", 1))
    call(PROVIDER, "create", 2, webhookParams(name, url, template))
    return webhooks().lastOrNull { it.url == url }
}

/** Points [hook] at [url] (the phone's address changed), keeping its name and rules template. */
suspend fun DsmClient.updateWebhook(hook: NasWebhook, url: String) {
    call(PROVIDER, "set", 2, webhookParams(hook.name, url, hook.templateId) + ("profile_id" to hook.profileId))
}

suspend fun DsmClient.deleteWebhook(profileId: Int) {
    call(PROVIDER, "delete", 2, mapOf("profile_id" to profileId))
}

/** Has DSM send its test notification through the webhook. */
suspend fun DsmClient.testWebhook(profileId: Int) {
    call(PROVIDER, "send_test", 2, mapOf("profile_id" to profileId))
}

/** The fields DSM's own webhook form sends for a custom POST of JSON (AdminCenter, `providerForAPI`). */
internal fun webhookParams(name: String, url: String, templateId: Int): Map<String, Any> {
    val uri = URI(url)
    val ssl = uri.scheme.equals("https", ignoreCase = true)
    return mapOf(
        "type" to "custom",
        "provider" to name,
        "url" to url,
        "port" to (uri.port.takeIf { it > 0 } ?: if (ssl) 443 else 80),
        "needssl" to ssl,
        "template_id" to templateId,
        "interval" to 0,
        "req_method" to "post",
        "req_header" to "Content-Type:application/json\r",
        "req_param" to WEBHOOK_BODY,
        "use_default_lang" to false,
        "prefix" to "",
        "sepchar" to " ",
    )
}

/** The rules template DSM gives a new webhook: the default one for critical events, else template 1. */
internal fun defaultWebhookTemplate(list: JSONObject): Int =
    list.optJSONArray("templates").objects().firstOrNull { item ->
        val config = item.optJSONObject("config")
        config != null && config.optBoolean("is_default") && config.optString("default_type") == "Critical"
    }?.optInt("template_id", 1) ?: 1

/** `list`: each webhook's settings are in `target_config`, as DSM's form reads them back. */
internal fun webhooksOf(data: JSONObject): List<NasWebhook> =
    data.optJSONArray("list").objects().map { item ->
        val config = item.optJSONObject("target_config") ?: JSONObject()
        NasWebhook(
            profileId = item.optInt("profile_id"),
            name = config.optString("provider").ifEmpty { item.optString("target_name") },
            type = config.optString("type"),
            url = config.optString("url"),
            templateId = item.optInt("template_id", 1),
        )
    }

private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
