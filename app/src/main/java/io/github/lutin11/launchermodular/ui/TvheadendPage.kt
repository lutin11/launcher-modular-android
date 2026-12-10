package io.github.lutin11.launchermodular.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.launch
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.lutin11.launchermodular.R
import io.github.lutin11.launchermodular.data.appContainer
import io.github.lutin11.launchermodular.data.TvProgramme
import io.github.lutin11.launchermodular.data.TvheadendAuthException
import io.github.lutin11.launchermodular.data.TvheadendClient
import io.github.lutin11.launchermodular.data.TvheadendException
import io.github.lutin11.launchermodular.data.TvheadendGuide
import io.github.lutin11.launchermodular.data.TvheadendRecording
import io.github.lutin11.launchermodular.data.TvheadendRecordings
import io.github.lutin11.launchermodular.data.TvheadendSettings
import io.github.lutin11.launchermodular.data.parseTvheadendSettings

@Composable
fun TvheadendPage() {
    val context = LocalContext.current
    val viewModel: TvheadendViewModel =
        viewModel(factory = TvheadendViewModel.factory(appContainer(context)))
    val state by viewModel.state.collectAsState()
    val settings = state.settings
    val guide = state.guide
    val recordings = state.recordings
    val tab = state.tab
    val loading = state.loading
    val actionBusy = state.actionBusy
    val message = state.message
    val messageIsError = state.messageIsError
    val zone = remember { ZoneId.systemDefault() }
    val today = remember { LocalDate.now(zone) }
    var selectedDate by remember { mutableStateOf(today) }
    var showSettings by remember { mutableStateOf(false) }

    LaunchedEffect(settings, tab) {
        if (!settings.configured)
            return@LaunchedEffect
        if (tab == 0) {
            if (guide == null)
                viewModel.loadGuide()
        } else if (recordings == null) {
            viewModel.loadRecordings()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 12.dp, end = 12.dp, top = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.page_tvheadend),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { viewModel.refresh() }, enabled = !loading) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = stringResource(R.string.sync_now),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            IconButton(onClick = { showSettings = true }) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = stringResource(R.string.tvh_settings),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        PrimaryTabRow(
            selectedTabIndex = tab,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.primary
        ) {
            Tab(
                selected = tab == 0,
                onClick = { viewModel.selectTab(0) },
                text = { Text(stringResource(R.string.tvh_guide)) }
            )
            Tab(
                selected = tab == 1,
                onClick = { viewModel.selectTab(1) },
                text = {
                    Text(
                        text = stringResource(R.string.tvh_recordings),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            )
        }

        message?.let {
            Text(
                text = it,
                color = if (messageIsError)
                    MaterialTheme.colorScheme.error
                else
                    MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        if (loading || actionBusy)
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())

        when {
            !settings.configured -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(24.dp)
                ) {
                    Text(
                        text = stringResource(R.string.tvh_not_configured),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(R.string.tvh_hint),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp
                    )
                    Button(onClick = { showSettings = true }) {
                        Text(stringResource(R.string.tvh_configure))
                    }
                }
            }
            tab == 0 -> {
                val data = guide
                if (data == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) { CircularProgressIndicator() }
                } else {
                    val dayStart = selectedDate.atStartOfDay(zone).toInstant().toEpochMilli()
                    val dayEnd = dayStart + TimeUnit.DAYS.toMillis(1)
                    val dayProgrammes = data.programmes.filter {
                        it.start < dayEnd && it.stop > dayStart
                    }
                    TvDaySelector(
                        date = selectedDate,
                        firstDate = today,
                        lastDate = today.plusDays(1),
                        today = today,
                        onPrevious = { selectedDate = selectedDate.minusDays(1) },
                        onNext = { selectedDate = selectedDate.plusDays(1) },
                        onToday = { selectedDate = today }
                    )
                    if (dayProgrammes.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = stringResource(R.string.tvh_no_programmes),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                TextButton(onClick = { viewModel.refresh() }) {
                                    Text(stringResource(R.string.retry))
                                }
                            }
                        }
                    } else {
                        TvGrid(
                            channels = data.channels,
                            programmes = dayProgrammes,
                            dayStart = dayStart,
                            zone = zone,
                            onProgrammeClick = { viewModel.requestProgramme(it) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
            else -> TvheadendRecordingsList(
                recordings = recordings,
                guide = guide,
                loading = loading,
                onCancel = { recording ->
                    viewModel.requestCancel(
                        TvheadendCancelTarget(recording.uuid, recording.title)
                    )
                },
                onRemove = { recording ->
                    viewModel.requestRemove(
                        TvheadendRemoveTarget(recording.uuid, recording.title)
                    )
                },
                modifier = Modifier.weight(1f)
            )
        }
    }

    state.selectedProgramme?.let { programme ->
        val channelName = guide?.channels?.firstOrNull { it.id == programme.channelId }?.name
            ?: programme.channelId
        TvheadendProgrammeDialog(
            programme = programme,
            channelName = channelName,
            zone = zone,
            busy = actionBusy,
            onRecord = { viewModel.record(programme) },
            onCancel = {
                if (programme.dvrUuid.isNotBlank())
                    viewModel.requestCancel(
                        TvheadendCancelTarget(programme.dvrUuid, programme.title)
                    )
            },
            onDismiss = { viewModel.dismissProgramme() }
        )
    }

    state.cancelTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissCancel() },
            title = { Text(stringResource(R.string.tvh_cancel_title)) },
            text = { Text(stringResource(R.string.tvh_cancel_text, target.title)) },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.cancelRecording(target) },
                    enabled = !actionBusy
                ) {
                    Text(stringResource(R.string.tvh_cancel_recording))
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissCancel() }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    state.removeTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissRemove() },
            title = { Text(stringResource(R.string.tvh_delete_title)) },
            text = { Text(stringResource(R.string.tvh_delete_text, target.title)) },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.removeRecording(target) },
                    enabled = !actionBusy
                ) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissRemove() }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showSettings) {
        TvheadendSettingsDialog(
            initial = settings,
            onDismiss = { showSettings = false },
            onSave = { updated ->
                viewModel.saveSettings(updated)
                showSettings = false
            }
        )
    }
}

