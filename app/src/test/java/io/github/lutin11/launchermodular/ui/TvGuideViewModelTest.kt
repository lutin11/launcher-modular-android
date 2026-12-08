package io.github.lutin11.launchermodular.ui

import android.app.Application
import io.github.lutin11.launchermodular.R
import io.github.lutin11.launchermodular.data.TvChannel
import io.github.lutin11.launchermodular.data.TvGuideRepository
import io.github.lutin11.launchermodular.data.TvGuideSettings
import io.github.lutin11.launchermodular.data.TvProgramme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * What: the XMLTV guide ViewModel migrated in P1-2 — the start-up read
 * from the store (settings, cached channels only for the cached source,
 * parsed programmes, fetch stamp), the stale-programmes sync, the channel
 * round trips of the settings dialog and the guards that never download.
 *
 * How: a real [TvGuideRepository] on the Robolectric application context;
 * only paths that never open a socket are driven (refresh and reload
 * speak HTTP to the saved source, out of scope for JVM tests).
 *
 * Expected: the initial state comes from the store and channels of another
 * source are dropped; the start-up sync clears programmes parsed for
 * another selection (memory and store) and leaves matching ones alone;
 * preparing for the settings dialog serves the cached channels only under
 * the saved source; saving an empty selection persists the URL, keeps the
 * loaded channels, clears the parsed programmes and reports it without a
 * download.
 *
 * Why: these rules lived in the composable; the ViewModel must not shift
 * them, and no coroutine test dependency is needed to pin them.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TvGuideViewModelTest {

    private lateinit var application: Application
    private lateinit var repository: TvGuideRepository

    private val url = "https://guide.example.org/xmltv.xml"

    @Before
    fun setUp() {
        application = RuntimeEnvironment.getApplication()
        repository = TvGuideRepository(application)
    }

    private fun viewModel(): TvGuideViewModel = TvGuideViewModel(application, repository)

    private fun programme(channelId: String) = TvProgramme(
        channelId = channelId,
        title = "Journal",
        subtitle = "",
        description = "",
        category = "",
        start = 1_000L,
        stop = 2_000L
    )

    @Test
    fun `start-up reads settings channels programmes and the stamp`() {
        val store = repository.store
        store.saveSettings(TvGuideSettings(url, setOf("c1")))
        store.saveChannels(url, listOf(TvChannel("c1", "La Une")))
        store.saveProgrammes(listOf(programme("c1")), 12_345L)
        val state = viewModel().state.value
        assertEquals(url, state.settings.sourceUrl)
        assertEquals(listOf("La Une"), state.channels.map { it.name })
        assertEquals(listOf("Journal"), state.programmes.map { it.title })
        assertEquals(12_345L, state.lastFetched)
    }

    @Test
    fun `start-up drops channels cached for another source`() {
        val store = repository.store
        store.saveChannels("https://other.example.org/x.xml", listOf(TvChannel("c9", "Autre")))
        store.saveSettings(TvGuideSettings(url, setOf("c1")))
        assertTrue(viewModel().state.value.channels.isEmpty())
    }

    @Test
    fun `the start-up sync does nothing without a source or a selection`() {
        val vm = viewModel()
        vm.syncOnStart()
        assertEquals(vm.state.value, viewModel().state.value)
    }

    @Test
    fun `the start-up sync drops programmes parsed for another selection`() {
        val store = repository.store
        store.saveSettings(TvGuideSettings(url, setOf("c1")))
        store.saveProgrammes(listOf(programme("c9")), 12_345L)
        val vm = viewModel()
        vm.syncOnStart()
        assertTrue(vm.state.value.programmes.isEmpty())
        assertEquals(0L, vm.state.value.lastFetched)
        assertTrue(store.loadProgrammes().isEmpty())
    }

    @Test
    fun `the start-up sync leaves matching programmes alone`() {
        val store = repository.store
        store.saveSettings(TvGuideSettings(url, setOf("c1")))
        store.saveProgrammes(listOf(programme("c1")), 12_345L)
        val vm = viewModel()
        vm.syncOnStart()
        assertEquals(listOf("Journal"), vm.state.value.programmes.map { it.title })
        assertEquals(12_345L, vm.state.value.lastFetched)
    }

    @Test
    fun `preparing for the settings dialog serves the cached channels of the source`() {
        val store = repository.store
        store.saveSettings(TvGuideSettings(url, setOf("c1")))
        store.saveChannels(url, listOf(TvChannel("c1", "La Une")))
        assertEquals(listOf("La Une"), viewModel().let {
            it.prepareChannelsForSettings()
            it.state.value.channels.map { channel -> channel.name }
        })
        store.saveChannels("https://other.example.org/x.xml", listOf(TvChannel("c9", "Autre")))
        assertTrue(viewModel().let {
            it.prepareChannelsForSettings()
            it.state.value.channels
        }.isEmpty())
    }

    @Test
    fun `dismissing the dialog reloads the channels of the store`() {
        repository.store.saveChannels(url, listOf(TvChannel("c1", "La Une")))
        val vm = viewModel()
        vm.reloadChannelsFromStore()
        assertEquals(listOf("La Une"), vm.state.value.channels.map { it.name })
    }

    @Test
    fun `saving an empty selection persists and reports without downloading`() {
        repository.store.saveProgrammes(listOf(programme("c1")), 12_345L)
        val vm = viewModel()
        vm.saveSettings(url, emptySet(), listOf(TvChannel("c1", "La Une")))
        val state = vm.state.value
        assertEquals(url, state.settings.sourceUrl)
        assertFalse(state.channels.isEmpty())
        assertTrue(state.programmes.isEmpty())
        assertEquals(application.getString(R.string.tv_no_selection), state.message)
        assertTrue(state.messageIsError)
        // persisted where a fresh reader looks
        val store = TvGuideRepository(application).store
        assertEquals(url, store.loadSettings().sourceUrl)
        assertEquals(listOf("La Une"), store.loadChannels().map { it.name })
        assertTrue(store.loadProgrammes().isEmpty())
        assertFalse(state.loading)
    }
}
