package com.igprod.solaris.feature.settings.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.text.format.DateFormat
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.edit
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.dsm.SavedNas
import com.igprod.solaris.core.dsm.attempt
import com.igprod.solaris.core.model.NasHealth
import com.igprod.solaris.core.model.NasStatus
import com.igprod.solaris.core.pro.ProStore
import com.igprod.solaris.feature.settings.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Date

/**
 * The home-screen widget (Pro): health, CPU, memory and storage of the NAS in use.
 *
 * It draws the values read last at once, then asks the NAS: when Android updates widgets (every 30 minutes,
 * the shortest period Android allows), when its refresh button is tapped, and when the app goes to the
 * background ([refreshNow]). A tap anywhere else opens the app. On the free plan it says it is part of Pro.
 *
 * No WorkManager here: work enqueued from a widget update makes WorkManager switch its receivers on and off,
 * and Android answers that with another widget update, in a loop.
 */
class NasWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        refresh(context.applicationContext, goAsync())
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) refresh(context.applicationContext, goAsync())
    }

    companion object {
        private const val ACTION_REFRESH = "com.igprod.solaris.widget.REFRESH"

        /** Android lets a broadcast run about 10 seconds; the widget waits a little less for the NAS. */
        private const val WAIT_MS = 8_000L

        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        private var reading: Job? = null

        /** Asks the NAS again for the widgets on the home screen, if there are any. The app calls it when it goes to the background. */
        fun refreshNow(context: Context) {
            val app = context.applicationContext
            if (ids(app).isNotEmpty()) refresh(app, null)
        }

        private fun refresh(context: Context, pending: BroadcastReceiver.PendingResult?) {
            val nas = drawNow(context)
            if (nas == null || reading?.isActive == true) {
                pending?.finish()
                return
            }
            val repository = NasRepository.get(context)
            reading = scope.launch {
                val read = async { attempt { repository.overview(checkUpdate = false) }.getOrNull() }
                try {
                    withTimeoutOrNull(WAIT_MS) { read.join() }
                } finally {
                    pending?.finish()
                }
                // A late answer is still drawn while Android keeps the process.
                val status = read.await()
                if (repository.saved.value?.id != nas.id) return@launch
                val store = WidgetStore(context)
                if (status != null) {
                    val snapshot = WidgetSnapshot.of(nas.id, status, System.currentTimeMillis())
                    store.save(snapshot)
                    draw(context, values(context, snapshot.name, snapshot, Line.Fresh))
                } else {
                    draw(context, values(context, nas.name, store.last(nas.id), Line.Offline))
                }
            }
        }

        /** Draws the free plan, the missing NAS or the last values at once. Returns the NAS to ask, if any. */
        private fun drawNow(context: Context): SavedNas? {
            if (!ProStore.get(context).unlocked) {
                draw(context, message(context, R.string.widget_pro))
                return null
            }
            val nas = NasRepository.get(context).saved.value
            if (nas == null) {
                draw(context, message(context, R.string.widget_no_nas))
                return null
            }
            draw(context, values(context, nas.name, WidgetStore(context).last(nas.id), Line.Reading))
            return nas
        }

        private fun ids(context: Context): IntArray =
            AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, NasWidget::class.java))

        private fun draw(context: Context, views: RemoteViews) {
            val ids = ids(context)
            if (ids.isNotEmpty()) AppWidgetManager.getInstance(context).updateAppWidget(ids, views)
        }

        private fun base(context: Context): RemoteViews =
            RemoteViews(context.packageName, R.layout.widget_nas).apply {
                setOnClickPendingIntent(R.id.widget_root, openApp(context))
            }

        private fun message(context: Context, text: Int): RemoteViews = base(context).apply {
            setViewVisibility(R.id.widget_meters, View.GONE)
            setViewVisibility(R.id.widget_footer_row, View.GONE)
            setViewVisibility(R.id.widget_message, View.VISIBLE)
            setTextViewText(R.id.widget_message, context.getString(text))
        }

        private fun values(context: Context, name: String, snapshot: WidgetSnapshot?, line: Line): RemoteViews =
            base(context).apply {
                setTextViewText(R.id.widget_name, name)
                setTextViewText(R.id.widget_footer, footer(context, snapshot, line))
                setViewVisibility(R.id.widget_refresh, View.VISIBLE)
                setOnClickPendingIntent(R.id.widget_refresh, refreshIntent(context))
                if (snapshot == null) {
                    setViewVisibility(R.id.widget_meters, View.GONE)
                    return@apply
                }
                setViewVisibility(R.id.widget_dot, View.VISIBLE)
                setImageViewResource(
                    R.id.widget_dot,
                    when (snapshot.health) {
                        NasHealth.Healthy -> R.drawable.widget_dot_healthy
                        NasHealth.Warning -> R.drawable.widget_dot_warning
                        NasHealth.Critical -> R.drawable.widget_dot_critical
                    },
                )
                setViewVisibility(R.id.widget_health, View.VISIBLE)
                setTextViewText(
                    R.id.widget_health,
                    context.getString(
                        when (snapshot.health) {
                            NasHealth.Healthy -> R.string.tile_healthy
                            NasHealth.Warning -> R.string.tile_warning
                            NasHealth.Critical -> R.string.tile_critical
                        },
                    ),
                )
                meter(context, R.id.widget_cpu, R.id.widget_cpu_bar, snapshot.cpu)
                meter(context, R.id.widget_memory, R.id.widget_memory_bar, snapshot.memory)
                meter(context, R.id.widget_storage, R.id.widget_storage_bar, snapshot.storage)
            }

        private fun RemoteViews.meter(context: Context, text: Int, bar: Int, percent: Int) {
            val value = percent.coerceIn(0, 100)
            setTextViewText(text, context.getString(R.string.widget_percent, value))
            setProgressBar(bar, 100, value, false)
        }

        private fun footer(context: Context, snapshot: WidgetSnapshot?, line: Line): String {
            val time = snapshot?.let { DateFormat.getTimeFormat(context).format(Date(it.at)) }
            return when (line) {
                Line.Reading -> context.getString(R.string.widget_reading)
                Line.Offline -> time?.let { context.getString(R.string.widget_offline_since, it) }
                    ?: context.getString(R.string.widget_offline)
                Line.Fresh -> {
                    val readAt = context.getString(R.string.widget_read_at, time)
                    snapshot?.temperature?.takeIf { it > 0 }
                        ?.let { context.getString(R.string.widget_temperature, it, readAt) } ?: readAt
                }
            }
        }

        private fun openApp(context: Context): PendingIntent? {
            val open = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
            return PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }

        private fun refreshIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
            context,
            1,
            Intent(context, NasWidget::class.java).setAction(ACTION_REFRESH),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}

