package com.igprod.solaris.feature.services

import com.igprod.solaris.core.model.LogEntry
import com.igprod.solaris.core.model.LogKind
import com.igprod.solaris.core.model.LogLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class LogsCsvTest {

    @Test
    fun rowsQuoteCommasQuotesAndLineBreaks() {
        val csv = logsCsv(
            listOf(
                LogEntry("2026/12/04 08:00:01", LogLevel.Warning, "SYSTEM", "Volume 1, \"data\"\nneeds a look"),
                LogEntry("2026/12/04 08:00:02", LogLevel.Info, "anna", "Uploaded", ip = "10.0.0.5", command = "upload", size = 2048),
            ),
        )
        val lines = csv.removePrefix("﻿").split("\r\n")
        assertEquals("Time,Level,Account,Address,Action,Size,Event", lines[0])
        assertEquals("2026/12/04 08:00:01,Warning,SYSTEM,,,,\"Volume 1, \"\"data\"\"\nneeds a look\"", lines[1])
        assertEquals("2026/12/04 08:00:02,Info,anna,10.0.0.5,upload,2048,Uploaded", lines[2])
        assertTrue(csv.startsWith("﻿"))
    }

    @Test
    fun formulasAreShownNotRun() {
        assertEquals("'=HYPERLINK(1)", csvField("=HYPERLINK(1)"))
        assertEquals("\"'=SUM(1,2)\"", csvField("=SUM(1,2)"))
        assertEquals("'-5", csvField("-5"))
        assertEquals("plain", csvField("plain"))
        assertEquals("", csvField(""))
    }

    @Test
    fun fileNameHasKindAndDayOnly() {
        assertEquals("nasdeck-logs-transfers-2026-12-04.csv", logsFileName(LogKind.FileTransfer, LocalDate.of(2026, 12, 4)))
    }
}
