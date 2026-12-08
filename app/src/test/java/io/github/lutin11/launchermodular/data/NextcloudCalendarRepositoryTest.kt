package io.github.lutin11.launchermodular.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * What: the Nextcloud calendar data layer extracted from the page (P1-2) —
 * the page config read with the shared-account fallback, its save round
 * trip, and the events cache (memory, disk, key invalidation, clearing).
 *
 * How: real stores and cache on the Robolectric application context; the
 * CalDAV calls are not exercised here, the client itself is covered by
 * `NextcloudWebDavTest` against a fake server.
 *
 * Expected: an unconfigured page derives the calendar home from the shared
 * account (direct calendar URLs stay as they are); a saved config wins and
 * comes back through a fresh repository with its names; a stored listing
 * is served from disk by another cache instance but never under another
 * endpoint or selection; clearing removes memory and disk.
 *
 * Why: these rules lived in the page file behind a global object; pinning
 * them is what makes the ViewModel migration safe and the cache testable.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NextcloudCalendarRepositoryTest {

    private lateinit var cache: NextcloudCalendarCache
    private lateinit var repository: NextcloudCalendarRepository

    private val pageId = "page_calendar_test"
    private val endpoint = CalendarEndpoint(
        url = "https://cloud.example.org/remote.php/dav/calendars/alice/",
        user = "alice",
        password = "app-password"
    )

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        cache = NextcloudCalendarCache(context)
        repository = NextcloudCalendarRepository(
            PageConfigStore(context),
            NextcloudAccountStore(context),
            cache
        )
    }

    @Test
    fun `an unconfigured page derives the calendar home from the shared account`() {
        NextcloudAccountStore(RuntimeEnvironment.getApplication())
            .save(NextcloudAccount("https://cloud.example.org", "al ice", "pw"))
        val config = repository.loadConfig(pageId)
        assertEquals(
            "https://cloud.example.org/remote.php/dav/calendars/al%20ice/",
            config.endpoint.url
        )
        assertEquals("al ice", config.endpoint.user)
    }

    @Test
    fun `a shared url already pointing at the calendar home is kept as is`() {
        NextcloudAccountStore(RuntimeEnvironment.getApplication())
            .save(NextcloudAccount("https://cloud.example.org/remote.php/dav/calendars/alice", "alice", "pw"))
        assertEquals(
            "https://cloud.example.org/remote.php/dav/calendars/alice/",
            repository.loadConfig(pageId).endpoint.url
        )
    }

    @Test
    fun `a saved config wins over the shared account and round-trips`() {
        val other = CalendarEndpoint("https://dav.example.net/", "bob", "secret")
        repository.saveConfig(
            pageId,
            other,
            setOf("/calendars/bob/work/"),
            listOf(
                NcCalendar("/calendars/bob/work/", "Travail"),
                NcCalendar("/calendars/bob/private/", "Non choisi")
            )
        )
        val fresh = NextcloudCalendarRepository(
            PageConfigStore(RuntimeEnvironment.getApplication()),
            NextcloudAccountStore(RuntimeEnvironment.getApplication()),
            cache
        ).loadConfig(pageId)
        assertEquals(other, fresh.endpoint)
        assertEquals(setOf("/calendars/bob/work/"), fresh.selected)
        // Only the chosen calendars keep their display names.
        assertEquals(mapOf("/calendars/bob/work/" to "Travail"), fresh.calendarNames)
    }

    @Test
    fun `a listing stored by one cache instance is read back by another`() {
        val key = CalendarCacheKey(pageId, endpoint, setOf("/work/"))
        cache.put(key, listOf(event("Réunion")))
        val reopened = NextcloudCalendarCache(RuntimeEnvironment.getApplication())
        assertEquals(
            listOf("Réunion"),
            reopened.get(key)?.map { it.summary }
        )
    }

    @Test
    fun `a listing is never served under another endpoint or selection`() {
        cache.put(CalendarCacheKey(pageId, endpoint, setOf("/work/")), listOf(event("Réunion")))
        assertNull(cache.get(CalendarCacheKey(pageId, endpoint.copy(user = "bob"), setOf("/work/"))))
        assertNull(cache.get(CalendarCacheKey(pageId, endpoint, setOf("/perso/"))))
        assertNull(cache.get(CalendarCacheKey("other-page", endpoint, setOf("/work/"))))
    }

    @Test
    fun `clearing the cache removes memory and disk`() {
        val key = CalendarCacheKey(pageId, endpoint, setOf("/work/"))
        cache.put(key, listOf(event("Réunion")))
        cache.clear(pageId)
        val reopened = NextcloudCalendarCache(RuntimeEnvironment.getApplication())
        assertNull(reopened.get(key))
    }

    @Test
    fun `the repository serves and stores listings under the page key`() {
        repository.putCachedEvents(pageId, endpoint, setOf("/work/"), listOf(event("Standup")))
        assertEquals(
            listOf("Standup"),
            repository.cachedEvents(pageId, endpoint, setOf("/work/"))?.map { it.summary }
        )
        assertNull(repository.cachedEvents(pageId, endpoint, emptySet()))
    }

    private fun event(summary: String) = NcEvent(
        summary = summary,
        description = "",
        location = "",
        start = 1_000L,
        end = 2_000L,
        allDay = false,
        calendarName = "Travail"
    )
}
