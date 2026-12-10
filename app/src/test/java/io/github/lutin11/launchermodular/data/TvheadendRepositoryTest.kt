package io.github.lutin11.launchermodular.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * What: the Tvheadend data layer extracted from the page (P1-2) — the
 * in-memory guide cache (matching key, invalidation on a server change)
 * and the JSON client cache that replaces the `remember(settings)` block.
 *
 * How: plain cache instances and a real store on the Robolectric
 * application context; the HTTP calls themselves are not exercised here.
 *
 * Expected: a cached guide only answers the settings it was stored under;
 * storing under another server address wipes the previous values; no client
 * exists for an unconfigured server; equal settings reuse one client and a
 * changed address builds a new one.
 *
 * Why: these were the page's global mutable state; pinning them is what
 * makes the ViewModel migration safe, and the client holds an OkHttp pool
 * so rebuilding it per request would be a regression.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TvheadendRepositoryTest {

    private lateinit var cache: TvheadendCache
    private lateinit var repository: TvheadendRepository

    private val settings = TvheadendSettings(
        baseUrl = "http://192.168.1.40:9981",
        user = "tvh",
        password = "secret",
        maxChannels = 30
    )
    private val guide = TvheadendGuide(
        channels = listOf(TvChannel(id = "ch-1", name = "La Une")),
        programmes = listOf(
            TvProgramme(
                channelId = "ch-1",
                title = "Journal",
                subtitle = "",
                description = "",
                category = "",
                start = 1_000L,
                stop = 2_000L,
                eventId = "ev-1"
            )
        )
    )

    @Before
    fun setUp() {
        cache = TvheadendCache()
        repository = TvheadendRepository(TvheadendStore(RuntimeEnvironment.getApplication()), cache)
    }

    @Test
    fun `a cached guide only answers its own settings`() {
        repository.storeGuide(settings, guide)
        assertTrue(cache.matches(settings))
        assertEquals(guide, repository.cachedGuide(settings))
        assertNull(repository.cachedGuide(settings.copy(maxChannels = 40)))
    }

    @Test
    fun `storing under another server wipes the previous values`() {
        repository.storeRecordings(
            settings,
            TvheadendRecordings(upcoming = emptyList(), finished = emptyList())
        )
        repository.storeGuide(settings.copy(baseUrl = "http://other:9981"), guide)
        assertNull(cache.recordings)
        assertNull(repository.cachedGuide(settings))
    }

    @Test
    fun `an unconfigured server gets no client`() {
        assertNull(repository.clientFor(TvheadendSettings()))
    }

    @Test
    fun `equal settings reuse one client and a new address builds another`() {
        val first = repository.clientFor(settings)
        assertSame(first, repository.clientFor(settings.copy(user = settings.user)))
        assertNotSame(first, repository.clientFor(settings.copy(baseUrl = "http://other:9981")))
    }
}
