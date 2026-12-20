package com.igprod.solaris.feature.storage

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate

/**
 * Asks the app to show Files on its Transfers tab: the transfers pill over the pages and the transfer
 * notifications do (the progress of a transfer can be followed from anywhere).
 */
object FilesStart {
    /** Extra of the app's launch intent that a transfer notification sets. */
    const val EXTRA_OPEN = "com.igprod.solaris.open"
    const val OPEN_TRANSFERS = "transfers"

    private val asked = MutableStateFlow(false)
    val transfersAsked: StateFlow<Boolean> = asked.asStateFlow()

    fun showTransfers() {
        asked.value = true
    }

    /** True once per request: Files switches to its Transfers tab. */
    internal fun take(): Boolean = asked.getAndUpdate { false }
}

/** The batch of transfers a notification speaks of: how far it got, and how it ended. */
internal data class TransferBatch(val transfers: List<Transfer>) {
    val active: List<Transfer> get() = transfers.filter { !it.finished }
    val done: Int get() = transfers.count { it.state == TransferState.Done }
    val failed: Int get() = transfers.count { it.state is TransferState.Failed }
    val exists: Int get() = transfers.count { it.state == TransferState.Exists }

    /** 0 to 1 over the whole batch, a finished transfer counting whole; null when a size is unknown. */
    val fraction: Float?
        get() {
            if (transfers.any { it.size == null }) return null
            val total = transfers.sumOf { it.size ?: 0L }
            if (total <= 0L) return null
            val moved = transfers.sumOf { if (it.finished) it.size ?: 0L else it.done.coerceAtMost(it.size ?: 0L) }
            return (moved.toFloat() / total).coerceIn(0f, 1f)
        }
}

/**
 * Android notifications of the uploads and downloads: one quiet notification with
 * the progress while they run, then one that says how they ended. Files fetched to be opened on the
 * phone are not announced, nor a batch the owner cancelled whole. Nothing shows without Android's
 * notification permission.
 */
internal class TransferNotices(private val context: Context) {

    private val manager = NotificationManagerCompat.from(context)
    private val batch = LinkedHashMap<Long, Transfer>()
    private var lastProgress = 0L

    suspend fun follow(transfers: StateFlow<List<Transfer>>) {
        channels()
        transfers.collect { list -> show(list.filter { it.kind != TransferKind.Open }) }
    }

    private fun show(list: List<Transfer>) {
        list.forEach { if (it.id in batch || !it.finished) batch[it.id] = it }
        if (batch.isEmpty()) return
        val current = TransferBatch(batch.values.toList())
        if (current.active.isNotEmpty()) {
            progress(current)
        } else {
            manager.cancel(PROGRESS_ID)
            ended(current)
            batch.clear()
            lastProgress = 0L
        }
    }

    private fun progress(batch: TransferBatch) {
        // Android drops a flood of updates; one a second follows a transfer well.
        val now = SystemClock.elapsedRealtime()
        if (lastProgress != 0L && now - lastProgress < PROGRESS_EVERY_MS) return
        lastProgress = now
        val active = batch.active
        val running = active.firstOrNull { it.state == TransferState.Running } ?: active.first()
        val uploads = active.count { it.kind == TransferKind.Upload }
        val title = when {
            uploads == active.size -> context.resources.getQuantityString(R.plurals.transfers_uploading, active.size, active.size)
            uploads == 0 -> context.resources.getQuantityString(R.plurals.transfers_downloading, active.size, active.size)
            else -> context.resources.getQuantityString(R.plurals.transfers_moving, active.size, active.size)
        }
        val percent = running.size?.takeIf { it > 0 }?.let { (running.done * 100 / it).toInt().coerceIn(0, 100) }
        val fraction = batch.fraction
        post(
            PROGRESS_ID,
            builder(CHANNEL_PROGRESS)
                .setContentTitle(title)
                .setContentText(if (percent == null) running.name else context.getString(R.string.transfers_current, running.name, percent))
                .setProgress(PROGRESS_MAX, ((fraction ?: 0f) * PROGRESS_MAX).toInt(), fraction == null)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setCategory(NotificationCompat.CATEGORY_PROGRESS),
        )
    }

    private fun ended(batch: TransferBatch) {
        val told = batch.done + batch.failed + batch.exists
        if (told == 0) return
        val only = batch.transfers.singleOrNull()
        val title = when {
            only != null && only.state == TransferState.Done ->
                context.getString(if (only.kind == TransferKind.Upload) R.string.transfers_uploaded else R.string.transfers_downloaded, only.name)
            else -> context.resources.getQuantityString(R.plurals.transfers_finished, batch.done, batch.done)
        }
        val problems = listOfNotNull(
            batch.failed.takeIf { it > 0 }?.let { context.resources.getQuantityString(R.plurals.transfers_failed, it, it) },
            batch.exists.takeIf { it > 0 }?.let { context.resources.getQuantityString(R.plurals.transfers_exists, it, it) },
        )
        val text = if (problems.isEmpty()) context.getString(R.string.transfers_done_body) else problems.joinToString(" · ")
        post(DONE_ID, builder(CHANNEL_DONE).setContentTitle(title).setContentText(text).setAutoCancel(true))
    }

    private fun builder(channel: String): NotificationCompat.Builder {
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            ?.putExtra(FilesStart.EXTRA_OPEN, FilesStart.OPEN_TRANSFERS)
        val tap = open?.let { PendingIntent.getActivity(context, TAP_REQUEST, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT) }
        return NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_transfer)
            .setColor(ACCENT)
            .setContentIntent(tap)
    }

    private fun post(id: Int, builder: NotificationCompat.Builder) {
        val allowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!allowed) return
        try {
            manager.notify(id, builder.build())
        } catch (_: SecurityException) {
            // The permission went away between the check and the post.
        }
    }

    private fun channels() {
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL_PROGRESS, NotificationManagerCompat.IMPORTANCE_LOW)
                .setName(context.getString(R.string.transfers_channel_progress))
                .setDescription(context.getString(R.string.transfers_channel_progress_body))
                .build(),
        )
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL_DONE, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName(context.getString(R.string.transfers_channel_done))
                .setDescription(context.getString(R.string.transfers_channel_done_body))
                .build(),
        )
    }

    private companion object {
        const val CHANNEL_PROGRESS = "transfers"
        const val CHANNEL_DONE = "transfers_done"
        const val PROGRESS_ID = 7_001
        const val DONE_ID = 7_002
        const val TAP_REQUEST = 7
        const val PROGRESS_MAX = 1_000
        const val PROGRESS_EVERY_MS = 1_000L
        const val ACCENT = 0xFFFD7411.toInt()
    }
}
