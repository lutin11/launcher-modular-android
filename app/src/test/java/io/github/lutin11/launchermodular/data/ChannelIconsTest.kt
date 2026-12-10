package io.github.lutin11.launchermodular.data

import android.graphics.Bitmap
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What: the channel logo helpers — relative-URL resolution, the download
 * with its memory cache, and the refusal paths.
 *
 * How: [resolveChannelIcon] is called directly with absolute, relative and
 * blank paths; [loadChannelIcon] is driven against a [MockWebServer] that
 * serves a small PNG (encoded by the platform itself), a 404, or nothing.
 * Each case uses its own URL: the session cache is process-wide.
 *
 * Expected: relative paths resolve like a browser against the source URL;
 * a served logo decodes once and is then answered from the cache without a
 * second request; a blank URL or a failed answer yield null without
 * throwing; answers over the byte or pixel caps are refused.
 *
 * Why: the TV grids call these for every visible row on every scroll; a
 * throwing or request-spamming loader would break the grid or exhaust the
 * guide server.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ChannelIconsTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    /** A real PNG of a few bytes, drawn through the platform encoder. */
    private fun pngBytes(): ByteArray {
        val bitmap = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        return out.toByteArray()
    }

    @Test
    fun `relative icon paths resolve against the source url`() {
        assertEquals(
            "http://cdn.example.org/tv/logo.png",
            resolveChannelIcon("http://cdn.example.org/tv/guide.xml", "logo.png")
        )
        assertEquals(
            "http://tvh.example.org:9981/imagecache/12",
            resolveChannelIcon("http://tvh.example.org:9981", "/imagecache/12")
        )
        assertEquals(
            "https://logos.example.org/deux.png",
            resolveChannelIcon("http://guide.test/tv.xml", "https://logos.example.org/deux.png")
        )
        assertEquals("", resolveChannelIcon("http://guide.test/tv.xml", "   "))
        assertEquals("", resolveChannelIcon("", "logo.png"))
    }

    @Test
    fun `a served logo is decoded once and answered from the cache`() {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(Buffer().write(pngBytes()))
        )
        val url = server.url("/icons/une.png").toString()

        val first = runBlocking { loadChannelIcon(url) }
        val second = runBlocking { loadChannelIcon(url) }

        assertNotNull(first)
        assertSame(first, second)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `a blank url or a failed answer loads nothing`() {
        assertNull(runBlocking { loadChannelIcon("") })
        assertEquals(0, server.requestCount)

        server.enqueue(MockResponse().setResponseCode(404))
        assertNull(runBlocking { loadChannelIcon(server.url("/icons/absent.png").toString()) })
        assertEquals(1, server.requestCount)
    }

    /**
     * What: a chunked answer bigger than the byte cap is refused.
     *
     * How: serve 600 Ko with a chunked transfer encoding, so the answer
     * carries no `Content-Length` and the cap cannot be read from headers.
     *
     * Expected: null, with the answer refused before decoding.
     *
     * Why: guide servers are arbitrary user input; an unbounded read of a
     * header-less stream would let a hostile server exhaust the memory.
     */
    @Test
    fun `a chunked answer over the byte cap is refused`() {
        server.enqueue(
            MockResponse().setResponseCode(200)
                .setChunkedBody("x".repeat(600 * 1024), 64 * 1024)
        )

        assertNull(runBlocking { loadChannelIcon(server.url("/icons/chunked.bin").toString()) })
    }

    /**
     * What: an image over the pixel cap is refused before decoding.
     *
     * How: encode a 2049 x 1 PNG — a few hundred bytes compressed — and
     * serve it as a logo.
     *
     * Expected: null: the bounds check rejects the width, so the full
     * decode never allocates the bitmap.
     *
     * Why: a compressed file under the byte cap can still stand for tens
     * of megabytes of pixels; decoding it would risk an out-of-memory.
     */
    @Test
    fun `an image over the pixel cap is refused`() {
        val wide = Bitmap.createBitmap(2049, 1, Bitmap.Config.ARGB_8888)
        val out = ByteArrayOutputStream()
        wide.compress(Bitmap.CompressFormat.PNG, 100, out)
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(Buffer().write(out.toByteArray()))
        )

        assertNull(runBlocking { loadChannelIcon(server.url("/icons/wide.png").toString()) })
    }
}
