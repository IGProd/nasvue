package com.igprod.solaris.core.dsm

import org.json.JSONArray
import org.json.JSONObject
import java.time.DateTimeException
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * The demo's dates follow the calendar. The samples were written for 7 Dec 2026, their "now"; each read moves every
 * date in a sample by the whole days since then, so a backup done two days before stays two days old and a task's
 * next run stays ahead (7 Dec 2026: the next runs of 6 Dec had already gone by).
 */
internal object DemoDates {
    /** The day the samples' dates were written for. */
    private val WRITTEN: LocalDate = LocalDate.of(2026, 12, 7)

    /**
     * A date in text as DSM writes it: 2026/12/05 02:00, 2026-12-08 04:00, 2026/12/7 10:30:00, and in a snapshot's
     * name, GMT+01-2026.12.07-03.00.01.
     */
    private val TEXT_DATE = Regex("""\b(20\d\d)([-/.])(\d{1,2})\2(\d{1,2})\b""")

    /** The samples' fields that hold a Unix time in seconds. */
    private val UNIX_TIMES = setOf("time", "mtime", "crtime", "atime", "ctime", "lastScanTime", "last_done_time")

    /** Unix times in seconds of 2020 to 2033: other numbers in those fields (none today) stay as they are. */
    private val SECONDS = 1_600_000_000L..1_999_999_999L

    /** Dates that are not events: the date of the DSM build stays. */
    private val KEPT = setOf("firmware_date")

    private const val DAY_SECONDS = 86_400L

    /** Whole days from the samples' day to [today] (the phone's), negative on a phone set before it. */
    fun daysSinceWritten(today: LocalDate = LocalDate.now()): Long = ChronoUnit.DAYS.between(WRITTEN, today)

    /** Moves every date in [node], a sample's object or list, by [days], in place. */
    fun shift(node: Any?, days: Long) {
        if (days == 0L) return
        when (node) {
            is JSONObject -> for (key in node.keys().asSequence().toList()) {
                if (key in KEPT) continue
                when (val value = node.opt(key)) {
                    is JSONObject, is JSONArray -> shift(value, days)
                    is String -> node.put(key, shiftText(value, days))
                    is Int, is Long -> if (key in UNIX_TIMES && value.toLong() in SECONDS) node.put(key, value.toLong() + days * DAY_SECONDS)
                }
            }
            is JSONArray -> for (i in 0 until node.length()) {
                when (val value = node.opt(i)) {
                    is JSONObject, is JSONArray -> shift(value, days)
                    is String -> node.put(i, shiftText(value, days))
                }
            }
        }
    }

    private fun shiftText(text: String, days: Long): String = TEXT_DATE.replace(text) { match ->
        val (year, separator, month, day) = match.destructured
        val date = try {
            LocalDate.of(year.toInt(), month.toInt(), day.toInt()).plusDays(days)
        } catch (_: DateTimeException) {
            return@replace match.value
        }
        // Written as the sample wrote it: two digits where it had two (12/05), one where it had one (12/7).
        fun part(value: Int, like: String) = if (like.length == 2) value.toString().padStart(2, '0') else value.toString()
        "${date.year}$separator${part(date.monthValue, month)}$separator${part(date.dayOfMonth, day)}"
    }
}
