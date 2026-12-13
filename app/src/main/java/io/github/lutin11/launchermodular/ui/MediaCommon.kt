package io.github.lutin11.launchermodular.ui

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lutin11.launchermodular.R
import io.github.lutin11.launchermodular.data.MediaRoot
import io.github.lutin11.launchermodular.data.PRIMARY_VOLUME
import io.github.lutin11.launchermodular.data.legacyVolumeRoots
import io.github.lutin11.launchermodular.data.mediaAbsoluteSelection
import io.github.lutin11.launchermodular.data.mediaRelativeSelection
import io.github.lutin11.launchermodular.data.mediaVolumeLabel

/**
 * One file shown by a local media page.
 *
 * @property uri content URI usable by thumbnails and external players
 * @property name display name shown to the user
 * @property size size in bytes
 * @property mimeType MIME type when MediaStore knows it, otherwise null
 */
internal data class MediaItem(
    val uri: Uri,
    val name: String,
    val size: Long,
    val mimeType: String?
)

/**
 * Returns the video permission required by the current API level.
 *
 * @return `READ_MEDIA_VIDEO` from API 33, `READ_EXTERNAL_STORAGE` before
 */
internal fun videoPermission(): String =
    if (Build.VERSION.SDK_INT >= 33)
        Manifest.permission.READ_MEDIA_VIDEO
    else
        Manifest.permission.READ_EXTERNAL_STORAGE

/**
 * Returns the image permission required by the current API level.
 *
 * @return `READ_MEDIA_IMAGES` from API 33, `READ_EXTERNAL_STORAGE` before
 */
internal fun imagePermission(): String =
    if (Build.VERSION.SDK_INT >= 33)
        Manifest.permission.READ_MEDIA_IMAGES
    else
        Manifest.permission.READ_EXTERNAL_STORAGE

/**
 * Tells whether the application may list videos.
 *
 * @param context context used for the permission check
 * @return true when [videoPermission] is granted
 */
internal fun hasVideoPermission(context: Context): Boolean =
    context.hasPermission(videoPermission())

/**
 * Tells whether the application may list images.
 *
 * On API 34+, the partial `READ_MEDIA_VISUAL_USER_SELECTED` grant counts as
 * access: the user picked some pictures and expects them to show.
 *
 * @param context context used for the permission check
 * @return true when images can be listed
 */
internal fun hasImagePermission(context: Context): Boolean {
    if (Build.VERSION.SDK_INT >= 34 &&
        context.hasPermission(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
    )
        return true
    return context.hasPermission(imagePermission())
}

/**
 * Queries [collection] and keeps only the files under [roots].
 *
 * On API 29+ the filter uses `VOLUME_NAME` and `RELATIVE_PATH`; older
 * versions match the absolute `DATA` path of every mounted volume, so a
 * folder stored on an SD card is searched like the internal ones.
 *
 * @param context context used for the query
 * @param collection MediaStore images or video collection
 * @param roots volumes and folders to search; empty returns no item
 * @return matching items, newest first
 */
internal fun queryMedia(
    context: Context,
    collection: Uri,
    roots: List<MediaRoot>
): List<MediaItem> {
    val selection = if (Build.VERSION.SDK_INT >= 29)
        mediaRelativeSelection(roots)
    else
        mediaAbsoluteSelection(roots, legacyVolumeRoots(context))
    if (selection == null)
        return emptyList()
    val result = mutableListOf<MediaItem>()
    context.contentResolver.query(
        collection,
        arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.MIME_TYPE
        ),
        selection.first,
        selection.second,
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

/**
 * Shows the permission explanation and the grant button of a media page.
 *
 * @param text explanation shown above the button
 * @param onGrant called when the user taps the grant button
 * @param modifier modifier applied to the root box
 */
@Composable
internal fun PermissionState(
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
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Button(onClick = onGrant) {
                Text(stringResource(R.string.grant))
            }
        }
    }
}

/**
 * Shows the empty state of a media page and a way to open its settings.
 *
 * @param text explanation shown above the button
 * @param action label of the settings button
 * @param onAction called when the user taps the button
 * @param modifier modifier applied to the root box
 */
@Composable
internal fun MediaEmptyState(
    text: String,
    action: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(24.dp)
        ) {
            Text(
                text = text,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Button(onClick = onAction) {
                Text(action)
            }
        }
    }
}

/**
 * Lets the user add and remove the root folders of one media page.
 *
 * Saving an empty list is allowed on purpose: the page then stays empty
 * until a folder is added again. Without media permission, only the current
 * roots can be edited; the available folders are replaced by a grant
 * button. Each root is shown with its storage volume, because the same
 * folder can exist on the internal storage and on an SD card.
 *
 * @param title dialog title, already localised
 * @param roots configured roots when the dialog opens
 * @param availableFolders folders known to MediaStore, including parents
 * @param permissionGranted whether the page may list available folders
 * @param onGrant called from the grant button when permission is missing
 * @param onSave called with the new list when the user confirms
 * @param onDismiss called when the user cancels or dismisses the dialog
 */
@Composable
internal fun MediaRootsDialog(
    title: String,
    roots: List<MediaRoot>,
    availableFolders: List<MediaRoot>,
    permissionGranted: Boolean,
    onGrant: () -> Unit,
    onSave: (List<MediaRoot>) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val internalLabel = stringResource(R.string.media_volume_internal)
    val volumeLabels = remember(availableFolders, roots, internalLabel) {
        (availableFolders + roots)
            .map { it.volume }
            .distinct()
            .associateWith { volume ->
                if (volume == PRIMARY_VOLUME)
                    internalLabel
                else
                    mediaVolumeLabel(context, volume) ?: volume
            }
    }
    fun labelOf(root: MediaRoot): String =
        "${volumeLabels[root.volume] ?: root.volume} · ${root.path}"

    var current by remember(roots) { mutableStateOf(roots) }
    var filter by remember { mutableStateOf("") }
    val filtered = remember(availableFolders, current, filter, volumeLabels) {
        availableFolders
            .filter { it !in current }
            .filter { folder ->
                filter.isBlank() ||
                    labelOf(folder).contains(filter, ignoreCase = true)
            }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = stringResource(R.string.media_roots_current),
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 13.sp
                )
                if (current.isEmpty()) {
                    Text(
                        text = stringResource(R.string.media_roots_none),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                current.forEach { root ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = labelOf(root),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 14.sp,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { current = current - root }) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = stringResource(R.string.remove),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Text(
                    text = stringResource(R.string.media_roots_available),
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 12.dp)
                )
                if (!permissionGranted) {
                    Text(
                        text = stringResource(R.string.media_roots_no_permission),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    Button(
                        onClick = onGrant,
                        modifier = Modifier.padding(top = 8.dp)
                    ) {
                        Text(stringResource(R.string.grant))
                    }
                } else {
                    OutlinedTextField(
                        value = filter,
                        onValueChange = { filter = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        singleLine = true,
                        placeholder = {
                            Text(stringResource(R.string.media_roots_filter))
                        }
                    )
                    if (filtered.isEmpty()) {
                        Text(
                            text = stringResource(R.string.media_roots_empty),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                    filtered.forEach { folder ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    current = current + folder
                                    filter = ""
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = labelOf(folder),
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 14.sp,
                                modifier = Modifier.padding(start = 8.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(current) }) {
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
