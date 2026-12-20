package com.igprod.solaris.feature.storage

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.igprod.solaris.core.designsystem.component.SolarisBackground
import com.igprod.solaris.core.designsystem.component.SolarisPage
import com.igprod.solaris.core.designsystem.theme.DarkPalette
import com.igprod.solaris.core.designsystem.theme.LightPalette
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisTheme
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.model.NasHealth
import com.igprod.solaris.core.model.NasShare
import com.igprod.solaris.core.model.NasStorage
import com.igprod.solaris.core.model.ShareSnapshot
import com.igprod.solaris.core.model.ShareSnapshots
import com.igprod.solaris.core.model.StorageDrive
import com.igprod.solaris.core.model.StoragePool
import com.igprod.solaris.core.model.StorageVolume
import java.time.Instant
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Pictures of the Storage page with a sample NAS, to look at its layout without one. They run only with
 * `./gradlew :feature:storage:testDebugUnitTest --tests '*StoragePictures*' -Pscreenshots` and land in
 * `feature/storage/build/outputs/roborazzi/`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class StoragePictures {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val repository get() = NasRepository.get(compose.activity)

    private fun shoot(name: String, dark: Boolean, page: @Composable (StorageViewModel) -> Unit) {
        // MainActivity sets the palette before it composes; the pictures do the same.
        SolarisColors.palette = if (dark) DarkPalette else LightPalette
        compose.mainClock.autoAdvance = false
        // Made outside the composition, as the app's ViewModel factory does (lint: ViewModelConstructorInComposable).
        val viewModel = StorageViewModel(repository)
        compose.setContent { SolarisTheme { SolarisBackground { page(viewModel) } } }
        compose.mainClock.advanceTimeBy(3_000)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    /** The palette is shared by every test in the process: leave it light. */
    @After
    fun lightAgain() {
        SolarisColors.palette = LightPalette
    }

    private fun sample(drive2: NasHealth = NasHealth.Healthy) = NasStorage(
        pools = listOf(
            StoragePool(
                "reuse_1", 1, "", "shr_with_1_disk_protect", "normal", NasHealth.Healthy, 3_210_000_000_000, 7_680_000_000_000,
                listOf("sata1", "sata2", "sata3"), "none", null, canScrub = true, scrubbing = "", lastScrub = 1_764_000_000,
            ),
        ),
        volumes = listOf(
            StorageVolume("volume_1", 1, "/volume1", "", "reuse_1", "btrfs", "normal", NasHealth.Healthy, 3_210_000_000_000, 7_680_000_000_000, "none", null),
        ),
        drives = (1..3).map {
            val health = if (it == 2) drive2 else NasHealth.Healthy
            StorageDrive(
                "sata$it", "/dev/sata$it", "Drive $it", "HAT5300-4T", 4_000_000_000_000, 35 + it, if (health == NasHealth.Healthy) "normal" else "warning",
                health, "normal", ssd = false, kind = "SATA", pool = "reuse_1", badSectors = 0, life = null, canTest = true, testing = false, testProgress = null,
            )
        },
    )

    private val shares = listOf(NasShare("docker"), NasShare("homes"), NasShare("photo"), NasShare("video"))

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun storage() = shoot("page-storage", dark = false) { viewModel ->
        StorageScreen(StorageUiState(loading = false, storage = sample(), shares = shares), PaddingValues(), {}, viewModel)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun storageDark() = shoot("page-storage-dark", dark = true) { viewModel ->
        StorageScreen(StorageUiState(loading = false, storage = sample(), shares = shares), PaddingValues(), {}, viewModel)
    }

    @Test
    @Config(qualifiers = "w360dp-h800dp-xxhdpi")
    fun storageWarning() = shoot("page-storage-warning", dark = false) { viewModel ->
        StorageScreen(StorageUiState(loading = false, storage = sample(NasHealth.Warning), shares = shares), PaddingValues(), {}, viewModel)
    }

    /** Two volumes, so the new folder's dialog offers a choice: Btrfs (checksum, quota) and ext4. */
    private val twoVolumes = sample().volumes + StorageVolume(
        "volume_2", 2, "/volume2", "", "reuse_1", "ext4", "normal", NasHealth.Healthy, 1_100_000_000_000, 3_840_000_000_000, "none", null,
    )

    /** A dialog over the Storage page: the dialog has its own window, so the picture is of the whole screen. */
    @OptIn(ExperimentalRoborazziApi::class)
    private fun shootDialog(name: String, dark: Boolean, dialog: @Composable () -> Unit) {
        SolarisColors.palette = if (dark) DarkPalette else LightPalette
        compose.mainClock.autoAdvance = false
        val viewModel = StorageViewModel(repository)
        compose.setContent {
            SolarisTheme {
                SolarisBackground {
                    StorageScreen(StorageUiState(loading = false, storage = sample(), shares = shares), PaddingValues(), {}, viewModel)
                }
                dialog()
            }
        }
        compose.mainClock.advanceTimeBy(3_000)
        captureScreenRoboImage("build/outputs/roborazzi/$name.png")
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun newShare() = shootDialog("dialog-share-new", dark = false) { ShareDialog(null, twoVolumes, {}, {}) }

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun newShareDark() = shootDialog("dialog-share-new-dark", dark = true) { ShareDialog(null, twoVolumes, {}, {}) }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun editShare() = shootDialog("dialog-share-edit", dark = false) {
        val photo = NasShare(
            "photo", description = "Family photos", volume = "/volume1", recycleBin = true, recycleBinAdminOnly = true,
            checksum = true, compression = false, quotaMb = 512_000, usedMb = 210_000,
        )
        ShareDialog(photo, twoVolumes, {}, {})
    }

    private fun at(time: String) = Instant.parse(time).toEpochMilli()

    private val snapshots = ShareSnapshots(
        "photo",
        listOf(
            ShareSnapshot("GMT+01-2026.12.07-03.00.01", at("2026-12-07T02:00:01Z"), "Scheduled snapshot taken by demo", scheduled = true),
            ShareSnapshot("GMT+01-2026.12.06-03.00.02", at("2026-12-06T02:00:02Z"), "Scheduled snapshot taken by demo", scheduled = true),
            ShareSnapshot("GMT+01-2026.12.05-18.42.10", at("2026-12-05T17:42:10Z"), "Before the photo import", locked = true),
            ShareSnapshot("GMT+01-2026.12.05-03.00.01", at("2026-12-05T02:00:01Z"), "", scheduled = true),
        ),
        visible = false,
    )

    /** The snapshots page as StorageScreen shows it over the shared folders, without its + button. */
    @Composable
    private fun SnapshotsPage() {
        SolarisPage("Snapshots of photo", onBack = {}) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Snapshots(NasShare("photo", snapshots = true), StorageUiState(loading = false, snapshots = snapshots), {}, {}, {})
            }
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun shareSnapshots() = shoot("page-snapshots", dark = false) { SnapshotsPage() }

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun shareSnapshotsDark() = shoot("page-snapshots-dark", dark = true) { SnapshotsPage() }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun takeSnapshot() = shootDialog("dialog-snapshot-take", dark = false) { SnapshotDialog(NasShare("photo"), null, { _, _ -> }, {}) }
}
