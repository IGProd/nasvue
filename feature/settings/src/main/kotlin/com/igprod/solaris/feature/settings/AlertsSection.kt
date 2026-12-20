package com.igprod.solaris.feature.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.igprod.solaris.core.designsystem.component.GlassCard
import com.igprod.solaris.core.designsystem.component.SectionLabel
import com.igprod.solaris.core.designsystem.component.ToggleRow
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType
import com.igprod.solaris.core.pro.rememberProGate
import com.igprod.solaris.feature.settings.alerts.NasAlerts

/**
 * Settings > Phone alerts (Pro): the switch of [NasAlerts] (the phone reads DSM every 15 minutes). On the free
 * plan it opens the Pro page; on Android 13 and later it asks for the notification permission first.
 * Instant alerts (DSM's webhook through a relay) went away in 0.4.1: the app talks only to the NAS, and to Google
 * Play for Pro and updates.
 */
@Composable
internal fun AlertsSection() {
    val context = LocalContext.current
    val proGate = rememberProGate()
    var on by remember { mutableStateOf(NasAlerts.enabled(context)) }
    var allowed by remember { mutableStateOf(NasAlerts.allowed(context)) }
    var refused by remember { mutableStateOf(false) }
    // The owner may allow or block notifications in Android's settings and come back.
    LifecycleResumeEffect(Unit) {
        allowed = NasAlerts.allowed(context)
        onPauseOrDispose {}
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        allowed = NasAlerts.allowed(context)
        refused = !granted
        if (granted) {
            NasAlerts.enable(context, true)
            on = true
        }
    }

    SectionLabel(stringResource(R.string.settings_section_alerts))
    GlassCard {
        // GlassCard is a Box: the rows stack in a Column.
        Column {
            ToggleRow(
                stringResource(R.string.settings_alerts),
                checked = on && proGate.unlocked,
                onCheckedChange = { wanted ->
                    if (!wanted) {
                        NasAlerts.enable(context, false)
                        on = false
                    } else {
                        proGate {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !NasAlerts.allowed(context)) {
                                permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                NasAlerts.enable(context, true)
                                on = true
                            }
                        }
                    }
                },
                body = stringResource(R.string.settings_alerts_body),
            )
        }
    }
    if ((on && proGate.unlocked || refused) && !allowed) {
        Text(
            stringResource(R.string.settings_alerts_denied),
            style = SolarisType.ReadingLabel,
            color = SolarisColors.BadgeRed,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}
