package io.github.lutin11.launchermodular.data

import android.content.Context
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import io.github.lutin11.launchermodular.ui.message

/**
 * Tests the XMLTV guide: channel list, programme selection, the cached-file
 * pruning, and the accepted source encodings.
 *
 * The repository is driven through its public API against a small XMLTV
 * document served by [MockWebServer] (or written straight into the cache
 * file). Programme times are built from the current time because `refresh`
 * keeps one past day and four future days.
 *
 * The TV guide is the only feature downloading a document of several hundred
 * megabytes, and a wrong date or a lost channel makes the whole page empty:
 * these cases lock the parsing contract, the size guards and the "the reduced
 * cache still reads back" rule.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class XmltvParsingTest {

    private lateinit var context: Context
    private lateinit var store: TvGuideStore
    private lateinit var repository: TvGuideRepository
    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        store = TvGuideStore(context)
        repository = TvGuideRepository(context)
        // Each case starts without a cached source, whatever ran before.
        store.clearRawSource()
        store.clearProgrammes()
        server = MockWebServer().apply { start() }
    }

    @After
    fun tearDown() {
        server.shutdown()
        store.clearRawSource()
        store.clearProgrammes()
    }

    /** XMLTV timestamp with an explicit offset, as guides usually send one. */
    private fun xmltvTime(millis: Long, offsetHours: Int = 1): String {
        val local = Instant.ofEpochMilli(millis)
            .atOffset(ZoneOffset.ofHours(offsetHours))
            .format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
        val sign = if (offsetHours < 0) "-" else "+"
        return "$local $sign${"%02d".format(kotlin.math.abs(offsetHours))}00"
    }

    /**
     * One <programme> element. Lines are joined explicitly: a trimIndent() on
     * a template that interpolates several lines would indent the XML
     * declaration of the whole document, and the platform parser refuses a
     * declaration that is not at the very first column.
     */
    private fun programme(
        channelId: String,
        start: Long,
        stop: Long,
        title: String = "Journal $channelId",
        extra: String = ""
    ): String =
        "<programme start=\"${xmltvTime(start)}\" stop=\"${xmltvTime(stop)}\"" +
            " channel=\"$channelId\">\n" +
            "  <title>$title</title>\n" +
            "  $extra\n" +
            "</programme>"

    /**
     * A guide with the same four channels: one clean, one whose name needs
     * trimming, one duplicated, one without a name (the app falls back to the
     * id), followed by the given programmes.
     */
    private fun guide(source: String): String =
        "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" +
            "<tv generator-info-name=\"test\">\n" +
            "  <channel id=\"une.fr\"><display-name>UNE</display-name>" +
            "<icon src=\"gone.png\"/></channel>\n" +
            "  <channel id=\"deux.fr\"><display-name>  DEUX  </display-name></channel>\n" +
            "  <channel id=\"deux.fr\"><display-name>doublon</display-name></channel>\n" +
            "  <channel id=\"trois.fr\"></channel>\n" +
            "$source\n" +
            "</tv>\n"

    /** Writes an XMLTV source into the cache without a download, and marks its URL. */
    private fun seedCache(content: String, url: String = "http://guide.test/tv.xml") =
        seedBinary(content.toByteArray(), url)

    /** Same, for a source stored compressed (gzip or zip), which is common. */
    private fun seedBinary(content: ByteArray, url: String = "http://guide.test/tv.xml") {
        store.rawFile().writeBytes(content)
        store.markRawSource(url)
    }

    @Test
    fun `channels are listed from the served document`() {
        val now = System.currentTimeMillis()
        val document = guide(
            programme("une.fr", now, now + TimeUnit.HOURS.toMillis(1))
        )
        server.enqueue(MockResponse().setResponseCode(200).setBody(document))

        val channels = runBlocking {
            repository.downloadChannels(server.url("/tv.xml").toString())
        }

        assertEquals(
            listOf("une.fr", "deux.fr", "trois.fr"),
            channels.map { it.id }
        )
        assertEquals(listOf("UNE", "DEUX", "trois.fr"), channels.map { it.name })
        // The source gives a server-relative logo path: it comes back
        // resolved, channels without an icon carry an empty string.
        assertEquals(
            listOf(server.url("/gone.png").toString(), "", ""),
            channels.map { it.icon }
        )
    }

    @Test
    fun `an html answer is refused before it is stored`() {
        server.enqueue(
            MockResponse().setResponseCode(200)
                .setBody("<!DOCTYPE html><html><body>Guide introuvable</body></html>")
        )

        val failure = assertThrows(Exception::class.java) {
            runBlocking {
                repository.downloadChannels(server.url("/tv.xml").toString())
            }
        }
        assertTrue(failure.message?.contains("Not XMLTV") == true)
    }

    @Test
    fun `programmes keep the selection and the five day window`() {
        val now = System.currentTimeMillis()
        val hour = TimeUnit.HOURS.toMillis(1)
        val day = TimeUnit.DAYS.toMillis(1)
        val document = guide(
            listOf(
                programme("une.fr", now - 2 * hour, now - hour),
                programme("une.fr", now + hour, now + 2 * hour),
                // Past the four kept days.
                programme("une.fr", now + 10 * day, now + 10 * day + hour),
                // Before the one kept past day.
                programme("une.fr", now - 10 * day, now - 10 * day + hour),
                // Not selected.
                programme("deux.fr", now + hour, now + 2 * hour)
            ).joinToString("\n")
        )
        seedBinary(document.toByteArray())

        val programmes = runBlocking {
            repository.refresh(
                url = "http://guide.test/tv.xml",
                selectedChannelIds = setOf("une.fr"),
                forceDownload = false
            )
        }

        assertEquals(2, programmes.size)
        assertTrue(programmes.all { it.channelId == "une.fr" })
        assertTrue(programmes.all { it.title.isNotBlank() })
    }

    @Test
    fun `a programme without an end time lasts half an hour`() {
        val now = System.currentTimeMillis()
        val document = guide(
            """
            <programme start="${xmltvTime(now)}" stop="${xmltvTime(now)}" channel="une.fr">
              <title>Sans fin</title>
            </programme>
            """.trimIndent()
        )
        seedBinary(document.toByteArray())

        val programmes = runBlocking {
            repository.refresh("http://guide.test/tv.xml", setOf("une.fr"), false)
        }

        assertEquals(1, programmes.size)
        assertEquals(
            TimeUnit.MINUTES.toMillis(30),
            programmes.first().stop - programmes.first().start
        )
    }

    @Test
    fun `titles, descriptions and categories are trimmed and capped`() {
        val now = System.currentTimeMillis()
        val long = "x".repeat(700)
        val document = guide(
            programme(
                channelId = "une.fr",
                start = now,
                stop = now + TimeUnit.HOURS.toMillis(1),
                title = "  Titre  ",
                extra = """
                    <sub-title>  Sous-titre  </sub-title>
                    <desc>$long</desc>
                    <category>  Info  </category>
                """.trimIndent()
            )
        )
        seedBinary(document.toByteArray())

        val programme = runBlocking {
            repository.refresh("http://guide.test/tv.xml", setOf("une.fr"), false)
        }.first()

        assertEquals("Titre", programme.title)
        assertEquals("Sous-titre", programme.subtitle)
        assertEquals("Info", programme.category)
        assertEquals(600, programme.description.length)
    }

    @Test
    fun `a programme without a title is dropped`() {
        val now = System.currentTimeMillis()
        val document = guide(
            """
            <programme start="${xmltvTime(now)}" stop="${xmltvTime(now + 3600000)}" channel="une.fr">
              <desc>Pas de titre</desc>
            </programme>
            """.trimIndent()
        )
        seedBinary(document.toByteArray())

        val programmes = runBlocking {
            repository.refresh("http://guide.test/tv.xml", setOf("une.fr"), false)
        }
        assertTrue(programmes.isEmpty())
    }

    @Test
    fun `the same instant in two offsets gives the same programme time`() {
        // One instant written as 12:00 +0200 and as 05:00 -0500 must land on
        // the same millisecond, and a naive read would shift it by hours.
        val instant = System.currentTimeMillis()
        val document = guide(
            listOf(
                """
                <programme start="${xmltvTime(instant, 2)}" stop="${xmltvTime(instant + 3600000, 2)}" channel="une.fr">
                  <title>Est</title>
                </programme>
                """.trimIndent(),
                """
                <programme start="${xmltvTime(instant, -5)}" stop="${xmltvTime(instant + 3600000, -5)}" channel="une.fr">
                  <title>Ouest</title>
                </programme>
                """.trimIndent()
            ).joinToString("\n")
        )
        seedBinary(document.toByteArray())

        val programmes = runBlocking {
            repository.refresh("http://guide.test/tv.xml", setOf("une.fr"), false)
        }

        assertEquals(2, programmes.size)
        val starts = programmes.map { it.start }.distinct()
        assertEquals(1, starts.size)
        assertEquals(3600000L, programmes.first().stop - programmes.first().start)
    }

    @Test
    fun `a gzipped source is read transparently`() {
        val now = System.currentTimeMillis()
        val document = guide(programme("une.fr", now, now + 3600000))
        val gzipped = ByteArrayOutputStream().use { bytes ->
            GZIPOutputStream(bytes).use { it.write(document.toByteArray()) }
            bytes.toByteArray()
        }
        seedBinary(gzipped)

        val programmes = runBlocking {
            repository.refresh("http://guide.test/tv.xml", setOf("une.fr"), false)
        }
        assertEquals(1, programmes.size)
    }

    @Test
    fun `a zipped source is read from its first xml entry`() {
        val now = System.currentTimeMillis()
        val document = guide(programme("une.fr", now, now + 3600000))
        val zipped = ByteArrayOutputStream().use { bytes ->
            ZipOutputStream(bytes).use { archive ->
                archive.putNextEntry(ZipEntry("readme.txt"))
                archive.write("ignorer ce fichier".toByteArray())
                archive.closeEntry()
                archive.putNextEntry(ZipEntry("tv.xml"))
                archive.write(document.toByteArray())
                archive.closeEntry()
            }
            bytes.toByteArray()
        }
        seedBinary(zipped)

        val programmes = runBlocking {
            repository.refresh("http://guide.test/tv.xml", setOf("une.fr"), false)
        }
        assertEquals(1, programmes.size)
    }

    @Test
    fun `the cache is pruned to the selection and keeps reading back`() {
        val now = System.currentTimeMillis()
        val document = guide(
            listOf(
                programme("une.fr", now, now + 3600000),
                programme("deux.fr", now + 7200000, now + 10800000),
                programme("trois.fr", now + 7200000, now + 10800000)
            ).joinToString("\n")
        )
        seedBinary(document.toByteArray())
        val fullSize = store.rawFile().length()

        val saved = runBlocking { repository.pruneCache(setOf("une.fr")) }

        assertNotNull(saved)
        assertEquals(setOf("une.fr"), store.rawKeptChannels())
        assertTrue(store.rawFile().length() < fullSize)

        // The reduced file must still give the programmes of the selection.
        val programmes = runBlocking {
            repository.refresh("http://guide.test/tv.xml", setOf("une.fr"), false)
        }
        assertEquals(1, programmes.size)
        assertEquals("une.fr", programmes.first().channelId)
    }

    /**
     * What: the channel logo survives the reduction of the cached source.
     *
     * How: prune a seeded guide whose first channel carries a logo down to
     * that channel, then read the gzip text of the reduced file.
     *
     * Expected: the kept channel element still has an `icon src`, already
     * resolved against the source URL that was seeded.
     *
     * Why: the grid shows the logo; dropping it during the reduction would
     * silently remove icons as soon as the cache is trimmed.
     */
    @Test
    fun `the pruned cache keeps the channel logo`() {
        val now = System.currentTimeMillis()
        seedCache(guide(programme("une.fr", now, now + 3600000)))

        runBlocking { repository.pruneCache(setOf("une.fr")) }

        val reduced = GZIPInputStream(FileInputStream(store.rawFile())).use {
            it.readBytes().toString(Charsets.UTF_8)
        }
        assertTrue(reduced.contains("une.fr"))
        assertTrue(reduced.contains("http://guide.test/gone.png"))
    }

    @Test
    fun `pruning an already trimmed cache does nothing`() {
        val now = System.currentTimeMillis()
        seedCache(guide(programme("une.fr", now, now + 3600000)))
        runBlocking { repository.pruneCache(setOf("une.fr")) }
        val sizeAfterFirstPrune = store.rawFile().length()

        val second = runBlocking { repository.pruneCache(setOf("une.fr")) }

        assertNull(second)
        assertEquals(sizeAfterFirstPrune, store.rawFile().length())
    }

    @Test
    fun `a missing cache cannot be pruned`() {
        val pruned = runBlocking { repository.pruneCache(setOf("une.fr")) }
        assertNull(pruned)
    }

    @Test
    fun `an empty selection never touches the cache`() {
        val now = System.currentTimeMillis()
        seedCache(guide(programme("une.fr", now, now + 3600000)))
        val sizeBefore = store.rawFile().length()

        val pruned = runBlocking { repository.pruneCache(emptySet()) }

        assertNull(pruned)
        assertNull(store.rawKeptChannels())
        assertEquals(sizeBefore, store.rawFile().length())
    }

    @Test
    fun `a selection the cache does not hold forces a new download`() {
        val now = System.currentTimeMillis()
        seedCache(guide(programme("une.fr", now, now + 3600000)))
        store.markRawKept(setOf("une.fr"))

        server.enqueue(MockResponse().setResponseCode(200).setBody(guide(
            programme("deux.fr", now, now + 3600000)
        )))
        val programmes = runBlocking {
            repository.refresh(
                server.url("/tv.xml").toString(),
                setOf("deux.fr"),
                forceDownload = false
            )
        }

        // The cached file only knew "une.fr": the source had to be fetched.
        assertEquals(1, server.requestCount)
        assertEquals(listOf("deux.fr"), programmes.map { it.channelId })
    }

    @Test
    fun `the downloaded source is stored once and reused`() {
        val now = System.currentTimeMillis()
        val document = guide(programme("une.fr", now, now + 3600000))
        server.enqueue(MockResponse().setResponseCode(200).setBody(document))
        val url = server.url("/tv.xml").toString()

        val first = runBlocking { repository.refresh(url, setOf("une.fr"), false) }
        val second = runBlocking { repository.refresh(url, setOf("une.fr"), false) }

        assertEquals(1, first.size)
        assertEquals(1, second.size)
        assertEquals(1, server.requestCount)
        assertEquals(url, store.rawSourceUrl())
        assertTrue(File(store.rawFile().path).isFile)
    }
}
