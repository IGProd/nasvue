package com.igprod.solaris

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Density
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.igprod.solaris.core.designsystem.theme.AppearanceStore
import com.igprod.solaris.core.designsystem.theme.DarkPalette
import com.igprod.solaris.core.designsystem.theme.LightPalette
import com.igprod.solaris.core.designsystem.theme.LocalLargestSize
import com.igprod.solaris.core.designsystem.theme.MAX_FONT_SCALE
import com.igprod.solaris.core.designsystem.theme.largestSize
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisTheme
import com.igprod.solaris.core.designsystem.theme.ThemeChoice
import com.igprod.solaris.core.pro.ProStore
import com.igprod.solaris.feature.settings.alerts.OldPush
import com.igprod.solaris.feature.settings.widget.NasWidget
import com.igprod.solaris.feature.storage.FilesStart

class MainActivity : ComponentActivity() {

    /** The theme this activity was made with; another choice in Settings makes it again. */
    private var madeWith: ThemeChoice = ThemeChoice.System

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
        // A Light or Dark choice overrides the phone's night mode, so `-night` resources follow it too.
        madeWith = AppearanceStore.appearance(newBase).value.theme
        if (madeWith != ThemeChoice.System) {
            val night = if (madeWith == ThemeChoice.Dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            val base = newBase.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()
            applyOverrideConfiguration(Configuration().apply { uiMode = base or night })
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val dark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        SolarisColors.palette = if (dark) DarkPalette else LightPalette
        // Transparent bars, with icons that read on the page: dark icons on light, light on dark.
        val bars = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) opened(intent)
        // Instant alerts went away in 0.4.1: the webhook an earlier version left on the NAS in use goes too.
        OldPush.cleanUp(this)
        setContent {
            val appearance by AppearanceStore.appearance(this).collectAsStateWithLifecycle()
            LaunchedEffect(appearance.theme) {
                if (appearance.theme != madeWith) recreate()
            }
            // The size the owner picked scales text, icons and spacing alike, up to what the screen's width
            // keeps inside the cards. The phone's own text size counts up to MAX_FONT_SCALE, for the same reason.
            val density = LocalDensity.current
            val widthDp = with(density) { LocalWindowInfo.current.containerSize.width.toDp() }.value.toInt()
            CompositionLocalProvider(
                LocalDensity provides Density(density.density * appearance.scale(widthDp), density.fontScale.coerceAtMost(MAX_FONT_SCALE)),
                LocalLargestSize provides largestSize(widthDp),
            ) {
                SolarisTheme {
                    SolarisApp()
                    // A newer Nasvue on Google Play comes before anything else.
                    RequiredUpdate()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        opened(intent)
    }

    /** A transfer notification was tapped: Files opens on its Transfers tab. */
    private fun opened(intent: Intent?) {
        if (intent?.getStringExtra(FilesStart.EXTRA_OPEN) == FilesStart.OPEN_TRANSFERS) FilesStart.showTransfers()
    }

    override fun onResume() {
        super.onResume()
        // Google Play tells what this account owns, also a payment finished while the app was away.
        ProStore.get(this).refresh()
    }

    override fun onStop() {
        super.onStop()
        // The home-screen widget shows what the NAS says as the owner leaves the app (only when a widget is placed).
        NasWidget.refreshNow(this)
    }
}
