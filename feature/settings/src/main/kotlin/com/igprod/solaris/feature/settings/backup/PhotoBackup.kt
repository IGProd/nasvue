package com.igprod.solaris.feature.settings.backup

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.igprod.solaris.core.dsm.DsmError
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.pro.ProStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

/** Why the last backup stopped short. */
enum class BackupProblem {
    /** Android no longer lets Nasvue read the photos. */
    Permission,

    /** The NAS in use is not the one the backup sends to. */
    OtherNas,

    /** The NAS or the network failed; the next run tries again. */
    Failed,
}

/** The photo backup's choices and where it stands, kept on the phone ("photo_backup"). */
data class PhotoBackupState(
    val on: Boolean = false,
    /** The NAS the photos go to: the one in use when the backup was turned on. */
    val nasId: String? = null,
    val folder: String = PhotoBackup.DEFAULT_FOLDER,
    val videos: Boolean = false,
    val wifiOnly: Boolean = true,
    val chargingOnly: Boolean = false,
    /** True while a backup runs. */
    val running: Boolean = false,
    /** When the last backup ended (Unix milliseconds), 0 before the first. */
    val lastRunAt: Long = 0,
    val lastSent: Int = 0,
    val problem: BackupProblem? = null,
)

/** A photo or video of the phone's camera folder (DCIM) not sent yet. */
internal data class MediaItem(val id: Long, val uri: Uri, val name: String, val size: Long, val addedSeconds: Long, val takenMillis: Long)

/**
 * Photo backup (Nasvue Pro): the photos, and the videos when chosen, of the phone's camera folder go to a
 * folder of the NAS through File Station, one subfolder per month ("2026-12"). WorkManager runs it every
 * 6 hours and on "Back up now", on Wi-Fi only when chosen. The backup remembers the last item sent
 * (date added, then MediaStore id) and goes on from there; a name already in that month's folder counts
 * as sent.
 */
object PhotoBackup {
    const val DEFAULT_FOLDER = "/home/Photos/Nasvue"
    private const val PREFS = "photo_backup"
    private const val PERIODIC = "photo_backup"
    private const val NOW = "photo_backup_now"
    private const val PERIOD_HOURS = 6L

    /** A run ends after this, under WorkManager's 10 minutes; the rest goes on at the next run. */
    private const val RUN_MILLIS = 8 * 60_000L
    private const val BATCH = 50
    private const val FILE_EXISTS = 414

    @Volatile private var flow: MutableStateFlow<PhotoBackupState>? = null

    fun state(context: Context): StateFlow<PhotoBackupState> = flow(context).asStateFlow()

