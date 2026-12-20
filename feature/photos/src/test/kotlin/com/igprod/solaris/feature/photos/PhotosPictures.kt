package com.igprod.solaris.feature.photos

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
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
import com.igprod.solaris.core.dsm.DemoNas
import com.igprod.solaris.core.dsm.DsmClient
import com.igprod.solaris.core.dsm.DsmLogin
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.dsm.PhotoFeatures
import com.igprod.solaris.core.dsm.PhotoSet
import com.igprod.solaris.core.dsm.PhotoSize
import com.igprod.solaris.core.dsm.photoFeatures
import com.igprod.solaris.core.dsm.photoGroups
import com.igprod.solaris.core.dsm.photoThumbnail
import com.igprod.solaris.core.dsm.photos
import com.igprod.solaris.core.model.PhotoGroup
import com.igprod.solaris.core.model.PhotoGroupKind
import com.igprod.solaris.core.model.PhotoItem
import com.igprod.solaris.core.model.PhotoSpace
import com.igprod.solaris.core.model.PhotoThumb
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream

/**
 * Pictures of the Photos gallery with sample photos (drawn here, no NAS), to look at its layouts. They run only with
 * `./gradlew :feature:photos:testDebugUnitTest --tests '*PhotosPictures*' -Pscreenshots` and land in
 * `feature/photos/build/outputs/roborazzi/`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class PhotosPictures {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val features = PhotoFeatures(
        installed = true,
        shared = true,
        albums = true,
        people = true,
        places = true,
        things = true,
        tags = true,
        folders = true,
        recent = true,
        favorites = true,
    )

    private fun shoot(name: String, dark: Boolean, state: PhotosUiState) {
        SolarisColors.palette = if (dark) DarkPalette else LightPalette
        compose.mainClock.autoAdvance = false
        val viewModel = PhotosViewModel(NasRepository.get(compose.activity), compose.activity.application)
        compose.setContent { Page { PhotosScreen(state, PaddingValues(), {}, null, viewModel) } }
        compose.mainClock.advanceTimeBy(3_000)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    @Composable
    private fun Page(content: @Composable () -> Unit) = SolarisTheme { SolarisBackground { content() } }

    /** The palette is shared by every test in the process: leave it light. */
    @After
    fun lightAgain() {
        SolarisColors.palette = LightPalette
    }

    /** A sample photo: a sky of its own colours, a sun and a hill, so the tiles read as photos. */
    private fun picture(seed: Int, face: Boolean = false): Bitmap {
        val side = 240
        val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val top = android.graphics.Color.HSVToColor(floatArrayOf((seed * 47f) % 360f, 0.45f, 0.95f))
        val bottom = android.graphics.Color.HSVToColor(floatArrayOf((seed * 47f + 50f) % 360f, 0.7f, 0.5f))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(0f, 0f, side.toFloat(), side.toFloat(), top, bottom, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, side.toFloat(), side.toFloat(), paint)
        paint.shader = null
        if (face) {
            paint.color = 0xFFF1C9A5.toInt()
            canvas.drawCircle(side / 2f, side * 0.42f, side * 0.2f, paint)
            canvas.drawOval(side * 0.2f, side * 0.68f, side * 0.8f, side * 1.2f, paint)
        } else {
            paint.color = 0x88FFFFFF.toInt()
            canvas.drawCircle(side * 0.72f, side * 0.3f, side * 0.11f, paint)
            paint.color = 0x55000000
            canvas.drawOval(-side * 0.2f, side * 0.62f, side * 1.2f, side * 1.4f, paint)
        }
        return bitmap
    }

    /** A thumbnail key with its sample picture already in the gallery's cache, so the page shows it at once. */
    private fun thumb(seed: Int, face: Boolean = false): PhotoThumb {
        val thumb = PhotoThumb(unitId = 1_000L + seed, cacheKey = "${1_000 + seed}_1764000000", large = true, face = face)
        val pictures = PhotoPictures.get(compose.activity)
        listOf(PhotoSize.Small, PhotoSize.Medium).forEach { size -> pictures.put(PhotoSpace.Personal, thumb, size, picture(seed, face)) }
        return thumb
    }

    /** Three days of photos, a video among them. */
    private fun sampleDays(): List<PhotoItem> {
        val day = 86_400L
        val first = 1_764_676_800L
        val counts = listOf(7, 12, 5)
        var seed = 0
        return counts.flatMapIndexed { index, count ->
            (0 until count).map { n ->
                seed++
                PhotoItem(
                    id = seed.toLong(),
                    name = "IMG_${2_400 + seed}.JPG",
                    size = 3_400_000L,
                    takenAt = first - index * day - n * 600L,
                    video = seed % 9 == 0,
                    width = 4032,
                    height = 3024,
                    thumb = thumb(seed),
                )
            }
        }
    }

    /** The demo NAS's library (DemoNas) as the gallery shows it, its bundled pictures in the gallery's cache. */
    private fun demo(tab: PhotoTab): PhotosUiState = runBlocking {
        val client = DsmClient(DemoNas.endpoint).apply { login(DsmLogin(DemoNas.ACCOUNT, DemoNas.PASSWORD, "pictures")) }
        val space = PhotoSpace.Personal
        val items = client.photos(space, PhotoSet.All, 0, 100).items
        val places = client.photoGroups(space, PhotoGroupKind.Place, 0, 50)
        val pictures = PhotoPictures.get(compose.activity)
        (items.mapNotNull { it.thumb } + places.mapNotNull { it.cover }).forEach { thumb ->
            val bytes = ByteArrayOutputStream().also { client.photoThumbnail(space, thumb, PhotoSize.Small, it) }.toByteArray()
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            listOf(PhotoSize.Small, PhotoSize.Medium).forEach { size -> pictures.put(space, thumb, size, bitmap) }
        }
        PhotosUiState(
            features = client.photoFeatures(space),
            tab = tab,
            lists = mapOf(PhotoTab.Photos to PhotoList(items = items, next = items.size, end = true, read = true)),
            groups = mapOf(PhotoTab.Places to GroupList(groups = places, end = true, read = true)),
        )
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun demoTimeline() = shoot("photos-demo", dark = false, demo(PhotoTab.Photos))

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun demoPlacesDark() = shoot("photos-demo-places-dark", dark = true, demo(PhotoTab.Places))

    @Test
    @Config(qualifiers = "w411dp-h1100dp-xxhdpi")
    fun timeline() = shoot(
        "photos-timeline",
        dark = false,
        PhotosUiState(features = features, lists = mapOf(PhotoTab.Photos to PhotoList(items = sampleDays(), next = 24, end = true, read = true))),
    )

    /** A long press chose photos: their marks, the others' rings, and the bar of what to do with them. */
    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun selection() = shoot(
        "photos-selection",
        dark = false,
        PhotosUiState(
            features = features,
            lists = mapOf(PhotoTab.Photos to PhotoList(items = sampleDays(), next = 24, end = true, read = true)),
            selected = setOf(2L, 3L, 9L),
        ),
    )

    /** A photo full screen: the info glyph at the top end, share, save and delete under it. */
    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun viewer() = shoot(
        "photos-viewer",
        dark = false,
        PhotosUiState(
            features = features,
            lists = mapOf(PhotoTab.Photos to PhotoList(items = sampleDays(), next = 24, end = true, read = true)),
            viewing = 1,
        ),
    )

    /** The Photos picture of the Play listing and the website: the demo NAS's photos, not sample tiles. */
    @Test
    @Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun timelineDark() = shoot("photos-timeline-dark", dark = true, demo(PhotoTab.Photos))

    @Test
    @Config(qualifiers = "w411dp-h1000dp-xxhdpi")
    fun people() {
        val names = listOf("Amina", "Youssef", "Salma", "Omar", "", "Nadia", "Karim", "", "Hind")
        val people = names.mapIndexed { index, name ->
            PhotoGroup(PhotoGroupKind.Person, id = index + 1L, name = name, count = 140 - index * 13, cover = thumb(40 + index, face = true))
        }
        shoot(
            "photos-people",
            dark = false,
            PhotosUiState(features = features, tab = PhotoTab.People, groups = mapOf(PhotoTab.People to GroupList(groups = people, end = true, read = true))),
        )
    }

    @Test
    @Config(qualifiers = "w411dp-h1100dp-night-xxhdpi")
    fun albumsDark() {
        val mine = listOf("Summer in Agadir", "Eid 2026", "Garden", "Work trip", "Kids", "Old phone").mapIndexed { index, name ->
            PhotoGroup(PhotoGroupKind.Album, id = index + 1L, name = name, count = 12 + index * 31, cover = thumb(60 + index))
        }
        val shared = listOf(
            PhotoGroup(PhotoGroupKind.Album, id = 50L, name = "Family", count = 320, cover = thumb(70), passphrase = "sample", sharedWithMe = true),
        )
        shoot(
            "photos-albums-dark",
            dark = true,
            PhotosUiState(
                features = features,
                tab = PhotoTab.Albums,
                groups = mapOf(PhotoTab.Albums to GroupList(groups = mine, sharedWithMe = shared, end = true, read = true)),
            ),
        )
    }
}
