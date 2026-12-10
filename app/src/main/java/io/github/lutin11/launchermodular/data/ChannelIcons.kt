package io.github.lutin11.launchermodular.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Absolute logo URL for [path] as sent by a guide source: XMLTV `icon src`
 * values and Tvheadend `channelIcon` fields are sometimes server-relative
 * (`/imagecache/12`, `imagecache/12` or `logo.png`) instead of full URLs.
 *
 * @param baseUrl URL of the source: a Tvheadend server root, or the XMLTV
 *     file URL — relative paths resolve against its directory, the way a
 *     browser would.
 * @param path logo URL or relative path, possibly blank.
 * @return [path] unchanged when it is already absolute, the resolved URL
 *     against [baseUrl] when relative, or an empty string when [path] is
 *     blank or [baseUrl] cannot be parsed.
 */
internal fun resolveChannelIcon(baseUrl: String, path: String): String {
    val value = path.trim()
    if (value.isBlank())
        return ""
    if (value.startsWith("http://") || value.startsWith("https://"))
        return value
    return baseUrl.toHttpUrlOrNull()?.resolve(value)?.toString().orEmpty()
}

/** Client for channel logos: small anonymous images, short timeouts. */
private val channelIconClient = OkHttpClient.Builder()
    .connectTimeout(5, TimeUnit.SECONDS)
    .readTimeout(10, TimeUnit.SECONDS)
    .callTimeout(15, TimeUnit.SECONDS)
    .build()

// Synchronized: OkHttp threads and composition can touch the cache at the
// same time. The cap is in bytes, not in entries: a bitmap costs its
// pixels, and 8 MB holds dozens of logos while bounding the worst case.
private val channelIconCache = object : LruCache<String, Bitmap>(MAX_CHANNEL_ICON_CACHE_BYTES) {
    override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
}

/**
 * Downloads and decodes a channel logo, held in a memory cache for the
 * session (icons are a few kilobytes and re-download cheaply, so there is
 * deliberately no disk cache).
 *
 * @param url absolute logo URL; blank means "the source has no logo".
 * @return the decoded bitmap, or null on a blank URL, a network or HTTP
 *     failure, an answer over 512 KB, an image above 2048 pixels per side
 *     or a decode failure — never an exception: a missing logo must not
 *     disturb the grid.
 */
internal suspend fun loadChannelIcon(url: String): Bitmap? {
    if (url.isBlank())
        return null
    synchronized(channelIconCache) { channelIconCache.get(url) }?.let {
        return it
    }
    return withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder().url(url).build()
            channelIconClient.newCall(request).execute().use { response ->
                val body = response.body
                if (!response.isSuccessful || body == null)
                    return@use null
                if (body.contentLength() > MAX_CHANNEL_ICON_BYTES)
                    return@use null
                // Chunked answers report no content length: read bounded,
                // refusing anything that grows past the cap on the wire.
                val source = body.source()
                source.request(MAX_CHANNEL_ICON_BYTES + 1)
                if (source.buffer.size > MAX_CHANNEL_ICON_BYTES)
                    return@use null
                val bytes = source.readByteArray()
                // A few hundred kilobytes of PNG can decode to hundreds of
                // megabytes of pixels: check the size before decoding.
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                if (bounds.outWidth > MAX_CHANNEL_ICON_PIXELS ||
                    bounds.outHeight > MAX_CHANNEL_ICON_PIXELS
                )
                    return@use null
                val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                if (bitmap != null)
                    synchronized(channelIconCache) { channelIconCache.put(url, bitmap) }
                bitmap
            }
        }.getOrNull()
    }
}

private const val MAX_CHANNEL_ICON_BYTES = 512L * 1024
private const val MAX_CHANNEL_ICON_CACHE_BYTES = 8 * 1024 * 1024
private const val MAX_CHANNEL_ICON_PIXELS = 2048
