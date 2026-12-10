package io.github.lutin11.launchermodular.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.lutin11.launchermodular.R
import io.github.lutin11.launchermodular.data.AppContainer
import io.github.lutin11.launchermodular.data.TvProgramme
import io.github.lutin11.launchermodular.data.TvheadendAuthException
import io.github.lutin11.launchermodular.data.TvheadendException
import io.github.lutin11.launchermodular.data.TvheadendGuide
import io.github.lutin11.launchermodular.data.TvheadendRecordings
import io.github.lutin11.launchermodular.data.TvheadendRepository
import io.github.lutin11.launchermodular.data.TvheadendSettings
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** A recording the user asked to cancel; the dialog carries the title. */
data class TvheadendCancelTarget(val uuid: String, val title: String)

/** A finished recording the user asked to delete. */
data class TvheadendRemoveTarget(val uuid: String, val title: String)

/**
 * State and actions of the Tvheadend page (audit P1-2 migration, saved
 * server + HTTP API pattern).
 *
 * The rules are the ones the composable held: the guide and recordings
 * start from the in-memory cache when it matches the saved settings, an
 * unconfigured server never queries, a recording action needs a real event
 * id, a success on the guide reloads it after a short pause and drops the
 * cached recordings, a success on the recordings list reloads it, cancel
 * follows the tab that was open. The day range of the guide is computed
 * from the current day at call time, as the composable's stable "today"
 * effectively was. `selectedDate` and the settings dialog stay page-local;
 * the program dialog and the two confirmation dialogs move in because a
 * successful action closes them.
 */
