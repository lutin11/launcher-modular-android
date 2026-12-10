package io.github.lutin11.launchermodular.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.lutin11.launchermodular.R
import io.github.lutin11.launchermodular.data.AppContainer
import io.github.lutin11.launchermodular.data.TvChannel
import io.github.lutin11.launchermodular.data.TvGuideRepository
import io.github.lutin11.launchermodular.data.TvGuideSettings
import io.github.lutin11.launchermodular.data.TvProgramme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * State and actions of the XMLTV guide page (audit P1-2 migration, saved
 * source + parsed guide kept on disk).
 *
 * The rules are the ones the composable held: the guide starts from what
 * the store kept, channels only come back when they were cached for the
 * saved source, the start-up sync drops programmes parsed for another
 * selection and re-parses the stored source when nothing is left, an
 * empty source or selection never downloads, saving a guide source clears
 * the parsed programmes and reloads unless the selection went empty.
 * The day, the settings dialog and the programme detail stay page-local;
 * the dialog keeps querying channels through the repository itself, as
 * before.
 */
class TvGuideViewModel(
    application: Application,
    private val repository: TvGuideRepository
) : AndroidViewModel(application) {

    data class UiState(
        val settings: TvGuideSettings = TvGuideSettings("", emptySet()),
        val channels: List<TvChannel> = emptyList(),
        val programmes: List<TvProgramme> = emptyList(),
        val lastFetched: Long = 0L,
        val loading: Boolean = false,
        val message: String? = null,
        val messageIsError: Boolean = false
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        val store = repository.store
        val settings = store.loadSettings()
        _state.value = UiState(
            settings = settings,
            channels = if (store.channelsSourceUrl() == settings.sourceUrl)
                store.loadChannels()
            else
                emptyList(),
            programmes = store.loadProgrammes(),
            lastFetched = store.lastFetchedAt()
        )
    }

    /** Start-up sync of the page: drop stale programmes, re-parse the source. */
    fun syncOnStart() {
        val current = _state.value.settings
        if (current.sourceUrl.isBlank() || current.selectedChannelIds.isEmpty())
            return
        val stale = _state.value.programmes.isNotEmpty() &&
            _state.value.programmes.none { it.channelId in current.selectedChannelIds }
        if (stale) {
            _state.value = _state.value.copy(programmes = emptyList(), lastFetched = 0L)
            repository.store.clearProgrammes()
        }
        if (_state.value.programmes.isEmpty() &&
            repository.store.hasRawSource(current.sourceUrl)
        )
            reloadProgrammes(forceDownload = false)
    }

    fun reloadProgrammes(forceDownload: Boolean) {
        val current = _state.value.settings
        if (current.sourceUrl.isBlank() || current.selectedChannelIds.isEmpty()) {
            _state.value = _state.value.copy(loading = false)
            return
        }
        viewModelScope.launch {
            _state.value = _state.value.copy(
                loading = true, message = null, messageIsError = false
            )
            val result = runCatching {
                repository.refresh(
                    url = current.sourceUrl,
                    selectedChannelIds = current.selectedChannelIds,
                    forceDownload = forceDownload
                )
            }
            _state.value = _state.value.copy(loading = false)
            result.onSuccess { loaded ->
                _state.value = _state.value.copy(
                    programmes = loaded,
                    channels = repository.store.loadChannels(),
                    lastFetched = repository.store.lastFetchedAt(),
                    message = loadedText(loaded.size),
                    messageIsError = false
                )
            }.onFailure {
                _state.value = _state.value.copy(
                    message = getApplication<Application>()
                        .getString(R.string.tv_load_error),
                    messageIsError = true
                )
            }
        }
    }

    /** Downloads the channel list again then re-parses the guide. */
    fun refreshSource() {
        val current = _state.value.settings
        if (current.sourceUrl.isBlank())
            return
        viewModelScope.launch {
            _state.value = _state.value.copy(
                loading = true, message = null, messageIsError = false
            )
            val result = runCatching {
                repository.downloadChannels(current.sourceUrl)
                repository.refresh(
                    url = current.sourceUrl,
                    selectedChannelIds = current.selectedChannelIds,
                    forceDownload = false
                )
            }
            _state.value = _state.value.copy(loading = false)
            result.onSuccess { loaded ->
                _state.value = _state.value.copy(
                    channels = repository.store.loadChannels(),
                    programmes = loaded,
                    lastFetched = repository.store.lastFetchedAt(),
                    message = loadedText(loaded.size),
                    messageIsError = false
                )
            }.onFailure {
                _state.value = _state.value.copy(
                    message = getApplication<Application>()
                        .getString(R.string.tv_load_error),
                    messageIsError = true
                )
            }
        }
    }

    /** Channels of the store for the saved source, like the settings icon. */
    fun prepareChannelsForSettings() {
        val store = repository.store
        val current = _state.value.settings
        _state.value = _state.value.copy(
            channels = if (store.channelsSourceUrl() == current.sourceUrl)
                store.loadChannels()
            else
                emptyList()
        )
    }

    fun reloadChannelsFromStore() {
        _state.value = _state.value.copy(channels = repository.store.loadChannels())
    }

    /** Persists the dialog result; a new source always drops the programmes. */
    fun saveSettings(url: String, selected: Set<String>, loadedChannels: List<TvChannel>) {
        val store = repository.store
        val updated = TvGuideSettings(url, selected)
        store.saveSettings(updated)
        _state.value = if (loadedChannels.isNotEmpty()) {
            store.saveChannels(url, loadedChannels)
            _state.value.copy(settings = updated, channels = loadedChannels, programmes = emptyList())
        } else {
            _state.value.copy(settings = updated, programmes = emptyList())
        }
        store.clearProgrammes()
        if (selected.isEmpty()) {
            _state.value = _state.value.copy(
                message = getApplication<Application>()
                    .getString(R.string.tv_no_selection),
                messageIsError = true
            )
        } else {
            reloadProgrammes(forceDownload = false)
        }
    }

    private fun loadedText(count: Int): String =
        getApplication<Application>().resources.getQuantityString(
            R.plurals.tv_programmes_loaded, count, count
        )

    companion object {
        fun factory(container: AppContainer) = viewModelFactory {
            initializer {
                TvGuideViewModel(container.application, container.tvGuideRepository)
            }
        }
    }
}
