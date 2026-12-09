package io.github.lutin11.launchermodular.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.io.File
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.text.format.Formatter
import io.github.lutin11.launchermodular.R
import io.github.lutin11.launchermodular.data.ThumbnailCache
import io.github.lutin11.launchermodular.data.appContainer
import io.github.lutin11.launchermodular.data.cached

data class MediaItem(
    val uri: Uri,
    val name: String,
    val size: Long,
    val mimeType: String?
)

private fun videoPermission(): String =
    if (Build.VERSION.SDK_INT >= 33)
        Manifest.permission.READ_MEDIA_VIDEO
    else
        Manifest.permission.READ_EXTERNAL_STORAGE

private fun imagePermission(): String =
    if (Build.VERSION.SDK_INT >= 33)
        Manifest.permission.READ_MEDIA_IMAGES
    else
        Manifest.permission.READ_EXTERNAL_STORAGE

private fun hasVideoPermission(context: Context): Boolean =
    context.hasPermission(videoPermission())

private fun hasImagePermission(context: Context): Boolean {
    if (Build.VERSION.SDK_INT >= 34 &&
        context.hasPermission(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
    )
        return true
    return context.hasPermission(imagePermission())
}

@Composable
fun VideosPage(onRequestPermissions: (Array<String>) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var granted by remember { mutableStateOf(hasVideoPermission(context)) }
    val cache = appContainer(context).pageCache
    val cachedVideos = remember { cache.cached<List<MediaItem>>("media_videos") }
    var videos by remember { mutableStateOf(cachedVideos ?: emptyList()) }
    var loading by remember { mutableStateOf(granted && cachedVideos == null) }
    var error by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    val queryErrorMessage = stringResource(R.string.media_query_error)
    val openErrorMessage = stringResource(R.string.open_media_failed)

    fun load() {
        if (!granted)
            return
        scope.launch {
            loading = true
            error = null
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    queryMedia(context, MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
                }
            }
            loading = false
            result.onSuccess {
                videos = it
                cache.put("media_videos", it)
            }.onFailure { error = queryErrorMessage }
        }
    }

    LaunchedEffect(granted) {
        if (granted && cache.get("media_videos") == null)
            load()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val nowGranted = hasVideoPermission(context)
                if (!nowGranted)
                    cache.remove("media_videos")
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
            IconButton(onClick = { load() }) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = stringResource(R.string.sync_now),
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
            onRefresh = { load() },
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
}

@Composable
fun PicturePage(onRequestPermissions: (Array<String>) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var granted by remember { mutableStateOf(hasImagePermission(context)) }
    val cache = appContainer(context).pageCache
    val cachedImages = remember { cache.cached<List<MediaItem>>("media_pictures") }
    var images by remember { mutableStateOf(cachedImages ?: emptyList()) }
    var loading by remember { mutableStateOf(granted && cachedImages == null) }
    var error by remember { mutableStateOf<String?>(null) }
    // Saveable so that an orientation change keeps the full-screen viewer
    // open on the same picture instead of falling back to the grid.
    var viewerIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    val queryErrorMessage = stringResource(R.string.media_query_error)

    fun load() {
        if (!granted)
            return
        scope.launch {
            loading = true
            error = null
            val result = withContext(Dispatchers.IO) {
                runCatching { queryMedia(context, MediaStore.Images.Media.EXTERNAL_CONTENT_URI) }
            }
            loading = false
            result.onSuccess {
                images = it
                cache.put("media_pictures", it)
            }.onFailure { error = queryErrorMessage }
        }
    }

    LaunchedEffect(granted) {
        if (granted && cache.get("media_pictures") == null)
            load()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val nowGranted = hasImagePermission(context)
                if (!nowGranted)
                    cache.remove("media_pictures")
                granted = nowGranted
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.page_picture),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { load() }) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = stringResource(R.string.sync_now),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
        }
        if (error != null && images.isNotEmpty()) {
            Text(
                text = error!!,
                color = MaterialTheme.colorScheme.error,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        RefreshableBox(
            refreshing = loading && images.isNotEmpty(),
            onRefresh = { load() },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            when {
                !granted -> PermissionState(
                    text = stringResource(R.string.image_permission),
                    modifier = Modifier.fillMaxSize(),
                    onGrant = {
                        val permissions = if (Build.VERSION.SDK_INT >= 34)
                            arrayOf(
                                Manifest.permission.READ_MEDIA_IMAGES,
                                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
                            )
                        else
                            arrayOf(imagePermission())
                        onRequestPermissions(permissions)
                    }
                )
                loading && images.isEmpty() -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) { CircularProgressIndicator() }
                error != null && images.isEmpty() -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(error!!, color = MaterialTheme.colorScheme.error)
                }
                images.isEmpty() -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        stringResource(R.string.no_images),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                else -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 104.dp),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(images.size) { index ->
                        MediaThumbnail(
                            context = context,
                            item = images[index],
                            modifier = Modifier
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { viewerIndex = index }
                        )
                    }
                }
            }
        }
    }

    // After a rotation the picture list is queried again: wait for it before
    // opening the viewer so it can restore the same index.
    viewerIndex?.let { index ->
        if (images.isNotEmpty()) {
            PictureViewer(
                images = images,
                initialIndex = index,
                onIndexChange = { viewerIndex = it },
                onClose = { viewerIndex = null }
            )
        }
    }
}

