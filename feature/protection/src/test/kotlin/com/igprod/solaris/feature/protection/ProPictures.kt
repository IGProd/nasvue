package com.igprod.solaris.feature.protection

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.igprod.solaris.core.designsystem.component.SolarisBackground
import com.igprod.solaris.core.designsystem.theme.DarkPalette
import com.igprod.solaris.core.designsystem.theme.LightPalette
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisTheme
import com.igprod.solaris.core.pro.Plan
import com.igprod.solaris.core.pro.ProState
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Pictures of the Nasvue Pro page (free and owned), to look at its layout without Google Play. They run
 * only with `./gradlew :feature:protection:testDebugUnitTest --tests '*ProPictures*' -Pscreenshots` and
 * land in `feature/protection/build/outputs/roborazzi/`. Tall screens, so the whole page fits.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class ProPictures {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun shoot(name: String, dark: Boolean, page: @Composable () -> Unit) {
        // MainActivity sets the palette before it composes; the pictures do the same.
        SolarisColors.palette = if (dark) DarkPalette else LightPalette
        // The buy button moves for ever: the clock moves only when told to.
        compose.mainClock.autoAdvance = false
        compose.setContent { SolarisTheme { SolarisBackground { page() } } }
        compose.mainClock.advanceTimeBy(3_000)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    /** The palette is shared by every test in the process: leave it light. */
    @After
    fun lightAgain() {
        SolarisColors.palette = LightPalette
    }

    @Test
    @Config(qualifiers = "w411dp-h1250dp-xxhdpi")
    fun pro() = shoot("page-pro", dark = false) {
        ProScreen(ProState(Plan.Free, price = "US$14.99"), PaddingValues(), {}, {}, {}, {})
    }

    @Test
    @Config(qualifiers = "w360dp-h1250dp-night-xxhdpi")
    fun proDark() = shoot("page-pro-dark", dark = true) {
        ProScreen(ProState(Plan.Free, price = "US$14.99"), PaddingValues(), {}, {}, {}, {})
    }

    @Test
    @Config(qualifiers = "w411dp-h1100dp-xxhdpi")
    fun proOwned() = shoot("page-pro-owned", dark = false) {
        ProScreen(ProState(Plan.Pro), PaddingValues(), {}, {}, {}, {})
    }

    @Test
    @Config(qualifiers = "w411dp-h1250dp-xxhdpi")
    fun proTrial() = shoot("page-pro-trial", dark = false) {
        ProScreen(ProState(Plan.Trial, price = "US$14.99", trialDays = 5), PaddingValues(), {}, {}, {}, {})
    }
}
