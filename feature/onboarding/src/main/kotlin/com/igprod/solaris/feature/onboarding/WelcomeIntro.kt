package com.igprod.solaris.feature.onboarding

import android.content.Context
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.provider.Settings
import android.view.Surface
import android.view.TextureView
import androidx.annotation.DrawableRes
import androidx.annotation.RawRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.merge
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * One page of the welcome intro: a video behind the page, and its words in the panel. [focus] is
 * where the subject sits in the video, as a share of its height: the page puts that line in the
 * middle of the room the header and the panel leave.
 */
internal class IntroSlide(
    @RawRes val video: Int,
    @DrawableRes val poster: Int,
    val loop: Boolean,
    val focus: Float,
    @StringRes val title: Int,
    @StringRes val body: Int,
)

internal val IntroSlides = listOf(
    IntroSlide(R.raw.onboarding_wake, R.drawable.onboarding_wake_poster, loop = false, focus = 0.5f, R.string.onboarding_welcome_title, R.string.onboarding_welcome_body),
    IntroSlide(R.raw.onboarding_live, R.drawable.onboarding_live_poster, loop = true, focus = 0.43f, R.string.onboarding_intro_live_title, R.string.onboarding_intro_live_body),
    IntroSlide(R.raw.onboarding_shield, R.drawable.onboarding_shield_poster, loop = false, focus = 0.45f, R.string.onboarding_intro_shield_title, R.string.onboarding_intro_shield_body),
    IntroSlide(R.raw.onboarding_radar, R.drawable.onboarding_radar_poster, loop = true, focus = 0.42f, R.string.onboarding_intro_radar_title, R.string.onboarding_intro_radar_body),
)

/** How long a page of the intro stays before the next comes by itself: about a video's length. */
private const val INTRO_PAGE_MS = 8_500L

/**
 * The welcome's hero: nothing to see (the videos play behind the page), it takes the swipes from one
 * page to the next and reports where its middle is, for the videos' subject. Pages turn by
 * themselves until the owner swipes, here or on the words ([swipes], from [IntroSwipes]).
 */
@Composable
internal fun IntroPager(intro: PagerState, swipes: InteractionSource, room: Dp, onPlaced: (centreY: Float) -> Unit) {
    var auto by rememberSaveable { mutableStateOf(true) }
    LaunchedEffect(intro, swipes) {
        merge(intro.interactionSource.interactions, swipes.interactions).collect { if (it is DragInteraction.Start) auto = false }
    }
    LaunchedEffect(auto, intro.settledPage) {
        if (!auto || intro.settledPage >= IntroSlides.lastIndex) return@LaunchedEffect
        delay(INTRO_PAGE_MS)
        intro.animateScrollToPage(intro.settledPage + 1, animationSpec = tween(700))
    }
    HorizontalPager(
        intro,
        Modifier
            .fillMaxWidth()
            .height(room)
            .onGloballyPositioned { onPlaced(it.boundsInRoot().center.y) },
    ) {
        Box(Modifier.fillMaxSize())
    }
}

/**
 * The dots and the words under the hero turn the pages too: they are where the owner looks, and a swipe
 * there did nothing. The pages settle as the hero's do; [swipes] tells the hero.
 */
@Composable
internal fun IntroSwipes(intro: PagerState, swipes: MutableInteractionSource, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .scrollable(
                intro,
                Orientation.Horizontal,
                reverseDirection = ScrollableDefaults.reverseDirection(LocalLayoutDirection.current, Orientation.Horizontal, false),
                flingBehavior = PagerDefaults.flingBehavior(intro),
                interactionSource = swipes,
            ),
        content = content,
    )
}

/** Where the intro is: one dot a page, the current one a longer orange bar. */
@Composable
internal fun IntroDots(intro: PagerState) {
    val description = stringResource(R.string.onboarding_intro_page, intro.currentPage + 1, IntroSlides.size)
    Row(
        Modifier.semantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(IntroSlides.size) { i ->
            val selected = i == intro.currentPage
            val width by animateDpAsState(if (selected) 22.dp else 7.dp, tween(300), label = "introDot")
            Box(
                Modifier
                    .size(width, 7.dp)
                    .clip(CircleShape)
                    .background(if (selected) SolarisColors.Orange else SolarisColors.InkMuted.copy(alpha = 0.22f)),
            )
        }
    }
}

/**
 * The words of every page, one over the other so the panel keeps the height of the longest; the
 * page under the finger shows, crossfading as it is swiped.
 */
@Composable
internal fun IntroWords(intro: PagerState) {
    Box {
        IntroSlides.forEachIndexed { i, slide ->
            Column(
                Modifier
                    .graphicsLayer {
                        val position = intro.currentPage + intro.currentPageOffsetFraction
                        alpha = (1f - abs(position - i) * 2f).coerceIn(0f, 1f)
                    }
                    .then(if (i == intro.currentPage) Modifier else Modifier.clearAndSetSemantics { }),
            ) {
                Text(stringResource(slide.title), style = Title, color = SolarisColors.Ink)
                Spacer(Modifier.height(8.dp))
                Text(stringResource(slide.body), style = Body, color = SolarisColors.InkMuted)
            }
        }
    }
}

