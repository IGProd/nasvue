package com.igprod.solaris.core.dsm

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.LocalDateTime
import java.util.concurrent.atomic.AtomicLong

/**
 * What the owner did through the app in this run, newest first, for the Activity tab: every DSM call that
 * changes something (written by [DsmClient.call] as it answers or fails), and the transfers.
 */
object ActionJournal {

    /** One action; [ok] is false when DSM refused it or it failed. */
    data class Entry(val id: Long, val title: String, val detail: String, val ok: Boolean, val at: LocalDateTime)

    private const val MAX = 40
    private val ids = AtomicLong()
    private val entries = MutableStateFlow<List<Entry>>(emptyList())
    val recent: StateFlow<List<Entry>> = entries.asStateFlow()

    /** A DSM call ended: written only when it changes something on the NAS. */
    internal fun called(api: String, method: String, params: Map<String, Any?>, ok: Boolean) {
        if (api in QuietApis) return
        val verb = writeVerb(method, params) ?: return
        add(Entry(ids.incrementAndGet(), "${areaOf(api)}: $verb", detailOf(params), ok, LocalDateTime.now()))
    }

    /** An action that is not one DSM call, such as a transfer. */
    fun record(title: String, detail: String = "", ok: Boolean = true) =
        add(Entry(ids.incrementAndGet(), title, detail, ok, LocalDateTime.now()))

    private fun add(entry: Entry) = entries.update { (listOf(entry) + it).take(MAX) }
}

/** Sign-in, API discovery, grouped reads, searches and folder sizes (their "start" reads): never something the owner changed. */
private val QuietApis = setOf("SYNO.API.Auth", "SYNO.API.Info", "SYNO.Entry.Request", SEARCH, DIR_SIZE)

private val WriteVerbs = setOf(
    "set", "save", "start", "stop", "restart", "install", "uninstall", "upgrade", "update", "delete", "remove",
    "create", "add", "edit", "rename", "move", "copy", "clear", "clean", "apply", "run", "enable", "disable",
    "reboot", "shutdown", "sync", "renew", "cancel", "pause", "resume", "eject", "mount", "unmount", "import",
    "block", "unblock", "kill", "reset", "repair", "scrub", "expand",
)

/** The verb of a call that changes something ("start", "set config"), from its method or its "action"; null for a read. */
internal fun writeVerb(method: String, params: Map<String, Any?>): String? {
    if (method.lowercase().split('_').first() in WriteVerbs) return method.replace('_', ' ')
    val action = (params["action"] as? String)?.lowercase() ?: return null
    return if (action.split('_').first() in WriteVerbs) action.replace('_', ' ') else null
}

/** "SYNO.Docker.Container" reads "Docker Container"; "SYNO.Core.Package.Control" reads "Package Control". */
internal fun areaOf(api: String): String = api.removePrefix("SYNO.").removePrefix("Core.").split('.')
    .joinToString(" ") { part -> part.replace(Regex("(?<=[a-z])(?=[A-Z])"), " ") }

/** What the call acted on, from the parameters that name it; never a password or a token. */
internal fun detailOf(params: Map<String, Any?>): String {
    val value = DetailKeys.firstNotNullOfOrNull { key -> params[key]?.let(::shown)?.takeIf { it.isNotBlank() } } ?: return ""
    return if (value.length > DETAIL_MAX) value.take(DETAIL_MAX - 1) + "…" else value
}

private const val DETAIL_MAX = 60

private val DetailKeys = listOf(
    "name", "names", "id", "ids", "path", "folder_path", "dest_folder_path", "task_name", "container", "project",
    "share_name", "package", "user", "group", "server", "timezone",
)

private fun shown(value: Any): String? = when (value) {
    is RawParam -> null
    is Collection<*> -> value.filterNotNull().joinToString(", ")
    is String, is Number, is Boolean -> value.toString()
    else -> null
}
