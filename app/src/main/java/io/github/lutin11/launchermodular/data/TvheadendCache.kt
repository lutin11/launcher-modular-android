package io.github.lutin11.launchermodular.data

/** Identifies the server (and channel cap) a cached guide was fetched for. */
data class TvheadendCacheKey(
    val baseUrl: String,
    val user: String,
    val maxChannels: Int
)

/**
 * Keeps the last guide and recordings for the configured server so that
 * swiping away from the page and back does not fetch them again. A change of
 * server settings or the explicit refresh action forces a new request.
 *
 * Moved from a global `object` in the page file to a plain class held by
 * [AppContainer] (audit P1-2, pattern C): one instance per process, a JVM
 * test can construct it.
 */
class TvheadendCache {

    private var key: TvheadendCacheKey? = null

    var guide: TvheadendGuide? = null
        private set

    var recordings: TvheadendRecordings? = null
        private set

    fun matches(settings: TvheadendSettings): Boolean = key == keyOf(settings)

    fun storeGuide(settings: TvheadendSettings, value: TvheadendGuide) {
        switchTo(settings)
        guide = value
    }

    fun storeRecordings(settings: TvheadendSettings, value: TvheadendRecordings) {
        switchTo(settings)
        recordings = value
    }

    private fun switchTo(settings: TvheadendSettings) {
        val current = keyOf(settings)
        if (key != current) {
            key = current
            guide = null
            recordings = null
        }
    }

    private fun keyOf(settings: TvheadendSettings) =
        TvheadendCacheKey(settings.baseUrl, settings.user, settings.maxChannels)
}
