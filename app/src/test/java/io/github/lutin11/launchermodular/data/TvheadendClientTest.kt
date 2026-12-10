package io.github.lutin11.launchermodular.data

import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What: the channel icons reported by the Tvheadend EPG grid.
 *
 * How: a [MockWebServer] answers `api/epg/events/grid` with two events, one
 * carrying a server-relative `channelIcon` and one an absolute URL; the
 * client is pointed at the server through [parseTvheadendSettings].
 *
 * Expected: the relative icon comes back resolved against the server root,
 * the absolute one unchanged.
 *
 * Why: the grid page shows the logo of every channel; an unresolved
 * `/imagecache/<id>` path would make the icon loader fail on every row.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TvheadendClientTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    /** Two events: one relative icon, one absolute icon, times in seconds. */
    private fun eventsGrid(): String {
        val now = System.currentTimeMillis() / 1000
        return """
            {"totalCount":2,"entries":[
              {"channelUuid":"uuid-une","channelName":"La Une","channelNumber":1,
               "channelIcon":"/imagecache/11","title":"Journal",
               "start":${now + 60},"stop":${now + 3600}},
              {"channelUuid":"uuid-deux","channelName":"Deux",
               "channelIcon":"http://logos.test/deux.png","title":"Film",
               "start":${now + 60},"stop":${now + 3600}}
            ]}
        """.trimIndent()
    }

    @Test
    fun `channel icons come resolved against the server`() {
        server.enqueue(MockResponse().setResponseCode(200).setBody(eventsGrid()))
        val settings = parseTvheadendSettings(server.url("/").toString(), "", "", "40")
        val now = System.currentTimeMillis()

        val guide = runBlocking {
            TvheadendClient(settings!!).guide(now, now + TimeUnit.HOURS.toMillis(6), 40)
        }

        val icons = guide.channels.associate { it.name to it.icon }
        assertEquals(server.url("/imagecache/11").toString(), icons["1 · La Une"])
        assertEquals("http://logos.test/deux.png", icons["Deux"])
    }
}
