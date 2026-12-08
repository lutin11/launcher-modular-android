package io.github.lutin11.launchermodular.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient

/**
 * Data source of the RSS page: the persisted feed list and the article
 * fetch across all feeds. Extracted from the composable so a ViewModel can
 * drive it and a JVM test can build it with a [okhttp3.mockwebserver.MockWebServer].
 */
class RssRepository(
    private val store: RssStore,
    private val client: OkHttpClient
) {

    /**
     * Outcome of one pass over the feeds: the merged articles when at least
     * one feed answered, null when all of them failed. The counts drive the
     * error and the partial-result notice on screen.
     */
    class FetchResult(
        val articles: List<RssArticle>?,
        val failures: Int,
        val total: Int
    )

    fun loadFeeds(): List<RssFeed> = store.load()

    fun saveFeeds(feeds: List<RssFeed>) = store.save(feeds)

    /** Last fetch, or null when the cache does not match [feeds]. */
    fun loadCachedArticles(feeds: List<RssFeed>): List<RssArticle>? =
        store.loadArticles(feeds.map { it.url }.toSet())

    fun clearArticles() = store.clearArticles()

    /**
     * Fetches every feed concurrently off the main thread, sorts the merged
     * articles newest first and caches them when at least one feed answered.
     * A failing feed only raises [FetchResult.failures]; it never discards
     * the articles of the feeds that answered.
     *
     * Ceiling, shared with the request counter this replaces: a fetch
     * cancelled at the very moment it writes may leave the cache file behind.
     * No stale data can show — [loadCachedArticles] rejects a file written
     * for another feed set — the leftover only costs the next reload.
     */
    suspend fun fetch(feeds: List<RssFeed>): FetchResult = withContext(Dispatchers.IO) {
        val results = coroutineScope {
            feeds.map { feed -> async { runCatching { fetchArticles(client, feed) } } }
                .awaitAll()
        }
        val failures = results.count { it.isFailure }
        if (failures >= results.size)
            return@withContext FetchResult(articles = null, failures = failures, total = results.size)
        val loaded = results
            .flatMap { it.getOrDefault(emptyList()) }
            .sortedWith(
                compareByDescending<RssArticle> { it.date }
                    .thenByDescending { it.title }
            )
        store.saveArticles(feeds.map { it.url }.toSet(), loaded)
        FetchResult(articles = loaded, failures = failures, total = results.size)
    }
}
