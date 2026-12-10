package io.github.lutin11.launchermodular.data

/**
 * Data source of the Tvheadend page: the saved server, the in-memory guide
 * cache and the HTTP calls. Extracted from the composable so a ViewModel
 * can drive it (audit P1-2).
 *
 * The client is cached per settings, the cache `remember(settings)` used to
 * hold in the composition: it owns an OkHttp pool and must not be rebuilt
 * per request. Only the page and its ViewModel touch this class, from the
 * main thread, so a plain field is enough. Calls return a [Result], the
 * `runCatching` wrapper the composable applied.
 */
class TvheadendRepository(
    private val store: TvheadendStore,
    private val cache: TvheadendCache
) {

    private var cachedClient: Pair<TvheadendSettings, TvheadendClient>? = null

    fun loadSettings(): TvheadendSettings = store.load()

    fun saveSettings(settings: TvheadendSettings) = store.save(settings)

    fun clientFor(settings: TvheadendSettings): TvheadendClient? {
        if (!settings.configured)
            return null
        cachedClient?.let { if (it.first == settings) return it.second }
        return TvheadendClient(settings).also { cachedClient = settings to it }
    }

    fun cacheMatches(settings: TvheadendSettings): Boolean = cache.matches(settings)

    fun cachedGuide(settings: TvheadendSettings): TvheadendGuide? =
        cache.guide.takeIf { cache.matches(settings) }

    fun cachedRecordings(settings: TvheadendSettings): TvheadendRecordings? =
        cache.recordings.takeIf { cache.matches(settings) }

    fun storeGuide(settings: TvheadendSettings, value: TvheadendGuide) =
        cache.storeGuide(settings, value)

    fun storeRecordings(settings: TvheadendSettings, value: TvheadendRecordings) =
        cache.storeRecordings(settings, value)

    suspend fun guide(
        client: TvheadendClient,
        from: Long,
        to: Long,
        maxChannels: Int
    ): Result<TvheadendGuide> = runCatching { client.guide(from, to, maxChannels) }

    suspend fun recordings(
        client: TvheadendClient
    ): Result<TvheadendRecordings> = runCatching { client.recordings() }

    suspend fun record(client: TvheadendClient, eventId: String): Result<Boolean> =
        runCatching { client.record(eventId) }

    suspend fun cancel(client: TvheadendClient, uuid: String): Result<Boolean> =
        runCatching { client.cancel(uuid) }

    suspend fun remove(client: TvheadendClient, uuid: String): Result<Boolean> =
        runCatching { client.remove(uuid) }
}
