package io.github.lutin11.launchermodular.data

import android.app.Application
import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * What: the settings backup round-trip and its refusal rules.
 *
 * How: a real Robolectric application context, a `launcher_home` preference
 * file filled with one value of each supported type, then export, clear and
 * restore. Invalid documents are fed to [SettingsBackup.restore] while the
 * preferences are observed.
 *
 * Expected: every type comes back unchanged; a foreign format or a file name
 * outside `launcher_*` is rejected without writing anything.
 *
 * Why: a restore silently changing a type or half-applying a corrupt file
 * would leave the launcher in an unusable state.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsBackupTest {

    private lateinit var application: Application
    private lateinit var backup: SettingsBackup

    @Before
    fun setUp() {
        application = RuntimeEnvironment.getApplication()
        backup = SettingsBackup(application)
        preferences().edit().clear().commit()
    }

    @Test
    fun `export and restore preserve every supported preference type`() {
        preferences().edit()
            .putBoolean("show_clock", false)
            .putInt("items_per_widget", 4)
            .putLong("timestamp", 42L)
            .putFloat("overlay", 0.55f)
            .putString("city", "Brest")
            .putStringSet("favorite_apps", setOf("org.example.a", "org.example.b"))
            .commit()

        val json = backup.export()
        preferences().edit().clear().commit()

        val snapshot = backup.restore(json)

        assertTrue(snapshot.files >= 1)
        val restored = preferences().all
        assertEquals(false, restored["show_clock"])
        assertEquals(4, restored["items_per_widget"])
        assertEquals(42L, restored["timestamp"])
        assertEquals(0.55f, restored["overlay"] as Float, 0.0001f)
        assertEquals("Brest", restored["city"])
        assertEquals(
            setOf("org.example.a", "org.example.b"),
            restored["favorite_apps"] as Set<*>
        )
    }

    @Test
    fun `the media root folders are exported and restored`() {
        val roots = listOf(
            MediaRoot(PRIMARY_VOLUME, "DCIM"),
            MediaRoot("1234-5678", "DCIM")
        )
        MediaRootsStore(application).save(PageType.PICTURE, roots)

        val json = backup.export()
        MediaRootsStore(application).save(PageType.PICTURE, emptyList())

        backup.restore(json)

        assertEquals(
            roots,
            MediaRootsStore(application).load(PageType.PICTURE)
        )
    }

    @Test
    fun `a SAF tree root is exported and restored`() {
        val root = MediaRoot(
            "",
            "",
            "content://com.android.providers.downloads.documents/tree/raw%3A1"
        )
        MediaRootsStore(application).save(PageType.FOLDERS, listOf(root))

        val json = backup.export()
        MediaRootsStore(application).save(PageType.FOLDERS, emptyList())

        backup.restore(json)

        assertEquals(
            listOf(root),
            MediaRootsStore(application).load(PageType.FOLDERS)
        )
    }

    @Test
    fun `a foreign document is rejected before writing anything`() {
        preferences().edit().putBoolean("show_clock", true).commit()
        val before = preferences().all

        val result = runCatching {
            backup.restore("""{"format":"something.else","version":1,"files":{}}""")
        }

        assertTrue(result.isFailure)
        assertEquals(before, preferences().all)
    }

    @Test
    fun `a preference file outside the launcher namespace is rejected`() {
        val result = runCatching {
            backup.restore(
                """{"format":"launchermodular.settings","version":1,""" +
                    """"files":{"other_prefs":{}}}"""
            )
        }

        assertTrue(result.isFailure)
    }

    private fun preferences() =
        application.getSharedPreferences("launcher_home", Context.MODE_PRIVATE)
}
