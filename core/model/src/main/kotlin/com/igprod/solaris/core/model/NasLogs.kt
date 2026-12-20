package com.igprod.solaris.core.model

/** The logs of Log Center, as its tabs group them. */
enum class LogKind { General, Connection, FileTransfer }

enum class LogLevel { Info, Warning, Error }

/** One line of a DSM log. File transfers add the [ip], the [command] and the [size]. */
data class LogEntry(
    /** As DSM writes it ("2025/06/15 10:38:55"). */
    val time: String,
    val level: LogLevel,
    /** The account, or SYSTEM. */
    val who: String,
    val text: String,
    val ip: String = "",
    val command: String = "",
    val size: Long? = null,
)

data class LogPage(val entries: List<LogEntry>, val total: Int)
