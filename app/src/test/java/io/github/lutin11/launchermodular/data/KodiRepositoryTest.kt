package io.github.lutin11.launchermodular.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * What: the Kodi data layer extracted from the page (P1-2) — the settings
 * round trip through the store and the JSON-RPC client cache that replaces
 * the `remember(settings)` block.
 *
 * How: real store on the Robolectric application context; the JSON-RPC
 * calls themselves are not exercised here, only which client the
 * repository hands out.
 *
 * Expected: saved servers come back unchanged, credentials included; no
 * client exists for settings that address no server; equal settings reuse
 * one client and a changed address builds a new one.
 *
 * Why: the client holds an OkHttp pool, so handing out a fresh instance per
 * poll would be a regression the cache exists to prevent; the round trip is
 * what the migrated ViewModel persists through.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class KodiRepositoryTest {

    private lateinit var repository: KodiRepository

    @Before
    fun setUp() {
        repository = KodiRepository(KodiStore(RuntimeEnvironment.getApplication()))
    }

    @Test
    fun `saved servers come back unchanged`() {
        val configs = listOf(
            KodiConfig(
                id = "srv-1",
                name = "Living room",
                settings = KodiSettings(
                    host = "192.168.1.30",
                    port = 8090,
                    user = "kodi",
                    password = "secret",
                    secure = true
                )
            ),
            KodiConfig(id = "srv-2", name = "Bedroom", settings = KodiSettings())
        )
        repository.saveConfigs(configs)
        repository.saveSelectedId("srv-2")
        assertEquals(configs, repository.loadConfigs())
        assertEquals("srv-2", repository.loadSelectedId())
    }

    @Test
    fun `settings that address no server get no client`() {
        assertNull(repository.clientFor(KodiSettings(host = "")))
        assertNull(repository.clientFor(KodiSettings(host = "kodi", port = 0)))
    }

    @Test
    fun `equal settings reuse one client and a new address builds another`() {
        val settings = KodiSettings(host = "kitchen", port = 8080)
        val first = repository.clientFor(settings)
        assertSame(first, repository.clientFor(settings.copy(port = 8080)))
        val changed = repository.clientFor(settings.copy(host = "bedroom"))
        assertNotSame(first, changed)
    }
}