/**
 * The welcome's videos, behind its page: the video of [page], as wide as the window (on a wide
 * window, a column of it), its subject at [centreY] (px from the top; a third of the window until
 * the page says), its edges fading into the scenery. Another page crossfades to its own video.
 */
@Composable
internal fun IntroBackdrop(visible: Boolean, page: Int, centreY: Float?) {
    AnimatedVisibility(visible, enter = fadeIn(tween(400)), exit = fadeOut(tween(300))) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val width = minOf(maxWidth, maxHeight * 0.75f)
            val narrower = width < maxWidth
            Crossfade(page, animationSpec = tween(500), label = "introVideo") { shown ->
                val slide = IntroSlides[shown]
                val density = LocalDensity.current
                val height = with(density) { (width * (16f / 9f)).toPx() }
                val centre = centreY ?: with(density) { maxHeight.toPx() / 3f }
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    SilentVideo(
                        slide.video,
                        slide.poster,
                        slide.loop,
                        Modifier
                            .width(width)
                            .aspectRatio(9f / 16f)
                            .offset { IntOffset(0, (centre - slide.focus * height).roundToInt()) }
                            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                            .drawWithContent {
                                drawContent()
                                drawRect(VerticalFade, blendMode = BlendMode.DstIn)
                                if (narrower) drawRect(SideFade, blendMode = BlendMode.DstIn)
                            },
                    )
                }
            }
            // The brand sits on the videos' bright skies: a veil of the page's own colour keeps it readable,
            // dark ink in the day theme and white at night.
            val veil = SolarisColors.PageTop
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(0f to veil.copy(alpha = 0.78f), 0.65f to veil.copy(alpha = 0.6f), 1f to Color.Transparent))
                    .statusBarsPadding()
                    .height(BrandVeilHeight),
            )
        }
    }
}

/** Below the status bar: the brand header (22 dp + its 40 dp logo) and room to fade out. */
private val BrandVeilHeight = 110.dp

private val VerticalFade = Brush.verticalGradient(
    0f to Color.Transparent,
    0.12f to Color.Black,
    0.72f to Color.Black,
    0.9f to Color.Transparent,
)
private val SideFade = Brush.horizontalGradient(
    0f to Color.Transparent,
    0.12f to Color.Black,
    0.88f to Color.Black,
    1f to Color.Transparent,
)

/**
 * Plays [video], a raw MP4, muted and filling its bounds, which have the video's shape: [loop] plays
 * it again and again, else it stops on its last frame. [poster], the video's first frame, shows
 * until that frame is drawn, and instead of the video where it cannot play or where animations are
 * turned off. The video pauses while the app is in the background.
 */
@Composable
internal fun SilentVideo(@RawRes video: Int, @DrawableRes poster: Int, loop: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val animate = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }
    var drawing by remember(video) { mutableStateOf(false) }
    Box(modifier) {
        Image(painterResource(poster), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        if (animate) {
            val player = remember(video) { VideoPlayer(context, video, loop) { drawing = true } }
            val lifecycle = LocalLifecycleOwner.current.lifecycle
            DisposableEffect(player, lifecycle) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_START -> player.resume()
                        Lifecycle.Event.ON_STOP -> player.pause()
                        else -> Unit
                    }
                }
                lifecycle.addObserver(observer)
                onDispose {
                    lifecycle.removeObserver(observer)
                    player.release()
                }
            }
            AndroidView(
                factory = { TextureView(it).apply { surfaceTextureListener = player } },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = if (drawing) 1f else 0f },
            )
        }
    }
}

/** A muted [MediaPlayer] that draws on the [TextureView] it listens to; any failure leaves the poster. */
private class VideoPlayer(
    context: Context,
    @RawRes video: Int,
    loop: Boolean,
    private val onFirstFrame: () -> Unit,
) : TextureView.SurfaceTextureListener {

    private val player = MediaPlayer()
    private var surface: Surface? = null
    private var prepared = false
    private var failed = false
    private var ended = false
    private var foreground = true
    private var released = false

    init {
        try {
            context.resources.openRawResourceFd(video).use { player.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            player.isLooping = loop
            player.setVolume(0f, 0f)
            player.setOnPreparedListener {
                prepared = true
                play()
            }
            player.setOnInfoListener { _, what, _ ->
                if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) onFirstFrame()
                false
            }
            // A video played once stays on its last frame.
            player.setOnCompletionListener { ended = true }
            player.setOnErrorListener { _, _, _ ->
                failed = true
                true
            }
            player.prepareAsync()
        } catch (_: Exception) {
            failed = true
        }
    }

    fun resume() {
        foreground = true
        play()
    }

    fun pause() {
        foreground = false
        if (prepared && !failed && !released && player.isPlaying) player.pause()
    }

    fun release() {
        released = true
        player.release()
        surface?.release()
        surface = null
    }

    private fun play() {
        if (prepared && !failed && !ended && !released && foreground && surface != null && !player.isPlaying) player.start()
    }

    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
        if (released) return
        surface = Surface(texture).also { if (!failed) player.setSurface(it) }
        play()
    }

    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
        if (!released && !failed) player.setSurface(null)
        surface?.release()
        surface = null
        return true
    }

    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = Unit

    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
}
