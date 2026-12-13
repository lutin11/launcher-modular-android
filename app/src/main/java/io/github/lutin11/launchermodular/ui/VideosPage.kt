package io.github.lutin11.launchermodular.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.MediaStore
import android.text.format.Formatter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.lutin11.launchermodular.R
import io.github.lutin11.launchermodular.data.MediaRoot
import io.github.lutin11.launchermodular.data.MediaRootsStore
import io.github.lutin11.launchermodular.data.PageType
import io.github.lutin11.launchermodular.data.appContainer
import io.github.lutin11.launchermodular.data.cached
import io.github.lutin11.launchermodular.data.knownMediaFolders
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Local videos page: a list of videos from the configured root folders,
 * opened by an external player.
 *
 * @param onRequestPermissions called when the user grants media access
 */
@Composable
fun VideosPage(onRequestPermissions: (Array<String>) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val rootsStore = remember { MediaRootsStore(context) }
    var roots by remember { mutableStateOf(rootsStore.load(PageType.VIDEOS)) }
    var granted by remember { mutableStateOf(hasVideoPermission(context)) }
    val cache = appContainer(context).pageCache
    var videos by remember {
        mutableStateOf(
            cache.cached<List<MediaItem>>(videosCacheKey(roots)) ?: emptyList()
        )
    }
    var loading by remember {
        mutableStateOf(
            granted && roots.isNotEmpty() &&
                cache.get(videosCacheKey(roots)) == null
        )
    }
    var error by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var availableFolders by remember { mutableStateOf<List<MediaRoot>>(emptyList()) }
    val queryErrorMessage = stringResource(R.string.media_query_error)
    val openErrorMessage = stringResource(R.string.open_media_failed)
    val settingsTitle = stringResource(R.string.media_roots_title_videos)

    fun load(force: Boolean = false) {
        if (!granted || roots.isEmpty()) {
            videos = emptyList()
            loading = false
            error = null
            return
        }
        val key = videosCacheKey(roots)
        if (!force) {
            cache.cached<List<MediaItem>>(key)?.let {
                videos = it
                loading = false
                error = null
                return
            }
        }
        scope.launch {
            loading = true
            error = null
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    queryMedia(context, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, roots)
                }
            }
            loading = false
            result.onSuccess {
                videos = it
                cache.put(key, it)
            }.onFailure { error = queryErrorMessage }
        }
    }

    LaunchedEffect(granted, roots) {
        if (!granted || roots.isEmpty()) {
            videos = emptyList()
            loading = false
            error = null
        } else {
            val stored = cache.cached<List<MediaItem>>(videosCacheKey(roots))
            if (stored != null) {
                videos = stored
                loading = false
                error = null
            } else {
                load()
            }
        }
    }

    LaunchedEffect(showSettings, granted) {
        if (showSettings && granted)
            availableFolders = withContext(Dispatchers.IO) {
                runCatching {
                    knownMediaFolders(context, MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
                }.getOrDefault(emptyList())
            }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val nowGranted = hasVideoPermission(context)
                if (!nowGranted)
                    cache.remove(videosCacheKey(roots))
                granted = nowGranted
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val filtered = remember(videos, query) {
        if (query.isBlank()) videos
        else videos.filter { it.name.contains(query, ignoreCase = true) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.page_videos),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { load(force = true) }) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = stringResource(R.string.sync_now),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            IconButton(onClick = { showSettings = true }) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = stringResource(R.string.settings),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            singleLine = true,
            placeholder = { Text(stringResource(R.string.search_videos)) }
        )
        message?.let {
            Text(
                text = it,
                color = MaterialTheme.colorScheme.error,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        if (error != null && videos.isNotEmpty()) {
            Text(
                text = error!!,
                color = MaterialTheme.colorScheme.error,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        RefreshableBox(
            refreshing = loading && videos.isNotEmpty(),
            onRefresh = { load(force = true) },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            when {
                !granted -> PermissionState(
                    text = stringResource(R.string.video_permission),
                    onGrant = { onRequestPermissions(arrayOf(videoPermission())) },
                    modifier = Modifier.fillMaxSize()
                )
                roots.isEmpty() -> MediaEmptyState(
                    text = stringResource(R.string.media_roots_none_description),
                    action = stringResource(R.string.media_roots_configure),
                    onAction = { showSettings = true },
                    modifier = Modifier.fillMaxSize()
                )
                loading && videos.isEmpty() -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) { CircularProgressIndicator() }
                error != null && videos.isEmpty() -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(error!!, color = MaterialTheme.colorScheme.error)
                }
                filtered.isEmpty() -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        stringResource(R.string.no_videos),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(filtered, key = { it.uri.toString() }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val intent = Intent(Intent.ACTION_VIEW)
                                        .setDataAndType(item.uri, item.mimeType ?: "video/*")
                                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    try {
                                        context.startActivity(intent)
                                    } catch (error: ActivityNotFoundException) {
                                        message = openErrorMessage
                                    }
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(32.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.name,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    fontSize = 15.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = Formatter.formatFileSize(context, item.size),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSettings) {
        MediaRootsDialog(
            title = settingsTitle,
            roots = roots,
            availableFolders = availableFolders,
            permissionGranted = granted,
            onGrant = { onRequestPermissions(arrayOf(videoPermission())) },
            onSave = { updated ->
                if (updated != roots) {
                    cache.remove(videosCacheKey(roots))
                    rootsStore.save(PageType.VIDEOS, updated)
                    roots = updated
                }
                showSettings = false
            },
            onDismiss = { showSettings = false }
        )
    }
}

/** Cache key of the video list for [roots]. */
private fun videosCacheKey(roots: List<MediaRoot>): String =
    "media_videos:" + roots.joinToString("|") { it.key }
