package com.igprod.solaris.core.dsm

import kotlinx.coroutines.delay

/**
 * How often a page reads the NAS again while it shows (every page live, "like big apps"):
 * [BUSY_MS] while something on it runs (a scan, a copy, a download), [PAGE_MS] otherwise, [HEAVY_MS] for pages that
 * ask DSM many things at once.
 */
object LiveRead {
    const val BUSY_MS = 2_000L
    const val PAGE_MS = 5_000L
    const val HEAVY_MS = 10_000L
}

/**
 * The beat of a page's watch loop, run while the page shows (`repeatOnLifecycle(STARTED)`). When the page shows
 * again after it was hidden (back from DSM's web pages, another app or another screen), it reads at once, so a change
 * made elsewhere shows right away; then it reads every [run]'s period. The first showing does not read at once: the
 * page read when it opened.
 */
class LiveBeat {
    private var shown = false

    suspend fun run(period: () -> Long, read: suspend () -> Unit) {
        if (shown) read() else shown = true
        while (true) {
            delay(period())
            read()
        }
    }
}
