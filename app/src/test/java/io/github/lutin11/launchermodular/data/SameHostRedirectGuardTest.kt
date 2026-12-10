package io.github.lutin11.launchermodular.data

import java.io.IOException
import java.util.concurrent.TimeUnit
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import io.github.lutin11.launchermodular.ui.message

/**
 * Tests [SameHostRedirectGuard], the OkHttp interceptor that every
 * authenticated client of the launcher installs (Nextcloud Notes, folders,
 * calendar, Kodi, Tvheadend): only redirects that stay on the configured
 * server may be followed, so the credentials can never be handed to a third
 * party through a crafted 3xx answer.
 *
 * Each case starts a [MockWebServer] as the configured server, enqueues the
 * 3xx answers a hostile or misconfigured server could send, and calls the
 * client with the same settings as production (`followRedirects(false)`, the
 * guard is then the only code following redirects). A refused redirect must be
 * returned to the caller as the original 3xx, and the second server must never
 * receive a request.
 *
 * The cross-host case uses an unused `.invalid` host name (RFC 2606): both
 * mock servers bind to the loopback address, so they share one host and only
 * differ by port.
 */
class SameHostRedirectGuardTest {

    private lateinit var server: MockWebServer
    private lateinit var otherPortServer: MockWebServer
    private lateinit var client: OkHttpClient

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        otherPortServer = MockWebServer().apply { start() }
        client = OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .addInterceptor(SameHostRedirectGuard())
            .build()
    }

    @After
    fun tearDown() {
        server.shutdown()
        otherPortServer.shutdown()
    }

    /** A 3xx pointing at [location], as a server would answer. */
    private fun redirect(code: Int, location: String): MockResponse =
        MockResponse().setResponseCode(code).setHeader("Location", location)

    /**
     * The next request the server received, failing the test after a short
     * wait instead of blocking the build when the guard stopped following.
     */
    private fun MockWebServer.nextRequest(): RecordedRequest =
        takeRequest(5, TimeUnit.SECONDS)
            ?: throw AssertionError("expected a request, none arrived")

    private fun authenticatedRequest(url: okhttp3.HttpUrl): Request =
        Request.Builder()
            .url(url)
            .header("Authorization", Credentials.basic("user", "not-a-secret"))
            .build()

    @Test
    fun `a redirect that stays on the server is followed`() {
        // The usual case: Nextcloud answers 302 from http to https or from a
        // shortened path to the real one, on the same host.
        server.enqueue(redirect(302, "/next"))
        server.enqueue(MockResponse().setResponseCode(200).setBody("final"))

        client.newCall(authenticatedRequest(server.url("/remote.php/dav"))).execute().use {
            assertEquals(200, it.code)
            assertEquals("final", it.body?.string())
        }
        assertEquals(2, server.requestCount)
    }

    @Test
    fun `credentials are sent again when the redirect stays on the server`() {
        // Contract of WebDAV: the followed request must stay authenticated,
        // otherwise every Nextcloud call would fail after a redirect.
        server.enqueue(redirect(302, "/next"))
        server.enqueue(MockResponse().setResponseCode(200))

        client.newCall(authenticatedRequest(server.url("/dav"))).execute().close()

        server.nextRequest()
        val followed = server.nextRequest()
        assertNotNull(followed.getHeader("Authorization"))
        assertEquals(
            Credentials.basic("user", "not-a-secret"),
            followed.getHeader("Authorization")
        )
    }

    @Test
    fun `a redirect to another host is returned to the caller`() {
        server.enqueue(redirect(302, "http://attacker.invalid/steal"))

        client.newCall(authenticatedRequest(server.url("/dav"))).execute().use {
            assertEquals(302, it.code)
            assertEquals("http://attacker.invalid/steal", it.header("Location"))
        }
        // One request only: nothing left this server, so the password did not.
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `a redirect to another port is returned to the caller`() {
        server.enqueue(redirect(302, otherPortServer.url("/steal").toString()))

        client.newCall(authenticatedRequest(server.url("/dav"))).execute().use {
            assertEquals(302, it.code)
        }
        assertEquals(0, otherPortServer.requestCount)
    }

    @Test
    fun `a redirect without a location is returned to the caller`() {
        server.enqueue(MockResponse().setResponseCode(301))

        client.newCall(authenticatedRequest(server.url("/dav"))).execute().use {
            assertEquals(301, it.code)
        }
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `a 303 answer turns the request into a get`() {
        server.enqueue(redirect(303, "/after-upload"))
        server.enqueue(MockResponse().setResponseCode(200))

        val request = Request.Builder()
            .url(server.url("/upload"))
            .post("note body".toRequestBody())
            .build()
        client.newCall(request).execute().close()

        server.nextRequest()
        assertEquals("GET", server.nextRequest().method)
    }

    @Test
    fun `a redirect loop is stopped`() {
        repeat(10) { server.enqueue(redirect(302, "/loop")) }

        val failure = assertThrows(IOException::class.java) {
            client.newCall(Request.Builder().url(server.url("/loop")).build())
                .execute()
                .close()
        }
        assertTrue(failure.message?.contains("redirects") == true)
    }
}
