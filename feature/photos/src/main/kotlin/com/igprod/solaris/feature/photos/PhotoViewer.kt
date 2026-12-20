package com.igprod.solaris.feature.photos

import android.app.Activity
import android.content.ContextWrapper
import android.text.format.DateFormat
import android.text.format.Formatter
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import com.igprod.solaris.core.designsystem.component.GlassCard
import com.igprod.solaris.core.designsystem.component.ProgressLine
import com.igprod.solaris.core.designsystem.component.failureText
import com.igprod.solaris.core.designsystem.icon.SolarisIcons
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType
import com.igprod.solaris.core.dsm.PhotoSize
import com.igprod.solaris.core.model.PhotoItem
import com.igprod.solaris.core.model.PhotoSpace
import java.text.SimpleDateFormat
import java.util.Date
import java.util.TimeZone

/**
 * A photo full screen, the list around it a swipe away: pinch or double tap to zoom, a tap hides the bars. Videos play
 * here too, once fetched to the phone (the NAS's own certificate never has to be trusted by another player). [bottom]
 * keeps its buttons above the app's bar.
 */
@Composable
internal fun PhotoViewer(
    state: PhotosUiState,
    start: Int,
    onPage: (Int) -> Unit,
    onClose: () -> Unit,
    onPlay: (PhotoItem) -> Unit,
    onSave: (PhotoItem) -> Unit,
    onShare: (PhotoItem) -> Unit,
    onDelete: (PhotoItem) -> Unit,
    bottom: Dp,
) {
    val items = state.shown.items
    if (items.isEmpty()) return
    val pager = rememberPagerState(initialPage = start.coerceIn(0, items.size - 1)) { items.size }
    val page by rememberUpdatedState(onPage)
    LaunchedEffect(pager) { snapshotFlow { pager.currentPage }.collect { page(it) } }
    var bars by remember { mutableStateOf(true) }
    var info by remember { mutableStateOf(false) }
    LightBarsOff()
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1, key = { items[it].id }) { index ->
            val item = items[index]
            if (item.video) {
                VideoPage(state.space, item, state.video?.takeIf { it.id == item.id }, onPlay = { onPlay(item) }, onTap = { bars = !bars })
            } else {
                ZoomablePhoto(state.space, item, onTap = { bars = !bars })
            }
        }
        val item = items[pager.currentPage.coerceIn(0, items.size - 1)]
        if (bars) {
            TopBars(item, pager.currentPage + 1, items.size, onClose, onInfo = { info = !info })
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f))))
                    .padding(bottom = bottom)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                ViewerAction(SolarisIcons.Share, stringResource(R.string.photos_share)) { onShare(item) }
                ViewerAction(SolarisIcons.Download, stringResource(R.string.photos_save_short)) { onSave(item) }
                ViewerAction(SolarisIcons.Trash, stringResource(R.string.photos_delete)) { onDelete(item) }
            }
        }
        if (info) InfoCard(item, Modifier.align(Alignment.BottomCenter).padding(bottom = bottom + 84.dp)) { info = false }
    }
}

@Composable
private fun TopBars(item: PhotoItem, number: Int, total: Int, onClose: () -> Unit, onInfo: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent)))
            .statusBarsPadding()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onClose),
            contentAlignment = Alignment.Center,
        ) {
            Icon(SolarisIcons.ArrowBack, stringResource(R.string.photos_close), tint = Color.White, modifier = Modifier.size(22.dp))
        }
        Column(Modifier.weight(1f).padding(start = 4.dp)) {
            Text(takenText(item.takenAt), style = SolarisType.RowTitle, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                stringResource(R.string.photos_page_of, number, total) + "  ·  " + item.name,
                style = SolarisType.RowMeta,
                color = Color.White.copy(alpha = 0.75f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onInfo),
            contentAlignment = Alignment.Center,
        ) {
            Icon(SolarisIcons.Info, stringResource(R.string.photos_info), tint = Color.White, modifier = Modifier.size(22.dp))
        }
    }
}

/** One action under the photo: a white glyph with its name. */
@Composable
private fun ViewerAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
        Text(label, style = SolarisType.RowMeta, color = Color.White, modifier = Modifier.padding(top = 4.dp))
    }
}

/** The photo, its medium picture at once and the extra large one over it when it comes; pinch and double tap zoom. */
@Composable
private fun ZoomablePhoto(space: PhotoSpace, item: PhotoItem, onTap: () -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    fun bounded(next: Offset, zoom: Float): Offset {
        val maxX = size.width * (zoom - 1f) / 2f
        val maxY = size.height * (zoom - 1f) / 2f
        return Offset(next.x.coerceIn(-maxX, maxX), next.y.coerceIn(-maxY, maxY))
    }
    // Pinches zoom round the fingers: the point under them stays under them, then follows the pan.
    val transform = rememberTransformableState { centroid, zoom, pan, _ ->
        val next = (scale * zoom).coerceIn(1f, MAX_ZOOM)
        val applied = next / scale
        val fromCentre = centroid - Offset(size.width / 2f, size.height / 2f)
        scale = next
        offset = if (next == 1f) Offset.Zero else bounded(fromCentre * (1f - applied) + offset * applied + pan, next)
    }
    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { size = it }
            .pointerInput(item.id) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = { at ->
                        if (scale > 1f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = DOUBLE_TAP_ZOOM
                            val centre = Offset(size.width / 2f, size.height / 2f)
                            offset = bounded((centre - at) * (DOUBLE_TAP_ZOOM - 1f), DOUBLE_TAP_ZOOM)
                        }
                    },
                )
            }
            // Swipes go to the pager until the photo is zoomed in; then they move the photo.
            .transformable(transform, canPan = { scale > 1f })
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            },
    ) {
        PhotoPicture(space, item.thumb, PhotoSize.Medium, Modifier.fillMaxSize(), ContentScale.Fit, item.name, Color.Transparent)
        if (item.thumb?.large == true) {
            PhotoPicture(space, item.thumb, PhotoSize.Large, Modifier.fillMaxSize(), ContentScale.Fit, item.name, Color.Transparent)
        }
    }
}

