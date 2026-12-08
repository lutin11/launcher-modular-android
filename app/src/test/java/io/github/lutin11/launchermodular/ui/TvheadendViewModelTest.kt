package io.github.lutin11.launchermodular.ui

import android.app.Application
import io.github.lutin11.launchermodular.R
import io.github.lutin11.launchermodular.data.TvChannel
import io.github.lutin11.launchermodular.data.TvProgramme
import io.github.lutin11.launchermodular.data.TvheadendCache
import io.github.lutin11.launchermodular.data.TvheadendGuide
import io.github.lutin11.launchermodular.data.TvheadendRepository
import io.github.lutin11.launchermodular.data.TvheadendSettings
import io.github.lutin11.launchermodular.data.TvheadendStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * What: the Tvheadend ViewModel migrated in P1-2 — the start-up read with
 * its cache matching, the guards that refuse work with no configured
 * server, the dialog targets, the tab selection and the settings reset.
 *
 * How: a real [TvheadendRepository] on the Robolectric application
 * context; only paths that never open a socket are driven (guide and
 * recordings fetching and the recording actions speak HTTP to a live
 * Tvheadend, out of scope for JVM tests).
 *
 * Expected: the initial state reads the saved server and shows the cached
 * guide only when it matches; loads and actions that need a client do
 * nothing while the server is unconfigured; recording a programme without a
 * usable event id reports the missing-event error without a request; the
 * dialog targets round-trip through the state; saving settings persists and
 * clears the guide, the recordings and the message.
 *
 * Why: these rules lived in the composable; the ViewModel must not shift
 * them, and no coroutine test dependency is needed to pin them.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TvheadendViewModelTest {

    private lateinit var application: Application
    private lateinit var store: TvheadendStore
    private lateinit var cache: TvheadendCache

    private val settings = TvheadendSettings(
        baseUrl = "http://192.168.1.40:9981",
        user = "tvh",
        password = "secret"
    )
    private val guide = TvheadendGuide(
        channels = listOf(TvChannel(id = "ch-1", name = "La Une")),
        programmes = emptyList()
    )

    @Before
    fun setUp() {
        application = RuntimeEnvironment.getApplication()
        store = TvheadendStore(application)
        cache = TvheadendCache()
    }

    private fun viewModel(): TvheadendViewModel =
        TvheadendViewModel(application, TvheadendRepository(store, cache))

    @Test
    fun `start-up shows the cached guide only when it matches`() {
        store.save(settings)
        cache.storeGuide(settings, guide)
        assertEquals(guide, viewModel().state.value.guide)
        store.save(settings.copy(baseUrl = "http://other:9981"))
        assertNull(viewModel().state.value.guide)
    }

    @Test
    fun `loads do nothing while no server is configured`() {
        val vm = viewModel()
        vm.loadGuide()
        vm.loadRecordings()
        vm.refresh()
        val state = vm.state.value
        assertTrue(!state.loading)
        assertNull(state.message)
    }

    @Test
    fun `recording without a usable event id reports the missing-event error`() {
        store.save(settings)
        val vm = viewModel()
        vm.record(
            TvProgramme(
                channelId = "ch-1",
                title = "Film",
                subtitle = "",
                description = "",
                category = "",
                start = 0L,
                stop = 1L,
                eventId = "0"
            )
        )
        val state = vm.state.value
        assertEquals(application.getString(R.string.tvh_missing_event), state.message)
        assertTrue(state.messageIsError)
    }

    @Test
    fun `dialog targets round-trip through the state`() {
        val vm = viewModel()
        val programme = TvProgramme(
            channelId = "ch-1",
            title = "Film",
            subtitle = "",
            description = "",
            category = "",
            start = 0L,
            stop = 1L
        )
        vm.requestProgramme(programme)
        assertEquals(programme, vm.state.value.selectedProgramme)
        vm.dismissProgramme()
        assertNull(vm.state.value.selectedProgramme)
        vm.requestCancel(TvheadendCancelTarget("u-1", "Film"))
        assertEquals("u-1", vm.state.value.cancelTarget?.uuid)
        vm.dismissCancel()
        assertNull(vm.state.value.cancelTarget)
        vm.requestRemove(TvheadendRemoveTarget("u-2", "Doc"))
        assertEquals("u-2", vm.state.value.removeTarget?.uuid)
        vm.dismissRemove()
        assertNull(vm.state.value.removeTarget)
    }

    @Test
    fun `selecting a tab keeps the rest of the state`() {
        val vm = viewModel()
        vm.requestCancel(TvheadendCancelTarget("u-1", "Film"))
        vm.selectTab(1)
        val state = vm.state.value
        assertEquals(1, state.tab)
        assertEquals("u-1", state.cancelTarget?.uuid)
    }

    @Test
    fun `saving settings persists and clears guide recordings and message`() {
        store.save(settings)
        cache.storeGuide(settings, guide)
        val vm = viewModel()
        assertNotNull(vm.state.value.guide)
        vm.saveSettings(settings.copy(baseUrl = "http://new:9981"))
        val state = vm.state.value
        assertEquals("http://new:9981", state.settings.baseUrl)
        assertNull(state.guide)
        assertNull(state.recordings)
        assertNull(state.selectedProgramme)
        assertNull(state.message)
        assertEquals("http://new:9981", TvheadendStore(application).load().baseUrl)
    }
}
