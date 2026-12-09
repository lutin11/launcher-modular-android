package io.github.lutin11.launchermodular.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.RadioButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.lutin11.launchermodular.R
import io.github.lutin11.launchermodular.data.CalendarEndpoint
import io.github.lutin11.launchermodular.data.NcCalendar
import io.github.lutin11.launchermodular.data.NcEvent
import io.github.lutin11.launchermodular.data.NextcloudCalendarClient
import io.github.lutin11.launchermodular.data.appContainer
import io.github.lutin11.launchermodular.data.calendarNameFromHref

private enum class CalendarViewMode(val labelRes: Int) {
    DAY(R.string.calendar_view_day),
    WEEK(R.string.calendar_view_week),
    MONTH(R.string.calendar_view_month)
}

internal fun startOfWeek(date: LocalDate): LocalDate =
    date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

internal fun dayStart(day: LocalDate, zone: ZoneId): Long =
    day.atStartOfDay(zone).toInstant().toEpochMilli()

private fun eventOverlapsDay(event: NcEvent, day: LocalDate, zone: ZoneId): Boolean {
    val eventZone = if (event.allDay) ZoneOffset.UTC else zone
    val from = dayStart(day, eventZone)
    val to = dayStart(day.plusDays(1), eventZone)
    return event.end > from && event.start < to
}

internal fun eventsForDay(
    events: List<NcEvent>,
    day: LocalDate,
    zone: ZoneId
): List<NcEvent> = events
    .filter { eventOverlapsDay(it, day, zone) }
    .sortedWith(compareBy({ !it.allDay }, { it.start }))

private fun formatPeriodLabel(
    mode: CalendarViewMode,
    date: LocalDate,
    locale: Locale
): String = when (mode) {
    CalendarViewMode.DAY -> date.format(
        DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale)
    )
    CalendarViewMode.WEEK -> {
        val start = startOfWeek(date)
        val end = start.plusDays(6)
        val startText = start.format(DateTimeFormatter.ofPattern("d MMM", locale))
        val endText = end.format(DateTimeFormatter.ofPattern("d MMM yyyy", locale))
        "$startText – $endText"
    }
    CalendarViewMode.MONTH -> date.format(
        DateTimeFormatter.ofPattern("MMMM yyyy", locale)
    )
}

