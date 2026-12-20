package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.LiveSample
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The shared live readings: every two seconds while watched, kept across screens, quiet when nobody looks. */
@OptIn(ExperimentalCoroutinesApi::class)
class NasLiveTest {

    private fun TestScope.live(answer: suspend (Int) -> LiveSample): Pair<NasLive, () -> Int> {
        var reads = 0
        val live = NasLive(backgroundScope, now = { testScheduler.currentTime }) { answer(++reads) }
        return live to { reads }
    }

    private fun sample(cpu: Int, takenAt: Long = 0) =
        LiveSample(cpuPercent = cpu, ramPercent = 40, receivedPerSecond = cpu * 1_000L, sentPerSecond = 10, takenAt = takenAt)

    @Test
    fun readsEveryTwoSecondsWhileWatched() = runTest {
        val (live, reads) = live { sample(it) }
        val watcher = backgroundScope.launch { live.history.collect {} }
        advanceTimeBy(5_000)
        runCurrent()
        assertEquals(3, reads())
        assertEquals(LinkState.Live, live.history.value.link)
        assertEquals(listOf(1, 2, 3), live.history.value.readings.map { it.sample.cpuPercent })
        // Without the NAS's time, a reading sits where it came.
        assertEquals(listOf(0L, 2_000L, 4_000L), live.history.value.readings.map { it.at })
        watcher.cancel()
    }

    @Test
    fun aScreenChangeKeepsTheRunAndTheHistory() = runTest {
        val (live, reads) = live { sample(it) }
        val home = backgroundScope.launch { live.history.collect {} }
        advanceTimeBy(3_500)
        home.cancel()
        // The next screen comes within the linger time: same run, nothing lost.
        advanceTimeBy(2_000)
        val monitor = backgroundScope.launch { live.history.collect {} }
        advanceTimeBy(2_000)
        runCurrent()
        assertEquals(4, reads())
        assertEquals(reads(), live.history.value.readings.size)
        monitor.cancel()
    }

    @Test
    fun stopsReadingWhenNobodyLooks() = runTest {
        val (live, reads) = live { sample(it) }
        val watcher = backgroundScope.launch { live.history.collect {} }
        advanceTimeBy(2_500)
        watcher.cancel()
        advanceTimeBy(15_000)
        val afterLinger = reads()
        advanceTimeBy(60_000)
        assertEquals(afterLinger, reads())
        // The readings stay for the next screen.
        assertEquals(afterLinger, live.history.value.readings.size)
    }

    @Test
    fun keepsTheLastReadings() = runTest {
        val (live, _) = live { sample(it % 100) }
        val watcher = backgroundScope.launch { live.history.collect {} }
        advanceTimeBy(300_000)
        runCurrent()
        assertEquals(NasLive.HISTORY, live.history.value.readings.size)
        watcher.cancel()
    }

    @Test
    fun aReadingDsmRepeatsCountsOnce() = runTest {
        // Asked at 0 s, then at 4 s (too early: the same reading) and again at 5 s (a new one).
        val (live, reads) = live { n -> sample(n, takenAt = if (n < 3) 1_000L else 1_004L) }
        val watcher = backgroundScope.launch { live.history.collect {} }
        advanceTimeBy(5_500)
        runCurrent()
        assertEquals(3, reads())
        assertEquals(listOf(1, 3), live.history.value.readings.map { it.sample.cpuPercent })
        watcher.cancel()
    }

    @Test
    fun asksOncePerReadingOfTheNas() = runTest {
        // The NAS renews its figures every four seconds and answers in 0.3 s.
        val (live, reads) = live {
            val asked = testScheduler.currentTime
            delay(300)
            sample(it, takenAt = 1_700_000_000L + asked / 4_000 * 4)
        }
        val watcher = backgroundScope.launch { live.history.collect {} }
        advanceTimeBy(13_000)
        runCurrent()
        assertEquals(4, reads())
        assertEquals(listOf(300L, 4_300L, 8_300L, 12_300L), live.history.value.readings.map { it.at })
        watcher.cancel()
    }

    @Test
    fun readingsSitWhereTheNasTookThem() = runTest {
        // The NAS takes a reading every four seconds and answers in 0.3 s, or 0.9 s every other reading.
        val (live, _) = live {
            val asked = testScheduler.currentTime
            val slow = asked / 4_000 % 2 == 1L
            delay(if (slow) 900 else 300)
            sample(it, takenAt = 1_700_000_000L + asked / 4_000 * 4)
        }
        val watcher = backgroundScope.launch { live.history.collect {} }
        advanceTimeBy(9_000)
        runCurrent()
        val history = live.history.value
        // Evenly four seconds apart, though the second came 0.6 s later than the others.
        assertEquals(listOf(300L, 4_300L, 8_300L), history.readings.map { it.at })
        // The longest wait was from 0.3 s (first reading) to 5.2 s (the slow second one), plus a margin.
        assertEquals(4_900L + 300L, history.delayMillis)
        watcher.cancel()
    }

    @Test
    fun failuresTellWhy() = runTest {
        val (live, _) = live { n -> if (n == 1) throw DsmError.WrongCredentials() else throw DsmError.Unreachable(IOException("down")) }
        val watcher = backgroundScope.launch { live.history.collect {} }
        runCurrent()
        assertEquals(LinkState.SignInNeeded, live.history.value.link)
        advanceTimeBy(6_000)
        runCurrent()
        assertEquals(LinkState.Offline, live.history.value.link)
        assertTrue(live.history.value.readings.isEmpty())
        watcher.cancel()
    }
}
