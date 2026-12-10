package io.github.lutin11.launchermodular.ui

import io.github.lutin11.launchermodular.R
import io.github.lutin11.launchermodular.data.MarkdownTutorialStore
import io.github.lutin11.launchermodular.data.Note
import io.github.lutin11.launchermodular.data.NotesRepository
import io.github.lutin11.launchermodular.data.NotesStore
import io.github.lutin11.launchermodular.data.NotesSyncSettings
import io.github.lutin11.launchermodular.data.NotesSyncSettingsStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * What: the synchronous half of the Notes ViewModel migrated in P1-2 — start-up
 * seeding, upsert/remove rules and the sync-settings state transitions.
 *
 * How: a real [NotesRepository] on the Robolectric application context; only
 * the paths that never reach `viewModelScope` are driven (the WebDAV sync and
 * remote deletion stay covered at the client level, `NextcloudWebDavTest`).
 *
 * Expected: the demo note is in the initial state; upsert stamps
 * `updatedAt`, replaces by id or appends, and persists; `removeNote`
 * persists; saving settings updates the state and zeroes the last-sync stamp;
 * clearing resets everything; the Markdown help only opens on an explicit
 * first visit and closing it persists the flag.
 *
 * Why: these rules lived in the composable; the ViewModel must not shift
 * them, and no coroutine test dependency is needed to pin them.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NotesViewModelTest {

    private lateinit var store: NotesStore
    private lateinit var viewModel: NotesViewModel

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        store = NotesStore(context)
        val repository = NotesRepository(
            store,
            NotesSyncSettingsStore(context),
            MarkdownTutorialStore(context)
        )
        viewModel = NotesViewModel(context, repository)
    }

    @Test
    fun `start-up seeds the demo note into the state`() {
        val demoTitle = RuntimeEnvironment.getApplication()
            .getString(R.string.markdown_demo_title)
        assertEquals(listOf(demoTitle), viewModel.state.value.notes.map { it.title })
    }

    @Test
    fun `upsert appends, replaces by id and persists`() {
        val created = viewModel.upsertNote(
            Note(id = "note-1", title = "Shopping", body = "bread")
        ).single { it.id == "note-1" }
        assertTrue(created.updatedAt > 0L)
        val updated = viewModel.upsertNote(created.copy(title = "Shopping list"))
        assertEquals(
            listOf("Shopping list"),
            updated.filter { it.id == "note-1" }.map { it.title }
        )
        assertEquals(
            listOf("Shopping list"),
            store.load().filter { it.id == "note-1" }.map { it.title }
        )
    }

    @Test
    fun `removeNote deletes and persists`() {
        viewModel.upsertNote(Note(id = "note-keep", title = "keep", body = ""))
        viewModel.upsertNote(Note(id = "note-drop", title = "drop", body = ""))
        viewModel.removeNote(Note(id = "note-drop", title = "drop", body = ""))
        assertFalse(viewModel.state.value.notes.any { it.id == "note-drop" })
        assertFalse(store.load().any { it.id == "note-drop" })
    }

    @Test
    fun `saving sync settings updates the state and clears the last sync`() {
        viewModel.saveSyncSettings(
            NotesSyncSettings(
                url = "https://cloud.example.org",
                user = "alice",
                password = "app-password"
            )
        )
        val state = viewModel.state.value
        assertTrue(state.syncSettings.configured)
        assertEquals(0L, state.lastSyncAt)
        assertFalse(state.showSyncSettings)
    }

    @Test
    fun `clearing sync settings resets the state`() {
        viewModel.saveSyncSettings(
            NotesSyncSettings(
                url = "https://cloud.example.org",
                user = "alice",
                password = "app-password"
            )
        )
        viewModel.clearSyncSettings()
        val state = viewModel.state.value
        assertFalse(state.syncSettings.configured)
        assertEquals(0L, state.lastSyncAt)
    }

    @Test
    fun `markdown help opens on first visit and stays closed once dismissed`() {
        // Creating the page from the picker must not open the dialog by
        // itself; only the explicit first visit does.
        assertFalse(viewModel.state.value.showMarkdownHelp)
        viewModel.showMarkdownHelpOnFirstVisit()
        assertTrue(viewModel.state.value.showMarkdownHelp)
        viewModel.dismissMarkdownHelp()
        assertFalse(viewModel.state.value.showMarkdownHelp)
        // A fresh ViewModel must not ask again, even on a first visit.
        val context = RuntimeEnvironment.getApplication()
        val reopened = NotesViewModel(
            context,
            NotesRepository(
                NotesStore(context),
                NotesSyncSettingsStore(context),
                MarkdownTutorialStore(context)
            )
        )
        assertFalse(reopened.state.value.showMarkdownHelp)
        reopened.showMarkdownHelpOnFirstVisit()
        assertFalse(reopened.state.value.showMarkdownHelp)
    }
}
