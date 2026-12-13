package io.github.lutin11.launchermodular.ui

import android.Manifest
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.github.lutin11.launchermodular.AppEntry
import io.github.lutin11.launchermodular.AppLog
import io.github.lutin11.launchermodular.NotificationFeed
import io.github.lutin11.launchermodular.findActivity
import io.github.lutin11.launchermodular.isDefaultLauncher
import io.github.lutin11.launchermodular.openAppInfo
import io.github.lutin11.launchermodular.openHomeSettings
import io.github.lutin11.launchermodular.requestDefaultLauncher
import io.github.lutin11.launchermodular.R
import io.github.lutin11.launchermodular.data.BackgroundMode
import io.github.lutin11.launchermodular.data.BackgroundSettings
import io.github.lutin11.launchermodular.data.SEARCH_ENGINES
import io.github.lutin11.launchermodular.data.SettingsBackup
import io.github.lutin11.launchermodular.data.WEATHER_ICON_STYLES
import io.github.lutin11.launchermodular.data.WEATHER_STYLE_LIGHT
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

private val BACKGROUND_COLORS = listOf(
    0xFF111111.toInt(),
    0xFF000000.toInt(),
    0xFF1B2A41.toInt(),
    0xFF263238.toInt(),
    0xFF2E1F3A.toInt(),
    0xFF143D2B.toInt(),
    0xFF3A1F1F.toInt(),
    0xFF4A3B2A.toInt(),
    0xFFE95420.toInt(),
    0xFFECEFF1.toInt()
)

