package io.github.lutin11.launchermodular.ui

import android.Manifest
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import io.github.lutin11.launchermodular.AppEntry
import io.github.lutin11.launchermodular.AppLog
import io.github.lutin11.launchermodular.NotificationEntry
import io.github.lutin11.launchermodular.NotificationFeed
import io.github.lutin11.launchermodular.launchApp
import io.github.lutin11.launchermodular.openAppInfo
import io.github.lutin11.launchermodular.R
import io.github.lutin11.launchermodular.data.Calculator
import io.github.lutin11.launchermodular.data.HomeSettings
import io.github.lutin11.launchermodular.data.appContainer
import io.github.lutin11.launchermodular.data.openAlarmSettings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

@Composable
fun HomePage(
    homeViewModel: HomeViewModel,
    apps: List<AppEntry>,
    onOpenSettings: () -> Unit,
    onRequestPermissions: (Array<String>) -> Unit
) {
    val context = LocalContext.current
    val settings by homeViewModel.settings.collectAsState()
    val weather by homeViewModel.weather.collectAsState()
    val weatherUnavailable by homeViewModel.weatherUnavailable.collectAsState()
    val summaries by homeViewModel.summaries.collectAsState()
    val favoriteContacts by homeViewModel.favoriteContacts.collectAsState()
    val feed = appContainer(context).notificationFeed
    val notifications by feed.items.collectAsState()
    LaunchedEffect(Unit) { feed.ensureLoaded() }

    var query by rememberSaveable { mutableStateOf("") }
    var contactResults by remember { mutableStateOf<List<ContactEntry>>(emptyList()) }
    val searchInteraction = remember { MutableInteractionSource() }
    val searchFocused by searchInteraction.collectIsFocusedAsState()
    val searchFocusRequester = remember { FocusRequester() }
    var searchActive by remember { mutableStateOf(false) }

    LaunchedEffect(searchActive) {
        if (searchActive)
            try {
                // Le champ peut ne pas être encore attaché à la fenêtre.
                searchFocusRequester.requestFocus()
            } catch (error: Exception) {
                AppLog.warn("Home", error)
            }
    }

    LaunchedEffect(query) {
        if (query.length >= 2 && context.hasPermission(Manifest.permission.READ_CONTACTS)) {
            delay(250)
            contactResults = homeViewModel.searchContacts(query)
        } else {
            contactResults = emptyList()
        }
    }

    val matchingApps = remember(apps, query) {
        if (query.isBlank()) emptyList()
        else apps.filter { it.label.contains(query, ignoreCase = true) }.take(6)
    }
    val calculation = remember(query) { Calculator.evaluate(query) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(
                        1.dp,
                        if (searchFocused) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                        // TODO: migrer vers l'API state (rememberTextFieldState) quand
                        // la sauvegarde de la requête (rememberSaveable) aura un
                        // équivalent ; la surcharge value/onValueChange est dépréciée.
                        @Suppress("DEPRECATION")
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(searchFocusRequester)
                                .focusProperties { canFocus = searchActive }
                                .onFocusChanged {
                                    if (!it.isFocused)
                                        searchActive = false
                                },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            interactionSource = searchInteraction,
                            decorationBox = { innerTextField ->
                                Box(contentAlignment = Alignment.CenterStart) {
                                    if (query.isEmpty()) {
                                        Text(
                                            text = stringResource(R.string.home_search_hint),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    innerTextField()
                                }
                            }
                        )
                        if (query.isNotEmpty()) {
                            // Web search, like the original widget: the same
                            // home/assets/websearch glyph inside the bar once
                            // the user typed something. It opens the browser
                            // then returns the bar to its empty state.
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        openWebSearch(context, query, settings.searchEngine)
                                        query = ""
                                        searchActive = false
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_websearch),
                                    contentDescription = stringResource(R.string.web_search),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .clickable { query = "" },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
                if (!searchActive) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clip(RoundedCornerShape(22.dp))
                            .clickable { searchActive = true }
                    )
                }
            }
            IconButton(onClick = onOpenSettings, modifier = Modifier.padding(start = 4.dp)) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = stringResource(R.string.home_settings),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        if (query.isBlank()) {
            HomeContent(
                settings = settings,
                weather = weather,
                weatherUnavailable = weatherUnavailable,
                summaries = summaries,
                notifications = notifications,
                favoriteContacts = favoriteContacts,
                apps = apps,
                onOpenSettings = onOpenSettings,
                onRequestPermissions = onRequestPermissions,
                onToggleClock = {
                    homeViewModel.updateSettings(
                        settings.copy(analogClock = !settings.analogClock),
                        refresh = false
                    )
                }
            )
        } else {
            HomeSearchResults(
                query = query,
                apps = matchingApps,
                contacts = contactResults,
                contactsPermission = context.hasPermission(Manifest.permission.READ_CONTACTS),
                calculation = calculation,
                onRequestContacts = {
                    onRequestPermissions(arrayOf(Manifest.permission.READ_CONTACTS))
                }
            )
        }
    }
}

