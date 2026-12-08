package io.github.lutin11.launchermodular.ui

import android.content.Context
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import io.github.lutin11.launchermodular.data.NextcloudNotesClient
import io.github.lutin11.launchermodular.data.Note
import io.github.lutin11.launchermodular.data.NotesStore
import io.github.lutin11.launchermodular.data.NotesSyncSettings
import io.github.lutin11.launchermodular.data.NotesSyncSettingsStore
import io.github.lutin11.launchermodular.data.SyncFailure
import io.github.lutin11.launchermodular.data.SyncResult
import io.github.lutin11.launchermodular.data.createMarkdownDemoNote
import io.github.lutin11.launchermodular.ui.MarkdownTutorialDialog
import io.github.lutin11.launchermodular.ui.MarkdownTutorialStore
import io.github.lutin11.launchermodular.ui.markdownToPlainText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import io.github.lutin11.launchermodular.R

@Composable
internal fun NotesPage() {
    val context = LocalContext.current
    val store = remember { NotesStore(context) }
    val syncStore = remember { NotesSyncSettingsStore(context) }
    val scope = rememberCoroutineScope()
    var notes by remember { mutableStateOf(store.load()) }
    var syncSettings by remember { mutableStateOf(syncStore.load()) }
    var editingNote by remember { mutableStateOf<Note?>(null) }
    var showSyncSettings by remember { mutableStateOf(false) }
    var syncing by remember { mutableStateOf(false) }
    var syncMessage by remember { mutableStateOf<String?>(null) }
    var syncFailed by remember { mutableStateOf(false) }
    var lastSyncAt by remember { mutableLongStateOf(syncStore.loadLastSync()) }
    var noteToDelete by remember { mutableStateOf<Note?>(null) }
    val tutorialStore = remember { MarkdownTutorialStore(context) }
    var showMarkdownHelp by remember { mutableStateOf(!tutorialStore.hasSeen()) }

    fun closeMarkdownHelp() {
        tutorialStore.markSeen()
        showMarkdownHelp = false
    }

    LaunchedEffect(Unit) {
        if (store.isDemoSeeded())
            return@LaunchedEffect
        val demoTitle = context.getString(R.string.markdown_demo_title)
        val seeded = if (notes.any { it.title == demoTitle })
            notes
        else
            notes + createMarkdownDemoNote(demoTitle)
        notes = seeded
        store.save(seeded)
        store.markDemoSeeded()
    }

    fun upsertNote(updated: Note): List<Note> {
        val stamped = updated.copy(updatedAt = System.currentTimeMillis())
        notes = if (notes.any { it.id == stamped.id })
            notes.map { if (it.id == stamped.id) stamped else it }
        else
            notes + stamped
        store.save(notes)
        return notes
    }

    fun startSync(sourceNotes: List<Note> = notes) {
        if (!syncSettings.configured) {
            showSyncSettings = true
            return
        }
        if (syncing)
            return
        scope.launch {
            syncing = true
            syncMessage = null
            val result = withContext(Dispatchers.IO) {
                NextcloudNotesClient(syncSettings).sync(sourceNotes)
            }
            if (result.failure == null) {
                notes = result.notes
                store.save(notes)
                syncFailed = false
                lastSyncAt = System.currentTimeMillis()
                syncStore.saveLastSync(lastSyncAt)
                syncMessage = if (result.downloaded == 0 && result.uploaded == 0) {
                    context.getString(R.string.sync_up_to_date)
                } else {
                    // Joining the two counts with a comma is acceptable for the
                    // languages shipped (en, fr); a richer layout would need a
                    // per-count line instead.
                    val counts = listOfNotNull(
                        if (result.downloaded > 0) context.resources.getQuantityString(
                            R.plurals.sync_downloaded, result.downloaded, result.downloaded
                        ) else null,
                        if (result.uploaded > 0) context.resources.getQuantityString(
                            R.plurals.sync_uploaded, result.uploaded, result.uploaded
                        ) else null
                    )
                    context.getString(R.string.sync_done, counts.joinToString(", "))
                }
            } else {
                syncFailed = true
                syncMessage = syncErrorMessage(context, result)
            }
            syncing = false
        }
    }

    fun deleteNote(note: Note) {
        if (syncing)
            return
        if (syncSettings.configured && note.remoteName.isNotBlank()) {
            scope.launch {
                syncing = true
                syncMessage = null
                val result = withContext(Dispatchers.IO) {
                    NextcloudNotesClient(syncSettings).delete(note)
                }
                if (result.success) {
                    notes = notes.filterNot { it.id == note.id }
                    store.save(notes)
                    syncFailed = false
                    syncMessage = context.getString(R.string.note_deleted)
                } else {
                    syncFailed = true
                    syncMessage = syncErrorMessage(context, result.failure, result.httpCode)
                }
                syncing = false
            }
        } else {
            notes = notes.filterNot { it.id == note.id }
            store.save(notes)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.notes),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f)
            )
            if (syncing) {
                Box(
                    modifier = Modifier.size(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp
                    )
                }
            } else {
                IconButton(onClick = { startSync() }) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = stringResource(R.string.sync_now),
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
            IconButton(
                onClick = {
                    editingNote = Note(
                        UUID.randomUUID().toString(),
                        "",
                        "",
                        updatedAt = System.currentTimeMillis()
                    )
                }
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = stringResource(R.string.new_note),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            IconButton(onClick = { showSyncSettings = true }) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = stringResource(R.string.nextcloud_sync),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            IconButton(onClick = { showMarkdownHelp = true }) {
                Icon(
                    painter = painterResource(R.drawable.ic_help),
                    contentDescription = stringResource(R.string.markdown_help),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        when {
            syncing -> {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
                Text(
                    text = stringResource(R.string.syncing),
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)
                )
            }
            syncMessage != null -> {
                Text(
                    text = syncMessage!!,
                    color = if (syncFailed)
                        MaterialTheme.colorScheme.error
                    else
                        MaterialTheme.colorScheme.primary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
            !syncSettings.configured -> Text(
                text = stringResource(R.string.sync_status_not_configured),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                modifier = Modifier.padding(bottom = 4.dp)
            )
            lastSyncAt > 0L -> Text(
                text = context.getString(
                    R.string.sync_last,
                    java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT)
                        .format(java.util.Date(lastSyncAt))
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                modifier = Modifier.padding(bottom = 4.dp)
            )
            else -> Text(
                text = stringResource(R.string.sync_never),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                modifier = Modifier.padding(bottom = 4.dp)
            )
        }

        if (notes.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.no_notes),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f),
                contentPadding = PaddingValues(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(count = notes.size, key = { notes[it].id }) { index ->
                    val note = notes[index]
                    NoteCard(
                        note = note,
                        onClick = { editingNote = note },
                        onLongClick = { noteToDelete = note }
                    )
                }
            }
        }
    }

    editingNote?.let { note ->
        NoteEditorScreen(
            note = note,
            isNew = notes.none { it.id == note.id },
            syncConfigured = syncSettings.configured,
            onSaveDraft = { updated -> upsertNote(updated) },
            onSaveAndSync = { updated -> startSync(upsertNote(updated)) },
            onDelete = {
                notes = notes.filterNot { it.id == note.id }
                store.save(notes)
                editingNote = null
            },
            onDismiss = { editingNote = null }
        )
    }

    if (showSyncSettings) {
        NotesSyncSettingsDialog(
            settings = syncSettings,
            onSave = { updated ->
                syncStore.save(updated)
                syncStore.saveLastSync(0L)
                syncSettings = updated
                lastSyncAt = 0L
                syncMessage = null
                showSyncSettings = false
            },
            onClear = {
                syncStore.clear()
                syncSettings = NotesSyncSettings()
                lastSyncAt = 0L
                syncMessage = null
                showSyncSettings = false
            },
            onDismiss = { showSyncSettings = false }
        )
    }

    noteToDelete?.let { note ->
        val remoteDeletion =
            syncSettings.configured && note.remoteName.isNotBlank()
        AlertDialog(
            onDismissRequest = { noteToDelete = null },
            title = { Text(stringResource(R.string.delete_note_title)) },
            text = {
                Text(
                    stringResource(
                        if (remoteDeletion)
                            R.string.delete_note_text_remote
                        else
                            R.string.delete_note_text
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        noteToDelete = null
                        deleteNote(note)
                    }
                ) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { noteToDelete = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showMarkdownHelp) {
        MarkdownTutorialDialog(onDismiss = { closeMarkdownHelp() })
    }
}

internal fun syncErrorMessage(context: Context, result: SyncResult): String =
    syncErrorMessage(context, result.failure, result.httpCode)

internal fun syncErrorMessage(
    context: Context,
    failure: SyncFailure?,
    httpCode: Int = 0
): String = when (failure) {
    SyncFailure.AUTHENTICATION -> context.getString(R.string.sync_error_auth)
    SyncFailure.NETWORK -> context.getString(R.string.sync_error_network)
    SyncFailure.CONFIGURATION -> context.getString(R.string.sync_error_config)
    SyncFailure.HTTP -> context.getString(R.string.sync_error_http, httpCode)
    null -> ""
}


@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NoteCard(
    note: Note,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = note.title.ifBlank { stringResource(R.string.untitled) },
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (note.body.isNotBlank()) {
                Text(
                    text = markdownToPlainText(note.body),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
