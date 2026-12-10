package io.github.lutin11.launchermodular.ui

import android.app.Application
import io.github.lutin11.launchermodular.R
import io.github.lutin11.launchermodular.data.KodiAuthException
import io.github.lutin11.launchermodular.data.KodiConfig
import io.github.lutin11.launchermodular.data.KodiRepository
import io.github.lutin11.launchermodular.data.KodiSettings
import io.github.lutin11.launchermodular.data.KodiStore
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * What: the Kodi ViewModel migrated in P1-2 — the editor's naming and
 * selection rules, the deletion fallback, the active-config fallback, the
 * failure mapping and the guards of the poll and player commands.
 *
 * How: a real [KodiRepository] on the Robolectric application context;
 * only paths that never open a socket are driven (the poll of a real
 * server needs a live Kodi, out of scope for JVM tests; the client itself
 * speaks plain JSON-RPC through OkHttp).
 *
 * Expected: a new server takes the trimmed name, falling back to the host
 * then to "Kodi", and becomes the selected one; updates keep the id;
 * deleting the selected server selects the first remaining one; a stale
 * selection falls back to the first server; authentication failures map
 * apart from other transport errors; `poll` reports idle and player
 * commands do nothing without a known player.
 *
 * Why: these rules lived in the composable; the ViewModel must not shift
 * them, and no coroutine test dependency is needed to pin them.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class KodiViewModelTest {

    private lateinit var application: Application
    private lateinit var store: KodiStore
    private lateinit var viewModel: KodiViewModel

    @Before
    fun setUp() {
        application = RuntimeEnvironment.getApplication()
        store = KodiStore(application)
        viewModel = KodiViewModel(application, KodiRepository(store))
    }

    @Test
    fun `a new server is named after the host and becomes the selected one`() {
        viewModel.saveConfig(null, "  ", KodiSettings(host = "kitchen"))
        val state = viewModel.state.value
        val saved = state.configs.single()
        assertEquals("kitchen", saved.name)
        assertEquals(saved.id, state.selectedId)
        // The rules must live in the store, not only in the state.
        val reopened = KodiViewModel(application, KodiRepository(KodiStore(application)))
        assertEquals(state.configs, reopened.state.value.configs)
        assertEquals(state.selectedId, reopened.state.value.selectedId)
    }

    @Test
    fun `a blank name and host fall back to Kodi and updates keep the id`() {
        viewModel.saveConfig(null, "", KodiSettings(host = ""))
        val created = viewModel.state.value.configs.single()
        assertEquals("Kodi", created.name)
        viewModel.saveConfig(created, "Bedroom", KodiSettings(host = "bedroom"))
        val state = viewModel.state.value
        assertEquals(listOf("Bedroom"), state.configs.map { it.name })
        assertEquals(created.id, state.configs.single().id)
    }

    @Test
    fun `deleting the selected server selects the first remaining one`() {
        viewModel.saveConfig(null, "a", KodiSettings(host = "a"))
        viewModel.saveConfig(null, "b", KodiSettings(host = "b"))
        val first = viewModel.state.value.configs.first()
        viewModel.deleteConfig(viewModel.state.value.configs.last())
        val state = viewModel.state.value
        assertEquals(listOf(first.id), state.configs.map { it.id })
        assertEquals(first.id, state.selectedId)
    }

    @Test
    fun `a stale selection falls back to the first server`() {
        store.saveConfigs(listOf(KodiConfig("x", "x", KodiSettings(host = "x"))))
        store.saveSelectedId("gone")
        val reopened = KodiViewModel(application, KodiRepository(KodiStore(application)))
        assertEquals("x", reopened.state.value.activeConfig?.name)
        assertEquals("x", reopened.state.value.settings.host)
    }

    @Test
    fun `fail maps authentication apart from other transport errors`() {
        viewModel.fail(KodiAuthException())
        assertEquals(KodiStatus.AUTH_FAILED, viewModel.state.value.status)
        assertEquals(
            application.getString(R.string.kodi_auth_failed),
            viewModel.state.value.message
        )
        viewModel.fail(IOException("boom"))
        assertEquals(KodiStatus.DISCONNECTED, viewModel.state.value.status)
        assertEquals(
            application.getString(R.string.kodi_connection_failed),
            viewModel.state.value.message
        )
    }

    @Test
    fun `an unconfigured poll reports idle`() = runBlocking {
        assertNull(viewModel.poll())
        assertEquals(KodiStatus.IDLE, viewModel.state.value.status)
    }

    @Test
    fun `a player command without a known player does nothing`() {
        val before = viewModel.state.value
        viewModel.playerCommand { _, _ -> }
        assertEquals(before, viewModel.state.value)
    }
}
