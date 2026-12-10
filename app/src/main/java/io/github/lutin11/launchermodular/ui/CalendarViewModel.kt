package io.github.lutin11.launchermodular.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.lutin11.launchermodular.data.AppContainer
import io.github.lutin11.launchermodular.data.CalendarSettings
import io.github.lutin11.launchermodular.data.CalendarSettingsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * State and actions of the device calendar page settings (audit P2-6
 * migration).
 *
 * Same rule as the other migrated pages: the settings are read from the
 * preferences once, in the ViewModel, not inside the composition where every
 * swipe back to the page paid for a synchronous disk read.
 */
class CalendarViewModel(private val store: CalendarSettingsStore) : ViewModel() {

    private val _settings = MutableStateFlow(store.load())
    val settings: StateFlow<CalendarSettings> = _settings.asStateFlow()

    /**
     * Replaces the settings and persists them; the page reloads through its
     * `LaunchedEffect(settings)` key, as before the extraction.
     *
     * @param settings full settings set, produced by the dialog with `copy`
     */
    fun update(settings: CalendarSettings) {
        _settings.value = settings
        store.save(settings)
    }

    companion object {
        fun factory(container: AppContainer) = viewModelFactory {
            initializer { CalendarViewModel(container.calendarSettingsStore) }
        }
    }
}