@Composable
fun HomeSettingsScreen(
    homeViewModel: HomeViewModel,
    apps: List<AppEntry>,
    wallpaper: ImageBitmap?,
    background: BackgroundSettings,
    onChooseWallpaper: () -> Unit,
    onRemoveWallpaper: () -> Unit,
    onColorSelected: (Int) -> Unit,
    onOverlayChange: (Float) -> Unit,
    onBlurChange: (Float) -> Unit,
    onResetBackground: () -> Unit,
    onBack: () -> Unit,
    onReplayOnboarding: () -> Unit,
    onRequestPermissions: (Array<String>) -> Unit
) {
    val context = LocalContext.current
    val settings by homeViewModel.settings.collectAsState()
    var city by remember(settings.weatherCity) { mutableStateOf(settings.weatherCity) }
    var apiKey by remember(settings.weatherApiKey) { mutableStateOf(settings.weatherApiKey) }
    var showFavoriteApps by remember { mutableStateOf(false) }
    var infoPage by rememberSaveable { mutableStateOf<String?>(null) }
    val version = remember { appVersionName(context) }
    val settingsScroll = rememberScrollState()
    var defaultLauncher by remember { mutableStateOf(isDefaultLauncher(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME)
                defaultLauncher = isDefaultLauncher(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Weather is saved as the user types; the short pause avoids a network
    // request on every keystroke.
    LaunchedEffect(city, apiKey) {
        val latest = homeViewModel.settings.value
        if (latest.weatherCity != city || latest.weatherApiKey != apiKey) {
            delay(500)
            val current = homeViewModel.settings.value
            if (current.weatherCity != city || current.weatherApiKey != apiKey)
                homeViewModel.updateSettings(
                    current.copy(weatherCity = city, weatherApiKey = apiKey)
                )
        }
    }

    // Leaving the screen before the pause expires must not drop the last
    // keystrokes.
    val latestCity by rememberUpdatedState(city)
    val latestApiKey by rememberUpdatedState(apiKey)
    DisposableEffect(Unit) {
        onDispose {
            val current = homeViewModel.settings.value
            if (current.weatherCity != latestCity || current.weatherApiKey != latestApiKey)
                homeViewModel.updateSettings(
                    current.copy(weatherCity = latestCity, weatherApiKey = latestApiKey)
                )
        }
    }

    val scope = rememberCoroutineScope()
    val backup = remember(context) { SettingsBackup(context) }
    var pendingImport by remember { mutableStateOf<String?>(null) }
    val exportedMessage = stringResource(R.string.backup_exported)
    val exportFailedMessage = stringResource(R.string.backup_export_failed)
    val invalidBackupMessage = stringResource(R.string.backup_import_invalid)
    val restartMessage = stringResource(R.string.backup_restart_required)

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val written = withContext(Dispatchers.IO) {
                    runCatching {
                        val json = backup.export()
                        context.contentResolver.openOutputStream(uri)?.use {
                            it.write(json.toByteArray())
                        } ?: throw IllegalStateException("no output stream")
                    }.isSuccess
                }
                Toast.makeText(
                    context,
                    if (written) exportedMessage else exportFailedMessage,
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val text = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)
                            ?.bufferedReader()
                            ?.use { it.readText() }
                    }.getOrNull()
                }
                if (text == null) {
                    Toast.makeText(context, invalidBackupMessage, Toast.LENGTH_LONG).show()
                    return@launch
                }
                val valid = withContext(Dispatchers.IO) {
                    runCatching { backup.inspect(text) }.isSuccess
                }
                if (valid)
                    pendingImport = text
                else
                    Toast.makeText(context, invalidBackupMessage, Toast.LENGTH_LONG).show()
            }
        }
    }

    BackHandler {
        if (infoPage != null)
            infoPage = null
        else
            onBack()
    }

    if (infoPage != null) {
        when (infoPage) {
            "new" -> NewFeaturesScreen(version = version, onClose = { infoPage = null })
            "about" -> AboutScreen(onBack = { infoPage = null })
            "contributors" -> ContributorsScreen(onBack = { infoPage = null })
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.back),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Text(
                text = stringResource(R.string.home_settings),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(settingsScroll)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SettingsSectionTitle(stringResource(R.string.background))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (background.mode == BackgroundMode.IMAGE && wallpaper != null) {
                    Image(
                        bitmap = wallpaper,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(width = 48.dp, height = 80.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(width = 48.dp, height = 80.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (background.mode == BackgroundMode.COLOR)
                                    Color(background.color)
                                else
                                    MaterialTheme.colorScheme.surfaceVariant
                            )
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.background_hint),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                    Row {
                        TextButton(onClick = onChooseWallpaper) {
                            Text(stringResource(R.string.choose_wallpaper))
                        }
                        if (background.imageUri != null) {
                            TextButton(onClick = onRemoveWallpaper) {
                                Text(stringResource(R.string.remove_wallpaper))
                            }
                        }
                    }
                }
            }

            Text(
                text = stringResource(R.string.background_color),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BACKGROUND_COLORS.forEach { color ->
                    val selected = background.mode == BackgroundMode.COLOR &&
                        background.color == color
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(color))
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected)
                                    MaterialTheme.colorScheme.primary
                                else
                                    MaterialTheme.colorScheme.outline,
                                shape = CircleShape
                            )
                            .clickable { onColorSelected(color) }
                    )
                }
            }

            Text(
                text = stringResource(
                    R.string.background_opacity,
                    (background.overlay * 100).roundToInt()
                ),
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
            Slider(
                state = rememberSyncedSliderState(
                    value = background.overlay,
                    valueRange = 0f..BackgroundSettings.MAX_OVERLAY
                ),
                onValueChange = onOverlayChange
            )

            Text(
                text = stringResource(
                    R.string.background_blur,
                    background.blur.roundToInt()
                ),
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 13.sp
            )
            Slider(
                state = rememberSyncedSliderState(
                    value = background.blur,
                    valueRange = 0f..BackgroundSettings.MAX_BLUR
                ),
                onValueChange = onBlurChange
            )

            TextButton(onClick = onResetBackground) {
                Text(stringResource(R.string.reset_defaults))
            }

            SettingsSectionTitle(stringResource(R.string.search))
            SEARCH_ENGINES.forEach { engine ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            homeViewModel.updateSettings(settings.copy(searchEngine = engine.url))
                        },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = settings.searchEngine == engine.url,
                        onClick = {
                            homeViewModel.updateSettings(settings.copy(searchEngine = engine.url))
                        }
                    )
                    Text(text = engine.label, color = MaterialTheme.colorScheme.onBackground)
                }
            }

            SettingsSectionTitle(stringResource(R.string.widgets))
            SettingsSwitch(stringResource(R.string.show_clock), settings.showClock) {
                homeViewModel.updateSettings(settings.copy(showClock = it))
            }
            SettingsSwitch(stringResource(R.string.analog_clock), settings.analogClock) {
                homeViewModel.updateSettings(
                    settings.copy(analogClock = it),
                    refresh = false
                )
            }
            SettingsSwitch(stringResource(R.string.show_weather), settings.showWeather) {
                homeViewModel.updateSettings(settings.copy(showWeather = it))
            }
            SettingsSwitch(stringResource(R.string.show_alarms), settings.showAlarms) {
                homeViewModel.updateSettings(settings.copy(showAlarms = it))
            }
            SettingsSwitch(stringResource(R.string.show_calls), settings.showCalls) {
                homeViewModel.updateSettings(settings.copy(showCalls = it))
            }
            SettingsSwitch(stringResource(R.string.show_messages), settings.showMessages) {
                homeViewModel.updateSettings(settings.copy(showMessages = it))
            }
            SettingsSwitch(stringResource(R.string.show_calendar), settings.showCalendar) {
                homeViewModel.updateSettings(settings.copy(showCalendar = it))
            }
            SettingsSwitch(stringResource(R.string.show_notifications), settings.showNotifications) {
                homeViewModel.updateSettings(settings.copy(showNotifications = it))
            }
            SettingsSwitch(
                stringResource(R.string.show_favorite_contacts),
                settings.showFavoriteContacts
            ) {
                homeViewModel.updateSettings(settings.copy(showFavoriteContacts = it))
            }
            SettingsSwitch(stringResource(R.string.show_favorite_apps), settings.showFavoriteApps) {
                homeViewModel.updateSettings(settings.copy(showFavoriteApps = it))
            }
            SettingsSwitch(stringResource(R.string.show_all_apps), settings.showAllApps) {
                homeViewModel.updateSettings(settings.copy(showAllApps = it), refresh = false)
            }
            Text(
                text = stringResource(R.string.items_per_widget),
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically
            ) {
                (1..5).forEach { count ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = settings.itemsPerWidget == count,
                            onClick = {
                                homeViewModel.updateSettings(settings.copy(itemsPerWidget = count))
                            }
                        )
                        Text(
                            text = count.toString(),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
            }

            SettingsSectionTitle(stringResource(R.string.weather))
            OutlinedTextField(
                value = city,
                onValueChange = { city = it },
                label = { Text(stringResource(R.string.weather_city)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                label = { Text(stringResource(R.string.weather_api_key)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (apiKey.isBlank()) {
                TextButton(
                    onClick = {
                        val intent = Intent(
                            Intent.ACTION_VIEW,
                            "https://home.openweathermap.org/api_keys".toUri()
                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        try {
                            context.startActivity(intent)
                        } catch (error: Exception) {
                            // Aucun navigateur installé : le lien reste affiché.
                            AppLog.warn("HomeSettings", error)
                        }
                    }
                ) {
                    Text(stringResource(R.string.weather_api_key_link))
                }
            }
            SettingsSwitch(stringResource(R.string.use_fahrenheit), settings.imperialUnits) {
                homeViewModel.updateSettings(
                    settings.copy(weatherCity = city, weatherApiKey = apiKey, imperialUnits = it)
                )
            }

            // Saved immediately, like the other widgets and the search engine.
            Text(
                text = stringResource(R.string.weather_icons),
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
            WEATHER_ICON_STYLES.forEach { style ->
                val label = stringResource(
                    if (style == WEATHER_STYLE_LIGHT)
                        R.string.weather_icons_light
                    else
                        R.string.weather_icons_color
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            homeViewModel.updateSettings(
                                settings.copy(
                                    weatherCity = city,
                                    weatherApiKey = apiKey,
                                    weatherIconStyle = style
                                )
                            )
                        },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = settings.weatherIconStyle == style,
                        onClick = {
                            homeViewModel.updateSettings(
                                settings.copy(
                                    weatherCity = city,
                                    weatherApiKey = apiKey,
                                    weatherIconStyle = style
                                )
                            )
                        }
                    )
                    Text(text = label, color = MaterialTheme.colorScheme.onBackground)
                }
            }

            SettingsSectionTitle(stringResource(R.string.favorites))
            Button(onClick = { showFavoriteApps = true }) {
                Text(stringResource(R.string.edit_favorite_apps))
            }

            SettingsSectionTitle(stringResource(R.string.permissions))
            PermissionSetting(
                label = stringResource(R.string.contacts_permission),
                permission = Manifest.permission.READ_CONTACTS,
                onRequestPermissions = onRequestPermissions
            )
            PermissionSetting(
                label = stringResource(R.string.calendar_permission),
                permission = Manifest.permission.READ_CALENDAR,
                onRequestPermissions = onRequestPermissions
            )
            PermissionSetting(
                label = stringResource(R.string.call_log_permission),
                permission = Manifest.permission.READ_CALL_LOG,
                onRequestPermissions = onRequestPermissions
            )
            PermissionSetting(
                label = stringResource(R.string.sms_permission),
                permission = Manifest.permission.READ_SMS,
                onRequestPermissions = onRequestPermissions
            )
            SettingsActionRow(
                icon = Icons.Default.Notifications,
                title = stringResource(R.string.notifications_permission),
                subtitle = if (NotificationFeed.isAccessGranted(context))
                    stringResource(R.string.granted)
                else
                    stringResource(R.string.grant),
                onClick = { NotificationFeed.openSettings(context) }
            )

            SettingsSectionTitle(stringResource(R.string.launcher))
            SettingsSwitch(stringResource(R.string.default_launcher), defaultLauncher) { checked ->
                if (checked) {
                    if (!isDefaultLauncher(context))
                        requestDefaultLauncher(context)
                } else {
                    // Android has no API to release the home role: send the
                    // user to the system screen where another launcher can be
                    // chosen.
                    openHomeSettings(context)
                }
            }

            SettingsSectionTitle(stringResource(R.string.backup))
            Text(
                text = stringResource(R.string.backup_hint),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp
            )
            SettingsActionRow(
                icon = Icons.Default.Share,
                title = stringResource(R.string.export_settings),
                subtitle = stringResource(R.string.export_settings_hint),
                onClick = {
                    exportLauncher.launch(
                        "launchermodular-settings-${LocalDate.now()}.json"
                    )
                }
            )
            SettingsActionRow(
                icon = Icons.Default.Refresh,
                title = stringResource(R.string.import_settings),
                subtitle = stringResource(R.string.import_settings_hint),
                onClick = {
                    importLauncher.launch(
                        arrayOf("application/json", "text/plain", "application/octet-stream")
                    )
                }
            )
            Text(
                text = stringResource(R.string.backup_contains_secrets),
                color = MaterialTheme.colorScheme.error,
                fontSize = 12.sp
            )

            SettingsSectionTitle(stringResource(R.string.help_and_information))
            SettingsActionRow(
                icon = Icons.Default.Refresh,
                title = stringResource(R.string.help),
                subtitle = stringResource(R.string.replay_welcome),
                onClick = onReplayOnboarding
            )
            SettingsActionRow(
                icon = Icons.Default.Star,
                title = stringResource(R.string.whats_new),
                onClick = { infoPage = "new" }
            )
            SettingsActionRow(
                icon = Icons.Default.Info,
                title = stringResource(R.string.about),
                onClick = { infoPage = "about" }
            )
            SettingsActionRow(
                icon = Icons.Default.Person,
                title = stringResource(R.string.contributors),
                onClick = { infoPage = "contributors" }
            )

            Spacer(Modifier.height(16.dp))
        }
    }

    if (showFavoriteApps) {
        FavoriteAppsDialog(
            apps = apps,
            selected = settings.favoriteApps,
            onSave = { selected ->
                homeViewModel.updateSettings(settings.copy(favoriteApps = selected))
                showFavoriteApps = false
            },
            onDismiss = { showFavoriteApps = false }
        )
    }

    pendingImport?.let { json ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text(stringResource(R.string.import_confirm_title)) },
            text = { Text(stringResource(R.string.import_confirm_text)) },
            confirmButton = {
                TextButton(onClick = {
                    pendingImport = null
                    scope.launch {
                        val restored = withContext(Dispatchers.IO) {
                            runCatching { backup.restore(json) }.isSuccess
                        }
                        if (!restored) {
                            Toast.makeText(
                                context,
                                invalidBackupMessage,
                                Toast.LENGTH_LONG
                            ).show()
                            return@launch
                        }
                        val activity = context.findActivity()
                        if (activity != null)
                            activity.recreate()
                        else
                            Toast.makeText(
                                context,
                                restartMessage,
                                Toast.LENGTH_LONG
                            ).show()
                    }
                }) {
                    Text(stringResource(R.string.restore))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingImport = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun SettingsSectionTitle(text: String) {
    Text(
        text = text,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(top = 8.dp)
    )
}

@Composable
private fun SettingsActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp)
        ) {
            Text(
                text = title,
                color = MaterialTheme.colorScheme.onBackground
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun SettingsSwitch(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun PermissionSetting(
    label: String,
    permission: String,
    onRequestPermissions: (Array<String>) -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    var granted by remember(permission) {
        mutableStateOf(context.hasPermission(permission))
    }
    var asked by rememberSaveable(permission) { mutableStateOf(false) }
    // The permission dialog pauses and resumes the activity without changing
    // the Compose state when the answer is still "denied": tick forces the
    // row to read the new system state on every return.
    var tick by remember(permission) { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner, permission) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                granted = context.hasPermission(permission)
                tick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permanentlyDenied = remember(granted, asked, tick, activity) {
        asked && !granted && activity != null &&
            !activity.shouldShowRequestPermissionRationale(permission)
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f)
        )
        if (granted) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = stringResource(R.string.granted),
                tint = MaterialTheme.colorScheme.primary
            )
        } else {
            TextButton(
                onClick = {
                    if (permanentlyDenied) {
                        openAppInfo(context, context.packageName)
                    } else {
                        asked = true
                        onRequestPermissions(arrayOf(permission))
                    }
                }
            ) {
                Text(
                    stringResource(
                        if (permanentlyDenied) R.string.open_settings else R.string.grant
                    )
                )
            }
        }
    }
}

@Composable
private fun FavoriteAppsDialog(
    apps: List<AppEntry>,
    selected: Set<String>,
    onSave: (Set<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var chosen by remember(selected) { mutableStateOf(selected) }
    var query by remember { mutableStateOf("") }
    val filtered = remember(apps, query) {
        if (query.isBlank()) apps
        else apps.filter { it.label.contains(query, ignoreCase = true) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.edit_favorite_apps)) },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.search_apps)) },
                    leadingIcon = {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp)
                        .padding(top = 8.dp)
                ) {
                    items(count = filtered.size, key = { filtered[it].packageName }) { index ->
                        val app = filtered[index]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    chosen = if (app.packageName in chosen)
                                        chosen - app.packageName
                                    else
                                        chosen + app.packageName
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = app.packageName in chosen,
                                onCheckedChange = { checked ->
                                    chosen = if (checked)
                                        chosen + app.packageName
                                    else
                                        chosen - app.packageName
                                }
                            )
                            Image(
                                bitmap = app.icon,
                                contentDescription = null,
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                            Text(
                                text = app.label,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(start = 8.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(chosen) }) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
