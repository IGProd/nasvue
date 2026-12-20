package com.igprod.solaris.feature.settings.tile

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.dsm.attempt
import com.igprod.solaris.core.model.NasHealth
import com.igprod.solaris.core.model.NasStatus
import com.igprod.solaris.core.pro.ProStore
import com.igprod.solaris.feature.settings.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * The Quick Settings tile (Pro): the NAS this phone uses, its health and CPU, read each time the owner
 * opens the panel. A tap opens the app. On the free plan the tile says it is part of Pro.
 */
class NasTileService : TileService() {

    private var scope: CoroutineScope? = null
    private var reading: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        val tile = qsTile ?: return
        if (!ProStore.get(this).unlocked) {
            show(tile, getString(R.string.tile_label), getString(R.string.tile_pro), Tile.STATE_INACTIVE)
            return
        }
        val repository = NasRepository.get(this)
        val name = repository.saved.value?.name
        if (name == null) {
            show(tile, getString(R.string.tile_label), getString(R.string.tile_no_nas), Tile.STATE_INACTIVE)
            return
        }
        // The last values read first, then the NAS's answer.
        repository.status.value?.let { show(tile, it) } ?: show(tile, name, getString(R.string.tile_reading), Tile.STATE_INACTIVE)
        val here = scope ?: CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).also { scope = it }
        reading?.cancel()
        reading = here.launch {
            val status = attempt { repository.overview(checkUpdate = false) }.getOrNull()
            val current = qsTile ?: return@launch
            if (status != null) show(current, status) else show(current, name, getString(R.string.tile_offline), Tile.STATE_INACTIVE)
        }
    }

    override fun onStopListening() {
        reading?.cancel()
        super.onStopListening()
    }

    override fun onDestroy() {
        scope?.cancel()
        scope = null
        super.onDestroy()
    }

    // Before Android 14 the PendingIntent form does not exist: the Intent form runs there alone.
    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        super.onClick()
        val open = packageManager.getLaunchIntentForPackage(packageName)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(open)
        }
    }

    private fun show(tile: Tile, status: NasStatus) {
        val health = getString(
            when (status.health) {
                NasHealth.Healthy -> R.string.tile_healthy
                NasHealth.Warning -> R.string.tile_warning
                NasHealth.Critical -> R.string.tile_critical
            },
        )
        show(tile, status.name, getString(R.string.tile_status, health, status.cpuPercent), Tile.STATE_ACTIVE)
    }

    private fun show(tile: Tile, label: String, subtitle: String, state: Int) {
        tile.icon = Icon.createWithResource(this, R.drawable.ic_stat_nasdeck)
        tile.state = state
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.label = label
            tile.subtitle = subtitle
        } else {
            tile.label = "$label: $subtitle"
        }
        tile.contentDescription = "$label, $subtitle"
        tile.updateTile()
    }
}