@Composable
fun NextcloudCalendarPage(pageId: String) {
    val context = LocalContext.current
    val locale = currentLocale
    val viewModel: NextcloudCalendarViewModel =
        viewModel(factory = NextcloudCalendarViewModel.factory(appContainer(context), pageId))
    val state by viewModel.state.collectAsState()
    val endpoint = state.endpoint
    val selected = state.selected
    val calendars = state.calendars
    val events = state.events
    val loading = state.loading
    val error = state.error
    var viewMode by rememberSaveable(pageId) { mutableStateOf(CalendarViewMode.MONTH) }
    var currentDayEpoch by rememberSaveable(pageId) { mutableLongStateOf(LocalDate.now().toEpochDay()) }
    val currentDate = LocalDate.ofEpochDay(currentDayEpoch)
    var showSettings by remember { mutableStateOf(false) }
    var selectedEvent by remember { mutableStateOf<NcEvent?>(null) }

    fun load() {
        if (!endpoint.configured || selected.isEmpty()) {
            showSettings = true
            return
        }
        viewModel.load()
    }

    LaunchedEffect(endpoint, selected) {
        if (endpoint.configured && selected.isNotEmpty())
            viewModel.loadFromCacheOrQuery()
    }


    fun movePeriod(direction: Int) {
        val target = when (viewMode) {
            CalendarViewMode.DAY -> currentDate.plusDays(direction.toLong())
            CalendarViewMode.WEEK -> currentDate.plusWeeks(direction.toLong())
            CalendarViewMode.MONTH -> currentDate
                .plusMonths(direction.toLong())
                .withDayOfMonth(1)
        }
        currentDayEpoch = target.toEpochDay()
    }

    fun selectDate(day: LocalDate) {
        currentDayEpoch = day.toEpochDay()
        viewMode = CalendarViewMode.DAY
    }

    if (showSettings) {
        NextcloudCalendarSettingsDialog(
            initialEndpoint = endpoint,
            calendars = calendars,
            selected = selected,
            onSave = { newEndpoint, chosen, available ->
                viewModel.saveSettings(newEndpoint, chosen, available)
                showSettings = false
            },
            onDismiss = { showSettings = false }
        )
    }

    selectedEvent?.let { event ->
        AlertDialog(
            onDismissRequest = { selectedEvent = null },
            title = { Text(event.summary.ifBlank { stringResource(R.string.untitled) }) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        formatNcTime(context, event),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (event.location.isNotBlank())
                        Text(event.location)
                    if (event.description.isNotBlank())
                        Text(event.description)
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedEvent = null }) {
                    Text(stringResource(R.string.close))
                }
            }
        )
    }

    state.newEventSlot?.let { slot ->
        val writable = selected.map { href ->
            calendars.firstOrNull { it.href == href }
                ?: NcCalendar(href, calendarNameFromHref(href))
        }
        NewCalendarEventDialog(
            slot = slot,
            zone = ZoneId.systemDefault(),
            calendars = writable,
            saving = state.creatingEvent,
            error = state.createEventError,
            onDismiss = { viewModel.dismissNewEvent() },
            onCreate = { calendar, title, location, description, duration ->
                viewModel.createEvent(calendar, title, location, description, slot, duration)
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.page_nextcloud_calendar),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = {
                if (selected.isEmpty() || !endpoint.configured)
                    showSettings = true
                else if (!loading)
                    load()
            }) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = stringResource(R.string.sync_now),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            IconButton(onClick = { showSettings = true }) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = stringResource(R.string.calendar_settings),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        if (loading && events.isNotEmpty()) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        }
        if (error != null && events.isNotEmpty()) {
            Text(
                text = error!!,
                color = MaterialTheme.colorScheme.error,
                fontSize = 12.sp,
                modifier = Modifier.padding(vertical = 4.dp)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { movePeriod(-1) }) {
                Icon(
                    imageVector = Icons.Default.KeyboardArrowLeft,
                    contentDescription = stringResource(R.string.previous),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Text(
                text = formatPeriodLabel(viewMode, currentDate, locale),
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { movePeriod(1) }) {
                Icon(
                    imageVector = Icons.Default.KeyboardArrowRight,
                    contentDescription = stringResource(R.string.next),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            TextButton(onClick = { currentDayEpoch = LocalDate.now().toEpochDay() }) {
                Text(
                    text = stringResource(R.string.calendar_today),
                    fontSize = 11.sp
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            CalendarViewMode.values().forEach { mode ->
                val selectedMode = mode == viewMode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(32.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (selectedMode)
                                MaterialTheme.colorScheme.primary
                            else
                                MaterialTheme.colorScheme.surfaceVariant
                        )
                        .clickable { viewMode = mode },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(mode.labelRes),
                        color = if (selectedMode)
                            MaterialTheme.colorScheme.onPrimary
                        else
                            MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        when {
            !endpoint.configured -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.nextcloud_calendar_configure),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(onClick = { showSettings = true }) {
                        Text(stringResource(R.string.caldav_configure))
                    }
                }
            }
            loading && events.isEmpty() -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) { CircularProgressIndicator() }
            selected.isEmpty() -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.caldav_select_calendars),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(onClick = { showSettings = true }) {
                        Text(stringResource(R.string.caldav_configure))
                    }
                }
            }
            error != null && events.isEmpty() -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(error!!, color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = { load() }) {
                        Text(stringResource(R.string.retry))
                    }
                }
            }
            else -> when (viewMode) {
                CalendarViewMode.DAY -> DayCalendarView(
                    events = events,
                    date = currentDate,
                    onEventClick = { selectedEvent = it },
                    modifier = Modifier
                        .fillMaxSize()
                        .weight(1f)
                )
                CalendarViewMode.WEEK -> WeekCalendarView(
                    events = events,
                    date = currentDate,
                    onEventClick = { selectedEvent = it },
                    onDayClick = { selectDate(it) },
                    onSlotClick = { day, minutes ->
                        viewModel.requestNewEvent(CalendarSlot(day, minutes))
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .weight(1f)
                )
                CalendarViewMode.MONTH -> MonthCalendarView(
                    events = events,
                    date = currentDate,
                    onDayClick = { selectDate(it) },
                    modifier = Modifier
                        .fillMaxSize()
                        .weight(1f)
                )
            }
        }
    }

}