private enum class Line { Reading, Fresh, Offline }

/** What the widget showed last, kept so it can draw at once after Android restarts the app. */
internal data class WidgetSnapshot(
    val nas: String,
    val name: String,
    val health: NasHealth,
    val cpu: Int,
    val memory: Int,
    val storage: Int,
    val temperature: Int,
    val at: Long,
) {
    companion object {
        fun of(nas: String, status: NasStatus, at: Long) = WidgetSnapshot(
            nas = nas,
            name = status.name,
            health = status.health,
            cpu = status.cpuPercent,
            memory = status.ramPercent,
            storage = status.storagePercent,
            temperature = status.temperatureCelsius,
            at = at,
        )
    }
}

private class WidgetStore(context: Context) {
    private val prefs = context.getSharedPreferences("widget", Context.MODE_PRIVATE)

    /** The last values of this NAS; null when none were kept, or they belong to another NAS. */
    fun last(nas: String): WidgetSnapshot? {
        if (prefs.getString(NAS, null) != nas) return null
        val health = NasHealth.entries.firstOrNull { it.name == prefs.getString(HEALTH, null) } ?: return null
        return WidgetSnapshot(
            nas = nas,
            name = prefs.getString(NAME, null).orEmpty(),
            health = health,
            cpu = prefs.getInt(CPU, 0),
            memory = prefs.getInt(MEMORY, 0),
            storage = prefs.getInt(STORAGE, 0),
            temperature = prefs.getInt(TEMPERATURE, 0),
            at = prefs.getLong(AT, 0L),
        )
    }

    fun save(snapshot: WidgetSnapshot) = prefs.edit {
        putString(NAS, snapshot.nas)
        putString(NAME, snapshot.name)
        putString(HEALTH, snapshot.health.name)
        putInt(CPU, snapshot.cpu)
        putInt(MEMORY, snapshot.memory)
        putInt(STORAGE, snapshot.storage)
        putInt(TEMPERATURE, snapshot.temperature)
        putLong(AT, snapshot.at)
    }

    private companion object {
        const val NAS = "nas"
        const val NAME = "name"
        const val HEALTH = "health"
        const val CPU = "cpu"
        const val MEMORY = "memory"
        const val STORAGE = "storage"
        const val TEMPERATURE = "temperature"
        const val AT = "at"
    }
}
