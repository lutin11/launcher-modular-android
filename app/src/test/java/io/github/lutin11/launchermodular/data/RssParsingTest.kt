package io.github.lutin11.launchermodular.data

import java.io.File
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Tests the feed page: RSS 2.0 and Atom parsing, link resolution, publication
 * dates, the answer guards of the request, and the article cache.
 *
 * Parsing is called directly, and the request path is driven through
 * [fetchArticles] against [MockWebServer]. Documents are assembled so that the
 * XML declaration stays in the first column: the platform parser refuses it
 * anywhere else, which is also why real feeds are accepted.
 *
 * This is the code that decides what the user sees as "news": a link that is
 * not resolved is an article that cannot be opened, and a date that is not
 * understood drops the article out of the sorted list.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RssParsingTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private companion object {
        const val DECLARATION = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"

        /** A document whose declaration is in the first column. */
        fun xml(body: String): String = DECLARATION + "\n" + body.trimIndent()
    }

    private fun feedAt(path: String, title: String = ""): RssFeed =
        RssFeed(id = "feed-1", url = server.url(path).toString(), title = title)

    private fun rss(items: String, channelTitle: String = "Mon flux"): String =
        xml(
            """
            <rss version="2.0">
              <channel>
                <title>$channelTitle</title>
                <link>https://blog.example.org/</link>
                $items
              </channel>
            </rss>
            """
        )

    @Test
    fun `an rss item yields its title its link and its publication date`() {
        val articles = parseFeed(
            rss(
                """
                <item>
                  <title>Bonne nouvelle</title>
                  <link>https://blog.example.org/nouvelle</link>
                  <pubDate>Tue, 08 Dec 2026 10:00:00 GMT</pubDate>
                </item>
                """
            ),
            RssFeed(id = "f", url = "https://blog.example.org/feed")
        )

        assertEquals(1, articles.size)
        assertEquals("Bonne nouvelle", articles.first().title)
        assertEquals("https://blog.example.org/nouvelle", articles.first().link)
        assertEquals(
            java.time.Instant.parse("2026-12-08T10:00:00Z").toEpochMilli(),
            articles.first().date
        )
        assertEquals("Mon flux", articles.first().feedTitle)
    }

    @Test
    fun `the domain stands in when neither the feed nor the channel is titled`() {
        val document = xml(
            """
            <rss version="2.0">
              <channel>
                <item><title>Sans titre de flux</title></item>
              </channel>
            </rss>
            """
        )

        val articles = parseFeed(
            document,
            RssFeed(id = "f", url = "https://blog.example.org/feed")
        )

        assertEquals("blog.example.org", articles.first().feedTitle)
    }

    @Test
    fun `an atom entry uses its href link and its updated date`() {
        val document = xml(
            """
            <feed xmlns="http://www.w3.org/2005/Atom">
              <title>Journal en Atom</title>
              <entry>
                <title>Note du jour</title>
                <link rel="alternate" href="/notes/du-jour"/>
                <updated>2026-12-08T11:00:00+02:00</updated>
              </entry>
            </feed>
            """
        )

        val articles = parseFeed(
            document,
            RssFeed(id = "f", url = "https://journal.example.org/atom")
        )

        assertEquals(1, articles.size)
        assertEquals("Note du jour", articles.first().title)
        assertEquals("https://journal.example.org/notes/du-jour", articles.first().link)
        assertEquals(
            java.time.Instant.parse("2026-12-08T09:00:00Z").toEpochMilli(),
            articles.first().date
        )
        assertEquals("Journal en Atom", articles.first().feedTitle)
    }

    @Test
    fun `the alternate link of an entry wins over a self link`() {
        // Feeds often announce themselves first; the address the reader opens
        // is the alternate one, whatever the order of the two elements.
        val document = xml(
            """
            <feed>
              <title>Deux liens</title>
              <entry>
                <title>Choix du lien</title>
                <link rel="self" href="https://journal.example.org/atom/1"/>
                <link rel="alternate" href="https://journal.example.org/article/1"/>
              </entry>
            </feed>
            """
        )

        val articles = parseFeed(
            document,
            RssFeed(id = "f", url = "https://journal.example.org/atom")
        )

        assertEquals("https://journal.example.org/article/1", articles.first().link)
    }

    @Test
    fun `the first alternate link is kept and a self link only stands alone`() {
        val document = xml(
            """
            <feed>
              <title>Liens en desordre</title>
              <entry>
                <title>Deux alternate</title>
                <link rel="alternate" href="https://journal.example.org/premier"/>
                <link rel="enclosure" href="https://journal.example.org/fichier.mp3"/>
                <link rel="alternate" href="https://journal.example.org/second"/>
              </entry>
              <entry>
                <title>Un seul lien self</title>
                <link rel="self" href="https://journal.example.org/atom/2"/>
              </entry>
            </feed>
            """
        )

        val articles = parseFeed(
            document,
            RssFeed(id = "f", url = "https://journal.example.org/atom")
        )

        assertEquals("https://journal.example.org/premier", articles.first().link)
        // Nothing better than the self address: it is better than nothing.
        assertEquals("https://journal.example.org/atom/2", articles.last().link)
    }

    @Test
    fun `links are resolved against the feed address`() {
        val base = "https://blog.example.org/rss/feed.xml"

        assertEquals("https://blog.example.org/article/7", resolveLink("/article/7", base))
        assertEquals("https://blog.example.org/rss/sous/article", resolveLink("sous/article", base))
        assertEquals("http://blog.example.org/a", resolveLink("http://blog.example.org/a", base))
        assertEquals("https://blog.example.org/rss/a?x=1#y", resolveLink("a?x=1#y", base))
        assertEquals("", resolveLink(null, base))
        assertEquals("", resolveLink("   ", base))
    }

    @Test
    fun `a protocol relative link borrows the feed scheme`() {
        assertEquals(
            "https://cdn.example.org/image.png",
            resolveLink("//cdn.example.org/image.png", "https://blog.example.org/feed")
        )
    }

    @Test
    fun `the domain of a feed address drops the scheme and the path`() {
        assertEquals("blog.example.org", domainOf("https://blog.example.org/rss?x=1"))
        assertEquals("localhost", domainOf("http://localhost:8080/feed"))
        assertEquals("pas une url", domainOf("pas une url"))
    }

    @Test
    fun `an item without title and without link is dropped`() {
        val articles = parseFeed(
            rss(
                """
                <item><description>Rien d'ouvert</description></item>
                <item><title>Un titre suffit</title></item>
                <item><link>https://blog.example.org/lien-seul</link></item>
                """
            ),
            RssFeed(id = "f", url = "https://blog.example.org/feed")
        )

        assertEquals(2, articles.size)
        assertEquals("", articles.first().link)
        assertEquals("https://blog.example.org/lien-seul", articles.last().link)
        assertEquals("", articles.last().title)
    }

    @Test
    fun `a title nested deeper than the item is not taken for its title`() {
        val articles = parseFeed(
            rss(
                """
                <item>
                  <source><title>Autre site</title></source>
                  <title>Le vrai titre</title>
                  <link>https://blog.example.org/un</link>
                </item>
                """
            ),
            RssFeed(id = "f", url = "https://blog.example.org/feed")
        )

        assertEquals("Le vrai titre", articles.first().title)
    }

    @Test
    fun `the channel image title does not replace the channel title`() {
        val document = xml(
            """
            <rss version="2.0">
              <channel>
                <title>Flux principal</title>
                <image><title>Logo du flux</title></image>
                <item><title>Article</title><link>https://blog.example.org/a</link></item>
              </channel>
            </rss>
            """
        )

        val articles = parseFeed(document, RssFeed(id = "f", url = "https://blog.example.org/feed"))

        assertEquals("Flux principal", articles.first().feedTitle)
    }

    @Test
    fun `publication dates are read in the four usual formats`() {
        val expected = java.time.Instant.parse("2026-12-08T10:00:00Z").toEpochMilli()

        assertEquals(expected, parseFeedDate("Tue, 08 Dec 2026 10:00:00 GMT"))
        assertEquals(expected, parseFeedDate("Tue, 08 Dec 2026 11:00:00 +0100"))
        assertEquals(expected, parseFeedDate("2026-12-08T10:00:00Z"))
        assertEquals(expected, parseFeedDate("2026-12-08T11:00:00.000+01:00"))
    }

    @Test
    fun `an unreadable publication date leaves the article undated`() {
        assertEquals(0L, parseFeedDate("pas une date"))
        assertEquals(0L, parseFeedDate(""))
        // No time of day: the formats all require one.
        assertEquals(0L, parseFeedDate("2026-12-08"))
    }

    @Test
    fun `a namespaced date is read as the item date`() {
        // Tag names are compared without their prefix, which is what lets
        // dc:date and pr:validation dates work in real feeds.
        val articles = parseFeed(
            rss(
                """
                <item>
                  <title>Article daté en dc</title>
                  <link>https://blog.example.org/dc</link>
                  <dc:date xmlns:dc="http://purl.org/dc/elements/1.1/">2026-12-08T10:00:00Z</dc:date>
                </item>
                """
            ),
            RssFeed(id = "f", url = "https://blog.example.org/feed")
        )

        assertEquals(
            java.time.Instant.parse("2026-12-08T10:00:00Z").toEpochMilli(),
            articles.first().date
        )
    }

    @Test
    fun `a date written on its own line is understood`() {
        // Editors indent the value; the whitespace around it is dropped before
        // the formats are tried.
        val articles = parseFeed(
            rss(
                """
                <item>
                  <title>Article mal formatte</title>
                  <link>https://blog.example.org/blanc</link>
                  <pubDate>
                    Tue, 08 Dec 2026 10:00:00 GMT
                  </pubDate>
                </item>
                """
            ),
            RssFeed(id = "f", url = "https://blog.example.org/feed")
        )

        assertEquals(
            java.time.Instant.parse("2026-12-08T10:00:00Z").toEpochMilli(),
            articles.first().date
        )
    }

    @Test
    fun `several items keep the document order`() {
        val articles = parseFeed(
            rss(
                """
                <item><title>Un</title><link>https://blog.example.org/1</link></item>
                <item><title>Deux</title><link>https://blog.example.org/2</link></item>
                <item><title>Trois</title><link>https://blog.example.org/3</link></item>
                """
            ),
            RssFeed(id = "f", url = "https://blog.example.org/feed")
        )

        assertEquals(listOf("Un", "Deux", "Trois"), articles.map { it.title })
    }

    @Test
    fun `the request names the app and parses the answer`() {
        server.enqueue(MockResponse().setResponseCode(200).setBody(rss(
            "<item><title>Reponse en ligne</title>" +
                "<link>https://blog.example.org/a</link></item>"
        )))

        val articles = fetchArticles(OkHttpClient(), feedAt("/feed.xml"))

        assertEquals(listOf("Reponse en ligne"), articles.map { it.title })
        val recorded = server.takeRequest()
        assertEquals("LauncherModular-Android", recorded.getHeader("User-Agent"))
        assertEquals("/feed.xml", recorded.path)
    }

    @Test
    fun `an http error is reported with its code`() {
        server.enqueue(MockResponse().setResponseCode(404).setBody("introuvable"))

        val failure = assertThrows(IllegalStateException::class.java) {
            fetchArticles(OkHttpClient(), feedAt("/missing.xml"))
        }

        assertEquals("HTTP 404", failure.message)
    }

    @Test
    fun `an html answer is refused as not a feed`() {
        server.enqueue(
            MockResponse().setResponseCode(200)
                .setBody("<!DOCTYPE html><html><body>Page web</body></html>")
        )

        // A web page has no <item>: reading it would leave the page saying
        // "no articles" instead of reporting the feed as broken.
        val failure = assertThrows(IllegalStateException::class.java) {
            fetchArticles(OkHttpClient(), feedAt("/page.html"))
        }

        assertEquals("Not a feed", failure.message)
    }

    @Test
    fun `a feed larger than two megabytes is refused`() {
        val padding = "x".repeat(2_000_001)
        server.enqueue(MockResponse().setResponseCode(200).setBody(padding))

        val failure = assertThrows(IllegalStateException::class.java) {
            fetchArticles(OkHttpClient(), feedAt("/huge.xml"))
        }

        assertEquals("Feed too large", failure.message)
    }

    @Test
    fun `articles round trip through the cache with their feed list`() {
        val store = RssStore(RuntimeEnvironment.getApplication())
        store.clearArticles()
        val urls = setOf("https://blog.example.org/feed", "https://journal.example.org/atom")
        val articles = listOf(
            RssArticle("Un", "https://blog.example.org/1", "Mon flux", 1_700_000_000_000L),
            RssArticle("Deux", "", "Journal en Atom", 0L)
        )

        store.saveArticles(urls, articles)

        val cached = store.loadArticles(urls)
        assertEquals(articles, cached)
        store.clearArticles()
    }

    @Test
    fun `a cache written for another feed list is ignored`() {
        val store = RssStore(RuntimeEnvironment.getApplication())
        store.clearArticles()
        store.saveArticles(
            setOf("https://blog.example.org/feed"),
            listOf(RssArticle("Un", "https://blog.example.org/1", "Mon flux", 1L))
        )

        assertNull(store.loadArticles(setOf("https://blog.example.org/autre")))
        store.clearArticles()
    }

    @Test
    fun `no article cache yet gives no cached articles`() {
        val store = RssStore(RuntimeEnvironment.getApplication())
        store.clearArticles()

        assertNull(store.loadArticles(setOf("https://blog.example.org/feed")))
    }

    @Test
    fun `a cache of another version is ignored`() {
        val context = RuntimeEnvironment.getApplication()
        val store = RssStore(context)
        store.clearArticles()
        File(context.filesDir, "rss_articles.json").writeText(
            """{"version":2,"feeds":["https://blog.example.org/feed"],"articles":[]}"""
        )

        assertNull(store.loadArticles(setOf("https://blog.example.org/feed")))
        store.clearArticles()
    }

    @Test
    fun `a damaged article cache gives no cached articles`() {
        val context = RuntimeEnvironment.getApplication()
        val store = RssStore(context)
        store.clearArticles()
        File(context.filesDir, "rss_articles.json").writeText("{ ce n'est pas du json")

        assertNull(store.loadArticles(setOf("https://blog.example.org/feed")))
        store.clearArticles()
    }

    @Test
    fun `the feed list round trips and an empty list is not an error`() {
        val store = RssStore(RuntimeEnvironment.getApplication())
        val feeds = listOf(
            RssFeed("id-1", "https://blog.example.org/feed", "Mon flux"),
            RssFeed("id-2", "https://journal.example.org/atom", "")
        )

        store.save(feeds)
        assertEquals(feeds, store.load())

        store.save(emptyList())
        assertEquals(emptyList<RssFeed>(), store.load())
    }
}
