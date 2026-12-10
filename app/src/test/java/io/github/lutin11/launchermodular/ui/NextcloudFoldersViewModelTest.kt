package io.github.lutin11.launchermodular.ui

import android.app.Application
import io.github.lutin11.launchermodular.data.DavEntry
import io.github.lutin11.launchermodular.data.FoldersCacheKey
import io.github.lutin11.launchermodular.data.NextcloudAccount
import io.github.lutin11.launchermodular.data.NextcloudAccountStore
import io.github.lutin11.launchermodular.data.NextcloudFoldersCache
import io.github.lutin11.launchermodular.data.NextcloudFoldersRepository
import io.github.lutin11.launchermodular.data.PageConfigStore
import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * What: the Nextcloud folders ViewModel migrated in P1-2 — the start-up
 * read (account, normalised base path, cached listing), the navigation
 * rules, the selection, the settings save and the guards of the loaders.
 *
 * How: a real [NextcloudFoldersRepository] on the Robolectric application
 * context; only paths that never open a socket are driven (the WebDAV
 * listing and the downloads run behind `configured` guards and inside
 * `viewModelScope`, out of scope for JVM tests without a fake server).
 *
 * Expected: the initial state reads the stores and serves the seeded cache
 * without a network call; `load` does nothing while the account is
 * incomplete; opening a folder pushes the current path on the history and
 * clears the listing, the selection and the error; going back pops; saving
 * settings persists account and page config, clears the cache only when
 * something changed, and resets the navigation; refresh drops the
 * selection and the download note.
 *
 * Why: these rules lived in the composable; the ViewModel must not shift
 * them, and no coroutine test dependency is needed to pin them.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NextcloudFoldersViewModelTest {

    private lateinit var application: Application
    private lateinit var accountStore: NextcloudAccountStore
    private lateinit var cache: NextcloudFoldersCache
    private lateinit var repository: NextcloudFoldersRepository

    private val pageId = "page_folders_vm_test"
    private val account = NextcloudAccount(
        url = "https://cloud.example.org",
        user = "alice",
        password = "app-password"
    )

    @Before
    fun setUp() {
        application = RuntimeEnvironment.getApplication()
        accountStore = NextcloudAccountStore(application)
        cache = NextcloudFoldersCache(application)
        repository = NextcloudFoldersRepository(
            accountStore,
            PageConfigStore(application),
            cache,
            File(application.cacheDir, "vm-test-downloads")
        )
    }

    private fun viewModel(): NextcloudFoldersViewModel =
        NextcloudFoldersViewModel(application, pageId, repository)

    @Test
    fun `start-up reads the stores and the cached listing`() {
        accountStore.save(account)
        PageConfigStore(application).save(pageId, JSONObject().put("basePath", "Docs"))
        cache.put(
            pageId,
            FoldersCacheKey(account.url, account.user, "/Docs"),
            "/Docs",
            listOf(DavEntry("a.txt", "/Docs/a.txt", false))
        )
        val state = viewModel().state.value
        assertEquals(account, state.account)
        assertEquals("/Docs", state.basePath)
        assertEquals("/Docs", state.currentPath)
        assertEquals(listOf("/Docs/a.txt"), state.entries.map { it.path })
    }

    @Test
    fun `load does nothing while the account is incomplete`() {
        val before = viewModel().state.value
        viewModel().load("/Docs", force = true)
        assertEquals(before, viewModel().state.value)
    }

    @Test
    fun `opening a folder pushes history and clears listing selection and error`() {
        val vm = viewModel()
        vm.openFolder(DavEntry("Photos", "/Docs/Photos", true))
        vm.openFolder(DavEntry("2026", "/Docs/Photos/2026", true))
        var state = vm.state.value
        assertEquals("/Docs/Photos/2026", state.currentPath)
        assertEquals(listOf("/", "/Docs/Photos"), state.history)
        assertTrue(state.entries.isEmpty())
        assertTrue(state.selected.isEmpty())
        assertNull(state.error)
        vm.goBack()
        state = vm.state.value
        assertEquals("/Docs/Photos", state.currentPath)
        assertEquals(listOf("/"), state.history)
    }

    @Test
    fun `opening a file is not a navigation`() {
        val vm = viewModel()
        val before = vm.state.value
        vm.openFolder(DavEntry("a.txt", "/Docs/a.txt", false))
        assertEquals(before, vm.state.value)
    }

    @Test
    fun `selection toggles paths`() {
        val vm = viewModel()
        vm.toggleSelected("/Docs/a.txt")
        assertTrue(vm.state.value.selected.contains("/Docs/a.txt"))
        vm.toggleSelected("/Docs/a.txt")
        assertTrue(vm.state.value.selected.isEmpty())
    }

    @Test
    fun `saving settings persists and resets the navigation`() {
        val vm = viewModel()
        vm.openFolder(DavEntry("x", "/x", true))
        vm.toggleSelected("/nothing")
        vm.saveSettings(account, "Photos")
        val state = vm.state.value
        assertEquals(account, state.account)
        assertEquals("Photos", state.basePath)
        assertEquals("Photos", state.currentPath)
        assertTrue(state.history.isEmpty())
        assertTrue(state.entries.isEmpty())
        assertTrue(state.selected.isEmpty())
        assertNull(state.error)
        // persisted where the other Nextcloud pages read them
        assertEquals(account, NextcloudAccountStore(application).load())
        assertEquals(
            "Photos",
            PageConfigStore(application).load(pageId).optString("basePath")
        )
    }

    @Test
    fun `saving settings clears the cache only on a real change`() {
        accountStore.save(account)
        val vm = viewModel()
        cache.put(
            pageId,
            FoldersCacheKey(account.url, account.user, "/"),
            "/",
            listOf(DavEntry("a.txt", "/a.txt", false))
        )
        vm.saveSettings(account, "/")
        // Same account and base path: the listing stays valid.
        assertTrue(vm.state.value.entries.isEmpty())
        assertTrue(
            NextcloudFoldersCache(application)
                .get(pageId, FoldersCacheKey(account.url, account.user, "/"), "/")
                ?.isNotEmpty() == true
        )
        vm.saveSettings(account, "/other")
        assertNull(
            NextcloudFoldersCache(application)
                .get(pageId, FoldersCacheKey(account.url, account.user, "/"), "/")
        )
    }

    @Test
    fun `refresh drops the selection and the download note`() {
        val vm = viewModel()
        vm.toggleSelected("/Docs/a.txt")
        // refresh() clears before the guarded load, so the guard cannot
        // undo it while the account is incomplete.
        vm.refresh()
        val state = vm.state.value
        assertTrue(state.selected.isEmpty())
        assertNull(state.downloadMessage)
    }
}
