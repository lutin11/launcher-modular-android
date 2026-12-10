package io.github.lutin11.launchermodular.ui

import android.app.Application
import io.github.lutin11.launchermodular.data.CalendarCacheKey
import io.github.lutin11.launchermodular.data.CalendarEndpoint
import io.github.lutin11.launchermodular.data.NcCalendar
import io.github.lutin11.launchermodular.data.NcEvent
import io.github.lutin11.launchermodular.data.NextcloudAccount
import io.github.lutin11.launchermodular.data.NextcloudAccountStore
import io.github.lutin11.launchermodular.data.NextcloudCalendarCache
import io.github.lutin11.launchermodular.data.NextcloudCalendarRepository
import io.github.lutin11.launchermodular.data.PageConfigStore
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * What: the Nextcloud calendar ViewModel migrated in P1-2 — the start-up
 * read (config with shared-account fallback, cached listing, calendar
 * names), the guards of the loaders, the new-event dialog slots and the
 * settings save.
 *
 * How: a real [NextcloudCalendarRepository] on the Robolectric application
 * context; only paths that never open a socket are driven (the REPORT and
 * PUT requests run behind `configured` guards and inside
 * `viewModelScope`, out of scope for JVM tests without a fake server).
 *
 * Expected: the initial state reads the page config, derives the calendar
 * names from the saved map or the href, and serves the seeded cache; loads
 * do nothing while the endpoint is incomplete; the new-event slot opens
 * and closes; saving settings persists endpoint, selection and names,
 * clears the events on a real change and keeps them otherwise.
 *
 * Why: these rules lived in the composable; the ViewModel must not shift
 * them, and no coroutine test dependency is needed to pin them.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NextcloudCalendarViewModelTest {

    private lateinit var application: Application
    private lateinit var cache: NextcloudCalendarCache
    private lateinit var repository: NextcloudCalendarRepository

    private val pageId = "page_calendar_vm_test"
    private val endpoint = CalendarEndpoint(
        url = "https://cloud.example.org/remote.php/dav/calendars/alice/",
        user = "alice",
        password = "app-password"
    )
    private val work = "/calendars/alice/work/"

    @Before
    fun setUp() {
        application = RuntimeEnvironment.getApplication()
        cache = NextcloudCalendarCache(application)
        repository = NextcloudCalendarRepository(
            PageConfigStore(application),
            NextcloudAccountStore(application),
            cache
        )
    }

    private fun viewModel(): NextcloudCalendarViewModel =
        NextcloudCalendarViewModel(application, pageId, repository)

    @Test
    fun `start-up reads the config and the seeded cache and names the calendars`() {
        repository.saveConfig(pageId, endpoint, setOf(work), listOf(NcCalendar(work, "Travail")))
        cache.put(
            CalendarCacheKey(pageId, endpoint, setOf(work)),
            listOf(event("Réunion"))
        )
        val state = viewModel().state.value
        assertEquals(endpoint, state.endpoint)
        assertEquals(setOf(work), state.selected)
        assertEquals(listOf("Travail"), state.calendars.map { it.name })
        assertEquals(listOf("Réunion"), state.events.map { it.summary })
    }

    @Test
    fun `an unconfigured start-up derives the endpoint from the shared account`() {
        NextcloudAccountStore(application)
            .save(NextcloudAccount("https://cloud.example.org", "alice", "pw"))
        val state = viewModel().state.value
        assertEquals(
            "https://cloud.example.org/remote.php/dav/calendars/alice/",
            state.endpoint.url
        )
    }

    @Test
    fun `loads do nothing while the endpoint or the selection is incomplete`() {
        val before = viewModel().state.value
        viewModel().load()
        viewModel().loadFromCacheOrQuery()
        val after = viewModel().state.value
        assertEquals(before, after)
        assertFalse(after.loading)
        assertNull(after.error)
    }

    @Test
    fun `a start-up effect finding the cache serves it`() {
        repository.saveConfig(pageId, endpoint, setOf(work), listOf(NcCalendar(work, "Travail")))
        val vm = viewModel()
        // Nothing cached at start-up; the cache appears, then the observer.
        assertEquals(emptyList<NcEvent>(), vm.state.value.events)
        cache.put(CalendarCacheKey(pageId, endpoint, setOf(work)), listOf(event("Standup")))
        vm.loadFromCacheOrQuery()
        assertEquals(listOf("Standup"), vm.state.value.events.map { it.summary })
    }

    @Test
    fun `saving settings persists endpoint selection and names and clears events`() {
        repository.saveConfig(pageId, endpoint, setOf(work), listOf(NcCalendar(work, "Travail")))
        cache.put(
            CalendarCacheKey(pageId, endpoint, setOf(work)),
            listOf(event("Réunion"))
        )
        val vm = viewModel()
        val other = CalendarEndpoint("https://dav.example.net/", "bob", "secret")
        val home = "/calendars/bob/home/"
        vm.saveSettings(other, setOf(home), listOf(NcCalendar(home, "Maison")))
        val state = vm.state.value
        assertEquals(other, state.endpoint)
        assertEquals(setOf(home), state.selected)
        assertEquals(listOf("Maison"), state.calendars.map { it.name })
        assertEquals(emptyList<NcEvent>(), state.events)
        val persisted = NextcloudCalendarRepository(
            PageConfigStore(application),
            NextcloudAccountStore(application),
            cache
        ).loadConfig(pageId)
        assertEquals(other, persisted.endpoint)
        assertEquals(setOf(home), persisted.selected)
        assertEquals(mapOf(home to "Maison"), persisted.calendarNames)
    }

    @Test
    fun `saving the same endpoint and selection keeps the loaded events`() {
        repository.saveConfig(pageId, endpoint, setOf(work), listOf(NcCalendar(work, "Travail")))
        cache.put(
            CalendarCacheKey(pageId, endpoint, setOf(work)),
            listOf(event("Réunion"))
        )
        val vm = viewModel()
        vm.saveSettings(endpoint, setOf(work), listOf(NcCalendar(work, "Travail")))
        assertEquals(listOf("Réunion"), vm.state.value.events.map { it.summary })
    }

    @Test
    fun `the new-event slot opens and closes`() {
        val vm = viewModel()
        val slot = CalendarSlot(LocalDate.of(2026, 12, 8), 540)
        vm.requestNewEvent(slot)
        assertEquals(slot, vm.state.value.newEventSlot)
        assertNull(vm.state.value.createEventError)
        vm.dismissNewEvent()
        assertNull(vm.state.value.newEventSlot)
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