@Composable
private fun TvheadendProgrammeDialog(
    programme: TvProgramme,
    channelName: String,
    zone: ZoneId,
    busy: Boolean,
    onRecord: () -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit
) {
    val scheduled = programme.dvrState.startsWith("scheduled") ||
        programme.dvrState.startsWith("recording")
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(programme.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = buildString {
                        append(channelName)
                        append(" · ")
                        append(formatTvheadendTime(programme.start, zone))
                        append(" – ")
                        append(formatTvheadendTime(programme.stop, zone))
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
                if (programme.subtitle.isNotBlank()) {
                    Text(
                        text = programme.subtitle,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.Medium
                    )
                }
                if (programme.description.isNotBlank()) {
                    Text(
                        text = programme.description,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontSize = 13.sp
                    )
                }
                if (programme.eventId.isBlank()) {
                    Text(
                        text = stringResource(R.string.tvh_missing_event),
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 10.sp
                    )
                }
            }
        },
        confirmButton = {
            Row {
                if (scheduled || programme.dvrUuid.isNotBlank()) {
                    TextButton(
                        onClick = onCancel,
                        enabled = !busy
                    ) {
                        Text(stringResource(R.string.tvh_cancel_recording))
                    }
                } else if (programme.eventId.isNotBlank()) {
                    Button(
                        onClick = onRecord,
                        enabled = !busy
                    ) {
                        Text(stringResource(R.string.tvh_record))
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close))
            }
        }
    )
}

