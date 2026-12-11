package io.github.lutin11.launchermodular.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import io.github.lutin11.launchermodular.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/**
 * In-memory thumbnail cache shared by every page that shows previews
 * (Pictures grid today, other grids later), so scrolling back to a previously
 * seen item costs no decode and pages do not duplicate work on the same uri.
 *
 * Resource/reaction balance:
 * - size bounded to 1/8 of the maximum heap, evicted LRU by real allocation,
 *   so the cache cannot grow with the library (a 320 px ARGB_8888 thumbnail
 *   costs ~0.4 MB);
 * - on API 29+, `ContentResolver.loadThumbnail` returns the thumbnail the
 *   media provider already keeps on disk instead of re-reading and
 *   re-scaling the full picture;
 * - below API 29, and as a fallback, the full image is still decoded but
 *   with an inSampleSize, and at most four decodes run at once so a fast
 *   grid scroll cannot saturate the CPU and drop frames.
 */
object ThumbnailCache {

    private val cache = object : LruCache<String, Bitmap>(
        (Runtime.getRuntime().maxMemory() / 8).toInt()
    ) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }

    private val decodePermits = Semaphore(4)

    /** Cached decode of a thumbnail; null when the uri cannot be read. */
    suspend fun load(context: Context, uri: Uri, maxSize: Int): Bitmap? {
        val key = "$uri@$maxSize"
        cache.get(key)?.let { return it }
        return decodePermits.withPermit {
            // Another coroutine may have decoded it while this one waited.
            cache.get(key)?.let { return@withPermit it }
            val bitmap = withContext(Dispatchers.IO) {
                decodeThumbnail(context, uri, maxSize)
            }
            if (bitmap != null)
                cache.put(key, bitmap)
            bitmap
        }
    }

    private fun decodeThumbnail(context: Context, uri: Uri, maxSize: Int): Bitmap? {
        if (Build.VERSION.SDK_INT >= 29) {
            val quick = runCatching {
                context.contentResolver.loadThumbnail(uri, Size(maxSize, maxSize), null)
            }.getOrNull()
            if (quick != null)
                return quick
        }
        return loadDownsampledBitmap(context, uri, maxSize)
    }
}

/**
 * Decodes a bitmap whose sides do not exceed maxSize: the stream is sampled
 * down so a full resolution picture never fills the heap for a preview.
 * Lives in data because both the thumbnail cache and the picture viewer
 * decode through it, and data must not import ui.
 */
internal fun loadDownsampledBitmap(context: Context, uri: Uri, maxSize: Int): Bitmap? {
    val resolver = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    try {
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    } catch (error: Exception) {
        // Les dimensions resteront à zéro : l'appelant rendra null.
        AppLog.warn("Thumbnails", error)
    }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0)
        return null
    var sample = 1
    while (bounds.outWidth / sample > maxSize || bounds.outHeight / sample > maxSize)
        sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    return try {
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    } catch (error: Exception) {
        AppLog.warn("Thumbnails", error)
        null
    }
}
