package com.igprod.solaris.feature.storage

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.igprod.solaris.core.designsystem.component.SolarisBackground
import com.igprod.solaris.core.designsystem.theme.DarkPalette
import com.igprod.solaris.core.designsystem.theme.LightPalette
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisTheme
import com.igprod.solaris.core.model.FolderSize
import com.igprod.solaris.core.model.NasFile
import com.igprod.solaris.core.model.ShareLink
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Pictures of My Files with a search of the NAS and the size and password dialogs. They run only with
 * `./gradlew :feature:storage:testDebugUnitTest --tests '*FilesPictures*' -Pscreenshots` and land in
 * `feature/storage/build/outputs/roborazzi/`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class FilesPictures {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val day = 1_796_637_600_000L

    private val home = listOf(
        NasFile("/homes/demo/Archives", "Archives", folder = true, modified = day),
        NasFile("/homes/demo/Documents", "Documents", folder = true, modified = day),
        NasFile("/homes/demo/Photos 2025.zip", "Photos 2025.zip", folder = false, size = 1_288_490_188, modified = day),
    )

    private val found = listOf(
        NasFile("/homes/demo/Documents/Notes.txt", "Notes.txt", folder = false, size = 1_294, modified = day),
        NasFile("/homes/demo/Documents/Meeting notes.docx", "Meeting notes.docx", folder = false, size = 22_816, modified = day),
        NasFile("/homes/demo/Documents/Notes", "Notes", folder = true, modified = day),
    )

    @OptIn(ExperimentalRoborazziApi::class)
    private fun shoot(name: String, dark: Boolean, state: FilesUiState) {
        // MainActivity sets the palette before it composes; the pictures do the same.
        SolarisColors.palette = if (dark) DarkPalette else LightPalette
        compose.mainClock.autoAdvance = false
        compose.setContent {
            SolarisTheme { SolarisBackground { FilesScreen(state, emptyList(), PaddingValues(), {}, NoActions) } }
        }
        compose.mainClock.advanceTimeBy(3_000)
        captureScreenRoboImage("build/outputs/roborazzi/$name.png")
    }

    private fun inHome(more: FilesUiState.() -> FilesUiState) =
        FilesUiState(folder = "/homes/demo", files = home, total = home.size, loading = false, favorites = emptyList()).more()

    /** The palette is shared by every test in the process: leave it light. */
    @After
    fun lightAgain() {
        SolarisColors.palette = LightPalette
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun search() = shoot("files-search", dark = false, inHome { copy(search = FileSearch("notes", found, finished = true)) })

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun searchDark() = shoot("files-search-dark", dark = true, inHome { copy(search = FileSearch("notes", found.take(1))) })

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun size() = shoot(
        "files-size",
        dark = false,
        inHome { copy(size = SizeCount(home[1], FolderSize(bytes = 4_831_838_208, files = 362, folders = 14))) },
    )

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun password() = shoot("files-password-dark", dark = true, inHome { copy(locked = LockedArchive(home[2], wrong = true)) })
}

/** The screen's actions, doing nothing: the pictures only look. */
private object NoActions : FilesActions {
    override fun open(folder: String?) = Unit
    override fun up() = Unit
    override fun refresh() = Unit
    override fun more() = Unit
    override fun view(file: NasFile) = Unit
    override fun viewAsText(file: NasFile) = Unit
    override fun openElsewhere(file: NasFile) = Unit
    override fun download(file: NasFile) = Unit
    override fun uploadFiles() = Unit
    override fun uploadMedia() = Unit
    override fun createFolder(name: String) = Unit
    override fun rename(file: NasFile, name: String) = Unit
    override fun delete(files: List<NasFile>) = Unit
    override fun clip(files: List<NasFile>, move: Boolean) = Unit
    override fun unclip() = Unit
    override fun paste() = Unit
    override fun share(file: NasFile) = Unit
    override fun favorite(file: NasFile) = Unit
    override fun unfavorite(path: String, name: String) = Unit
    override fun loadLinks() = Unit
    override fun loadFavorites() = Unit
    override fun shareLink(link: ShareLink) = Unit
    override fun copyLink(link: ShareLink) = Unit
    override fun deleteLink(link: ShareLink) = Unit
    override fun openTransfer(transfer: Transfer) = Unit
    override fun cancelTransfer(transfer: Transfer) = Unit
    override fun replaceTransfer(transfer: Transfer) = Unit
    override fun clearTransfers() = Unit
    override fun noticeShown() = Unit
    override fun search(words: String) = Unit
    override fun clearSearch() = Unit
    override fun countSize(file: NasFile) = Unit
    override fun sizeShown() = Unit
    override fun compress(files: List<NasFile>, name: String) = Unit
    override fun extract(file: NasFile, password: String?) = Unit
    override fun lockedShown() = Unit
}
