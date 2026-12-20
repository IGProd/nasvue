package com.igprod.solaris

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.model.ActivityResult
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.UpdateAvailability
import com.igprod.solaris.core.designsystem.component.GlassDefaults
import com.igprod.solaris.core.designsystem.component.GlassSurface
import com.igprod.solaris.core.designsystem.component.LiquidButton
import com.igprod.solaris.core.designsystem.icon.SolarisIcons
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType
import com.igprod.solaris.core.designsystem.theme.themed
import com.igprod.solaris.core.designsystem.R as DesignR

/**
 * When Google Play has a newer Nasvue, everyone takes it, with no "Later". [UpdateDialog]
 * asks for it over the whole app, and Back or a tap beside it leaves it open. Its button starts Google Play's
 * immediate update, which downloads and installs the new version, then opens it. An update left half way (Play's
 * screen closed, the app left) goes on as the app comes back. Where Play cannot tell (an app not installed from
 * Google Play, no connection) nothing shows, and the app stays usable.
 */
@Composable
internal fun RequiredUpdate() {
    val context = LocalContext.current
    val manager = remember(context) { AppUpdateManagerFactory.create(context.applicationContext) }
    var available by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    // OK: Play installs the update and starts the new version. Cancelled: the dialog stays. Failed: it says so.
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        failed = result.resultCode == ActivityResult.RESULT_IN_APP_UPDATE_FAILED
    }
    val start: (AppUpdateInfo) -> Unit = { info ->
        val started = info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE) &&
            manager.startUpdateFlowForResult(info, launcher, AppUpdateOptions.newBuilder(AppUpdateType.IMMEDIATE).build())
        // Play does not run this update in the app: its page has the Update button.
        if (!started) openPlayPage(context)
    }
    // Every return to the app asks again: a version published while it was away, an update left half way.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        manager.appUpdateInfo.addOnSuccessListener { info ->
            val availability = info.updateAvailability()
            available = availability == UpdateAvailability.UPDATE_AVAILABLE ||
                availability == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS
            if (availability == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS) start(info)
        }
    }
    if (available) {
        UpdateDialog(failed) {
            failed = false
            // An AppUpdateInfo starts one update only: each tap asks Play again.
            manager.appUpdateInfo
                .addOnSuccessListener(start)
                .addOnFailureListener { openPlayPage(context) }
        }
    }
}

/** Nasvue's page in the Google Play app, or on the web where that app does not open it. */
private fun openPlayPage(context: Context) {
    val page = "https://play.google.com/store/apps/details?id=${context.packageName}".toUri()
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, page).setPackage("com.android.vending"))
    } catch (_: ActivityNotFoundException) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, page))
        } catch (_: ActivityNotFoundException) {
            // Neither Google Play nor a browser: the dialog stays, and its button tries again.
        }
    }
}

/**
 * The required update, as the app's dialogs look (Dialogs.kt: their veil, glass and corners) with the hero of
 * the Pro page: the app's mark in an orange glow, what is asked and why, one liquid button. [failed]: Play's last
 * try did not install it.
 */
@Composable
internal fun UpdateDialog(failed: Boolean, onUpdate: () -> Unit) {
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        LaunchedEffect(window) { window?.setDimAmount(0f) }
        Box(
            Modifier
                .fillMaxSize()
                .background(themed(Color(0x66482A1E), Color(0x99000000))),
            contentAlignment = Alignment.Center,
        ) {
            GlassSurface(
                Modifier
                    .padding(horizontal = 22.dp)
                    .widthIn(max = 440.dp)
                    .fillMaxWidth(),
                shape = RoundedCornerShape(26.dp),
                fill = GlassDefaults.PaleFill,
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 22.dp, vertical = 26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val glow = SolarisColors.OrangeGlow
                    Image(
                        painterResource(DesignR.drawable.sol_logo_mark),
                        contentDescription = null,
                        modifier = Modifier
                            .size(64.dp)
                            .drawBehind {
                                drawCircle(
                                    Brush.radialGradient(listOf(glow.copy(alpha = 0.42f), Color.Transparent), radius = size.minDimension),
                                    radius = size.minDimension,
                                )
                            },
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        stringResource(R.string.update_title),
                        style = SolarisType.SectionTitle,
                        color = SolarisColors.Ink,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.update_body),
                        style = SolarisType.TileValue,
                        color = SolarisColors.InkSecondary,
                        textAlign = TextAlign.Center,
                    )
                    if (failed) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            stringResource(R.string.update_failed),
                            style = SolarisType.CardLine,
                            color = SolarisColors.BadgeRed,
                            textAlign = TextAlign.Center,
                        )
                    }
                    Spacer(Modifier.height(22.dp))
                    LiquidButton(
                        stringResource(R.string.update_now),
                        onUpdate,
                        leading = { Icon(SolarisIcons.Download, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp)) },
                    )
                }
            }
        }
    }
}