@Composable
private fun TvheadendRecordingsList(
    recordings: TvheadendRecordings?,
    guide: TvheadendGuide?,
    loading: Boolean,
    onCancel: (TvheadendRecording) -> Unit,
    onRemove: (TvheadendRecording) -> Unit,
    modifier: Modifier = Modifier
) {
    val data = recordings
    if (data == null) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            if (loading)
                CircularProgressIndicator()
            else
                Text(
                    text = stringResource(R.string.tvh_no_recordings),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
        }
        return
    }
    val active = data.upcoming.filter { it.status.startsWith("recording") }
    val scheduled = data.upcoming.filterNot { it.status.startsWith("recording") }
    if (active.isEmpty() && scheduled.isEmpty() && data.finished.isEmpty()) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.tvh_no_recordings),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (active.isNotEmpty()) {
            item {
                TvheadendSectionTitle(stringResource(R.string.tvh_recording_in_progress))
            }
            items(active, key = { "a-${it.uuid}" }) { recording ->
                TvheadendRecordingRow(
                    recording = recording,
                    channel = recordingChannelName(recording, guide),
                    onCancel = { onCancel(recording) }
                )
            }
        }
        if (scheduled.isNotEmpty()) {
            item {
                TvheadendSectionTitle(stringResource(R.string.tvh_upcoming))
            }
            items(scheduled, key = { "u-${it.uuid}" }) { recording ->
                TvheadendRecordingRow(
                    recording = recording,
                    channel = recordingChannelName(recording, guide),
                    onCancel = { onCancel(recording) }
                )
            }
        }
        if (data.finished.isNotEmpty()) {
            item {
                TvheadendSectionTitle(stringResource(R.string.tvh_finished))
            }
            items(data.finished, key = { "f-${it.uuid}" }) { recording ->
                TvheadendRecordingRow(
                    recording = recording,
                    channel = recordingChannelName(recording, guide),
                    onCancel = null,
                    onRemove = { onRemove(recording) }
                )
            }
        }
    }
}

@Composable
private fun TvheadendSectionTitle(text: String) {
    Text(
        text = text,
        color = MaterialTheme.colorScheme.primary,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
    )
}

@Composable
private fun TvheadendRecordingRow(
    recording: TvheadendRecording,
    channel: String,
    onCancel: (() -> Unit)?,
    onRemove: (() -> Unit)? = null
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (recording.status.startsWith("recording")) {
                        Box(
                            modifier = Modifier
                                .padding(end = 5.dp)
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFE53935))
                        )
                    }
                    Text(
                        text = recording.title,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    text = buildString {
                        if (channel.isNotBlank()) {
                            append(channel)
                            append(" · ")
                        }
                        append(formatTvheadendDate(recording.start))
                        if (recording.status.isNotBlank()) {
                            append(" · ")
                            append(tvheadendStatusLabel(recording.status))
                        }
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (onCancel != null) {
                TextButton(onClick = onCancel) {
                    Text(stringResource(R.string.tvh_cancel_recording))
                }
            } else if (onRemove != null) {
                TextButton(onClick = onRemove) {
                    Text(stringResource(R.string.delete))
                }
            }
        }
    }
}