class TvheadendViewModel(
    application: Application,
    private val repository: TvheadendRepository
) : AndroidViewModel(application) {

    data class UiState(
        val settings: TvheadendSettings = TvheadendSettings(),
        val guide: TvheadendGuide? = null,
        val recordings: TvheadendRecordings? = null,
        val tab: Int = 0,
        val loading: Boolean = false,
        val actionBusy: Boolean = false,
        val message: String? = null,
        val messageIsError: Boolean = false,
        val selectedProgramme: TvProgramme? = null,
        val cancelTarget: TvheadendCancelTarget? = null,
        val removeTarget: TvheadendRemoveTarget? = null
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        val settings = repository.loadSettings()
        _state.value = UiState(
            settings = settings,
            guide = repository.cachedGuide(settings),
            recordings = repository.cachedRecordings(settings)
        )
    }

    fun selectTab(tab: Int) {
        _state.value = _state.value.copy(tab = tab)
    }

    fun refresh() {
        if (_state.value.tab == 0) loadGuide() else loadRecordings()
    }

    fun loadGuide(clearMessage: Boolean = true) {
        val settings = _state.value.settings
        val client = repository.clientFor(settings) ?: return
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val from = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val to = today.plusDays(2).atStartOfDay(zone).toInstant().toEpochMilli()
        viewModelScope.launch {
            _state.value = _state.value.copy(loading = true)
            if (clearMessage) {
                _state.value = _state.value.copy(message = null, messageIsError = false)
            }
            val result = repository.guide(client, from, to, settings.maxChannels)
            _state.value = _state.value.copy(loading = false)
            result.onSuccess {
                repository.storeGuide(settings, it)
                _state.value = _state.value.copy(guide = it)
            }.onFailure { error ->
                _state.value = _state.value.copy(
                    message = errorMessage(error),
                    messageIsError = true
                )
            }
        }
    }

    fun loadRecordings(clearMessage: Boolean = true) {
        val settings = _state.value.settings
        val client = repository.clientFor(settings) ?: return
        viewModelScope.launch {
            _state.value = _state.value.copy(loading = true)
            if (clearMessage) {
                _state.value = _state.value.copy(message = null, messageIsError = false)
            }
            val result = repository.recordings(client)
            _state.value = _state.value.copy(loading = false)
            result.onSuccess {
                repository.storeRecordings(settings, it)
                _state.value = _state.value.copy(recordings = it)
            }.onFailure { error ->
                _state.value = _state.value.copy(
                    message = errorMessage(error),
                    messageIsError = true
                )
            }
        }
    }

    fun requestProgramme(programme: TvProgramme) {
        _state.value = _state.value.copy(selectedProgramme = programme)
    }

    fun dismissProgramme() {
        _state.value = _state.value.copy(selectedProgramme = null)
    }

    fun requestCancel(target: TvheadendCancelTarget) {
        _state.value = _state.value.copy(cancelTarget = target)
    }

    fun dismissCancel() {
        _state.value = _state.value.copy(cancelTarget = null)
    }

    fun requestRemove(target: TvheadendRemoveTarget) {
        _state.value = _state.value.copy(removeTarget = target)
    }

    fun dismissRemove() {
        _state.value = _state.value.copy(removeTarget = null)
    }

    fun record(programme: TvProgramme) {
        val client = repository.clientFor(_state.value.settings) ?: return
        if (programme.eventId.isBlank() || programme.eventId == "0") {
            _state.value = _state.value.copy(
                message = getApplication<Application>()
                    .getString(R.string.tvh_missing_event),
                messageIsError = true
            )
            return
        }
        viewModelScope.launch {
            _state.value = _state.value.copy(actionBusy = true)
            val result = repository.record(client, programme.eventId)
            _state.value = _state.value.copy(actionBusy = false)
            result.onSuccess {
                val state = _state.value
                _state.value = state.copy(
                    selectedProgramme = null,
                    message = getApplication<Application>()
                        .getString(R.string.tvh_recording_scheduled, programme.title),
                    messageIsError = false
                )
                delay(800)
                loadGuide(clearMessage = false)
                _state.value = _state.value.copy(recordings = null)
            }.onFailure { error ->
                _state.value = _state.value.copy(
                    message = errorMessage(error),
                    messageIsError = true
                )
            }
        }
    }

    fun removeRecording(target: TvheadendRemoveTarget) {
        val client = repository.clientFor(_state.value.settings) ?: return
        viewModelScope.launch {
            _state.value = _state.value.copy(actionBusy = true)
            val result = repository.remove(client, target.uuid)
            _state.value = _state.value.copy(actionBusy = false)
            result.onSuccess {
                _state.value = _state.value.copy(
                    removeTarget = null,
                    message = getApplication<Application>()
                        .getString(R.string.tvh_recording_deleted),
                    messageIsError = false
                )
                loadRecordings(clearMessage = false)
            }.onFailure { error ->
                _state.value = _state.value.copy(
                    message = errorMessage(error),
                    messageIsError = true
                )
            }
        }
    }

    fun cancelRecording(target: TvheadendCancelTarget) {
        val client = repository.clientFor(_state.value.settings) ?: return
        viewModelScope.launch {
            _state.value = _state.value.copy(actionBusy = true)
            val result = repository.cancel(client, target.uuid)
            _state.value = _state.value.copy(actionBusy = false)
            result.onSuccess {
                val tab = _state.value.tab
                _state.value = _state.value.copy(
                    cancelTarget = null,
                    selectedProgramme = null,
                    message = getApplication<Application>()
                        .getString(R.string.tvh_recording_cancelled),
                    messageIsError = false
                )
                if (tab == 0) loadGuide(clearMessage = false)
                else loadRecordings(clearMessage = false)
                _state.value = _state.value.copy(recordings = null)
            }.onFailure { error ->
                _state.value = _state.value.copy(
                    message = errorMessage(error),
                    messageIsError = true
                )
            }
        }
    }

    fun saveSettings(updated: TvheadendSettings) {
        repository.saveSettings(updated)
        _state.value = _state.value.copy(
            settings = updated,
            guide = null,
            recordings = null,
            selectedProgramme = null,
            message = null,
            messageIsError = false
        )
    }

    private fun errorMessage(error: Throwable): String {
        val context = getApplication<Application>()
        return when (error) {
            is TvheadendAuthException -> context.getString(R.string.tvh_auth_failed)
            is TvheadendException -> {
                val text = error.message.orEmpty()
                when {
                    text == "No DVR profile" ->
                        context.getString(R.string.tvh_no_dvr_profile)
                    text.startsWith("HTTP ") ->
                        context.getString(
                            R.string.tvh_server_error,
                            text.removePrefix("HTTP ").toIntOrNull() ?: 0
                        )
                    else -> context.getString(R.string.tvh_network_error)
                }
            }
            else -> context.getString(R.string.tvh_network_error)
        }
    }

    companion object {
        fun factory(container: AppContainer) = viewModelFactory {
            initializer {
                TvheadendViewModel(container.application, container.tvheadendRepository)
            }
        }
    }
}
