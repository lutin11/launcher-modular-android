package io.github.lutin11.launchermodular.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.github.lutin11.launchermodular.AppLog
import io.github.lutin11.launchermodular.R
import io.github.lutin11.launchermodular.data.MediaRoot
import io.github.lutin11.launchermodular.data.PageType
import io.github.lutin11.launchermodular.data.appContainer
import io.github.lutin11.launchermodular.data.cached

data class FolderEntry(
    val uri: Uri,
    val name: String,
    val isDirectory: Boolean,
    val mimeType: String?
)

/**
 * Device folders page: browses the configured SAF roots and shares the files
 * they contain.
 *
 * The page starts on the list of roots. Tapping one opens it with the
 * document tree browser; the back action returns to the root list. The gear
 * opens the shared root folder settings, which adds a folder through the
 * system picker and removes one with the trash action.
 */
@Composable
fun FoldersPage() {
    val context = LocalContext.current
    val store = appContainer(context).mediaRootsStore
    val cache = appContainer(context).pageCache
    val scope = rememberCoroutineScope()
    var roots by remember { mutableStateOf(store.load(PageType.FOLDERS)) }
    var currentRoot by remember { mutableStateOf<MediaRoot?>(null) }
    var currentUri by remember { mutableStateOf<Uri?>(null) }
    var currentName by remember { mutableStateOf("") }
    var history by remember { mutableStateOf<List<Pair<Uri?, String>>>(emptyList()) }
    var entries by remember(currentRoot) {
        mutableStateOf(
            currentRoot?.let { root ->
                cache.cached<List<FolderEntry>>(foldersCacheKey(root, null))
            } ?: emptyList()
        )
    }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    val accessLostMessage = stringResource(R.string.folder_access_lost)
    val loadErrorMessage = stringResource(R.string.folders_error)
    val shareErrorMessage = stringResource(R.string.folders_share_failed)
    val settingsTitle = stringResource(R.string.media_roots_title_folders)
    val invalidSelectionMessage = stringResource(R.string.root_folders_invalid)
    val internalLabel = stringResource(R.string.media_volume_internal)

    fun treeOf(root: MediaRoot): Uri? = root.treeUri?.toUri()

    fun hasGrant(uri: Uri): Boolean =
        context.contentResolver.persistedUriPermissions.any {
            it.uri == uri && it.isReadPermission
        }

    fun load(root: MediaRoot?, uri: Uri?, name: String, force: Boolean = false) {
        val tree = root?.let(::treeOf) ?: return
        if (!hasGrant(tree)) {
            entries = emptyList()
            error = accessLostMessage
            return
        }
        currentUri = uri
        currentName = name
        val key = foldersCacheKey(root, uri)
        if (!force) {
            val stored = cache.cached<List<FolderEntry>>(key)
            if (stored != null) {
                entries = stored
                error = null
                return
            }
        }
        scope.launch {
            loading = true
            error = null
            val result = withContext(Dispatchers.IO) {
                runCatching { listChildren(context, tree, uri) }
            }
            loading = false
            result.onSuccess {
                entries = it
                cache.put(key, it)
            }.onFailure { error = loadErrorMessage }
        }
    }

    fun enterRoot(root: MediaRoot) {
        currentRoot = root
        currentUri = null
        currentName = ""
        history = emptyList()
        error = null
        message = null
        load(root, null, "")
    }

    fun leaveRoot() {
        currentRoot = null
        currentUri = null
        currentName = ""
        history = emptyList()
        entries = emptyList()
        error = null
        message = null
    }

    fun goBack() {
        if (history.isNotEmpty()) {
            val previous = history.last()
            history = history.dropLast(1)
            entries = emptyList()
            error = null
            load(currentRoot, previous.first, previous.second)
        } else {
            leaveRoot()
        }
    }

    // A saved folder that is no longer configured must not stay open, and a
    // folder picked again keeps the page on its fresh SAF grant.
    LaunchedEffect(roots) {
        val open = currentRoot ?: return@LaunchedEffect
        val updated = roots.firstOrNull { it.key == open.key }
        when {
            updated == null -> leaveRoot()
            updated != open -> enterRoot(updated)
        }
    }

    BackHandler(enabled = currentRoot != null) { goBack() }

    val openRoot = currentRoot
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (currentRoot != null) {
                IconButton(onClick = { goBack() }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.back),
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
            Text(
                text = stringResource(R.string.page_folders),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f)
            )
            if (currentRoot != null) {
                IconButton(onClick = { load(currentRoot, currentUri, currentName, force = true) }) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = stringResource(R.string.sync_now),
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
            IconButton(onClick = { showSettings = true }) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = stringResource(R.string.settings),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        Text(
            text = when {
                openRoot == null && roots.isEmpty() ->
                    stringResource(R.string.no_folder)
                openRoot == null -> stringResource(R.string.media_roots_current)
                currentName.isBlank() ->
                    mediaRootLabel(context, openRoot, internalLabel)
                else -> currentName
            },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp)
        )

        message?.let {
            Text(
                text = it,
                color = MaterialTheme.colorScheme.error,
                fontSize = 12.sp,
                modifier = Modifier.padding(vertical = 4.dp)
            )
        }

        if (error != null && entries.isNotEmpty()) {
            Text(
                text = error!!,
                color = MaterialTheme.colorScheme.error,
                fontSize = 12.sp,
                modifier = Modifier.padding(vertical = 4.dp)
            )
        }

        RefreshableBox(
            refreshing = loading && entries.isNotEmpty(),
            onRefresh = {
                if (currentRoot != null)
                    load(currentRoot, currentUri, currentName, force = true)
            },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            when {
                currentRoot == null && roots.isEmpty() -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.no_folder),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(onClick = { showSettings = true }) {
                            Text(stringResource(R.string.root_folders_add))
                        }
                    }
                }
                currentRoot == null -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(roots, key = { it.key }) { root ->
                        FolderRootRow(
                            label = mediaRootLabel(context, root, internalLabel),
                            onClick = { enterRoot(root) }
                        )
                    }
                }
                loading && entries.isEmpty() -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) { CircularProgressIndicator() }
                error != null && entries.isEmpty() -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = error!!,
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 13.sp
                        )
                        Button(
                            onClick = {
                                load(currentRoot, currentUri, currentName, force = true)
                            }
                        ) {
                            Text(stringResource(R.string.retry))
                        }
                    }
                }
                entries.isEmpty() -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.folder_empty),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(entries, key = { it.uri.toString() }) { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    if (entry.isDirectory) {
                                        history = history + (currentUri to currentName)
                                        entries = emptyList()
                                        error = null
                                        load(currentRoot, entry.uri, entry.name)
                                    } else {
                                        val shared = shareFile(context, entry)
                                        if (!shared)
                                            message = shareErrorMessage
                                    }
                                }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                painter = painterResource(
                                    if (entry.isDirectory) R.drawable.ic_folder
                                    else R.drawable.ic_file
                                ),
                                contentDescription = null,
                                tint = if (entry.isDirectory)
                                    MaterialTheme.colorScheme.primary
                                else
                                    MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(24.dp)
                            )
                            Text(
                                text = entry.name,
                                color = MaterialTheme.colorScheme.onBackground,
                                fontSize = 15.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSettings) {
        RootFoldersDialog(
            title = settingsTitle,
            roots = roots,
            invalidSelectionMessage = invalidSelectionMessage,
            persistPermission = true,
            onSave = { updated ->
                if (updated != roots) {
                    // A removed root keeps its grant forever otherwise; the
                    // system caps the persisted grants of an application.
                    roots
                        .filterNot { old -> updated.any { it.key == old.key } }
                        .forEach { old ->
                            old.treeUri?.toUri()?.let { tree ->
                                runCatching {
                                    context.contentResolver
                                        .releasePersistableUriPermission(
                                            tree,
                                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                                        )
                                }.onFailure { AppLog.warn("Folders", it) }
                            }
                        }
                    store.save(PageType.FOLDERS, updated)
                    roots = updated
                }
                showSettings = false
            },
            onDismiss = { showSettings = false }
        )
    }
}