@Composable
private fun TvheadendSettingsDialog(
    initial: TvheadendSettings,
    onDismiss: () -> Unit,
    onSave: (TvheadendSettings) -> Unit
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val invalidUrlMessage = stringResource(R.string.tvh_invalid_url)
    val connectionOkMessage = stringResource(R.string.connection_ok)
    val authFailedMessage = stringResource(R.string.tvh_auth_failed)
    val networkErrorMessage = stringResource(R.string.tvh_network_error)
    var url by remember { mutableStateOf(initial.baseUrl) }
    var user by remember { mutableStateOf(initial.user) }
    var password by remember { mutableStateOf(initial.password) }
    var maxChannels by remember { mutableStateOf(initial.maxChannels.toString()) }
    var showPassword by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }
    var testOk by remember { mutableStateOf(false) }

    fun parsed(): TvheadendSettings? = parseTvheadendSettings(
        url = url,
        user = user,
        password = password,
        maxChannels = maxChannels
    )

    fun test() {
        val target = parsed()
        if (target == null) {
            error = invalidUrlMessage
            return
        }
        error = null
        testResult = null
        scope.launch {
            testing = true
            val result = runCatching { TvheadendClient(target).test() }
            testing = false
            testOk = result.isSuccess
            val failure = result.exceptionOrNull()
            testResult = when {
                result.isSuccess -> connectionOkMessage
                failure is TvheadendAuthException -> authFailedMessage
                failure is TvheadendException && failure.message?.startsWith("HTTP ") == true ->
                    resources.getString(
                        R.string.tvh_server_error,
                        failure.message.orEmpty().removePrefix("HTTP ").toIntOrNull() ?: 0
                    )
                else -> networkErrorMessage
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .imePadding()
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = stringResource(R.string.tvh_settings),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = stringResource(R.string.tvh_hint),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(top = 2.dp, bottom = 8.dp)
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(stringResource(R.string.tvh_url)) },
                    placeholder = { Text("https://tv.example.com") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = stringResource(R.string.tvh_url_hint),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 10.sp
                )
                OutlinedTextField(
                    value = user,
                    onValueChange = { user = it },
                    label = { Text(stringResource(R.string.kodi_user)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                )
                // TODO: la bascule afficher/masquer s'appuie encore sur
                // VisualTransformation, déprécié au profit des champs
                // "secure" state-based ; à migrer sans perdre le masque.
                @Suppress("DEPRECATION")
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(R.string.kodi_password)) },
                    singleLine = true,
                    visualTransformation = if (showPassword)
                        VisualTransformation.None
                    else
                        PasswordVisualTransformation(),
                    trailingIcon = {
                        TextButton(onClick = { showPassword = !showPassword }) {
                            Text(
                                stringResource(
                                    if (showPassword) R.string.hide_password
                                    else R.string.show_password
                                )
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                )
                OutlinedTextField(
                    value = maxChannels,
                    onValueChange = { maxChannels = it.filter(Char::isDigit) },
                    label = { Text(stringResource(R.string.tvh_max_channels)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                )
                error?.let {
                    Text(
                        text = it,
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 11.sp
                    )
                }
                testResult?.let {
                    Text(
                        text = it,
                        color = if (testOk)
                            MaterialTheme.colorScheme.primary
                        else
                            MaterialTheme.colorScheme.error,
                        fontSize = 11.sp
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(onClick = { test() }, enabled = !testing) {
                        Text(stringResource(R.string.test_connection))
                    }
                    if (testing) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .padding(start = 10.dp)
                                .size(18.dp),
                            strokeWidth = 2.dp
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.cancel))
                    }
                    TextButton(onClick = {
                        val target = parsed()
                        if (target == null) {
                            error = invalidUrlMessage
                        } else {
                            error = null
                            onSave(target)
                        }
                    }) {
                        Text(stringResource(R.string.save))
                    }
                }
            }
        }
    }
}

private fun recordingChannelName(
    recording: TvheadendRecording,
    guide: TvheadendGuide?
): String {
    val value = recording.channel
    if (value.isBlank())
        return ""
    return guide?.channels?.firstOrNull { it.id == value }?.name ?: value
}

@Composable
private fun tvheadendStatusLabel(status: String): String = when {
    status.startsWith("recording") -> stringResource(R.string.tvh_status_recording)
    status.startsWith("scheduled") -> stringResource(R.string.tvh_status_scheduled)
    status.startsWith("completed") -> stringResource(R.string.tvh_status_completed)
    else -> status
}

private fun formatTvheadendTime(epochMillis: Long, zone: ZoneId): String =
    Instant.ofEpochMilli(epochMillis)
        .atZone(zone)
        .format(DateTimeFormatter.ofPattern("HH:mm"))

private fun formatTvheadendDate(epochMillis: Long): String =
    Instant.ofEpochMilli(epochMillis)
        .atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("dd/MM HH:mm", Locale.getDefault()))
