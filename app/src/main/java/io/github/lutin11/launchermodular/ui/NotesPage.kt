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
import androidx.compose.runtime.remember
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
import java.util.UUID
import io.github.lutin11.launchermodular.data.Note
import io.github.lutin11.launchermodular.data.SyncFailure
import io.github.lutin11.launchermodular.data.SyncResult
import io.github.lutin11.launchermodular.ui.MarkdownTutorialDialog
import io.github.lutin11.launchermodular.ui.markdownToPlainText
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.lutin11.launchermodular.R
import io.github.lutin11.launchermodular.data.appContainer

@Composable
internal fun NotesPage(autoShowHelp: Boolean = false) {
    val context = LocalContext.current
    val viewModel: NotesViewModel =
        viewModel(factory = NotesViewModel.factory(appContainer(context)))
    val state by viewModel.state.collectAsState()
    val notes = state.notes
    val syncSettings = state.syncSettings
    val syncing = state.syncing
    val syncMessage = state.syncMessage
    val syncFailed = state.syncFailed
    val lastSyncAt = state.lastSyncAt
    var editingNote by remember { mutableStateOf<Note?>(null) }
    var noteToDelete by remember { mutableStateOf<Note?>(null) }

    LaunchedEffect(autoShowHelp) {
        if (autoShowHelp)
            viewModel.showMarkdownHelpOnFirstVisit()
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
                IconButton(onClick = { viewModel.startSync() }) {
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
            IconButton(onClick = { viewModel.requestSyncSettings() }) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = stringResource(R.string.nextcloud_sync),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            IconButton(onClick = { viewModel.requestMarkdownHelp() }) {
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
                text = stringResource(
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
            onSaveDraft = { updated -> viewModel.upsertNote(updated) },
            onSaveAndSync = { updated ->
                viewModel.startSync(viewModel.upsertNote(updated))
            },
            onDelete = {
                viewModel.removeNote(note)
                editingNote = null
            },
            onDismiss = { editingNote = null }
        )
    }

    if (state.showSyncSettings) {
        NotesSyncSettingsDialog(
            settings = syncSettings,
            onSave = { viewModel.saveSyncSettings(it) },
            onClear = { viewModel.clearSyncSettings() },
            onDismiss = { viewModel.dismissSyncSettings() }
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
                        viewModel.deleteNote(note)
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

    if (state.showMarkdownHelp) {
        MarkdownTutorialDialog(onDismiss = { viewModel.dismissMarkdownHelp() })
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
