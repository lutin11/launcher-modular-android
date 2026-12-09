package io.github.lutin11.launchermodular.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.lutin11.launchermodular.data.AppContainer
import io.github.lutin11.launchermodular.data.ClockSettings
import io.github.lutin11.launchermodular.data.ClockSettingsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * State and actions of the clock page settings (audit P2-6 migration).
 *
 * The settings are read from the preferences once, here, instead of at every
 * composition entry: the screen kept them in a `remember { mutableStateOf(
 * store.load()) }`, which re-read the disk synchronously on every swipe back
 * to the page.
 */
class ClockViewModel(private val store: ClockSettingsStore) : ViewModel() {

    private val _settings = MutableStateFlow(store.load())
    val settings: StateFlow<ClockSettings> = _settings.asStateFlow()

    /**
     * Replaces the settings and persists them, the rule the screen held
     * before the extraction.
     *
     * @param settings full settings set, produced by the dialog with `copy`
     */
    fun update(settings: ClockSettings) {
        _settings.value = settings
        store.save(settings)
    }

    companion object {
        fun factory(container: AppContainer) = viewModelFactory {
            initializer { ClockViewModel(container.clockSettingsStore) }
        }
    }
}