@Composable
private fun NewCalendarEventDialog(
    slot: CalendarSlot,
    zone: ZoneId,
    calendars: List<NcCalendar>,
    saving: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onCreate: (NcCalendar, String, String, String, Int) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var duration by remember { mutableIntStateOf(60) }
    var selectedHref by remember(calendars) {
        mutableStateOf(calendars.firstOrNull()?.href.orEmpty())
    }
    val locale = currentLocale
    val calendar = calendars.firstOrNull { it.href == selectedHref }
    val start = slot.day.atStartOfDay(zone)
        .plusMinutes(slot.startMinutes.toLong())
    val end = start.plusMinutes(duration.toLong())
    val formatter = DateTimeFormatter.ofPattern("dd/MM HH:mm", locale)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.calendar_new_event)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "${start.format(formatter)} – ${end.format(formatter)}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
                if (calendars.size > 1) {
                    Text(
                        text = stringResource(R.string.calendar_event_calendar),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                    calendars.forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedHref = item.href },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedHref == item.href,
                                onClick = { selectedHref = item.href }
                            )
                            Text(
                                text = item.name,
                                color = MaterialTheme.colorScheme.onBackground,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else if (calendar != null) {
                    Text(
                        text = calendar.name,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.calendar_event_title)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = { Text(stringResource(R.string.calendar_event_location)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(stringResource(R.string.calendar_event_description)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 72.dp)
                )
                Text(
                    text = stringResource(R.string.calendar_event_duration),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(30, 60, 90, 120).forEach { minutes ->
                        FilterChip(
                            selected = duration == minutes,
                            onClick = { duration = minutes },
                            label = {
                                Text(stringResource(R.string.calendar_minutes, minutes))
                            }
                        )
                    }
                }
                error?.let {
                    Text(
                        text = it,
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (calendar != null && title.isNotBlank()) {
                        onCreate(
                            calendar,
                            title.trim(),
                            location.trim(),
                            description.trim(),
                            duration
                        )
                    }
                },
                enabled = !saving && title.isNotBlank() && calendar != null
            ) {
                Text(stringResource(R.string.calendar_event_create))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
private fun NextcloudCalendarSettingsDialog(
    initialEndpoint: CalendarEndpoint,
    calendars: List<NcCalendar>,
    selected: Set<String>,
    onSave: (CalendarEndpoint, Set<String>, List<NcCalendar>) -> Unit,
    onDismiss: () -> Unit
) {
    var url by remember(initialEndpoint.url) { mutableStateOf(initialEndpoint.url) }
    var user by remember(initialEndpoint.user) { mutableStateOf(initialEndpoint.user) }
    var password by remember(initialEndpoint.password) { mutableStateOf(initialEndpoint.password) }
    var passwordVisible by remember { mutableStateOf(false) }
    var loaded by remember { mutableStateOf(calendars) }
    var chosen by remember(selected) { mutableStateOf(selected) }
    var loading by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<Boolean?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var loadedFingerprint by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val noCalendarsMessage = stringResource(R.string.no_calendars_found)
    val caldavErrorMessage = stringResource(R.string.caldav_error)

    fun candidate() = CalendarEndpoint(
        url = url.trim().let { if (it.endsWith("/")) it else "$it/" },
        user = user.trim(),
        password = password
    )

    fun loadCalendars(saveAfter: Boolean) {
        if (loading)
            return
        val endpoint = candidate()
        if (!endpoint.configured)
            return
        val fingerprint = endpoint.toString()
        if (saveAfter && status == true && loadedFingerprint == fingerprint) {
            onSave(endpoint, chosen, loaded)
            return
        }
        loading = true
        status = null
        error = null
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    NextcloudCalendarClient(
                        endpoint.url,
                        endpoint.user,
                        endpoint.password
                    ).listCalendars()
                }
            }
            loading = false
            result.onSuccess { available ->
                loaded = available
                chosen = chosen.intersect(available.map { it.href }.toSet())
                if (available.isEmpty()) {
                    status = false
                    error = noCalendarsMessage
                } else {
                    status = true
                    loadedFingerprint = fingerprint
                    if (saveAfter && chosen.isNotEmpty())
                        onSave(endpoint, chosen, available)
                }
            }.onFailure {
                status = false
                error = caldavErrorMessage
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.calendar_settings)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.caldav_hint),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it; status = null; error = null },
                    label = { Text(stringResource(R.string.caldav_address)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = user,
                    onValueChange = { user = it; status = null; error = null },
                    label = { Text(stringResource(R.string.nextcloud_user)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it; status = null; error = null },
                    label = { Text(stringResource(R.string.nextcloud_password)) },
                    singleLine = true,
                    visualTransformation = if (passwordVisible)
                        androidx.compose.ui.text.input.VisualTransformation.None
                    else
                        androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    trailingIcon = {
                        TextButton(onClick = { passwordVisible = !passwordVisible }) {
                            Text(
                                text = stringResource(
                                    if (passwordVisible)
                                        R.string.hide_password
                                    else
                                        R.string.show_password
                                ),
                                fontSize = 11.sp
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = { loadCalendars(saveAfter = false) },
                        enabled = !loading && url.isNotBlank() && user.isNotBlank() && password.isNotBlank()
                    ) {
                        Text(
                            text = stringResource(
                                if (loading) R.string.testing_connection else R.string.caldav_load
                            )
                        )
                    }
                    if (!loading && status != null) {
                        Icon(
                            imageVector = if (status == true)
                                androidx.compose.material.icons.Icons.Default.Check
                            else
                                androidx.compose.material.icons.Icons.Default.Close,
                            contentDescription = stringResource(
                                if (status == true) R.string.connection_ok
                                else R.string.connection_failed
                            ),
                            tint = if (status == true)
                                CallIncomingColor
                            else
                                MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                error?.let {
                    Text(
                        text = it,
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp
                    )
                }
                if (loaded.isNotEmpty() && chosen.isEmpty()) {
                    Text(
                        text = stringResource(R.string.caldav_select_one),
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp
                    )
                }
                if (loaded.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.calendars),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                    loaded.forEach { calendar ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    chosen = if (calendar.href in chosen)
                                        chosen - calendar.href
                                    else
                                        chosen + calendar.href
                                },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = calendar.href in chosen,
                                onCheckedChange = null
                            )
                            Text(
                                text = calendar.name,
                                color = MaterialTheme.colorScheme.onBackground,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val current = candidate()
                    // Saving an unchanged endpoint does not need another
                    // PROPFIND: the loaded list already contains the names.
                    if (current == initialEndpoint && loaded.isNotEmpty())
                        onSave(current, chosen, loaded)
                    else
                        loadCalendars(saveAfter = true)
                },
                enabled = !loading &&
                    url.isNotBlank() &&
                    user.isNotBlank() &&
                    password.isNotBlank() &&
                    (loaded.isEmpty() || chosen.isNotEmpty())
            ) {
                Text(
                    text = stringResource(
                        if (loading) R.string.testing_connection else R.string.save
                    )
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}


internal fun formatNcTime(context: Context, event: NcEvent): String {
    if (event.allDay)
        return context.getString(R.string.all_day)
    val format = android.text.format.DateFormat.getTimeFormat(context)
    return format.format(Date(event.start)) + " – " + format.format(Date(event.end))
}