@Composable
private fun HomeContent(
    settings: HomeSettings,
    weather: WeatherInfo?,
    weatherUnavailable: Boolean,
    summaries: HomeSummaries,
    notifications: List<NotificationEntry>,
    favoriteContacts: List<ContactEntry>,
    apps: List<AppEntry>,
    onOpenSettings: () -> Unit,
    onRequestPermissions: (Array<String>) -> Unit,
    onToggleClock: () -> Unit
) {
    val context = LocalContext.current
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            now = LocalDateTime.now()
        }
    }
    val favoriteApps = remember(apps, settings.favoriteApps) {
        apps.filter { it.packageName in settings.favoriteApps }
    }
    var weatherExpanded by rememberSaveable { mutableStateOf(false) }
    var flippedContact by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(flippedContact) {
        if (flippedContact != null) {
            delay(2500)
            flippedContact = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (settings.showClock && settings.showWeather) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = if (weatherExpanded)
                    Alignment.Top
                else
                    Alignment.CenterVertically
            ) {
                ClockWidget(
                    modifier = Modifier.weight(1f),
                    analog = settings.analogClock,
                    now = now,
                    onToggle = onToggleClock
                )
                WeatherCard(
                    modifier = Modifier.weight(1f),
                    settings = settings,
                    weather = weather,
                    unavailable = weatherUnavailable,
                    expanded = weatherExpanded,
                    onToggle = { weatherExpanded = !weatherExpanded },
                    onOpenSettings = onOpenSettings
                )
            }
        } else {
            if (settings.showClock) {
                ClockWidget(
                    modifier = Modifier.fillMaxWidth(),
                    analog = settings.analogClock,
                    now = now,
                    onToggle = onToggleClock
                )
            }
            if (settings.showWeather) {
                WeatherCard(
                    modifier = Modifier.fillMaxWidth(),
                    settings = settings,
                    weather = weather,
                    unavailable = weatherUnavailable,
                    expanded = weatherExpanded,
                    onToggle = { weatherExpanded = !weatherExpanded },
                    onOpenSettings = onOpenSettings
                )
            }
        }

        if (settings.showAlarms || settings.showCalls || settings.showMessages || settings.showCalendar) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (settings.showAlarms) {
                        WidgetSection(
                            title = stringResource(R.string.next_alarm),
                            icon = Icons.Default.Notifications,
                            onClick = { openAlarmSettings(context) }
                        ) {
                            if (summaries.alarms.isEmpty()) {
                                EmptyWidgetText(stringResource(R.string.no_alarm))
                            } else {
                                summaries.alarms.forEach { alarm ->
                                    Text(
                                        text = alarm.title,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    }
                    if (settings.showCalls) {
                        WidgetSection(
                            title = stringResource(R.string.last_calls),
                            icon = Icons.Default.Phone
                        ) {
                            if (!context.hasPermission(Manifest.permission.READ_CALL_LOG)) {
                                InlinePermission(
                                    text = stringResource(R.string.call_log_permission),
                                    onGrant = {
                                        onRequestPermissions(arrayOf(Manifest.permission.READ_CALL_LOG))
                                    }
                                )
                            } else if (summaries.calls.isEmpty()) {
                                EmptyWidgetText(stringResource(R.string.no_recent_calls))
                            } else {
                                summaries.calls.forEach { call -> WidgetEntry(call) }
                            }
                        }
                    }
                    if (settings.showMessages) {
                        WidgetSection(
                            title = stringResource(R.string.last_messages),
                            icon = Icons.Default.Email
                        ) {
                            if (!context.hasPermission(Manifest.permission.READ_SMS)) {
                                InlinePermission(
                                    text = stringResource(R.string.sms_permission),
                                    onGrant = {
                                        onRequestPermissions(arrayOf(Manifest.permission.READ_SMS))
                                    }
                                )
                            } else if (summaries.messages.isEmpty()) {
                                EmptyWidgetText(stringResource(R.string.no_recent_messages))
                            } else {
                                summaries.messages.forEach { message -> WidgetEntry(message) }
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (settings.showCalendar) {
                        WidgetSection(
                            title = stringResource(R.string.events),
                            icon = Icons.Default.Info
                        ) {
                            if (!context.hasPermission(Manifest.permission.READ_CALENDAR)) {
                                InlinePermission(
                                    text = stringResource(R.string.calendar_permission),
                                    onGrant = {
                                        onRequestPermissions(arrayOf(Manifest.permission.READ_CALENDAR))
                                    }
                                )
                            } else if (summaries.events.isEmpty()) {
                                EmptyWidgetText(stringResource(R.string.no_events))
                            } else {
                                summaries.events.forEach { event -> EventWidgetEntry(event) }
                            }
                        }
                    }
                    if (settings.showNotifications) {
                        WidgetSection(
                            title = stringResource(R.string.notifications),
                            icon = Icons.Default.Notifications
                        ) {
                            if (!NotificationFeed.isAccessGranted(context)) {
                                InlinePermission(
                                    text = stringResource(R.string.notifications_permission),
                                    onGrant = { NotificationFeed.openSettings(context) }
                                )
                            } else if (notifications.isEmpty()) {
                                EmptyWidgetText(stringResource(R.string.no_notifications))
                            } else {
                                notifications
                                    .take(settings.itemsPerWidget)
                                    .forEach { entry -> NotificationWidgetEntry(entry) }
                            }
                        }
                    }
                }
            }
        }

        if (settings.showFavoriteContacts) {
            SectionTitle(stringResource(R.string.favorite_contacts))
            if (!context.hasPermission(Manifest.permission.READ_CONTACTS)) {
                PermissionRow(
                    text = stringResource(R.string.contacts_permission),
                    onGrant = {
                        onRequestPermissions(arrayOf(Manifest.permission.READ_CONTACTS))
                    }
                )
            } else if (favoriteContacts.isEmpty()) {
                Text(
                    text = stringResource(R.string.no_favorite_contacts),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    favoriteContacts.forEach { contact ->
                        ContactFlipTile(
                            contact = contact,
                            flipped = flippedContact == contact.number,
                            onToggle = {
                                flippedContact =
                                    if (flippedContact == contact.number) null
                                    else contact.number
                            },
                            onCall = {
                                flippedContact = null
                                dial(context, contact.number)
                            },
                            onMessage = {
                                flippedContact = null
                                message(context, contact.number)
                            }
                        )
                    }
                }
            }
        }

        if (settings.showFavoriteApps) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionTitle(stringResource(R.string.favorite_apps), Modifier.weight(1f))
                TextButton(onClick = onOpenSettings) {
                    Text(stringResource(R.string.edit))
                }
            }
            if (favoriteApps.isEmpty()) {
                Text(
                    text = stringResource(R.string.no_favorite_apps),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    favoriteApps.forEach { app ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { launchApp(context, app.packageName) }
                                .padding(4.dp)
                        ) {
                            Image(
                                bitmap = app.icon,
                                contentDescription = app.label,
                                modifier = Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)),
                                contentScale = ContentScale.Fit
                            )
                            Text(
                                text = app.label,
                                color = MaterialTheme.colorScheme.onBackground,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.width(64.dp)
                            )
                        }
                    }
                }
            }
        }

        if (settings.showAllApps && apps.isNotEmpty()) {
            SectionTitle(stringResource(R.string.all_applications))
            apps.chunked(4).forEach { rowApps ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    rowApps.forEach { app ->
                        HomeAppTile(app = app, modifier = Modifier.weight(1f))
                    }
                    repeat(4 - rowApps.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomeAppTile(app: AppEntry, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(
                onClick = { launchApp(context, app.packageName) },
                onLongClick = { openAppInfo(context, app.packageName) }
            )
            .padding(vertical = 6.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Image(
            bitmap = app.icon,
            contentDescription = app.label,
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(14.dp)),
            contentScale = ContentScale.Fit
        )
        Text(
            text = app.label,
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 11.sp,
            lineHeight = 13.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
internal fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        modifier = modifier.padding(top = 4.dp)
    )
}
