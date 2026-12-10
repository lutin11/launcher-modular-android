package io.github.lutin11.launchermodular.data

import android.content.Context
import io.github.lutin11.launchermodular.NotificationFeed
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.shadows.ShadowLog
import org.robolectric.annotation.Config

/**
 * Tests what the local stores write and read back: the JSON documents kept in
 * SharedPreferences or under the files directory, their defaults when a field
 * is missing, and what they give up when a document cannot be read.
 *
 * These stores are the only memory of the app: a note or a selection that does
 * not survive a save is lost silently, and a page that starts empty is what
 * the user sees. The damaged documents are written by hand, because that is
 * what an interrupted write or an older release leaves behind.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StoreMappingTest {

    private val context: Context
        get() = RuntimeEnvironment.getApplication()

    // ----- Todos ----------------------------------------------------------

    @Test
    fun `todos round trip and are listed newest first`() {
        val store = TodoStore(context)
        val todos = listOf(
            Todo(id = "vieux", name = "Le plus ancien", done = false, createdAt = 1_000L),
            Todo(id = "recent", name = "Le plus recent", done = true, createdAt = 3_000L),
            Todo(id = "milieu", name = "Au milieu", done = false, createdAt = 2_000L)
        )

        store.save(todos)

        assertEquals(listOf("recent", "milieu", "vieux"), store.load().map { it.id })
        assertEquals("Le plus recent", store.load().first().name)
        assertTrue(store.load().first().done)
    }

    @Test
    fun `a todo missing its optional fields keeps its defaults`() {
        context.getSharedPreferences("launcher_todos", Context.MODE_PRIVATE).edit()
            .putString("todos", """[{"id":"sans-champs"}]""")
            .apply()

        val loaded = TodoStore(context).load().single()

        assertEquals("sans-champs", loaded.id)
        assertEquals("", loaded.name)
        assertFalse(loaded.done)
        assertEquals(0L, loaded.createdAt)
    }

    @Test
    fun `a todo list without an identifier is given up entirely`() {
        // The identifier is read strictly, so one element missing it makes the
        // whole document unreadable: the page shows no todo at all.
        context.getSharedPreferences("launcher_todos", Context.MODE_PRIVATE).edit()
            .putString("todos", """[{"name":"sans identifiant"},{"id":"ok"}]""")
            .apply()

        assertTrue(TodoStore(context).load().isEmpty())
    }

    @Test
    fun `a damaged todo list gives no todo`() {
        context.getSharedPreferences("launcher_todos", Context.MODE_PRIVATE).edit()
            .putString("todos", "{ ce n'est pas du json")
            .apply()

        assertTrue(TodoStore(context).load().isEmpty())
    }

    // ----- Notes ----------------------------------------------------------

    @Test
    fun `notes round trip with their remote name and modification time`() {
        val store = NotesStore(context)
        val notes = listOf(
            Note("id-1", "Note de service", "# Titre", 1_700_000_000_000L, "Note-de-service.md"),
            Note("id-2", "Note locale", "Sans sync", 0L, "")
        )

        store.save(notes)

        assertEquals(notes, store.load())
    }

    @Test
    fun `a note missing its remote fields is still readable`() {
        context.getSharedPreferences("launcher_notes", Context.MODE_PRIVATE).edit()
            .putString("notes", """[{"id":"id-1","title":"Seule la note"}]""")
            .apply()

        val loaded = NotesStore(context).load().single()

        assertEquals("Seule la note", loaded.title)
        assertEquals("", loaded.body)
        assertEquals(0L, loaded.updatedAt)
        assertEquals("", loaded.remoteName)
    }

    @Test
    fun `a damaged note list gives no note`() {
        context.getSharedPreferences("launcher_notes", Context.MODE_PRIVATE).edit()
            .putString("notes", "[]")
            .apply()
        assertTrue(NotesStore(context).load().isEmpty())

        context.getSharedPreferences("launcher_notes", Context.MODE_PRIVATE).edit()
            .putString("notes", "[{")
            .apply()
        assertTrue(NotesStore(context).load().isEmpty())
    }

    @Test
    fun `the demo note is seeded only once`() {
        val store = NotesStore(context)
        assertFalse(store.isDemoSeeded())

        store.markDemoSeeded()

        assertTrue(store.isDemoSeeded())
    }

    // ----- Nextcloud account ----------------------------------------------

    @Test
    fun `the account round trips and can be cleared`() {
        val store = NextcloudAccountStore(context)

        store.save(NextcloudAccount("https://cloud.example.org", "alice", "mot-de-passe"))

        assertEquals(
            NextcloudAccount("https://cloud.example.org", "alice", "mot-de-passe"),
            store.load()
        )

        store.clear()
        assertEquals(NextcloudAccount(), store.load())
    }

    @Test
    fun `an incomplete account is not usable`() {
        assertFalse(NextcloudAccount("https://cloud.example.org", "alice", "").configured)
        assertTrue(NextcloudAccount("https://cloud.example.org", "alice", "mot").configured)
    }

    @Test
    fun `a notes-only account is imported once into the shared account`() {
        context.getSharedPreferences("launcher_notes_sync", Context.MODE_PRIVATE).edit()
            .putString("url", "https://ancien.example.org")
            .putString("user", "bruno")
            .putString("password", "ancien-mot")
            .apply()
        val store = NextcloudAccountStore(context)

        assertEquals(
            NextcloudAccount("https://ancien.example.org", "bruno", "ancien-mot"),
            store.load()
        )

        // The import is written back: the next read does not look again.
        assertEquals(
            "https://ancien.example.org",
            context.getSharedPreferences("launcher_nextcloud", Context.MODE_PRIVATE)
                .getString("url", "")
        )
    }

    @Test
    fun `a partial legacy account is not imported`() {
        context.getSharedPreferences("launcher_notes_sync", Context.MODE_PRIVATE).edit()
            .putString("url", "https://incomplet.example.org")
            .putString("user", "bruno")
            .apply()

        assertEquals(NextcloudAccount(), NextcloudAccountStore(context).load())
    }

    // ----- TV guide caches -------------------------------------------------

    @Test
    fun `channels round trip with their source and a name fallback`() {
        val store = TvGuideStore(context)

        store.saveChannels("http://guide.test/tv.xml", listOf(
            TvChannel("une.fr", "UNE"),
            TvChannel("sans-nom", "")
        ))

        assertEquals(listOf("une.fr", "sans-nom"), store.loadChannels().map { it.id })
        assertEquals(listOf("UNE", "sans-nom"), store.loadChannels().map { it.name })
        assertEquals("http://guide.test/tv.xml", store.channelsSourceUrl())
    }

    @Test
    fun `a channel without an identifier is not stored`() {
        val store = TvGuideStore(context)
        store.saveChannels("http://guide.test/tv.xml", listOf(
            TvChannel("", "Introuvable"),
            TvChannel("une.fr", "UNE")
        ))

        assertEquals(listOf("une.fr"), store.loadChannels().map { it.id })
    }

    @Test
    fun `an absent channel cache gives no channel`() {
        val store = TvGuideStore(context)
        File(context.filesDir, "tvguide_channels.json").delete()

        assertTrue(store.loadChannels().isEmpty())
        assertEquals("", store.channelsSourceUrl())
    }

    @Test
    fun `an absent cache stays silent, a damaged one is logged`() {
        // What: the line between a cache that was never written and a cache
        // that cannot be understood (audit P3-10 refinement).
        // How: delete both caches, read them, then write a truncated channels
        // document; the debug log is read through Robolectric's ShadowLog.
        // Expected: absence returns the defaults without any warning, damage
        // still goes through AppLog under the TvGuide tag.
        // Why: on the emulator a fresh install logged a full ENOENT stack for
        // every cache read, drowning the warnings that do matter.
        val store = TvGuideStore(context)
        File(context.filesDir, "tvguide_channels.json").delete()
        File(context.filesDir, "tvguide_programmes.json").delete()
        ShadowLog.clear()

        assertTrue(store.loadChannels().isEmpty())
        assertEquals("", store.channelsSourceUrl())
        assertTrue(store.loadProgrammes().isEmpty())
        assertTrue(ShadowLog.getLogsForTag("TvGuide").isEmpty())

        File(context.filesDir, "tvguide_channels.json").writeText("{tronque")
        assertTrue(store.loadChannels().isEmpty())
        assertEquals(1, ShadowLog.getLogsForTag("TvGuide").size)
    }

    @Test
    fun `programmes round trip through their compact cache`() {
        val store = TvGuideStore(context)
        val programmes = listOf(
            TvProgramme(
                channelId = "une.fr",
                title = "Journal",
                subtitle = "Edition du soir",
                description = "L'actualite",
                category = "Info",
                start = 1_000L,
                stop = 2_000L
            )
        )

        store.saveProgrammes(programmes, fetchedAt = 123_456L)

        assertEquals(programmes, store.loadProgrammes())
        assertEquals(123_456L, store.lastFetchedAt())

        store.clearProgrammes()
        assertTrue(store.loadProgrammes().isEmpty())
        assertEquals(0L, store.lastFetchedAt())
    }

    @Test
    fun `an unusable cached programme is skipped, not fatal`() {
        val store = TvGuideStore(context)
        File(context.filesDir, "tvguide_programmes.json").writeText(
            """
            {"fetched_at":1,"programmes":[
              {"c":"une.fr","t":"Valide","a":1000,"b":2000},
              {"c":"","t":"Sans chaine","a":1000,"b":2000},
              {"c":"une.fr","t":"","a":1000,"b":2000},
              {"c":"une.fr","t":"Sans heure","a":0,"b":2000},
              {"c":"une.fr","t":"Termine avant de commencer","a":2000,"b":1000},
              pas-un-objet
            ]}
            """.trimIndent()
        )

        val loaded = store.loadProgrammes()

        assertEquals(listOf("Valide"), loaded.map { it.title })
        assertEquals("une.fr", loaded.single().channelId)
    }

    @Test
    fun `a damaged programme cache gives no programme`() {
        val store = TvGuideStore(context)
        File(context.filesDir, "tvguide_programmes.json").writeText("{ ce n'est pas du json")

        assertTrue(store.loadProgrammes().isEmpty())
    }

    @Test
    fun `the selected channels round trip as a set`() {
        val store = TvGuideStore(context)

        store.saveSettings(
            TvGuideSettings(
                sourceUrl = "http://guide.test/tv.xml",
                selectedChannelIds = setOf("une.fr", "deux.fr")
            )
        )

        val loaded = store.loadSettings()
        assertEquals("http://guide.test/tv.xml", loaded.sourceUrl)
        assertEquals(setOf("une.fr", "deux.fr"), loaded.selectedChannelIds)
    }

    @Test
    fun `a damaged selection gives an empty one`() {
        context.getSharedPreferences("launcher_tv", Context.MODE_PRIVATE).edit()
            .putString("selected_channels", "[[")
            .apply()

        assertEquals(
            TvGuideSettings(sourceUrl = "", selectedChannelIds = emptySet()),
            TvGuideStore(context).loadSettings()
        )
    }

    // ----- Page settings ---------------------------------------------------

    @Test
    fun `a page configuration round trip and defaults to nothing`() {
        val store = PageConfigStore(context)
        assertTrue(store.load("rss").length() == 0)

        store.save("rss", org.json.JSONObject().put("columns", 3))

        assertEquals(3, store.load("rss").getInt("columns"))

        store.remove("rss")
        assertTrue(store.load("rss").length() == 0)
    }

    @Test
    fun `a damaged page configuration defaults to nothing`() {
        context.getSharedPreferences("launcher_page_configs", Context.MODE_PRIVATE).edit()
            .putString("rss", "{ pas du json")
            .apply()

        assertTrue(PageConfigStore(context).load("rss").length() == 0)
    }

    // ----- Folders, clock and calendar settings -------------------------

    @Test
    fun `the folders tree uri round trips and clears`() {
        val store = FoldersStore(context)
        assertNull(store.treeUri())

        store.saveTree("content://tree/1")
        assertEquals("content://tree/1", FoldersStore(context).treeUri())

        store.clearTree()
        assertNull(FoldersStore(context).treeUri())
    }

    @Test
    fun `the clock settings round trip and the font keeps its default style`() {
        val store = ClockSettingsStore(context)
        assertEquals(ClockFont.SYSTEM, store.load().font)

        store.save(
            ClockSettings(
                fontKey = ClockFont.DSEG_BOLD.key,
                sizePercent = 55,
                fontColor = 0x123456,
                showDate = false
            )
        )

        val loaded = ClockSettingsStore(context).load()
        assertEquals(ClockFont.DSEG_BOLD, loaded.font)
        assertEquals(ClockFontStyle.BOLD, loaded.fontStyle)
        assertEquals(55, loaded.sizePercent)
        assertEquals(0x123456, loaded.fontColor)
        assertFalse(loaded.showDate)
    }

    @Test
    fun `the clock settings clamp the size and inherit the legacy font family`() {
        context.getSharedPreferences("launcher_clock", Context.MODE_PRIVATE).edit()
            .putString("font_family", "dseg7")
            .putInt("size_percent", 150)
            .apply()

        val loaded = ClockSettingsStore(context).load()
        assertEquals(ClockFont.DSEG_REGULAR, loaded.font)
        assertEquals(100, loaded.sizePercent)
    }

    @Test
    fun `the calendar settings round trip the ids and clamp the horizon`() {
        val store = CalendarSettingsStore(context)
        assertEquals(31, store.load().limitDays)

        store.save(
            CalendarSettings(
                limitDays = 900,
                allCalendars = false,
                selectedIds = setOf(7L, 9L)
            )
        )

        val loaded = CalendarSettingsStore(context).load()
        assertEquals(366, loaded.limitDays)
        assertFalse(loaded.allCalendars)
        assertEquals(setOf(7L, 9L), loaded.selectedIds)
    }

    // ----- Page cache and notification feed ------------------------------

    @Test
    fun `the page cache round trips and the typed read drops another type`() {
        val cache = PageCache()
        assertNull(cache.get("root"))

        cache.put("root", listOf(1, 2))

        assertEquals(listOf(1, 2), cache.cached<List<Int>>("root"))
        // A key reused by another page with another type reads as nothing.
        assertNull(cache.cached<String>("root"))

        cache.remove("root")
        assertNull(cache.get("root"))
    }

    @Test
    fun `the notification feed loads the entries persisted on disk`() {
        context.getSharedPreferences("launcher_notifications", Context.MODE_PRIVATE).edit()
            .putString(
                "items",
                org.json.JSONArray()
                    .put(
                        org.json.JSONObject()
                            .put("key", "1|org.example.app")
                            .put("package", "org.example.app")
                            .put("label", "Example")
                            .put("title", "Un message")
                            .put("text", "Bonjour")
                            .put("posted", 123L)
                    )
                    .toString()
            )
            .apply()

        val feed = NotificationFeed(context)
        feed.ensureLoaded()

        val items = feed.items.value
        assertEquals(1, items.size)
        assertEquals("Un message", items[0].title)
        assertEquals("Example", items[0].appLabel)
        assertEquals(123L, items[0].postedAt)
    }

    // ----- Release notes and onboarding ---------------------------------

    @Test
    fun `the release notes store keeps the last seen version`() {
        val store = ReleaseNotesStore(context)
        assertNull(store.lastSeen())

        store.markSeen("1.4.0")

        assertEquals("1.4.0", ReleaseNotesStore(context).lastSeen())
    }

    @Test
    fun `the onboarding store remembers its completion`() {
        val store = OnboardingStore(context)
        assertFalse(store.isCompleted())

        store.complete()

        assertTrue(OnboardingStore(context).isCompleted())
    }
}