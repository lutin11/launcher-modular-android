package io.github.lutin11.launchermodular.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.lutin11.launchermodular.R
import io.github.lutin11.launchermodular.data.AppContainer
import io.github.lutin11.launchermodular.data.ConnectionResult
import io.github.lutin11.launchermodular.data.Note
import io.github.lutin11.launchermodular.data.NotesRepository
import io.github.lutin11.launchermodular.data.NotesSyncSettings
import io.github.lutin11.launchermodular.data.SyncResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * State and actions of the Notes page (audit P1-2 migration, local store +
 * remote sync pattern).
 *
 * The sync rules are the ones the composable held: an unconfigured account
 * opens the settings dialog instead of syncing, a sync in flight refuses a
 * new sync and a remote deletion, a successful sync stamps the last-sync
 * time, saving or clearing account settings resets it. `editingNote` and the
 * pending deletion stay in the screen — they are purely visual.
 */
class NotesViewModel(
    application: Application,
    private val repository: NotesRepository
) : AndroidViewModel(application) {

    data class UiState(
        val notes: List<Note> = emptyList(),
        val syncSettings: NotesSyncSettings = NotesSyncSettings(),
        val syncing: Boolean = false,
        val syncMessage: String? = null,
        val syncFailed: Boolean = false,
        val lastSyncAt: Long = 0L,
        val showSyncSettings: Boolean = false,
        val showMarkdownHelp: Boolean = false
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        // The demo note goes in on the very first run, like the start-up
        // effect of the composable did.
        val notes = repository.seedDemoNote(
            getApplication<Application>().getString(R.string.markdown_demo_title)
        )
        _state.value = UiState(
            notes = notes,
            syncSettings = repository.loadSyncSettings(),
            lastSyncAt = repository.loadLastSync()
        )
    }

    /** Stores [updated] with a fresh timestamp and returns the list to show. */
    fun upsertNote(updated: Note): List<Note> {
        val stamped = updated.copy(updatedAt = System.currentTimeMillis())
        val current = _state.value.notes
        val notes = if (current.any { it.id == stamped.id })
            current.map { if (it.id == stamped.id) stamped else it }
        else
            current + stamped
        repository.saveNotes(notes)
        _state.value = _state.value.copy(notes = notes)
        return notes
    }

    /** Local deletion without the server: the editor's Delete action. */
    fun removeNote(note: Note) {
        val notes = _state.value.notes.filterNot { it.id == note.id }
        repository.saveNotes(notes)
        _state.value = _state.value.copy(notes = notes)
    }

    fun deleteNote(note: Note) {
        val current = _state.value
        if (current.syncing)
            return
        if (current.syncSettings.configured && note.remoteName.isNotBlank()) {
            _state.value = current.copy(syncing = true, syncMessage = null)
            viewModelScope.launch {
                val result = repository.deleteRemote(current.syncSettings, note)
                applyRemoteResult(result, note)
            }
        } else {
            removeNote(note)
        }
    }

    fun startSync(sourceNotes: List<Note> = _state.value.notes) {
        val current = _state.value
        if (!current.syncSettings.configured) {
            _state.value = current.copy(showSyncSettings = true)
            return
        }
        if (current.syncing)
            return
        _state.value = current.copy(syncing = true, syncMessage = null)
        viewModelScope.launch {
            val result = repository.sync(_state.value.syncSettings, sourceNotes)
            applySyncResult(result)
        }
    }

    private fun applySyncResult(result: SyncResult) {
        val context = getApplication<Application>()
        _state.value = if (result.failure == null) {
            val now = System.currentTimeMillis()
            repository.saveNotes(result.notes)
            repository.saveLastSync(now)
            _state.value.copy(
                notes = result.notes,
                syncFailed = false,
                lastSyncAt = now,
                syncMessage = syncDoneMessage(result)
            )
        } else {
            _state.value.copy(
                syncFailed = true,
                syncMessage = syncErrorMessage(context, result)
            )
        }.copy(syncing = false)
    }

    private fun applyRemoteResult(result: ConnectionResult, note: Note) {
        val context = getApplication<Application>()
        if (result.success) {
            removeNote(note)
            _state.value = _state.value.copy(
                syncFailed = false,
                syncMessage = context.getString(R.string.note_deleted)
            )
        } else {
            _state.value = _state.value.copy(
                syncFailed = true,
                syncMessage = syncErrorMessage(context, result.failure, result.httpCode)
            )
        }
        _state.value = _state.value.copy(syncing = false)
    }

    private fun syncDoneMessage(result: SyncResult): String {
        val context = getApplication<Application>()
        if (result.downloaded == 0 && result.uploaded == 0)
            return context.getString(R.string.sync_up_to_date)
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
        return context.getString(R.string.sync_done, counts.joinToString(", "))
    }

    fun requestSyncSettings() {
        _state.value = _state.value.copy(showSyncSettings = true)
    }

    fun dismissSyncSettings() {
        _state.value = _state.value.copy(showSyncSettings = false)
    }

    fun saveSyncSettings(updated: NotesSyncSettings) {
        repository.saveSyncSettings(updated)
        _state.value = _state.value.copy(
            syncSettings = updated,
            lastSyncAt = 0L,
            syncMessage = null,
            showSyncSettings = false
        )
    }

    fun clearSyncSettings() {
        repository.clearSyncSettings()
        _state.value = _state.value.copy(
            syncSettings = NotesSyncSettings(),
            lastSyncAt = 0L,
            syncMessage = null,
            showSyncSettings = false
        )
    }

    fun requestMarkdownHelp() {
        _state.value = _state.value.copy(showMarkdownHelp = true)
    }

    /**
     * Shows the Markdown example the first time the page is actually visited.
     * The page calls this when it becomes the current page: merely adding it
     * from the page picker must not open the tutorial behind the dialog.
     */
    fun showMarkdownHelpOnFirstVisit() {
        if (!repository.hasSeenMarkdownHelp())
            _state.value = _state.value.copy(showMarkdownHelp = true)
    }

    fun dismissMarkdownHelp() {
        repository.markMarkdownHelpSeen()
        _state.value = _state.value.copy(showMarkdownHelp = false)
    }

    companion object {
        fun factory(container: AppContainer) = viewModelFactory {
            initializer { NotesViewModel(container.application, container.notesRepository) }
        }
    }
}
