package io.github.lutin11.launchermodular.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.lutin11.launchermodular.R
import io.github.lutin11.launchermodular.data.AppContainer
import io.github.lutin11.launchermodular.data.RssArticle
import io.github.lutin11.launchermodular.data.RssFeed
import io.github.lutin11.launchermodular.data.RssRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * State and actions of the RSS page (audit P1-2 migration, network pattern).
 *
 * The fetch rules are the ones the composable used: wait only when no cache
 * entry matches the feeds, keep the previous articles when every feed fails,
 * show a partial notice when some do. [fetchJob] replaces the request counter
 * that guarded against a stale response.
 */
class RssViewModel(
    application: Application,
    private val repository: RssRepository
) : AndroidViewModel(application) {

    /** Everything the screen renders; `showSettings` stays purely visual. */
    data class UiState(
        val feeds: List<RssFeed> = emptyList(),
        val articles: List<RssArticle> = emptyList(),
        val loading: Boolean = false,
        val error: String? = null,
        val message: String? = null
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var fetchJob: Job? = null

    init {
        val feeds = repository.loadFeeds()
        val cached = repository.loadCachedArticles(feeds)
        // Only wait for a fetch when there is no cached result to show.
        _state.value = UiState(
            feeds = feeds,
            articles = cached.orEmpty(),
            loading = feeds.isNotEmpty() && cached == null
        )
        if (feeds.isNotEmpty() && cached == null)
            load()
    }

    fun load() {
        val feeds = _state.value.feeds
        if (feeds.isEmpty())
            return
        fetchJob?.cancel()
        _state.value = _state.value.copy(loading = true, error = null, message = null)
        fetchJob = viewModelScope.launch {
            val result = repository.fetch(feeds)
            _state.value = _state.value.copy(
                loading = false,
                articles = result.articles ?: _state.value.articles,
                error = if (result.failures == result.total)
                    getApplication<Application>().getString(R.string.rss_error)
                else
                    null,
                message = if (result.failures > 0 && result.failures < result.total)
                    getApplication<Application>().getString(R.string.rss_partial_error)
                else
                    null
            )
        }
    }

    /**
     * Applies the edited feed list. A reload runs even when the content did
     * not change: pressing Save would otherwise leave the list cleared and
     * the "no articles" notice up.
     */
    fun saveFeeds(updated: List<RssFeed>) {
        repository.saveFeeds(updated)
        _state.value = _state.value.copy(feeds = updated, error = null, message = null)
        if (updated.isEmpty()) {
            // Discard any fetch still in flight so its articles cannot
            // repopulate the page of an emptied list.
            fetchJob?.cancel()
            _state.value = _state.value.copy(articles = emptyList(), loading = false)
            repository.clearArticles()
        } else {
            load()
        }
    }

    /**
     * The screen launches the browser intent of an article; this reports the
     * failure to open it (no browser installed).
     */
    fun reportOpenLinkFailed() {
        _state.value = _state.value.copy(
            message = getApplication<Application>().getString(R.string.open_link_failed)
        )
    }

    companion object {
        fun factory(container: AppContainer) = viewModelFactory {
            initializer {
                RssViewModel(container.application, container.rssRepository)
            }
        }
    }
}
