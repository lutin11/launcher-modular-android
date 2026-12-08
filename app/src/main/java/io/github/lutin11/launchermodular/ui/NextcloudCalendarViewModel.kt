package io.github.lutin11.launchermodular.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.lutin11.launchermodular.R
import io.github.lutin11.launchermodular.data.AppContainer
import io.github.lutin11.launchermodular.data.CalendarEndpoint
import io.github.lutin11.launchermodular.data.NcCalendar
import io.github.lutin11.launchermodular.data.NcEvent
import io.github.lutin11.launchermodular.data.NextcloudCalendarRepository
import io.github.lutin11.launchermodular.data.calendarNameFromHref
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** A tapped week-grid slot: opens the new-event dialog with its start. */
data class CalendarSlot(val day: LocalDate, val startMinutes: Int)

/**
 * State and actions of the Nextcloud calendar page (audit P1-2 migration,
 * shared account + CalDAV + events cache pattern).
 *
 * The rules are the ones the composable held: the config is read once from
 * the page store with the shared account as fallback, the events start
 * from the cache, a stale response is dropped through the request counter,
 * the calendar home runs from sixty days ago to a hundred and eighty days
 * ahead, a successful creation appends the event locally then reloads, and
 * saving the settings clears the events only when the endpoint or the
 * selection actually changed. `viewMode`, the current day, the settings
 * dialog and the event detail stay page-local; the new-event dialog moves
 * in because a successful creation closes it.
 */
class NextcloudCalendarViewModel(
    application: Application,
    private val pageId: String,
    private val repository: NextcloudCalendarRepository
) : AndroidViewModel(application) {

    data class UiState(
        val endpoint: CalendarEndpoint = CalendarEndpoint("", "", ""),
        val selected: Set<String> = emptySet(),
        val calendarNames: Map<String, String> = emptyMap(),
        val calendars: List<NcCalendar> = emptyList(),
        val events: List<NcEvent> = emptyList(),
        val loading: Boolean = false,
        val error: String? = null,
        val newEventSlot: CalendarSlot? = null,
        val creatingEvent: Boolean = false,
        val createEventError: String? = null
    )

    /** Guards stale responses, the counter the page held as `loadRequest`. */
    private var loadRequest = 0

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        val saved = repository.loadConfig(pageId)
        _state.value = UiState(
            endpoint = saved.endpoint,
            selected = saved.selected,
            calendarNames = saved.calendarNames,
            calendars = saved.selected.map { href ->
                NcCalendar(href, saved.calendarNames[href] ?: calendarNameFromHref(href))
            },
            events = repository.cachedEvents(pageId, saved.endpoint, saved.selected)
                ?: emptyList()
        )
    }

    /** Cache first, like the page's start-up effect: serve or query. */
    fun loadFromCacheOrQuery() {
        val current = _state.value
        if (!current.endpoint.configured || current.selected.isEmpty())
            return
        val cached = repository.cachedEvents(pageId, current.endpoint, current.selected)
        if (cached != null)
            _state.value = current.copy(events = cached, error = null)
        else
            load()
    }

    /** Queries every selected calendar; a failure keeps the shown events. */
    fun load() {
        val current = _state.value
        if (!current.endpoint.configured || current.selected.isEmpty())
            return
        val endpoint = current.endpoint
        val currentSelected = current.selected
        val chosen = currentSelected.map { href ->
            NcCalendar(href, current.calendarNames[href] ?: calendarNameFromHref(href))
        }
        val zone = ZoneId.systemDefault()
        val start = LocalDate.now(zone).minusDays(60).atStartOfDay(zone)
            .toInstant().toEpochMilli()
        val end = LocalDate.now(zone).plusDays(180).atStartOfDay(zone)
            .toInstant().toEpochMilli()
        val request = ++loadRequest
        _state.value = current.copy(loading = true, error = null)
        viewModelScope.launch {
            val result = repository.queryEvents(endpoint, chosen, start, end)
            if (request != loadRequest)
                return@launch
            _state.value = _state.value.copy(loading = false)
            result.onSuccess { remoteEvents ->
                _state.value = _state.value.copy(events = remoteEvents)
                viewModelScope.launch(Dispatchers.IO) {
                    repository.putCachedEvents(pageId, endpoint, currentSelected, remoteEvents)
                }
            }.onFailure {
                _state.value = _state.value.copy(
                    error = getApplication<Application>()
                        .getString(R.string.nextcloud_calendar_error)
                )
            }
        }
    }

    fun requestNewEvent(slot: CalendarSlot) {
        _state.value = _state.value.copy(newEventSlot = slot, createEventError = null)
    }

    fun dismissNewEvent() {
        _state.value = _state.value.copy(newEventSlot = null, createEventError = null)
    }

    /** PUTs the event; on success appends it locally then reloads. */
    fun createEvent(
        calendar: NcCalendar,
        title: String,
        location: String,
        description: String,
        slot: CalendarSlot,
        durationMinutes: Int
    ) {
        val zone = ZoneId.systemDefault()
        val start = slot.day.atStartOfDay(zone)
            .plusMinutes(slot.startMinutes.toLong())
            .toInstant()
            .toEpochMilli()
        val end = start + durationMinutes * 60_000L
        val endpoint = _state.value.endpoint
        viewModelScope.launch {
            _state.value = _state.value.copy(creatingEvent = true, createEventError = null)
            val result = repository.createEvent(
                endpoint, calendar, title, description, location, start, end
            )
            _state.value = _state.value.copy(creatingEvent = false)
            result.onSuccess { success ->
                if (success) {
                    _state.value = _state.value.copy(
                        events = (_state.value.events + NcEvent(
                            summary = title,
                            description = description,
                            location = location,
                            start = start,
                            end = end,
                            allDay = false,
                            calendarName = calendar.name
                        )).sortedBy { it.start },
                        newEventSlot = null
                    )
                    load()
                } else {
                    _state.value = _state.value.copy(createEventError = createFailedText())
                }
            }.onFailure {
                _state.value = _state.value.copy(createEventError = createFailedText())
            }
        }
    }

    /** Persists endpoint, selection and names; clears events on a change. */
    fun saveSettings(
        newEndpoint: CalendarEndpoint,
        chosen: Set<String>,
        available: List<NcCalendar>
    ) {
        val current = _state.value
        val changed = newEndpoint != current.endpoint || chosen != current.selected
        repository.saveConfig(pageId, newEndpoint, chosen, available)
        _state.value = current.copy(
            endpoint = newEndpoint,
            selected = chosen,
            calendarNames = available
                .filter { it.href in chosen }
                .associate { it.href to it.name },
            calendars = available,
            events = if (changed) emptyList() else current.events
        )
    }

    private fun createFailedText(): String =
        getApplication<Application>().getString(R.string.calendar_event_error)

    companion object {
        fun factory(container: AppContainer, pageId: String) = viewModelFactory {
            initializer {
                NextcloudCalendarViewModel(
                    container.application,
                    pageId,
                    container.nextcloudCalendarRepository
                )
            }
        }
    }
}
