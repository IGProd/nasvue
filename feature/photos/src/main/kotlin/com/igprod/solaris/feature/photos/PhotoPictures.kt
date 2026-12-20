package com.igprod.solaris.feature.photos

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.dsm.PhotoSize
import com.igprod.solaris.core.dsm.attempt
import com.igprod.solaris.core.dsm.photoThumbnail
import com.igprod.solaris.core.model.PhotoSpace
import com.igprod.solaris.core.model.PhotoThumb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Synology Photos' pictures, fetched once and kept: in memory for the pages shown, on the phone (cache folder) for
 * the next time, so the gallery opens at once (no wait, no white page). A few at a time go to the
 * NAS; a tile that scrolls away stops its fetch.
 */
internal class PhotoPictures private constructor(context: Context) {

    private val app = context.applicationContext as Application
    private val repository = NasRepository.get(app)
    private val folder = File(app.cacheDir, FOLDER)
    private val memory = object : LruCache<String, ImageBitmap>(memoryBytes()) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * BYTES_PER_PIXEL
    }
    private val gate = Semaphore(AT_ONCE)

    @Volatile
    private var written = 0

    /** The picture when it is in memory already, to draw it in the first frame. */
    fun cached(space: PhotoSpace, thumb: PhotoThumb, size: PhotoSize): ImageBitmap? = memory.get(key(space, thumb, size))

    /** The picture from memory, the phone or the NAS; null when the NAS has none or could not be reached. */
    suspend fun load(space: PhotoSpace, thumb: PhotoThumb, size: PhotoSize): ImageBitmap? {
        val key = key(space, thumb, size)
        memory.get(key)?.let { return it }
        val file = File(folder, "$key.jpg")
        val image = withContext(Dispatchers.IO) { decode(file) } ?: run {
            val bytes = gate.withPermit {
                attempt {
                    repository.withClient { client ->
                        ByteArrayOutputStream().also { out -> client.photoThumbnail(space, thumb, size, out) }.toByteArray()
                    }
                }.getOrNull()
            } ?: return null
            withContext(Dispatchers.IO) {
                folder.mkdirs()
                // The copy on disk only saves a later download: a full disk is no reason to fail.
                val _ = runCatching { file.writeBytes(bytes) }
                if (++written % TRIM_EVERY == 0) trim()
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }
        } ?: return null
        memory.put(key, image)
        return image
    }

    /** Puts [bitmap] in memory as the picture of [thumb]: the gallery's pictures for tests and screenshots. */
    fun put(space: PhotoSpace, thumb: PhotoThumb, size: PhotoSize, bitmap: Bitmap) {
        memory.put(key(space, thumb, size), bitmap.asImageBitmap())
    }

    private fun decode(file: File): ImageBitmap? =
        if (file.isFile) runCatching { BitmapFactory.decodeFile(file.path)?.asImageBitmap() }.getOrNull() else null

    /** Keeps the phone's copies under [DISK_BYTES], the oldest going first. */
    private fun trim() {
        val files = folder.listFiles()?.sortedBy { it.lastModified() } ?: return
        var total = files.sumOf { it.length() }
        for (file in files) {
            if (total <= DISK_BYTES) break
            total -= file.length()
            file.delete()
        }
    }

    /** One NAS's picture of one unit in one size; a changed file has a new cache key, so a new name. */
    private fun key(space: PhotoSpace, thumb: PhotoThumb, size: PhotoSize): String {
        val nas = repository.saved.value?.id.orEmpty().filter(Char::isLetterOrDigit).take(NAS_KEY_CHARS)
        val kind = if (thumb.face) "p" else "u"
        val cache = thumb.cacheKey.filter { it.isLetterOrDigit() || it == '_' }
        return "$nas-${space.ordinal}-$kind${thumb.unitId}-$cache-${size.key}"
    }

    companion object {
        private const val FOLDER = "photos"
        private const val AT_ONCE = 6
        private const val BYTES_PER_PIXEL = 4
        private const val TRIM_EVERY = 64
        private const val DISK_BYTES = 200L * 1_024 * 1_024
        private const val NAS_KEY_CHARS = 24

        @Volatile
        private var instance: PhotoPictures? = null

        fun get(context: Context): PhotoPictures =
            instance ?: synchronized(this) { instance ?: PhotoPictures(context).also { instance = it } }

        /** An eighth of the app's memory, as Android's guide to caching bitmaps advises. */
        private fun memoryBytes(): Int = (Runtime.getRuntime().maxMemory() / 8).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }
}

/**
 * Synology Photos' picture of [thumb], cropped to fill; [placeholder] (the page's quiet tile colour) until it arrives
 * (a skeleton, never a spinner), and for a photo the NAS has no picture of yet.
 */
@Composable
internal fun PhotoPicture(
    space: PhotoSpace,
    thumb: PhotoThumb?,
    size: PhotoSize,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    description: String? = null,
    placeholder: Color = SolarisColors.NeutralFill,
) {
    val pictures = PhotoPictures.get(LocalContext.current)
    val image by produceState(thumb?.let { pictures.cached(space, it, size) }, space, thumb, size) {
        if (value == null && thumb != null) value = pictures.load(space, thumb, size)
    }
    Box(modifier.background(placeholder)) {
        image?.let { Image(it, description, Modifier.fillMaxSize(), contentScale = contentScale) }
    }
}
