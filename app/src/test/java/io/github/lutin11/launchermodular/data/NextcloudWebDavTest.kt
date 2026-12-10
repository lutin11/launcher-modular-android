package io.github.lutin11.launchermodular.data

import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
 * Tests the Nextcloud conversations: the WebDAV file listing, the CalDAV
 * calendar and event queries, the ICS reader, and the Notes synchronisation.
 *
 * Everything is driven against [MockWebServer], so the HTTP verbs, the Depth
 * headers, the multistatus bodies and the ICS documents are the real ones.
 * Times are given as GMT strings: the answers do not depend on the machine's
 * zone. The password is a test-only value and never leaves the process.
 *
 * These paths are where a wrong answer is silently turned into an empty page:
 * the failure kinds (authentication, missing, parse, network) are what the
 * settings screen shows to the user.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NextcloudWebDavTest {

    private lateinit var server: MockWebServer

    private val baseTime = Instant.parse("2026-12-08T10:00:00Z").toEpochMilli()

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private companion object {
        const val DECLARATION = "<?xml version=\"1.0\" encoding=\"utf-8\"?>"

        /** A multistatus document, declaration in the first column. */
        fun multistatus(responses: String): String =
            DECLARATION + "\n<d:multistatus xmlns:d=\"DAV:\" " +
                "xmlns:c=\"urn:ietf:params:xml:ns:caldav\">\n" + responses + "\n</d:multistatus>"

        fun response(href: String, properties: String): String =
            "  <d:response>\n    <d:href>$href</d:href>\n" +
                "    <d:propstat>\n      <d:prop>\n$properties\n      </d:prop>\n" +
                "    </d:propstat>\n  </d:response>"
    }

    private fun account(url: String = server.url("/").toString()) =
        NextcloudAccount(url = url, user = "alice", password = "mot-de-passe")

    // ----- WebDAV file listing -------------------------------------------

    @Test
    fun `a dav path is normalised to a rooted path`() {
        assertEquals("/", normalizeDavPath(""))
        assertEquals("/", normalizeDavPath("//"))
        assertEquals("/Documents", normalizeDavPath("Documents"))
        assertEquals("/Documents", normalizeDavPath("/Documents/"))
        assertEquals("/Photos", normalizeDavPath("/Photos/../Photos"))
        assertEquals("/", normalizeDavPath("/Photos/.."))
        assertEquals("/A/B", normalizeDavPath("\\A\\B"))
        assertEquals("/B", normalizeDavPath("/A/../B"))
        assertEquals("/", normalizeDavPath("/A/../../B/.."))
    }

    @Test
    fun `a listing gives folders first then names without the current folder`() {
        server.enqueue(
            MockResponse().setResponseCode(207).setBody(
                multistatus(
                    response("/remote.php/dav/files/alice/Documents/", "<d:resourcetype><d:collection/></d:resourcetype>") +
                        "\n" +
                        response(
                            "/remote.php/dav/files/alice/Documents/Note%20de%20service.md",
                            "<d:resourcetype/><d:getcontentlength>128</d:getcontentlength>"
                        ) +
                        "\n" +
                        response(
                            "/remote.php/dav/files/alice/Documents/Archives/",
                            "<d:resourcetype><d:collection/></d:resourcetype>"
                        ) +
                        "\n" +
                        response(
                            "/remote.php/dav/files/alice/Documents/beta.txt",
                            "<d:resourcetype/><d:getcontentlength>not-a-number</d:getcontentlength>"
                        )
                )
            )
        )

        val result = NextcloudFoldersClient(account(), "/Documents").list("/Documents")

        assertNull(result.failure)
        // Folders first, then names compared without regard to case.
        assertEquals(
            listOf("Archives", "beta.txt", "Note de service.md"),
            result.entries.map { it.name }
        )
        assertEquals(listOf(true, false, false), result.entries.map { it.isFolder })
        assertEquals(
            listOf("/Documents/Archives", "/Documents/beta.txt", "/Documents/Note de service.md"),
            result.entries.map { it.path }
        )
        assertEquals(0L, result.entries[1].size)
        assertEquals(128L, result.entries[2].size)
        // An unparsable length is not an error, it is simply unknown.
    }

    @Test
    fun `a listing asks for one level with basic credentials`() {
        server.enqueue(MockResponse().setResponseCode(207).setBody(multistatus("")))

        NextcloudFoldersClient(account(), "/").list("/Documents 2026")

        val recorded = server.takeRequest()
        assertEquals("PROPFIND", recorded.method)
        assertEquals("1", recorded.getHeader("Depth"))
        assertEquals("LauncherModular-Android", recorded.getHeader("User-Agent"))
        assertTrue(recorded.getHeader("Authorization").orEmpty().startsWith("Basic "))
        assertEquals("/remote.php/dav/files/alice/Documents%202026/", recorded.requestUrl?.encodedPath)
    }

    @Test
    fun `a listing reports the kind of failure behind each status`() {
        val failures = listOf(
            401 to FoldersFailure.AUTHENTICATION,
            403 to FoldersFailure.AUTHENTICATION,
            404 to FoldersFailure.NOT_FOUND,
            500 to FoldersFailure.HTTP
        )
        failures.forEach { (code, expected) ->
            server.enqueue(MockResponse().setResponseCode(code))

            val result = NextcloudFoldersClient(account(), "/").list("/Documents")

            assertEquals(expected, result.failure)
            assertEquals(code, result.httpCode)
            assertTrue(result.entries.isEmpty())
        }
    }

    @Test
    fun `a multistatus that cannot be read is a parse failure`() {
        server.enqueue(MockResponse().setResponseCode(207).setBody("<d:multistatus"))

        val result = NextcloudFoldersClient(account(), "/").list("/Documents")

        assertEquals(FoldersFailure.PARSE, result.failure)
    }

    @Test
    fun `an unreachable server is a network failure`() {
        val closed = MockWebServer().apply { start() }
        val url = closed.url("/").toString()
        closed.shutdown()

        val result = NextcloudFoldersClient(account(url), "/").list("/Documents")

        assertEquals(FoldersFailure.NETWORK, result.failure)
    }

    @Test
    fun `an incomplete account never reaches the network`() {
        val result = NextcloudFoldersClient(
            NextcloudAccount(url = server.url("/").toString(), user = "alice", password = ""),
            "/"
        ).list("/Documents")

        assertEquals(FoldersFailure.CONFIGURATION, result.failure)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `a file is written only when the download succeeded`() {
        val context = RuntimeEnvironment.getApplication()
        val target = File(context.cacheDir, "note.md")
        server.enqueue(MockResponse().setResponseCode(200).setBody("# Contenu distant"))

        val result = NextcloudFoldersClient(account(), "/")
            .download(DavEntry("note.md", "/Documents/note.md", false), target)

        assertTrue(result.success)
        assertEquals("# Contenu distant", target.readText())
        target.delete()
    }

    @Test
    fun `a missing file leaves the target untouched`() {
        val context = RuntimeEnvironment.getApplication()
        val target = File(context.cacheDir, "absent.md")
        server.enqueue(MockResponse().setResponseCode(404))

        val result = NextcloudFoldersClient(account(), "/")
            .download(DavEntry("absent.md", "/Documents/absent.md", false), target)

        assertEquals(FoldersFailure.NOT_FOUND, result.failure)
        assertFalse(target.exists())
    }

    // ----- CalDAV calendars ----------------------------------------------

    private fun calendarHome(): String =
        server.url("/remote.php/dav/calendars/alice/").toString()

    @Test
    fun `calendars keep their display name and fall back to the address`() {
        server.enqueue(
            MockResponse().setResponseCode(207).setBody(
                multistatus(
                    response("/remote.php/dav/calendars/alice/", "<d:resourcetype><d:collection/></d:resourcetype>") +
                        "\n" +
                        response(
                            "/remote.php/dav/calendars/alice/perso/",
                            "<d:displayname>Personnel</d:displayname>" +
                                "<d:resourcetype><d:collection/><c:calendar/></d:resourcetype>"
                        ) +
                        "\n" +
                        response(
                            "/remote.php/dav/calendars/alice/Travail%20%C3%A9quipe/",
                            "<d:resourcetype><d:collection/><c:calendar/></d:resourcetype>"
                        )
                )
            )
        )

        val calendars = NextcloudCalendarClient(calendarHome(), "alice", "mot-de-passe")
            .listCalendars()

        assertEquals(2, calendars.size)
        assertEquals("Personnel", calendars[0].name)
        assertEquals("/remote.php/dav/calendars/alice/perso/", calendars[0].href)
        // No display name: the last part of the address is the name.
        assertEquals("Travail équipe", calendars[1].name)
    }

    @Test
    fun `a calendar address rather than a home is retried without depth`() {
        server.enqueue(MockResponse().setResponseCode(207).setBody(multistatus("")))
        server.enqueue(
            MockResponse().setResponseCode(207).setBody(
                multistatus(
                    response(
                        "/remote.php/dav/calendars/alice/perso/",
                        "<d:displayname>Un seul agenda</d:displayname>" +
                            "<d:resourcetype><d:collection/><c:calendar/></d:resourcetype>"
                    )
                )
            )
        )

        val calendars = NextcloudCalendarClient(calendarHome(), "alice", "mot-de-passe")
            .listCalendars()

        assertEquals(listOf("Un seul agenda"), calendars.map { it.name })
        server.takeRequest()
        assertEquals("0", server.takeRequest().getHeader("Depth"))
    }

    @Test
    fun `a refused calendar query is reported with its status`() {
        server.enqueue(MockResponse().setResponseCode(401))

        val failure = assertThrows(IllegalStateException::class.java) {
            NextcloudCalendarClient(calendarHome(), "alice", "mot-de-passe").listCalendars()
        }

        assertEquals("HTTP 401", failure.message)
    }

    // ----- ICS events -----------------------------------------------------

    private fun icsDocument(events: String): String =
        "BEGIN:VCALENDAR\r\nVERSION:2.0\r\n" + events + "END:VCALENDAR\r\n"

    private val timedEvent =
        "BEGIN:VEVENT\r\nUID:1\r\nSUMMARY:Reunion\\, mensuelle\r\n" +
            "DTSTART:20261208T100000Z\r\nDTEND:20261208T110000Z\r\nEND:VEVENT\r\n"

    @Test
    fun `events are read from the report and sorted by start`() {
        val report = multistatus(
            response(
                "/remote.php/dav/calendars/alice/perso/1.ics",
                "<c:calendar-data>" + icsDocument(
                    "BEGIN:VEVENT\r\nUID:late\r\nSUMMARY:Fin de journee\r\n" +
                        "DTSTART:20261208T180000Z\r\nDTEND:20261208T190000Z\r\nEND:VEVENT\r\n" +
                        timedEvent
                ) + "</c:calendar-data>"
            )
        )
        server.enqueue(MockResponse().setResponseCode(207).setBody(report))

        val events = NextcloudCalendarClient(calendarHome(), "alice", "mot-de-passe").queryEvents(
            listOf(NcCalendar("/remote.php/dav/calendars/alice/perso/", "Personnel")),
            baseTime,
            baseTime + 86_400_000L
        )

        assertEquals(
            listOf("Reunion, mensuelle", "Fin de journee"),
            events.map { it.summary }
        )
        assertEquals(listOf("Personnel", "Personnel"), events.map { it.calendarName })
        assertEquals(3_600_000L, events.first().end - events.first().start)
        assertFalse(events.first().allDay)

        val recorded = server.takeRequest()
        assertEquals("REPORT", recorded.method)
        assertEquals("1", recorded.getHeader("Depth"))
        assertTrue(recorded.body.readUtf8().contains("calendar-query"))
    }

    @Test
    fun `a folded summary is unfolded and its escapes are read back`() {
        val event = "BEGIN:VEVENT\r\nUID:f1\r\nSUMMARY:Une tres longue ligne de\r\n  titre\r\n" +
            "DESCRIPTION:Point un\\nPoint deux\r\nLOCATION:Bureau\\, 3\r\n" +
            "DTSTART:20261208T100000Z\r\nEND:VEVENT\r\n"
        server.enqueue(
            MockResponse().setResponseCode(207).setBody(
                multistatus(
                    response(
                        "/remote.php/dav/calendars/alice/perso/f1.ics",
                        "<c:calendar-data>" + icsDocument(event) + "</c:calendar-data>"
                    )
                )
            )
        )

        val event1 = NextcloudCalendarClient(calendarHome(), "alice", "mot-de-passe").queryEvents(
            listOf(NcCalendar("/remote.php/dav/calendars/alice/perso/", "Personnel")),
            baseTime,
            baseTime + 86_400_000L
        ).first()

        assertEquals("Une tres longue ligne de titre", event1.summary)
        assertEquals("Point un\nPoint deux", event1.description)
        assertEquals("Bureau, 3", event1.location)
        // No DTEND on a timed event: one hour is assumed.
        assertEquals(3_600_000L, event1.end - event1.start)
    }

    @Test
    fun `an all day event is read as a whole day`() {
        val event = "BEGIN:VEVENT\r\nUID:d1\r\nSUMMARY:Anniversaire\r\n" +
            "DTSTART;VALUE=DATE:20261208\r\nEND:VEVENT\r\n"
        server.enqueue(
            MockResponse().setResponseCode(207).setBody(
                multistatus(
                    response(
                        "/remote.php/dav/calendars/alice/perso/d1.ics",
                        "<c:calendar-data>" + icsDocument(event) + "</c:calendar-data>"
                    )
                )
            )
        )

        val allDay = NextcloudCalendarClient(calendarHome(), "alice", "mot-de-passe").queryEvents(
            listOf(NcCalendar("/remote.php/dav/calendars/alice/perso/", "Personnel")),
            baseTime,
            baseTime + 86_400_000L
        ).first()

        assertTrue(allDay.allDay)
        assertEquals(Instant.parse("2026-12-08T00:00:00Z").toEpochMilli(), allDay.start)
        assertEquals(86_400_000L, allDay.end - allDay.start)
    }

    @Test
    fun `an event without a start is dropped`() {
        val event = "BEGIN:VEVENT\r\nUID:no-start\r\nSUMMARY+Sans date\r\nEND:VEVENT\r\n"
        server.enqueue(
            MockResponse().setResponseCode(207).setBody(
                multistatus(
                    response(
                        "/remote.php/dav/calendars/alice/perso/n.ics",
                        "<c:calendar-data>" + icsDocument(event) + "</c:calendar-data>"
                    )
                )
            )
        )

        val events = NextcloudCalendarClient(calendarHome(), "alice", "mot-de-passe").queryEvents(
            listOf(NcCalendar("/remote.php/dav/calendars/alice/perso/", "Personnel")),
            baseTime,
            baseTime + 86_400_000L
        )

        assertTrue(events.isEmpty())
    }

    @Test
    fun `a created event is put as a new file with escaped text`() {
        server.enqueue(MockResponse().setResponseCode(201))

        val created = NextcloudCalendarClient(calendarHome(), "alice", "mot-de-passe").createEvent(
            calendar = NcCalendar("/remote.php/dav/calendars/alice/perso/", "Personnel"),
            summary = "Reunion, mensuelle",
            description = "Premier point",
            location = "Bureau 3",
            start = baseTime,
            end = baseTime + 3_600_000L
        )

        assertTrue(created)
        val recorded = server.takeRequest()
        assertEquals("PUT", recorded.method)
        assertEquals("*", recorded.getHeader("If-None-Match"))
        assertTrue(recorded.requestUrl?.encodedPath.orEmpty().endsWith(".ics"))
        val body = recorded.body.readUtf8()
        assertTrue(body.contains("SUMMARY:Reunion\\, mensuelle"))
        assertTrue(body.contains("DTSTART:20261208T100000Z"))
        assertTrue(body.contains("DTEND:20261208T110000Z"))
    }

    /**
     * What: a whole-day creation must use iCalendar DATE values, not UTC
     * timestamps, otherwise Nextcloud shows a timed event at midnight.
     *
     * How: PUT a whole-day event whose bounds are local midnights and read
     * the recorded request body.
     *
     * Expected: `DTSTART;VALUE=DATE:20261208` and an exclusive end on the
     * next day, with no timed `DTSTART`.
     *
     * Why: the all-day option is new; a regression would silently create an
     * event at the wrong time.
     */
    @Test
    fun `a whole-day event is written with iCalendar dates`() {
        server.enqueue(MockResponse().setResponseCode(201))
        val start = LocalDate.of(2026, 12, 8).atStartOfDay(ZoneOffset.UTC)
            .toInstant().toEpochMilli()
        val end = LocalDate.of(2026, 12, 9).atStartOfDay(ZoneOffset.UTC)
            .toInstant().toEpochMilli()

        val created = NextcloudCalendarClient(
            calendarHome(),
            "alice",
            "mot-de-passe"
        ).createEvent(
            calendar = NcCalendar("/remote.php/dav/calendars/alice/perso/", "Personnel"),
            summary = "Journée portes ouvertes",
            description = "",
            location = "",
            start = start,
            end = end,
            allDay = true
        )

        assertTrue(created)
        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("DTSTART;VALUE=DATE:20261208"))
        assertTrue(body.contains("DTEND;VALUE=DATE:20261209"))
        assertFalse(body.contains("DTSTART:2026"))
    }

    @Test
    fun `an existing event file is not overwritten`() {
        server.enqueue(MockResponse().setResponseCode(412))

        val created = NextcloudCalendarClient(calendarHome(), "alice", "mot-de-passe").createEvent(
            calendar = NcCalendar("/remote.php/dav/calendars/alice/perso/", "Personnel"),
            summary = "Reunion",
            description = "",
            location = "",
            start = baseTime,
            end = baseTime + 3_600_000L
        )

        assertFalse(created)
    }

    @Test
    fun `a blank summary never reaches the server`() {
        val created = NextcloudCalendarClient(calendarHome(), "alice", "mot-de-passe").createEvent(
            calendar = NcCalendar("/remote.php/dav/calendars/alice/perso/", "Personnel"),
            summary = "   ",
            description = "",
            location = "",
            start = baseTime,
            end = baseTime + 3_600_000L
        )

        assertFalse(created)
        assertEquals(0, server.requestCount)
    }

    // ----- Notes synchronisation -----------------------------------------

    private fun notesSettings() = NotesSyncSettings(
        url = server.url("/").toString(),
        user = "alice",
        password = "mot-de-passe",
        folder = "Notes"
    )

    private fun notesListing(entries: String): String = multistatus(
        response("/remote.php/dav/files/alice/Notes/", "<d:resourcetype><d:collection/></d:resourcetype>") +
            entries
    )

    private fun noteResponse(name: String, modified: String): String = response(
        "/remote.php/dav/files/alice/Notes/$name",
        "<d:resourcetype/><d:getlastmodified>$modified</d:getlastmodified>"
    )

    @Test
    fun `a sync downloads a newer note, uploads a local one and adds a remote one`() {
        server.enqueue(MockResponse().setResponseCode(405))
        server.enqueue(
            MockResponse().setResponseCode(207).setBody(
                notesListing(
                    "\n" + noteResponse("Locale.md", "Tue, 08 Dec 2026 10:01:00 GMT") +
                        "\n" + noteResponse("Serveur.md", "Tue, 08 Dec 2026 09:00:00 GMT")
                )
            )
        )
        server.enqueue(MockResponse().setResponseCode(200).setBody("# Version du serveur"))
        server.enqueue(MockResponse().setResponseCode(201))
        server.enqueue(MockResponse().setResponseCode(200).setBody("# Venue du serveur"))

        val local = listOf(
            Note(id = "1", title = "Locale", body = "Vieux texte",
                updatedAt = baseTime, remoteName = "Locale.md"),
            Note(id = "2", title = "Nouvelle note", body = "Texte local",
                updatedAt = baseTime, remoteName = "")
        )

        val result = NextcloudNotesClient(notesSettings()).sync(local)

        assertNull(result.failure)
        assertEquals(1, result.uploaded)
        assertEquals(2, result.downloaded)

        val downloaded = result.notes.first { it.id == "1" }
        assertEquals("# Version du serveur", downloaded.body)
        assertEquals("Locale", downloaded.title)
        assertEquals(Instant.parse("2026-12-08T10:01:00Z").toEpochMilli(), downloaded.updatedAt)

        val created = result.notes.first { it.id == "2" }
        assertEquals("Nouvelle note.md", created.remoteName)

        val added = result.notes.first { it.title == "Serveur" }
        assertEquals("# Venue du serveur", added.body)
        assertEquals("Serveur.md", added.remoteName)
        assertTrue(added.id.isNotBlank())

        // Verbs in order: the folder is created once, then listed, then read.
        assertEquals(
            listOf("MKCOL", "PROPFIND", "GET", "PUT", "GET"),
            (1..5).map { server.takeRequest().method }
        )
    }

    @Test
    fun `a different text keeps its own file beside the colliding name`() {
        server.enqueue(MockResponse().setResponseCode(405))
        server.enqueue(
            MockResponse().setResponseCode(207).setBody(
                notesListing("\n" + noteResponse("Doublon.md", "Tue, 08 Dec 2026 09:00:00 GMT"))
            )
        )
        // Read once to compare, then read again as a note of its own: the
        // local text differs, so nothing on the server is overwritten.
        server.enqueue(MockResponse().setResponseCode(200).setBody("# Contenu different"))
        server.enqueue(MockResponse().setResponseCode(201))
        server.enqueue(MockResponse().setResponseCode(200).setBody("# Contenu different"))

        val result = NextcloudNotesClient(notesSettings()).sync(
            listOf(
                Note(
                    id = "1",
                    title = "Doublon",
                    body = "Texte local",
                    updatedAt = baseTime,
                    remoteName = ""
                )
            )
        )

        assertNull(result.failure)
        assertEquals(1, result.uploaded)
        assertEquals(1, result.downloaded)
        assertEquals("Doublon (2).md", result.notes.first { it.id == "1" }.remoteName)
        assertEquals("Doublon.md", result.notes.last { it.id != "1" }.remoteName)
    }

    @Test
    fun `a note whose remote file still holds its text is adopted`() {
        server.enqueue(MockResponse().setResponseCode(405))
        server.enqueue(
            MockResponse().setResponseCode(207).setBody(
                notesListing("\n" + noteResponse("Doublon.md", "Tue, 08 Dec 2026 09:00:00 GMT"))
            )
        )
        server.enqueue(MockResponse().setResponseCode(200).setBody("Texte local"))

        // The remote name was lost but the text is identical: the note takes
        // the file back instead of duplicating it.
        val result = NextcloudNotesClient(notesSettings()).sync(
            listOf(
                Note(
                    id = "1",
                    title = "Doublon",
                    body = "Texte local",
                    updatedAt = baseTime,
                    remoteName = ""
                )
            )
        )

        assertNull(result.failure)
        assertEquals(0, result.uploaded)
        assertEquals(0, result.downloaded)
        assertEquals(1, result.notes.size)
        assertEquals("Doublon.md", result.notes.single().remoteName)
        assertEquals(
            Instant.parse("2026-12-08T09:00:00Z").toEpochMilli(),
            result.notes.single().updatedAt
        )
        // Read to compare, never written back.
        assertEquals(listOf("MKCOL", "PROPFIND", "GET"), (1..3).map { server.takeRequest().method })
        assertEquals(3, server.requestCount)
    }

    @Test
    fun `a rejected listing stops the sync and keeps the local notes`() {
        server.enqueue(MockResponse().setResponseCode(405))
        server.enqueue(MockResponse().setResponseCode(401))
        val local = listOf(Note(id = "1", title = "Locale", body = "Texte", updatedAt = baseTime))

        val result = NextcloudNotesClient(notesSettings()).sync(local)

        assertEquals(SyncFailure.AUTHENTICATION, result.failure)
        assertEquals(401, result.httpCode)
        assertEquals(local, result.notes)
    }

    @Test
    fun `a sync without an account never reaches the network`() {
        val result = NextcloudNotesClient(NotesSyncSettings()).sync(
            listOf(Note(id = "1", title = "Locale", body = "Texte", updatedAt = 0L))
        )

        assertEquals(SyncFailure.CONFIGURATION, result.failure)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `deleting a note that is already gone remotely is a success`() {
        server.enqueue(MockResponse().setResponseCode(404))

        val result = NextcloudNotesClient(notesSettings())
            .delete(Note(id = "1", title = "Locale", body = "", remoteName = "Partie.md"))

        assertTrue(result.success)
        assertEquals("DELETE", server.takeRequest().method)
    }

    @Test
    fun `a note that was never uploaded has nothing to delete`() {
        val result = NextcloudNotesClient(notesSettings())
            .delete(Note(id = "1", title = "Locale", body = "", remoteName = ""))

        assertTrue(result.success)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `a rejected deletion reports the status`() {
        server.enqueue(MockResponse().setResponseCode(500))

        val result = NextcloudNotesClient(notesSettings())
            .delete(Note(id = "1", title = "Locale", body = "", remoteName = "Note.md"))

        assertFalse(result.success)
        assertEquals(SyncFailure.HTTP, result.failure)
        assertEquals(500, result.httpCode)
    }
}