/** A video: its picture and a play button; once fetched to the phone, Android's player with its controls. */
@Composable
private fun VideoPage(space: PhotoSpace, item: PhotoItem, fetch: VideoFetch?, onPlay: () -> Unit, onTap: () -> Unit) {
    Box(Modifier.fillMaxSize().pointerInput(item.id) { detectTapGestures(onTap = { onTap() }) }, contentAlignment = Alignment.Center) {
        val file = fetch?.file
        if (file != null) {
            AndroidView(
                factory = { context ->
                    FrameLayout(context).apply {
                        val video = VideoView(context)
                        addView(video, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
                        video.setMediaController(MediaController(context).also { it.setAnchorView(video) })
                        video.setVideoPath(file.path)
                        video.setOnPreparedListener { video.start() }
                    }
                },
                modifier = Modifier.fillMaxSize(),
                onRelease = { frame -> (frame.getChildAt(0) as? VideoView)?.stopPlayback() },
            )
        } else {
            PhotoPicture(space, item.thumb, PhotoSize.Medium, Modifier.fillMaxSize(), ContentScale.Fit, item.name, Color.Transparent)
            when {
                fetch?.failure != null -> GlassCard(Modifier.padding(24.dp)) {
                    Text(
                        stringResource(R.string.photos_video_failed) + " " + failureText(fetch.failure),
                        style = SolarisType.RowBody,
                        color = SolarisColors.Ink,
                        modifier = Modifier.padding(16.dp),
                    )
                }
                fetch != null -> GlassCard(Modifier.width(260.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            stringResource(R.string.photos_video_fetching, (fetch.progress * 100).toInt()),
                            style = SolarisType.RowBody,
                            color = SolarisColors.Ink,
                        )
                        Box(Modifier.padding(top = 10.dp).fillMaxWidth()) { ProgressLine(fetch.progress.takeIf { it > 0f }) }
                    }
                }
                else -> Box(
                    Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f))
                        .clickable(onClick = onPlay),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(SolarisIcons.Play, stringResource(R.string.photos_play), tint = Color.White, modifier = Modifier.size(30.dp))
                }
            }
        }
    }
}

@Composable
private fun InfoCard(item: PhotoItem, modifier: Modifier, onClose: () -> Unit) {
    val context = LocalContext.current
    GlassCard(modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).clickable(onClick = onClose)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            InfoLine(stringResource(R.string.photos_info_file), item.name)
            InfoLine(stringResource(R.string.photos_info_taken), takenText(item.takenAt, withTime = true))
            InfoLine(stringResource(R.string.photos_info_size), Formatter.formatShortFileSize(context, item.size))
            if (item.width > 0 && item.height > 0) InfoLine(stringResource(R.string.photos_info_resolution), "${item.width} × ${item.height}")
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, style = SolarisType.RowMeta, color = SolarisColors.InkMuted, modifier = Modifier.width(96.dp))
        Text(value, style = SolarisType.RowBody, color = SolarisColors.Ink, modifier = Modifier.weight(1f))
    }
}

/** When the photo was taken, as its camera's clock said (Photos keeps that time written as UTC). */
@Composable
private fun takenText(seconds: Long, withTime: Boolean = false): String {
    val locale = LocalLocale.current.platformLocale
    val skeleton = if (withTime) "EEEdMMMyyyy" + (if (DateFormat.is24HourFormat(LocalContext.current)) "Hm" else "hm") else "EEEdMMMyyyy"
    return SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, skeleton), locale)
        .apply { timeZone = TimeZone.getTimeZone("UTC") }
        .format(Date(seconds * 1_000))
}

/** White status bar icons over the black viewer; the page's own come back when it closes. */
@Composable
private fun LightBarsOff() {
    val view = LocalView.current
    DisposableEffect(view) {
        val activity = generateSequence(view.context) { (it as? ContextWrapper)?.baseContext }.firstNotNullOfOrNull { it as? Activity }
        val controller = activity?.window?.let { WindowCompat.getInsetsController(it, view) }
        val light = controller?.isAppearanceLightStatusBars
        controller?.isAppearanceLightStatusBars = false
        onDispose { if (light != null) controller.isAppearanceLightStatusBars = light }
    }
}

private const val MAX_ZOOM = 5f
private const val DOUBLE_TAP_ZOOM = 2.5f
