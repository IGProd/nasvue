package com.igprod.solaris

import android.util.Log
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.printToString
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.igprod.solaris.core.designsystem.theme.DarkPalette
import com.igprod.solaris.core.designsystem.theme.LightPalette
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisTheme
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLog
import java.io.File
import java.util.Collections

/**
 * A phone made of the JVM, to walk the whole app ([SolarisApp]) without a device: each test opens the app, taps "Try
 * the demo", goes to its [place] (a place of the bottom bar, or a page of Modules), lets the demo NAS answer, and draws
 * the screen, light and dark. It fails on a crash; the log's warnings and errors go next to the pictures. Run it with
 * `./gradlew :app:testDebugUnitTest --tests '*PhoneWalk*' -Pscreenshots`; the pictures and logs land in
 * `app/build/outputs/walk/`.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class PhoneWalk(private val place: String) {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** What threads other than the test's own threw: a crash on a real phone. */
    private val crashes = Collections.synchronizedList(mutableListOf<Throwable>())
    private var before: Thread.UncaughtExceptionHandler? = null

    @Before
    fun catchCrashes() {
        before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, error -> crashes += error }
        // Signing in keeps the password sealed with a Keystore key.
        FakeAndroidKeyStore.install()
    }

    /** The palette and the crash handler are shared by every test in the process: put them back. */
    @After
    fun putBack() {
        Thread.setDefaultUncaughtExceptionHandler(before)
        SolarisColors.palette = LightPalette
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun light() = walk(dark = false)

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun dark() = walk(dark = true)

    @OptIn(ExperimentalRoborazziApi::class)
    private fun walk(dark: Boolean) {
        // MainActivity sets the palette before it composes; the walk does the same.
        SolarisColors.palette = if (dark) DarkPalette else LightPalette
        // Glows and progress lines move for ever: the clock moves only when told to.
        compose.mainClock.autoAdvance = false
        compose.setContent { SolarisTheme { SolarisApp() } }
        settle(2_000)
        // The app's repository lives as long as the JVM: after the first test the demo NAS is already signed in.
        if (shows(DEMO)) tap(DEMO)
        waitFor(MODULES)
        when (place) {
            HOME -> Unit
            in BAR -> tap(place)
            else -> {
                tap(MODULES)
                waitFor(place)
                tap(place)
                // A full walk still drew Modules 5.5 s after the tap, where the same test alone drew the page: wait
                // until Modules is gone (each check syncs with the app), not for a set time.
                waitUntil("Modules never gave way to $place") { !shows(MODULES_HEADER) }
            }
        }
        settle(4_000)
        val name = place.lowercase() + if (dark) "-dark" else "-light"
        captureScreenRoboImage("$OUT/$name.png")
        val log = ShadowLog.getLogs().filter { it.type >= Log.WARN }
        File(OUT).mkdirs()
        File("$OUT/$name.log").writeText(
            log.joinToString("\n") { "${if (it.type >= Log.ERROR) "E" else "W"}/${it.tag}: ${it.msg}" + (it.throwable?.let { t -> "\n  $t" } ?: "") },
        )
        assertTrue("$place crashed: ${crashes.joinToString()}", crashes.isEmpty())
    }

    private fun shows(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    /** Taps [text] where it shows lowest: a page can show a bottom bar label too. */
    private fun tap(text: String) {
        val found = compose.onAllNodesWithText(text)
        val lowest = found.fetchSemanticsNodes().withIndex().maxByOrNull { it.value.boundsInRoot.top }?.index
            ?: error("Nothing shows \"$text\" on the way to $place")
        found[lowest].performSemanticsAction(SemanticsActions.OnClick)
        settle(1_500)
    }

    private fun waitFor(text: String) = waitUntil("\"$text\" never showed") { shows(text) }

    /** Waits until [done]; when it never is, the screen and its tree go next to the pictures, to see what shows instead. */
    @OptIn(ExperimentalRoborazziApi::class)
    private fun waitUntil(failure: String, done: () -> Boolean) {
        val end = System.currentTimeMillis() + WAIT_MS
        while (!done()) {
            if (System.currentTimeMillis() >= end) {
                File(OUT).mkdirs()
                captureScreenRoboImage("$OUT/stuck-$place.png")
                File("$OUT/stuck-$place.txt").writeText(compose.onRoot().printToString())
                error("$failure on the way to $place")
            }
            settle(STEP_MS * 2)
        }
    }

    /** Moves the app's clock [millis] ahead in small steps; the demo NAS answers on other threads meanwhile. */
    private fun settle(millis: Long) {
        repeat((millis / STEP_MS).toInt()) {
            compose.mainClock.advanceTimeBy(STEP_MS)
            Thread.sleep(REAL_PAUSE_MS)
        }
    }

    companion object {
        private const val OUT = "build/outputs/walk"
        private const val DEMO = "Try the demo, no NAS needed"
        private const val HOME = "Home"
        private const val MODULES = "Modules"

        /** Shown only by the Modules page, under its title. */
        private const val MODULES_HEADER = "All NAS Applications"
        private val BAR = listOf(MODULES, "Activity", "Settings", "Quick")
        private const val STEP_MS = 100L
        private const val REAL_PAUSE_MS = 15L
        private const val WAIT_MS = 30_000L

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun places(): List<Array<Any>> = (
            listOf(HOME) + BAR +
                listOf("Files", "Storage", "Security", "Network", "Backups", "Packages", "Users", "Tasks", "Logs", "Terminal")
            ).map { arrayOf(it) }
    }
}
