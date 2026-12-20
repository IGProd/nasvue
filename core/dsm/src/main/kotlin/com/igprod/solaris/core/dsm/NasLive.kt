package com.igprod.solaris.core.dsm

import android.os.SystemClock
import com.igprod.solaris.core.model.LiveSample
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Where the link to the NAS stands. */
enum class LinkState {
    /** First answer not there yet. */
    Connecting,

    /** The last reading came from the NAS. */
    Live,

    /** The NAS did not answer the last time: screens keep the last values. */
    Offline,

    /** DSM refused the saved sign-in (password changed, 2-step code needed, account blocked). */
    SignInNeeded,
}

/** One reading of the live NAS and when the NAS took it, on the phone's clock ([SystemClock.elapsedRealtime]). */
data class LiveReading(val sample: LiveSample, val at: Long)

/**
 * The last readings, oldest first, and how the link stands. Charts draw [delayMillis] behind the
 * clock: a little more than the longest wait for a new reading lately, so a line never stops at the
 * right edge to wait for the next one.
 */
data class LiveHistory(
    val readings: List<LiveReading> = emptyList(),
    val link: LinkState = LinkState.Connecting,
    val delayMillis: Long = NasLive.MIN_DELAY_MS,
) {
    val latest: LiveSample? get() = readings.lastOrNull()?.sample
}

/**
 * Reads CPU, memory, drives and network every [LIVE_MS] while a screen shows them and keeps the last
 * [HISTORY] readings for all screens: going from Home to the monitor and back does not empty the
 * charts. Reading stops [LINGER_MS] after the last screen left, so the phone does not ask the NAS
 * while nobody looks.
 *
 * DSM renews its figures every few seconds (about 4 on a DS720+), whoever asks, and a request takes
 * about a second. So the phone asks once per reading, when DSM should have the next one, keeps each
 * reading once, and places it at the time the NAS took it rather than when it came: the line runs at
 * the NAS's own pace, and the NAS answers about one request every four seconds.
 */
