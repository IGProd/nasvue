package com.igprod.solaris.feature.settings.alerts

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.dsm.attempt
import com.igprod.solaris.core.dsm.notificationTexts
import com.igprod.solaris.core.dsm.notifications
import com.igprod.solaris.core.dsm.storage
import com.igprod.solaris.core.model.LogLevel
import com.igprod.solaris.core.model.NasHealth
import com.igprod.solaris.core.model.NasNotification
import com.igprod.solaris.core.model.NasStorage
import com.igprod.solaris.core.pro.ProStore
import com.igprod.solaris.feature.settings.R
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Phone alerts (Pro): every 15 minutes, Android's shortest period, WorkManager reads the NAS this phone
 * uses and shows what is new as phone notifications: DSM's own notifications (a failed backup, a
 * degraded volume, an update) and storage that needs attention. Off until the owner turns it on in
 * Settings; it then runs after a restart of the phone too.
 */
object NasAlerts {
    private const val PREFS = "alerts"
    private const val ENABLED = "enabled"
    /** Epoch seconds of the newest DSM notification already seen; absent until the first check. */
    private const val LAST_SEEN = "last_seen"
    /** The storage problems last shown, so the same ones are not shown again every 15 minutes. */
    private const val STORAGE_SHOWN = "storage_shown"
    private const val WORK = "nas_alerts"
    private const val PERIOD_MINUTES = 15L

    internal const val CHANNEL_ALERTS = "nas_alerts"
    internal const val CHANNEL_NOTICES = "nas_notices"
    private const val GROUP = "nas_alerts"
    private const val STORAGE_ID = 1
    private const val SUMMARY_ID = 2
    private const val FIRST_NOTICE_ID = 100

    /** At most this many DSM notifications become phone notifications at once; a summary counts the rest. */
    private const val MAX_SHOWN = 5

    fun enabled(context: Context): Boolean = prefs(context).getBoolean(ENABLED, false)

    /** Turns the alerts on or off. On, they start from now: older DSM notifications stay in the app. */
    fun enable(context: Context, on: Boolean) {
        prefs(context).edit {
            putBoolean(ENABLED, on)
            remove(LAST_SEEN)
            remove(STORAGE_SHOWN)
        }
        val work = WorkManager.getInstance(context)
        if (on) {
            val request = PeriodicWorkRequestBuilder<NasAlertWorker>(PERIOD_MINUTES, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            work.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, request)
        } else {
            work.cancelUniqueWork(WORK)
        }
    }

    /** True when Android lets the app post notifications (asked for on Android 13 and later). */
    fun allowed(context: Context): Boolean =
        (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** One check: what is new on the NAS since the last one becomes phone notifications. */
    internal suspend fun check(context: Context) {
        if (!enabled(context) || !ProStore.get(context).unlocked || !allowed(context)) return
        val repository = NasRepository.get(context)
        val saved = repository.saved.value ?: return
        val nas = saved.name
        val found = attempt {
            repository.read { client ->
                val texts = attempt { client.notificationTexts() }.getOrNull()
                client.notifications(texts) to attempt { client.storage() }.getOrNull()
            }
        }.getOrNull() ?: return
        val (notices, storage) = found
        val prefs = prefs(context)

        val lastSeen = prefs.getLong(LAST_SEEN, -1L)
        val newest = notices.maxOfOrNull { it.time } ?: lastSeen
        // The first check only marks where the alerts start: what DSM said before stays in the app.
        if (lastSeen >= 0) show(context, nas, newSince(notices, lastSeen))
        prefs.edit { putLong(LAST_SEEN, maxOf(newest, lastSeen, 0L)) }

        if (storage != null) {
            val problems = storageProblems(storage)
            val key = problems.joinToString("|") { it.key }
            if (key != prefs.getString(STORAGE_SHOWN, "")) {
                if (problems.isNotEmpty()) showStorage(context, nas, problems)
                prefs.edit { putString(STORAGE_SHOWN, key) }
            }
        }
    }

    private fun show(context: Context, nas: String, notices: List<NasNotification>) {
        if (notices.isEmpty()) return
        channels(context)
        val manager = NotificationManagerCompat.from(context)
        notices.takeLast(MAX_SHOWN).forEachIndexed { index, notice ->
            val urgent = notice.level != LogLevel.Info
            post(
                context,
                manager,
                FIRST_NOTICE_ID + ((notice.time + index) % 1_000).toInt(),
                builder(context, if (urgent) CHANNEL_ALERTS else CHANNEL_NOTICES)
                    .setContentTitle(notice.title.ifEmpty { nas })
                    .setContentText(notice.body)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(notice.body))
                    .setSubText(nas)
                    .setWhen(notice.time * MILLIS)
                    .setShowWhen(true)
                    .setPriority(if (urgent) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT),
            )
        }
        if (notices.size > 1) {
            post(
                context,
                manager,
                SUMMARY_ID,
                builder(context, CHANNEL_NOTICES)
                    .setContentTitle(nas)
                    .setContentText(context.resources.getQuantityString(R.plurals.alerts_new, notices.size, notices.size))
                    .setGroupSummary(true),
            )
        }
    }

