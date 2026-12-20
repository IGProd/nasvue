package com.igprod.solaris

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.igprod.solaris.core.designsystem.component.SolarisBackground
import com.igprod.solaris.core.designsystem.theme.DarkPalette
import com.igprod.solaris.core.designsystem.theme.LightPalette
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisTheme
import com.igprod.solaris.core.dsm.DsmEndpoint
import com.igprod.solaris.core.dsm.SavedNas
import com.igprod.solaris.feature.onboarding.OnboardingRoute
import com.igprod.solaris.feature.onboarding.Step
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import com.igprod.solaris.core.designsystem.R as DesignR

/**
 * Pictures of the dashboard at phone and tablet sizes, light and dark, to look at layouts without a
 * device. They run only with `./gradlew :app:testDebugUnitTest --tests '*LayoutScreenshots*' -Pscreenshots`
 * and land in `app/build/outputs/roborazzi/`. No NAS is signed in, so pages show their empty or
 * signed-out states.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class LayoutScreenshots {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val nas = SavedNas(
        id = "layout",
        endpoint = DsmEndpoint("127.0.0.1", 1, https = true),
        account = "owner",
        name = "Home NAS",
        model = "DS923+",
        bays = 4,
        certificateSha256 = null,
    )

    private fun shoot(name: String, dark: Boolean = false) {
        // MainActivity sets the palette before it composes; the tests do the same.
        SolarisColors.palette = if (dark) DarkPalette else LightPalette
        // Progress lines and glows move for ever: the clock moves only when told to.
        compose.mainClock.autoAdvance = false
        compose.setContent { SolarisTheme { Dashboard(nas, onSignIn = {}, onAccounts = {}) } }
        compose.mainClock.advanceTimeBy(3_000)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    /** Taps [text] where it shows lowest (a page can show a bottom bar label too), then shoots [name]. */
    private fun tapAndShoot(text: String, name: String) {
        val found = compose.onAllNodesWithText(text)
        val lowest = found.fetchSemanticsNodes().withIndex().maxBy { it.value.boundsInRoot.top }.index
        found[lowest].performSemanticsAction(SemanticsActions.OnClick)
        compose.mainClock.advanceTimeBy(3_000)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    /** The palette is shared by every test in the process: leave it light. */
    @After
    fun lightAgain() {
        SolarisColors.palette = LightPalette
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun tabletLandscape() = shoot("tablet-landscape")

    @Test
    @Config(qualifiers = "w800dp-h1280dp-xhdpi")
    fun tabletPortrait() = shoot("tablet-portrait")

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun phone() = shoot("phone")

    /** Every page of the bottom bar, dark. */
    @Test
    @Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun phoneDark() {
        shoot("phone-dark", dark = true)
        listOf("modules" to DesignR.string.nav_modules, "activity" to DesignR.string.nav_activity, "settings" to DesignR.string.nav_settings)
            .forEach { (name, label) -> tapAndShoot(compose.activity.getString(label), "phone-dark-$name") }
    }

    /** The Quick panel over Home, its bottom round the disc, then its editor. */
    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun quickPanel() {
        shoot("phone")
        tapAndShoot(compose.activity.getString(DesignR.string.nav_quick), "phone-quick")
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.quick_edit)).performSemanticsAction(SemanticsActions.OnClick)
        compose.mainClock.advanceTimeBy(3_000)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/phone-quick-edit.png")
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun quickPanelDark() {
        shoot("phone-dark", dark = true)
        tapAndShoot(compose.activity.getString(DesignR.string.nav_quick), "phone-quick-dark")
    }

    /** An inner page, dark, opened from Modules (one per test: going back between pages stalls the test clock's transitions). */
    private fun innerPageDark(page: String) {
        shoot("phone-dark", dark = true)
        tapAndShoot(compose.activity.getString(DesignR.string.nav_modules), "phone-dark-modules")
        tapAndShoot(page, "phone-dark-${page.lowercase()}")
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun filesDark() = innerPageDark("Files")

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun storageDark() = innerPageDark("Storage")

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun securityDark() = innerPageDark("Security")

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun networkDark() = innerPageDark("Network")

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun tasksDark() = innerPageDark("Tasks")

    /** An onboarding step, dark: the owner found its grey text hard to read at night (4 Dec 2026). */
    private fun onboardingDark(step: Step) {
        SolarisColors.palette = DarkPalette
        compose.mainClock.autoAdvance = false
        compose.setContent { SolarisTheme { SolarisBackground { OnboardingRoute(start = step) } } }
        compose.mainClock.advanceTimeBy(3_000)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/onboarding-dark-${step.name.lowercase()}.png")
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun onboardingWelcomeDark() = onboardingDark(Step.Welcome)

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun onboardingSignInDark() = onboardingDark(Step.SignIn)

    @Test
    @Config(qualifiers = "w1280dp-h800dp-night-xhdpi")
    fun tabletLandscapeDark() = shoot("tablet-landscape-dark", dark = true)

    /** The Pro page, opened from the banner at the end of Modules (no Google Play here: the free plan). */
    private fun proPage(dark: Boolean) {
        val look = if (dark) "phone-dark" else "phone"
        shoot(look, dark)
        tapAndShoot(compose.activity.getString(DesignR.string.nav_modules), "$look-modules")
        tapAndShoot("Unlock Pro Features", "$look-pro")
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun proLight() = proPage(dark = false)

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun proDark() = proPage(dark = true)

    /** The required update over Home. A dialog has its own window, so the picture is of the whole screen. */
    @OptIn(ExperimentalRoborazziApi::class)
    private fun update(name: String, dark: Boolean, failed: Boolean) {
        SolarisColors.palette = if (dark) DarkPalette else LightPalette
        compose.mainClock.autoAdvance = false
        compose.setContent {
            SolarisTheme {
                Dashboard(nas, onSignIn = {}, onAccounts = {})
                UpdateDialog(failed, onUpdate = {})
            }
        }
        compose.mainClock.advanceTimeBy(3_000)
        captureScreenRoboImage("build/outputs/roborazzi/$name.png")
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun updateLight() = update("dialog-update", dark = false, failed = false)

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun updateDarkFailed() = update("dialog-update-dark-failed", dark = true, failed = true)
}