internal class NasLive(
    scope: CoroutineScope,
    private val now: () -> Long = SystemClock::elapsedRealtime,
    private val read: suspend () -> LiveSample,
) {
    private val state = MutableStateFlow(LiveHistory())
    val history: StateFlow<LiveHistory> = state.asStateFlow()

    /** Phone time minus NAS time, from the quickest answer: puts the NAS's clock on the phone's. */
    private var offset: Long? = null

    /** How long the newest reading had to wait for the next one, the last [WAITS] times. */
    private val waits = ArrayDeque<Long>()

    /** True until the first reading of a run: the wait since the previous run means nothing. */
    private var resumed = true

    /** Gaps between the times DSM took its last readings. */
    private val periods = ArrayDeque<Long>()

    /** Counts [clear]s: an answer asked before the last one is of the NAS of before, and is dropped. */
    private var generation = 0

    init {
        scope.launch { watchSubscribers() }
    }

    /** Forgets the readings, for another NAS or after signing out. */
    @Synchronized
    fun clear() {
        generation++
        offset = null
        waits.clear()
        periods.clear()
        resumed = true
        state.value = LiveHistory()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun watchSubscribers() {
        state.subscriptionCount
            .map { it > 0 }
            // A screen that leaves and the next that comes (Home to the monitor) keep the same run.
            .transformLatest { watched ->
                if (!watched) delay(LINGER_MS)
                emit(watched)
            }
            .distinctUntilChanged()
            .collectLatest { watched -> if (watched) poll() }
    }

    private suspend fun poll() {
        synchronized(this) { resumed = true }
        while (true) {
            val asked = now()
            val round = synchronized(this) { generation }
            val wait = try {
                add(read(), asked, now(), round)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                synchronized(this) {
                    if (round == generation) {
                        state.update { it.copy(link = if (e is DsmError && e.needsSignIn()) LinkState.SignInNeeded else LinkState.Offline) }
                        RETRY_MS
                    } else {
                        MIN_GAP_MS
                    }
                }
            }
            delay(wait)
        }
    }

    /**
     * Keeps [sample], asked at [asked] and come at [received], unless it is the reading DSM gave last
     * time. Returns how long to wait before asking again: until DSM has its next reading when it says
     * when it took them (one request per reading, so the NAS is not asked for nothing), else
     * [LIVE_MS] from the last request.
     */
    @Synchronized
    private fun add(sample: LiveSample, asked: Long, received: Long, round: Int): Long {
        // Another NAS since it was asked: ask the new one at once.
        if (round != generation) return MIN_GAP_MS
        val current = state.value
        val last = current.readings.lastOrNull()
        if (last != null && sample.takenAt != 0L && sample.takenAt == last.sample.takenAt) {
            if (current.link != LinkState.Live) state.value = current.copy(link = LinkState.Live)
            // Asked before DSM renewed its figures: a little later.
            return REPEAT_MS
        }
        val at = place(sample.takenAt, received).let { if (last != null) maxOf(it, last.at + 1) else it }
        if (last != null && !resumed) {
            waits.addLast(received - last.at)
            while (waits.size > WAITS) waits.removeFirst()
        }
        if (last != null && last.sample.takenAt > 0 && sample.takenAt > 0) {
            periods.addLast((sample.takenAt - last.sample.takenAt) * 1_000)
            while (periods.size > PERIODS) periods.removeFirst()
        }
        resumed = false
        val delay = waits.maxOrNull()?.let { (it + DELAY_MARGIN_MS).coerceIn(MIN_DELAY_MS, MAX_DELAY_MS) } ?: current.delayMillis
        state.value = LiveHistory((current.readings + LiveReading(sample, at)).takeLast(HISTORY), LinkState.Live, delay)
        return if (sample.takenAt > 0) {
            (at + period() - received).coerceIn(MIN_GAP_MS, MAX_WAIT_MS)
        } else {
            (LIVE_MS - (received - asked)).coerceAtLeast(MIN_GAP_MS)
        }
    }

    /** How often DSM renews its figures: the middle of the last gaps between its readings. */
    private fun period(): Long = periods.sorted().getOrNull(periods.size / 2)?.coerceIn(MIN_PERIOD_MS, MAX_WAIT_MS) ?: DEFAULT_PERIOD_MS

    /**
     * Phone time of a reading the NAS took at [takenAt] (seconds by its clock) and the phone got at
     * [received]; the time it came when DSM does not say. The quickest answer tells the two clocks
     * apart best; a NAS clock set back, or far forward, starts over.
     */
    private fun place(takenAt: Long, received: Long): Long {
        if (takenAt <= 0L) return received
        val lag = received - takenAt * 1_000
        val known = offset
        val use = if (known == null || lag < known || lag - known > RESYNC_MS) lag else known
        offset = use
        return takenAt * 1_000 + use
    }

    companion object {
        /** Between requests to a DSM that does not say when it took its readings. */
        const val LIVE_MS = 2_000L

        /** The last 120 readings: about eight minutes. */
        const val HISTORY = 120

        const val MIN_DELAY_MS = 1_000L
        private const val MAX_DELAY_MS = 15_000L
        private const val DELAY_MARGIN_MS = 300L
        private const val WAITS = 8
        private const val RESYNC_MS = 15_000L
        private const val LINGER_MS = 10_000L
        private const val RETRY_MS = 5_000L
        private const val MIN_GAP_MS = 200L
        private const val REPEAT_MS = 1_000L
        private const val DEFAULT_PERIOD_MS = 4_000L
        private const val MIN_PERIOD_MS = 1_000L
        private const val MAX_WAIT_MS = 10_000L
        private const val PERIODS = 5
    }
}

/** True when DSM refused the saved sign-in: the owner has to sign in again. */
fun DsmError.needsSignIn(): Boolean = this is DsmError.NotSignedIn || this is DsmError.WrongCredentials ||
    this is DsmError.OtpRequired || this is DsmError.OtpWrong || this is DsmError.AccountDisabled ||
    this is DsmError.PasswordExpired || this is DsmError.IpBlocked || this is DsmError.UntrustedCertificate
