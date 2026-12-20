package com.igprod.solaris.feature.services

import com.igprod.solaris.core.model.LogEntry
import com.igprod.solaris.core.model.LogKind
import java.time.LocalDate

/** The name offered for an exported log: kind and day, never the NAS's name. */
internal fun logsFileName(kind: LogKind, day: LocalDate): String {
    val name = when (kind) {
        LogKind.General -> "general"
        LogKind.Connection -> "connection"
        LogKind.FileTransfer -> "transfers"
    }
    return "nasdeck-logs-$name-$day.csv"
}

/**
 * The log as CSV (RFC 4180): a header, then one row per line, newest first as DSM gives them. It starts with a
 * byte order mark so spreadsheet apps read accents as UTF-8.
 */
internal fun logsCsv(entries: List<LogEntry>): String = buildString {
    append('\uFEFF')
    append("Time,Level,Account,Address,Action,Size,Event\r\n")
    entries.forEach { entry ->
        listOf(entry.time, entry.level.name, entry.who, entry.ip, entry.command, entry.size?.toString().orEmpty(), entry.text)
            .joinTo(this, ",") { csvField(it) }
        append("\r\n")
    }
}

/**
 * One CSV cell. Text that a spreadsheet would run as a formula (an account name such as "=HYPERLINK(…)" typed at
 * a failed sign-in) gets a leading apostrophe, so the file only shows it.
 */
internal fun csvField(value: String): String {
    val safe = if (value.isNotEmpty() && value[0] in "=+-@\t\r") "'$value" else value
    return if (safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"${safe.replace("\"", "\"\"")}\"" else safe
}
