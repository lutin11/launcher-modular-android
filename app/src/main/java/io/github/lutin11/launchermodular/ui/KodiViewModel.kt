package io.github.lutin11.launchermodular.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.lutin11.launchermodular.R
import io.github.lutin11.launchermodular.data.AppContainer
import io.github.lutin11.launchermodular.data.KodiAuthException
import io.github.lutin11.launchermodular.data.KodiClient
import io.github.lutin11.launchermodular.data.KodiConfig
import io.github.lutin11.launchermodular.data.KodiNowPlaying
import io.github.lutin11.launchermodular.data.KodiPlayback
import io.github.lutin11.launchermodular.data.KodiRepository
import io.github.lutin11.launchermodular.data.KodiSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

enum class KodiStatus {
    IDLE,
    CONNECTED,
    DISCONNECTED,
    AUTH_FAILED
}

/**
 * State and actions of the Kodi remote page (audit P1-2 migration, saved
 * servers + JSON-RPC pattern).
 *
 * The three-second polling loop stays in the composable: it must stop when
 * the page leaves the pager, and the ViewModel outlives the page. The rules
 * are the ones the composable held — a command success bumps the refresh
 * signal so the loop restarts, a command failure maps the authentication
 * error apart from the other transport errors without restarting the loop,
 * a player command without a known player id does nothing. The slider
 * volume, the mute echo and the drag flag stay page-local, so a finger
 * drag is never overwritten by a poll.
 */
class KodiViewModel(
    application: Application,
    private val repository: KodiRepository
) : AndroidViewModel(application) {

    data class UiState(
        val configs: List<KodiConfig> = emptyList(),
        val selectedId: String? = null,
        val status: KodiStatus = KodiStatus.IDLE,
        val nowPlaying: KodiNowPlaying? = null,
        val playback: KodiPlayback? = null,
        val playerId: Int? = null,
        val message: String? = null,
        val refreshSignal: Int = 0
    ) {
        val activeConfig: KodiConfig?
            get() = configs.firstOrNull { it.id == selectedId } ?: configs.firstOrNull()

        val settings: KodiSettings
            get() = activeConfig?.settings ?: KodiSettings()
    }

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        _state.value = UiState(
            configs = repository.loadConfigs(),
            selectedId = repository.loadSelectedId()
        )
    }

    /** Restarts the polling loop, the Refresh button and every change. */
    fun refresh() {
        _state.value = _state.value.copy(refreshSignal = _state.value.refreshSignal + 1)
    }

    fun onIdle() {
        _state.value = _state.value.copy(status = KodiStatus.IDLE)
    }

    /** Loop start: an already connected badge stays, stale errors clear. */
    fun startConnecting() {
        val current = _state.value
        _state.value = current.copy(
            status = if (current.status == KodiStatus.CONNECTED)
                KodiStatus.CONNECTED
            else
                KodiStatus.IDLE,
            message = null
        )
    }

    /**
     * One poll: applies the player state and returns the volume read, which
     * the page ignores while the slider is dragged. Null when no server is
     * configured; transport errors propagate to the page's handler.
     */
    suspend fun poll(): KodiRepository.Snapshot? {
        val snapshot = repository.snapshot(_state.value.settings)
        if (snapshot == null) {
            onIdle()
            return null
        }
        _state.value = _state.value.copy(
            status = KodiStatus.CONNECTED,
            nowPlaying = snapshot.nowPlaying,
            playback = snapshot.playback,
            playerId = snapshot.playerId,
            message = null
        )
        return snapshot
    }

    fun fail(error: Throwable) {
        val context = getApplication<Application>()
        val status =
            if (error is KodiAuthException) KodiStatus.AUTH_FAILED else KodiStatus.DISCONNECTED
        _state.value = _state.value.copy(
            status = status,
            message = context.getString(
                if (status == KodiStatus.AUTH_FAILED)
                    R.string.kodi_auth_failed
                else
                    R.string.kodi_connection_failed
            )
        )
    }

    fun selectConfig(config: KodiConfig) {
        repository.saveSelectedId(config.id)
        _state.value = _state.value.copy(selectedId = config.id)
        refresh()
    }

    /**
     * Adds [target] is null ? a new server : the updated one, the rules of
     * the editor: a blank name falls back to the host, then to "Kodi"; a
     * new server (or no selection yet) becomes the selected one.
     */
    fun saveConfig(target: KodiConfig?, name: String, updated: KodiSettings) {
        val id = target?.id ?: UUID.randomUUID().toString()
        val resolvedName = name.trim().ifBlank { updated.host.ifBlank { "Kodi" } }
        val config = KodiConfig(id, resolvedName, updated)
        val current = _state.value
        val configs = if (target == null)
            current.configs + config
        else
            current.configs.map { if (it.id == id) config else it }
        val selectedId =
            if (current.selectedId == null || target == null) id else current.selectedId
        repository.saveConfigs(configs)
        repository.saveSelectedId(selectedId)
        _state.value = current.copy(configs = configs, selectedId = selectedId)
        refresh()
    }

    fun deleteConfig(config: KodiConfig) {
        val current = _state.value
        val configs = current.configs.filterNot { it.id == config.id }
        val selectedId = if (current.selectedId == config.id)
            configs.firstOrNull()?.id
        else
            current.selectedId
        repository.saveConfigs(configs)
        repository.saveSelectedId(selectedId)
        _state.value = current.copy(configs = configs, selectedId = selectedId)
        refresh()
    }

    /** One JSON-RPC command on the selected server, then a re-poll. */
    fun kodiCommand(block: suspend (KodiClient) -> Unit) {
        val settings = _state.value.settings
        viewModelScope.launch {
            try {
                val client = repository.clientFor(settings) ?: return@launch
                block(client)
                _state.value = _state.value.copy(
                    message = null,
                    refreshSignal = _state.value.refreshSignal + 1
                )
            } catch (error: Exception) {
                fail(error)
            }
        }
    }

    /** A command needing a player; ignored until a poll found one. */
    fun playerCommand(block: suspend (KodiClient, Int) -> Unit) {
        val id = _state.value.playerId ?: return
        kodiCommand { client -> block(client, id) }
    }

    companion object {
        fun factory(container: AppContainer) = viewModelFactory {
            initializer { KodiViewModel(container.application, container.kodiRepository) }
        }
    }
}
