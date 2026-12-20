package com.igprod.solaris.feature.home

import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.igprod.solaris.core.designsystem.component.SolarisBackground
import com.igprod.solaris.core.designsystem.component.SolarisBottomBar
import com.igprod.solaris.core.designsystem.component.SolarisDestination
import com.igprod.solaris.core.designsystem.component.solarisBottomBarHeight
import com.igprod.solaris.core.designsystem.theme.DarkPalette
import com.igprod.solaris.core.designsystem.theme.LightPalette
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisTheme
import com.igprod.solaris.core.model.NasHealth
import com.igprod.solaris.core.model.NasStatus
import com.igprod.solaris.core.model.UpdateState
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.sin

/**
 * Home with sample readings (no NAS), under the bar as the app draws it, for the Google Play screenshots
 * and the website (web/site/graphics.py frames them). They run only with
 * `./gradlew :feature:home:testDebugUnitTest --tests '*StorePictures*' -Pscreenshots` and land in
 * `feature/home/build/outputs/roborazzi/`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class StorePictures {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val nas = NasStatus(
        name = "HomeVault",
        model = "DS224+",
        osVersion = "DSM 7.3",
        health = NasHealth.Healthy,
        cpuPercent = 18,
        ramPercent = 37,
        storagePercent = 46,
        temperatureCelsius = 41,
        uptimeSeconds = 15L * 86_400 + 3 * 3_600,
        unreadNotifications = 2,
        update = UpdateState.UpToDate,
        bays = 2,
    )

    /** One minute of readings, a second apart, ending now: CPU and memory in percent, the network in bytes a second. */
    private fun live(): LiveLines {
        val now = SystemClock.elapsedRealtime()
        val steps = 0 until 60
        return LiveLines(
            times = steps.map { now - (59 - it) * 1_000L },
            cpu = steps.map { 16f + 6f * sin(it / 5f) },
            ram = steps.map { 37f },
            received = steps.map { 2_400_000f + 900_000f * sin(it / 4f) },
            sent = steps.map { 380_000f + 160_000f * sin(it / 3f + 1f) },
        )
    }

    private fun shoot(name: String, dark: Boolean, demo: Boolean = false) {
        SolarisColors.palette = if (dark) DarkPalette else LightPalette
        compose.mainClock.autoAdvance = false
        val state = HomeUiState(nas, Connection.Live, live(), uptimeReadAt = SystemClock.elapsedRealtime(), demo = demo)
        compose.setContent {
            SolarisTheme {
                SolarisBackground {
                    Box {
                        HomeScreen(state, contentPadding = PaddingValues(bottom = solarisBottomBarHeight() + 12.dp))
                        SolarisBottomBar(SolarisDestination.Home, {}, Modifier.align(Alignment.BottomCenter))
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(3_000)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    /** The palette is shared by every test in the process: leave it light. */
    @After
    fun lightAgain() {
        SolarisColors.palette = LightPalette
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun home() = shoot("store-home", dark = false)

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun homeDark() = shoot("store-home-dark", dark = true)

    /** Home on the demo NAS, with its note (not a store picture). */
    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun homeDemo() = shoot("home-demo", dark = false, demo = true)

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun homeDemoDark() = shoot("home-demo-dark", dark = true, demo = true)
}
