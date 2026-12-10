package io.github.lutin11.launchermodular.data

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
 * What: the Notes data layer extracted from the page (P1-2) — one-shot demo
 * seeding, the account-settings round trip through the shared Nextcloud
 * account store, the last-sync reset and the tutorial flag.
 *
 * How: real stores on the Robolectric application context; the WebDAV calls
 * are not exercised here, the client itself is covered by
 * `NextcloudWebDavTest`.
 *
 * Expected: the demo note is added exactly once and never duplicated, saving
 * settings stores the credentials and zeroes the last-sync stamp, clearing
 * removes everything, the tutorial flag persists.
 *
 * Why: these rules were held by the composable; pinning them in the
 * repository is what makes the Notes ViewModel migration safe.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NotesRepositoryTest {

    private lateinit var store: NotesStore
    private lateinit var settingsStore: NotesSyncSettingsStore
    private lateinit var repository: NotesRepository

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        store = NotesStore(context)
        settingsStore = NotesSyncSettingsStore(context)
        repository = NotesRepository(
            store,
            settingsStore,
            MarkdownTutorialStore(context)
        )
    }

    @Test
    fun `demo note is seeded once and never again`() {
        val seeded = repository.seedDemoNote("Demo note")
        assertEquals(listOf("Demo note"), seeded.map { it.title })
        assertTrue(store.isDemoSeeded())
        // A second run must not touch the list again.
        repository.saveNotes(emptyList())
        assertTrue(repository.seedDemoNote("Demo note").isEmpty())
    }

    @Test
    fun `an existing demo title is not duplicated on seeding`() {
        store.save(
            listOf(Note(id = "kept-1", title = "Demo note", body = "mine"))
        )
        val seeded = repository.seedDemoNote("Demo note")
        assertEquals(1, seeded.count { it.title == "Demo note" })
        assertEquals("mine", seeded.single().body)
    }

    @Test
    fun `saving settings stores the account and resets the last sync`() {
        settingsStore.saveLastSync(5_000L)
        repository.saveSyncSettings(
            NotesSyncSettings(
                url = "https://cloud.example.org",
                user = "alice",
                password = "app-password",
                folder = "Carnets"
            )
        )
        assertEquals(0L, repository.loadLastSync())
        val loaded = repository.loadSyncSettings()
        assertEquals("https://cloud.example.org", loaded.url)
        assertEquals("alice", loaded.user)
        assertEquals("Carnets", loaded.folder)
        assertTrue(loaded.configured)
    }

    @Test
    fun `clearing settings leaves nothing configured`() {
        repository.saveSyncSettings(
            NotesSyncSettings(
                url = "https://cloud.example.org",
                user = "alice",
                password = "app-password"
            )
        )
        settingsStore.saveLastSync(9_000L)
        repository.clearSyncSettings()
        assertFalse(repository.loadSyncSettings().configured)
        assertEquals(0L, repository.loadLastSync())
    }

    @Test
    fun `the markdown tutorial flag persists`() {
        assertFalse(repository.hasSeenMarkdownHelp())
        repository.markMarkdownHelpSeen()
        assertTrue(repository.hasSeenMarkdownHelp())
    }
}
