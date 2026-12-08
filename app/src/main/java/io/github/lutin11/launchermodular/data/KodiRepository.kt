package io.github.lutin11.launchermodular.data

/**
 * Data source of the Kodi page: the saved servers, the selected one and the
 * JSON-RPC reads the remote polls. Extracted from the composable so a
 * ViewModel can drive it (audit P1-2).
 *
 * The client is cached per settings, the cache `remember(settings)` used to
 * hold in the composition: it is only rebuilt when the address or the
 * credentials change. The page and its polling loop call this class from
 * the main thread only, so a plain field is enough.
 */
class KodiRepository(private val store: KodiStore) {

    /** One poll of the player state, the reads the remote displays. */
    data class Snapshot(
        val playerId: Int?,
        val nowPlaying: KodiNowPlaying?,
        val playback: KodiPlayback?,
        val volume: Int,
        val muted: Boolean
    )

    private var cached: Pair<KodiSettings, KodiClient>? = null

    fun loadConfigs(): List<KodiConfig> = store.loadConfigs()

    fun loadSelectedId(): String? = store.loadSelectedId()

    fun saveConfigs(configs: List<KodiConfig>) = store.saveConfigs(configs)

    fun saveSelectedId(id: String?) = store.saveSelectedId(id)

    /** The client of [settings], or null when they address no server. */
    fun clientFor(settings: KodiSettings): KodiClient? {
        if (!settings.configured)
            return null
        cached?.let { if (it.first == settings) return it.second }
        return KodiClient(settings).also { cached = settings to it }
    }

    /**
     * One read of the player, in the order the polling loop made the calls.
     * Returns null when nothing is configured; transport errors propagate
     * as the client throws them (the ViewModel maps them).
     */
    suspend fun snapshot(settings: KodiSettings): Snapshot? {
        val client = clientFor(settings) ?: return null
        val playerId = client.activePlayerId()
        val nowPlaying = if (playerId == null) null else client.nowPlaying(playerId)
        val playback = if (playerId == null) null else client.playback(playerId)
        val volume = client.volume()
        return Snapshot(playerId, nowPlaying, playback, volume.volume, volume.muted)
    }
}