/**
 * One configured root on the folders page.
 *
 * @param label storage volume and path, already localised
 * @param onClick opens the root in the document tree browser
 */
@Composable
private fun FolderRootRow(label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_folder),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp)
        )
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 15.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

private fun foldersCacheKey(root: MediaRoot, folder: Uri?): String =
    "saf_folders:${root.key}:${folder?.toString().orEmpty()}"

private fun listChildren(
    context: Context,
    tree: Uri,
    folder: Uri?
): List<FolderEntry> {
    val parentDocument = if (folder == null)
        DocumentsContract.getTreeDocumentId(tree)
    else
        DocumentsContract.getDocumentId(folder)
    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentDocument)
    val entries = mutableListOf<FolderEntry>()
    context.contentResolver.query(
        childrenUri,
        arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        ),
        null,
        null,
        null
    )?.use { cursor ->
        while (cursor.moveToNext()) {
            val documentId = cursor.getString(0) ?: continue
            val name = cursor.getString(1) ?: continue
            if (name.startsWith("."))
                continue
            val mime = cursor.getString(2)
            entries.add(
                FolderEntry(
                    uri = DocumentsContract.buildDocumentUriUsingTree(tree, documentId),
                    name = name,
                    isDirectory = mime == DocumentsContract.Document.MIME_TYPE_DIR,
                    mimeType = mime
                )
            )
        }
    }
    return entries.sortedWith(
        compareBy<FolderEntry> { !it.isDirectory }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
    )
}

private fun shareFile(context: Context, entry: FolderEntry): Boolean {
    return try {
        val mime = entry.mimeType ?: context.contentResolver.getType(entry.uri)
            ?: "application/octet-stream"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, entry.uri)
            clipData = ClipData.newRawUri(entry.name, entry.uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, null))
        true
    } catch (error: Exception) {
        AppLog.warn("Folders", error)
        false
    }
}