    private fun showStorage(context: Context, nas: String, problems: List<StorageProblem>) {
        channels(context)
        val lines = problems.map { problem ->
            val status = problem.status.replace('_', ' ').trim().replaceFirstChar { it.titlecase(Locale.getDefault()) }
            when (problem.kind) {
                StorageProblem.Kind.Pool -> context.getString(R.string.alerts_pool, problem.number, status)
                StorageProblem.Kind.Volume -> context.getString(R.string.alerts_volume, problem.number, status)
                StorageProblem.Kind.Drive -> context.getString(R.string.alerts_drive, problem.name, status)
            }
        }
        val text = lines.joinToString("\n")
        post(
            context,
            NotificationManagerCompat.from(context),
            STORAGE_ID,
            builder(context, CHANNEL_ALERTS)
                .setContentTitle(context.getString(R.string.alerts_storage_title))
                .setContentText(lines.first())
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setSubText(nas)
                .setPriority(NotificationCompat.PRIORITY_HIGH),
        )
    }

    private fun builder(context: Context, channel: String): NotificationCompat.Builder {
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val tap = open?.let { PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT) }
        return NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_nasdeck)
            .setColor(ACCENT)
            .setGroup(GROUP)
            .setAutoCancel(true)
            .setContentIntent(tap)
    }

    private fun post(context: Context, manager: NotificationManagerCompat, id: Int, builder: NotificationCompat.Builder) {
        // Android 13 and later: the owner may take the permission back at any time.
        if (!allowed(context)) return
        try {
            manager.notify(id, builder.build())
        } catch (_: SecurityException) {
            // The permission went away between the check and the post.
        }
    }

    /** The two channels the owner can tune in Android's settings: problems, and DSM's other news. */
    private fun channels(context: Context) {
        val manager = NotificationManagerCompat.from(context)
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL_ALERTS, NotificationManagerCompat.IMPORTANCE_HIGH)
                .setName(context.getString(R.string.alerts_channel_alerts))
                .setDescription(context.getString(R.string.alerts_channel_alerts_body))
                .build(),
        )
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL_NOTICES, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName(context.getString(R.string.alerts_channel_notices))
                .setDescription(context.getString(R.string.alerts_channel_notices_body))
                .build(),
        )
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private const val MILLIS = 1_000L
    private const val ACCENT = 0xFFFD7411.toInt()
}

/** Runs [NasAlerts.check] for WorkManager; a failed read waits for the next period. */
class NasAlertWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        NasAlerts.check(applicationContext)
        return Result.success()
    }
}

/** A pool, a volume or a drive that is not healthy. [key] tells one state from another. */
internal data class StorageProblem(val kind: Kind, val id: String, val number: Int, val name: String, val status: String, val health: NasHealth) {
    enum class Kind { Pool, Volume, Drive }

    val key: String get() = "${kind.name}:$id:$status:${health.name}"
}

/** DSM's notifications newer than [lastSeen] (epoch seconds), oldest first. */
internal fun newSince(notices: List<NasNotification>, lastSeen: Long): List<NasNotification> =
    notices.filter { it.time > lastSeen }.sortedBy { it.time }

/** Every pool, volume and drive of [storage] that is not healthy, worst first. */
internal fun storageProblems(storage: NasStorage): List<StorageProblem> = buildList {
    storage.pools.filter { it.health != NasHealth.Healthy }.forEach { add(StorageProblem(StorageProblem.Kind.Pool, it.id, it.number, "", it.status, it.health)) }
    storage.volumes.filter { it.health != NasHealth.Healthy }.forEach { add(StorageProblem(StorageProblem.Kind.Volume, it.id, it.number, "", it.status, it.health)) }
    storage.drives.filter { it.health != NasHealth.Healthy }.forEach { add(StorageProblem(StorageProblem.Kind.Drive, it.id, 0, it.name, it.status, it.health)) }
}.sortedByDescending { it.health }
