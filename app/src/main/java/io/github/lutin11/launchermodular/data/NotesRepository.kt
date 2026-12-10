package io.github.lutin11.launchermodular.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Data source of the Notes page: the note list, the one-shot demo note, the
 * sync settings (shared with the other Nextcloud pages through
 * `NextcloudAccountStore`) and the WebDAV calls. Extracted from the
 * composable so a ViewModel can drive it (audit P1-2).
 *
 * The WebDAV client stays constructed per call, as the page built it: the
 * client is cheap to create and bound to the account of the settings it
 * receives, which can change between two calls.
 */
class NotesRepository(
    private val store: NotesStore,
    private val settingsStore: NotesSyncSettingsStore,
    private val tutorialStore: MarkdownTutorialStore
) {

    fun loadNotes(): List<Note> = store.load()

    fun saveNotes(notes: List<Note>) = store.save(notes)

    /**
     * Adds the demo note on the very first run and returns the list to show,
     * the rule the page's start-up effect applied: a list that already carries
     * the demo title is kept as is, and the seeded flag stops any re-run.
     */
    fun seedDemoNote(demoTitle: String): List<Note> {
        if (store.isDemoSeeded())
            return store.load()
        val notes = store.load()
        val seeded =
            if (notes.any { it.title == demoTitle }) notes
            else notes + createMarkdownDemoNote(demoTitle)
        store.save(seeded)
        store.markDemoSeeded()
        return seeded
    }

    fun loadSyncSettings(): NotesSyncSettings = settingsStore.load()

    fun loadLastSync(): Long = settingsStore.loadLastSync()

    fun saveLastSync(timestamp: Long) = settingsStore.saveLastSync(timestamp)

    /** Saving new account settings invalidates the previous last-sync stamp. */
    fun saveSyncSettings(settings: NotesSyncSettings) {
        settingsStore.save(settings)
        settingsStore.saveLastSync(0L)
    }

    fun clearSyncSettings() = settingsStore.clear()

    fun hasSeenMarkdownHelp(): Boolean = tutorialStore.hasSeen()

    fun markMarkdownHelpSeen() = tutorialStore.markSeen()

    /** Blocking WebDAV sync of [notes], moved off the caller thread. */
    suspend fun sync(settings: NotesSyncSettings, notes: List<Note>): SyncResult =
        withContext(Dispatchers.IO) { NextcloudNotesClient(settings).sync(notes) }

    /** Removes the note from the server too; only called when it lives there. */
    suspend fun deleteRemote(settings: NotesSyncSettings, note: Note): ConnectionResult =
        withContext(Dispatchers.IO) { NextcloudNotesClient(settings).delete(note) }
}
