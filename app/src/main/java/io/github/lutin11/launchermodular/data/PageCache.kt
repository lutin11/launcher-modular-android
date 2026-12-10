package io.github.lutin11.launchermodular.data

/**
 * Process-wide cache for the data shown by a page.
 *
 * Pages are hosted in a pager and leave the composition when the user swipes
 * to another page, so a plain `remember` loses its content and every return
 * used to trigger a new load. Keeping the last successful result here lets a
 * page display it immediately; a load is only started when nothing is cached.
 * The toolbar refresh icon and pull-to-refresh still force a reload.
 *
 * The cache is in memory only: it disappears with the process, which bounds
 * stale data to the current session. It is held by [AppContainer] instead of
 * being a global object (audit P1-2, pattern C); pages reach it through
 * `appContainer(context).pageCache`.
 */
class PageCache {

    private val values = HashMap<String, Any>()

    @Synchronized
    fun get(key: String): Any? = values[key]

    @Synchronized
    fun put(key: String, value: Any) {
        values[key] = value
    }

    @Synchronized
    fun remove(key: String) {
        values.remove(key)
    }
}

/** Reads [key] from this cache with a real type check. */
inline fun <reified T : Any> PageCache.cached(key: String): T? = get(key) as? T