    /** The permissions that read the whole camera folder: photos, and videos when [videos]. */
    private fun readPermissions(videos: Boolean): List<String> = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
            listOfNotNull(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO.takeIf { videos })
        else -> listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    /**
     * What to ask for: [readPermissions], and from Android 14 the access to picked photos, which lets Android offer
     * that choice. The backup needs the whole folder: with picked photos only, [canRead] stays false and the owner is
     * asked again.
     */
    fun permissions(videos: Boolean): List<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            readPermissions(videos) + Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
        } else {
            readPermissions(videos)
        }

    fun canRead(context: Context, videos: Boolean): Boolean =
        readPermissions(videos).all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

    /** Starts the backup to the NAS [nasId]: every photo of the camera folder when [all], else those taken from now on. */
    fun turnOn(context: Context, nasId: String, all: Boolean) {
        prefs(context).edit {
            putBoolean(KEY_ON, true)
            putString(KEY_NAS, nasId)
            putLong(KEY_MARK_ADDED, if (all) 0L else System.currentTimeMillis() / 1_000)
            putLong(KEY_MARK_ID, if (all) 0L else Long.MAX_VALUE)
            remove(KEY_PROBLEM)
        }
        reload(context)
        schedule(context)
        runNow(context)
    }

    fun turnOff(context: Context) {
        prefs(context).edit { putBoolean(KEY_ON, false) }
        reload(context)
        schedule(context)
    }

    /** Saves the folder, videos, Wi-Fi and charging choices, and runs the backup under them from now on. */
    fun update(context: Context, change: (PhotoBackupState) -> PhotoBackupState) {
        val next = change(flow(context).value)
        prefs(context).edit {
            putString(KEY_FOLDER, next.folder.trim().ifEmpty { DEFAULT_FOLDER })
            putBoolean(KEY_VIDEOS, next.videos)
            putBoolean(KEY_WIFI, next.wifiOnly)
            putBoolean(KEY_CHARGING, next.chargingOnly)
        }
        reload(context)
        schedule(context)
    }

    fun runNow(context: Context) {
        val request = OneTimeWorkRequestBuilder<PhotoBackupWorker>().setConstraints(constraints(flow(context).value)).build()
        WorkManager.getInstance(context).enqueueUniqueWork(NOW, ExistingWorkPolicy.KEEP, request)
    }

    private fun schedule(context: Context) {
        val work = WorkManager.getInstance(context)
        val state = flow(context).value
        if (!state.on) {
            work.cancelUniqueWork(PERIODIC)
            work.cancelUniqueWork(NOW)
            return
        }
        val request = PeriodicWorkRequestBuilder<PhotoBackupWorker>(PERIOD_HOURS, TimeUnit.HOURS).setConstraints(constraints(state)).build()
        work.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    private fun constraints(state: PhotoBackupState): Constraints = Constraints.Builder()
        .setRequiredNetworkType(if (state.wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
        .setRequiresCharging(state.chargingOnly)
        .setRequiresBatteryNotLow(true)
        .build()

    /** One run: sends what is new, for up to [RUN_MILLIS]. True when it should run again soon (more to send, or a failure). */
    internal suspend fun run(context: Context, stopped: () -> Boolean): Boolean {
        val state = flow(context).value
        if (!state.on || !ProStore.get(context).unlocked) return false
        if (!canRead(context, state.videos)) return finish(context, 0, BackupProblem.Permission, again = false)
        val repository = NasRepository.get(context)
        if (repository.saved.value?.id != state.nasId) return finish(context, 0, BackupProblem.OtherNas, again = false)
        flow(context).update { it.copy(running = true) }
        val started = SystemClock.elapsedRealtime()
        var sent = 0
        return try {
            var more = true
            while (more && !stopped() && SystemClock.elapsedRealtime() - started < RUN_MILLIS) {
                val batch = newItems(context, state.videos, mark(context), BATCH)
                more = batch.size == BATCH
                for (item in batch) {
                    if (stopped() || SystemClock.elapsedRealtime() - started >= RUN_MILLIS) {
                        more = true
                        break
                    }
                    send(context, repository, state.folder, item)
                    prefs(context).edit {
                        putLong(KEY_MARK_ADDED, item.addedSeconds)
                        putLong(KEY_MARK_ID, item.id)
                    }
                    sent++
                }
            }
            finish(context, sent, null, again = more)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            finish(context, sent, BackupProblem.Failed, again = true)
        } finally {
            flow(context).update { it.copy(running = false) }
        }
    }

    private suspend fun send(context: Context, repository: NasRepository, folder: String, item: MediaItem) {
        val target = monthFolder(folder, item.takenMillis.takeIf { it > 0 } ?: (item.addedSeconds * 1_000))
        try {
            // The file opens inside the call, so a call made again after a new sign-in sends it whole.
            repository.withClient { client ->
                context.contentResolver.openInputStream(item.uri)?.use { input ->
                    client.upload(target, item.name, item.size.takeIf { it > 0 } ?: -1L, overwrite = false, source = input)
                }
            }
        } catch (e: DsmError.Api) {
            // The same name in that month's folder: sent before (the backup was turned off and on).
            if (e.code != FILE_EXISTS) throw e
        }
    }

    private fun finish(context: Context, sent: Int, problem: BackupProblem?, again: Boolean): Boolean {
        prefs(context).edit {
            putLong(KEY_LAST_RUN, System.currentTimeMillis())
            putInt(KEY_LAST_SENT, sent)
            if (problem == null) remove(KEY_PROBLEM) else putString(KEY_PROBLEM, problem.name)
        }
        reload(context)
        return again
    }

    private fun mark(context: Context): Pair<Long, Long> =
        prefs(context).let { it.getLong(KEY_MARK_ADDED, 0L) to it.getLong(KEY_MARK_ID, 0L) }

    /** Up to [limit] items of the camera folder after [mark], oldest first. */
    private fun newItems(context: Context, videos: Boolean, mark: Pair<Long, Long>, limit: Int): List<MediaItem> {
        val collection = MediaStore.Files.getContentUri("external")
        val type = MediaStore.Files.FileColumns.MEDIA_TYPE
        val kinds = if (videos) {
            "($type = ${MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE} OR $type = ${MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO})"
        } else {
            "$type = ${MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE}"
        }
        val place = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE 'DCIM/%' AND ${MediaStore.MediaColumns.IS_PENDING} = 0"
        } else {
            // Before Android 10 the path is the only way to find the camera folder.
            @Suppress("DEPRECATION")
            "${MediaStore.MediaColumns.DATA} LIKE '%/DCIM/%'"
        }
        val added = MediaStore.MediaColumns.DATE_ADDED
        val id = MediaStore.MediaColumns._ID
        val taken = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) MediaStore.MediaColumns.DATE_TAKEN else MediaStore.Images.ImageColumns.DATE_TAKEN
        val projection = arrayOf(id, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE, added, taken)
        val selection = "$kinds AND $place AND ($added > ? OR ($added = ? AND $id > ?))"
        val args = arrayOf(mark.first.toString(), mark.first.toString(), mark.second.toString())
        val items = mutableListOf<MediaItem>()
        context.contentResolver.query(collection, projection, selection, args, "$added ASC, $id ASC")?.use { cursor ->
            while (items.size < limit && cursor.moveToNext()) {
                val itemId = cursor.getLong(0)
                val name = cursor.getString(1)?.takeIf { it.isNotBlank() } ?: continue
                items += MediaItem(
                    id = itemId,
                    uri = ContentUris.withAppendedId(collection, itemId),
                    name = name,
                    size = cursor.getLong(2),
                    addedSeconds = cursor.getLong(3),
                    takenMillis = cursor.getLong(4),
                )
            }
        }
        return items
    }

    private fun prefs(context: Context): SharedPreferences = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun flow(context: Context): MutableStateFlow<PhotoBackupState> =
        flow ?: synchronized(this) { flow ?: MutableStateFlow(read(prefs(context))).also { flow = it } }

    private fun reload(context: Context) {
        val running = flow(context).value.running
        flow(context).value = read(prefs(context)).copy(running = running)
    }

    private fun read(prefs: SharedPreferences) = PhotoBackupState(
        on = prefs.getBoolean(KEY_ON, false),
        nasId = prefs.getString(KEY_NAS, null),
        folder = prefs.getString(KEY_FOLDER, null) ?: DEFAULT_FOLDER,
        videos = prefs.getBoolean(KEY_VIDEOS, false),
        wifiOnly = prefs.getBoolean(KEY_WIFI, true),
        chargingOnly = prefs.getBoolean(KEY_CHARGING, false),
        lastRunAt = prefs.getLong(KEY_LAST_RUN, 0L),
        lastSent = prefs.getInt(KEY_LAST_SENT, 0),
        problem = prefs.getString(KEY_PROBLEM, null)?.let { name -> BackupProblem.entries.firstOrNull { it.name == name } },
    )

    private const val KEY_ON = "on"
    private const val KEY_NAS = "nas"
    private const val KEY_FOLDER = "folder"
    private const val KEY_VIDEOS = "videos"
    private const val KEY_WIFI = "wifi_only"
    private const val KEY_CHARGING = "charging_only"
    private const val KEY_MARK_ADDED = "mark_added"
    private const val KEY_MARK_ID = "mark_id"
    private const val KEY_LAST_RUN = "last_run"
    private const val KEY_LAST_SENT = "last_sent"
    private const val KEY_PROBLEM = "problem"
}

/** The month folder of a photo taken at [takenMillis] (the phone's time zone): "<folder>/2026-12". */
internal fun monthFolder(folder: String, takenMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    folder.trim().trimEnd('/').ifEmpty { PhotoBackup.DEFAULT_FOLDER } + "/" +
        MonthFormat.format(Instant.ofEpochMilli(takenMillis).atZone(zone))

private val MonthFormat = DateTimeFormatter.ofPattern("yyyy-MM")

/** WorkManager's side of [PhotoBackup]: one run, then again soon when there is more to send. */
class PhotoBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val again = PhotoBackup.run(applicationContext, stopped = { isStopped })
        return if (again && runAttemptCount < MAX_TRIES) Result.retry() else Result.success()
    }

    private companion object {
        const val MAX_TRIES = 5
    }
}