@Composable
private fun PermissionState(
    text: String,
    onGrant: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = text,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(onClick = onGrant) {
                Text(stringResource(R.string.grant))
            }
        }
    }
}

@Composable
private fun MediaThumbnail(context: Context, item: MediaItem, modifier: Modifier) {
    val bitmap by produceState<ImageBitmap?>(initialValue = null, item.uri) {
        // Shared cached thumbnail: instant when scrolling back, no duplicate
        // decode when another page shows the same picture.
        value = ThumbnailCache.load(context, item.uri, 320)?.asImageBitmap()
    }
    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        bitmap?.let {
            Image(
                bitmap = it,
                contentDescription = item.name,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }
    }
}

@Composable
private fun PictureViewer(
    images: List<MediaItem>,
    initialIndex: Int,
    onIndexChange: (Int) -> Unit,
    onClose: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(
        initialPage = initialIndex.coerceIn(0, (images.size - 1).coerceAtLeast(0))
    ) { images.size }
    // Keep the caller's index in sync so a rotation restores the page shown,
    // and not the one the viewer was first opened on.
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }.collect { onIndexChange(it) }
    }
    BackHandler { onClose() }
    // The viewer opens clean: the first tap on the picture reveals the
    // buttons, the second one returns to the grid (user request).
    var controlsVisible by remember { mutableStateOf(false) }
    // While a picture is zoomed in, a drag pans the picture instead of
    // swiping to the next one, so the pager is disabled meanwhile.
    var zoomed by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(color = Color.Black, modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                HorizontalPager(
                    state = pagerState,
                    userScrollEnabled = !zoomed,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    ViewerImage(
                        item = images[page],
                        isActive = pagerState.currentPage == page,
                        onZoomChanged = { value ->
                            if (pagerState.currentPage == page)
                                zoomed = value
                        },
                        onImageTap = {
                            if (controlsVisible)
                                onClose()
                            else
                                controlsVisible = true
                        }
                    )
                }
                if (controlsVisible) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.align(Alignment.TopEnd)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.cancel),
                            tint = Color.White
                        )
                    }
                    if (pagerState.currentPage > 0) {
                        IconButton(
                            onClick = {
                                scope.launch {
                                    pagerState.animateScrollToPage(pagerState.currentPage - 1)
                                }
                            },
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .background(Color.Black.copy(alpha = 0.35f))
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.previous),
                                tint = Color.White
                            )
                        }
                    }
                    if (pagerState.currentPage < pagerState.pageCount - 1) {
                        IconButton(
                            onClick = {
                                scope.launch {
                                    pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                }
                            },
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .background(Color.Black.copy(alpha = 0.35f))
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = stringResource(R.string.next),
                                tint = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ViewerImage(
    item: MediaItem,
    isActive: Boolean,
    onZoomChanged: (Boolean) -> Unit,
    onImageTap: () -> Unit
) {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(initialValue = null, item.uri) {
        value = withContext(Dispatchers.IO) {
            loadDownsampledBitmap(context, item.uri, 2048)?.asImageBitmap()
        }
    }
    // Pinch zoom and pan, reset when the page is left so every picture
    // starts fitted to the screen.
    var scale by remember(item.uri) { mutableFloatStateOf(1f) }
    var offset by remember(item.uri) { mutableStateOf(Offset.Zero) }
    LaunchedEffect(isActive) {
        if (!isActive) {
            scale = 1f
            offset = Offset.Zero
        }
    }
    LaunchedEffect(isActive, scale) {
        onZoomChanged(isActive && scale > 1.01f)
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        val boxWidth = constraints.maxWidth.toFloat()
        val boxHeight = constraints.maxHeight.toFloat()
        bitmap?.let { image ->
            // Size the picture really occupies at fit scale, to clamp the
            // pan to the picture edges (not to the letterbox) once zoomed.
            val fit = min(boxWidth / image.width, boxHeight / image.height)
            val displayWidth = image.width * fit
            val displayHeight = image.height * fit
            // Shared clamp used by the pinch and the one-finger pan: scale
            // between 1x and 5x, translation limited to the zoomed edges.
            fun zoomPan(zoomChange: Float, pan: Offset) {
                val newScale = (scale * zoomChange).coerceIn(1f, 5f)
                val maxX = ((displayWidth * newScale - boxWidth) / 2f).coerceAtLeast(0f)
                val maxY = ((displayHeight * newScale - boxHeight) / 2f).coerceAtLeast(0f)
                offset = Offset(
                    (offset.x + pan.x).coerceIn(-maxX, maxX),
                    (offset.y + pan.y).coerceIn(-maxY, maxY)
                )
                scale = newScale
            }
            Image(
                bitmap = image,
                contentDescription = item.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    }
                    .pointerInput(isActive, boxWidth, boxHeight) {
                        if (!isActive)
                            return@pointerInput
                        // One detector for every drag so the gestures never
                        // fight each other: two fingers zoom and pan, one
                        // finger pans only while zoomed in, and an unmoved
                        // finger is left to the tap detector below (and to
                        // the pager at fit size).
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            var previousPair: Pair<Offset, Offset>? = null
                            do {
                                val event = awaitPointerEvent()
                                val fingers = event.changes
                                    .filter { change -> change.pressed }
                                    .sortedBy { change -> change.id.value }
                                if (fingers.size >= 2) {
                                    val pair = fingers[0].position to fingers[1].position
                                    previousPair?.let { (before0, before1) ->
                                        val span = (pair.first - pair.second).getDistance()
                                        val before = (before0 - before1).getDistance()
                                        zoomPan(
                                            if (before > 0f) span / before else 1f,
                                            ((pair.first + pair.second) - (before0 + before1)) / 2f
                                        )
                                    }
                                    previousPair = pair
                                    fingers.forEach { change -> change.consume() }
                                } else if (fingers.size == 1 && scale > 1f) {
                                    val finger = fingers[0]
                                    zoomPan(1f, finger.position - finger.previousPosition)
                                    finger.consume()
                                    previousPair = null
                                } else {
                                    previousPair = null
                                }
                            } while (event.changes.any { change -> change.pressed })
                        }
                    }
                    .pointerInput(isActive) {
                        if (isActive)
                            detectTapGestures(onTap = { onImageTap() })
                    }
            )
        } ?: CircularProgressIndicator(color = Color.White)
    }
}

private fun queryMedia(context: Context, collection: Uri): List<MediaItem> {
    val result = mutableListOf<MediaItem>()
    context.contentResolver.query(
        collection,
        arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.MIME_TYPE
        ),
        null,
        null,
        "${MediaStore.MediaColumns.DATE_ADDED} DESC"
    )?.use { cursor ->
        while (cursor.moveToNext()) {
            val id = cursor.getLong(0)
            val name = cursor.getString(1) ?: continue
            result.add(
                MediaItem(
                    uri = ContentUris.withAppendedId(collection, id),
                    name = name,
                    size = cursor.getLong(2),
                    mimeType = cursor.getString(3)
                )
            )
        }
    }
    return result
}

internal fun loadDownsampledBitmap(context: Context, uri: Uri, maxSize: Int): android.graphics.Bitmap? {
    val resolver = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    runCatching {
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0)
        return null
    var sample = 1
    while (bounds.outWidth / sample > maxSize || bounds.outHeight / sample > maxSize)
        sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    return runCatching {
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    }.getOrNull()
}
