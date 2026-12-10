package io.github.lutin11.launchermodular.data

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * What: the RSS fetch orchestration extracted from the page (P1-2) — merging
 * several feeds, the partial-failure rules and the article cache.
 *
 * How: [MockWebServer] with a path-based dispatcher (the repository fetches
 * its feeds concurrently, so an ordered queue could not promise which feed
 * gets which body) and a real [RssStore] on the Robolectric context.
 *
 * Expected: answered feeds are merged newest first and cached; a failing
 * feed only raises the failure count; when every feed fails no articles come
 * back and nothing is cached.
 *
 * Why: the composable held these rules; pinning them at the repository is
 * what makes the page migratable to a ViewModel without a device.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RssRepositoryTest {

    private lateinit var server: MockWebServer
    private lateinit var store: RssStore
    private lateinit var repository: RssRepository

    private val alphaFeed: RssFeed
        get() = RssFeed(id = "id-alpha", url = server.url("/alpha.xml").toString())
    private val betaFeed: RssFeed
        get() = RssFeed(id = "id-beta", url = server.url("/beta.xml").toString())

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        store = RssStore(RuntimeEnvironment.getApplication())
        repository = RssRepository(store, OkHttpClient())
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    /** One-item RSS document; the dates differ so the merge order is visible. */
    private fun document(title: String, link: String, pubDate: String): String =
        """
        <rss version="2.0"><channel>
            <title>Test channel</title>
            <item>
                <title>$title</title>
                <link>$link</link>
                <pubDate>$pubDate</pubDate>
            </item>
        </channel></rss>
        """.trimIndent()

    private fun serve(alpha: MockResponse, beta: MockResponse) {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                when (request.path) {
                    "/alpha.xml" -> alpha
                    "/beta.xml" -> beta
                    else -> MockResponse().setResponseCode(404)
                }
        }
    }

    @Test
    fun `fetch merges feeds newest first and caches the result`() {
        serve(
            MockResponse().setBody(
                document(
                    "Newest alpha item",
                    "https://alpha.example.org/newest",
                    "Fri, 02 Feb 2024 08:00:00 GMT"
                )
            ),
            MockResponse().setBody(
                document(
                    "Older beta item",
                    "https://beta.example.org/older",
                    "Thu, 01 Feb 2024 08:00:00 GMT"
                )
            )
        )
        val feeds = listOf(alphaFeed, betaFeed)
        val result = runBlocking { repository.fetch(feeds) }
        assertEquals(0, result.failures)
        assertEquals(2, result.total)
        assertEquals(
            listOf("Newest alpha item", "Older beta item"),
            result.articles?.map { it.title }
        )
        assertEquals(result.articles, repository.loadCachedArticles(feeds))
    }

    @Test
    fun `a failing feed keeps the articles of the other feeds`() {
        serve(
            MockResponse().setBody(
                document(
                    "Answered item",
                    "https://alpha.example.org/answered",
                    "Fri, 02 Feb 2024 08:00:00 GMT"
                )
            ),
            MockResponse().setResponseCode(500)
        )
        val result = runBlocking { repository.fetch(listOf(alphaFeed, betaFeed)) }
        assertEquals(1, result.failures)
        assertEquals(2, result.total)
        assertEquals(listOf("Answered item"), result.articles?.map { it.title })
    }

    @Test
    fun `every feed failing returns nothing and caches nothing`() {
        serve(
            MockResponse().setResponseCode(500),
            MockResponse().setResponseCode(404)
        )
        val feeds = listOf(alphaFeed, betaFeed)
        val result = runBlocking { repository.fetch(feeds) }
        assertEquals(2, result.failures)
        assertEquals(2, result.total)
        assertNull(result.articles)
        assertNull(repository.loadCachedArticles(feeds))
    }
}
