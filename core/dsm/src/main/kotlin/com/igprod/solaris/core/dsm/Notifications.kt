package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.LogLevel
import com.igprod.solaris.core.model.NasNotification
import org.json.JSONArray
import org.json.JSONObject

/*
 * DSM's notification center, as the bell of DSM's desktop reads it: SYNO.Core.DSMNotify notify
 * (action "load") gives each notification as a string key and its parameters; the texts of the keys
 * come from SYNO.Core.DSMNotify.Strings (DSM caches them for an hour, and so does the screen).
 */

private const val NOTIFY = "SYNO.Core.DSMNotify"
private const val STRINGS = "SYNO.Core.DSMNotify.Strings"

/** The texts of DSM's notifications, in one language; read once, then kept. */
class NotificationTexts internal constructor(internal val strings: JSONObject)

/** [language] is DSM's code for it: enu, fre, ger, spn… */
suspend fun DsmClient.notificationTexts(language: String = "enu"): NotificationTexts =
    NotificationTexts(call(STRINGS, "get", 1, mapOf("pkgName" to "", "lang" to language)))

/** Newest first. Without [texts], titles show as DSM's keys made readable. */
suspend fun DsmClient.notifications(texts: NotificationTexts?): List<NasNotification> =
    notificationsOf(call(NOTIFY, "notify", 1, mapOf("action" to "load")), texts?.strings)

/** Clears the notification center, as its Clear button in DSM does. */
suspend fun DsmClient.clearNotifications() {
    call(NOTIFY, "notify", 1, mapOf("action" to "apply", "clean" to "all"))
}

internal fun notificationsOf(load: JSONObject, strings: JSONObject?): List<NasNotification> =
    load.optJSONArray("items").objects().map { item ->
        val key = item.optString("title")
        val template = strings?.optJSONObject(key)
        val params = item.optJSONArray("msg")?.optString(0)?.let { runCatching { JSONObject(it) }.getOrNull() } ?: JSONObject()
        var title = template?.optString("title").orEmpty().ifEmpty { readableKey(key) }
        var body = template?.optString("msg").orEmpty()
        // Values may hold names of other values: DSM fills them in up to five rounds.
        for (round in 0 until FILL_ROUNDS) {
            var changed = false
            for (name in params.keys()) {
                val value = readable(params.optString(name))
                if (name in title) {
                    title = title.replace(name, value)
                    changed = true
                }
                if (name in body) {
                    body = body.replace(name, value)
                    changed = true
                }
            }
            if (!changed) break
        }
        NasNotification(
            app = item.optString("className"),
            title = plain(title),
            body = plain(body),
            level = notifyLevelOf(template?.optString("level").orEmpty().ifEmpty { item.optString("level") }),
            time = item.optLong("time"),
        )
    }.sortedByDescending { it.time }

private const val FILL_ROUNDS = 5

/** NOTIFICATION_INFO, NOTIFICATION_WARN, NOTIFICATION_ERROR, NOTIFICATION_CRITICAL… */
internal fun notifyLevelOf(level: String): LogLevel {
    val word = level.uppercase()
    return when {
        "ERR" in word || "CRIT" in word -> LogLevel.Error
        "WARN" in word -> LogLevel.Warning
        else -> LogLevel.Info
    }
}

/** A parameter that is a DSM string key ("volume:volume_crashed") as words ("Volume crashed"); any other as it is. */
private fun readable(value: String): String = if (KEY.matches(value)) readableKey(value) else value

/** A notification's key ("StorageManager:volume_degraded") as words, when DSM gave no text for it. */
private fun readableKey(key: String): String = key.substringAfter(':').replace('_', ' ').trim().replaceFirstChar { it.uppercase() }

private val KEY = Regex("""[a-z_][a-z0-9_]*:[a-z_][a-z0-9_]*""")

/** DSM's texts carry HTML: line breaks become spaces, tags go, entities read as their characters. */
internal fun plain(html: String): String = html
    .replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), " ")
    .replace(Regex("""<[^>]+>"""), "")
    .replace("&nbsp;", " ")
    .replace("&lt;", "<")
    .replace("&gt;", ">")
    .replace("&quot;", "\"")
    .replace("&#39;", "'")
    .replace("&amp;", "&")
    .replace(Regex("""\s+"""), " ")
    .trim()

private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
