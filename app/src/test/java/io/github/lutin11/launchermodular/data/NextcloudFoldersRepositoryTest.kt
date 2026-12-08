package io.github.lutin11.launchermodular.data

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * What: the Nextcloud folders data layer extracted from the page (P1-2) —
 * the listing cache (memory, disk, key invalidation, clearing), the page's
 * base-path round trip and the download file-naming guard.
 *
 * How: real stores, cache and temp directory on the Robolectric application
 * context; the WebDAV calls are not exercised here, the client itself is
 * covered by `NextcloudWebDavTest`-style fixtures at the client level.
 *
 * Expected: a stored listing comes back from a fresh cache instance (disk
 * read), a listing saved under another account or base path is not served,
 * clearing removes memory and disk; the base path is normalised on load;
 * download names strip separators, fall back to "file" when the name could
 * escape the directory, and add a " (2)" suffix to an existing name.
 *
 * Why: these rules lived in the page file behind a global object; pinning
 * them is what makes the ViewModel migration safe and the cache testable.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NextcloudFoldersRepositoryTest {

    private lateinit var cache: NextcloudFoldersCache
    private lateinit var repository: NextcloudFoldersRepository
    private lateinit var downloadsDir: File

    private val pageId = "page_folders_test"
    private val key = FoldersCacheKey("https://cloud.example.org", "alice", "/Docs")

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        cache = NextcloudFoldersCache(context)
        downloadsDir = File(context.cacheDir, "test-downloads")
        repository = NextcloudFoldersRepository(
            NextcloudAccountStore(context),
            PageConfigStore(context),
            cache,
            downloadsDir
        )
    }

    @Test
    fun `a listing saved by one cache instance is read back by another`() {
        cache.put(pageId, key, "/Docs", listOf(DavEntry("a.txt", "/Docs/a.txt", false)))
        val reopened = NextcloudFoldersCache(RuntimeEnvironment.getApplication())
        val stored = reopened.get(pageId, key, "/Docs")
        assertEquals(listOf("/Docs/a.txt"), stored?.map { it.path })
    }

    @Test
    fun `a listing saved under another key is not served`() {
        cache.put(pageId, key, "/Docs", listOf(DavEntry("a.txt", "/Docs/a.txt", false)))
        val otherKey = key.copy(accountUser = "bob")
        assertNull(cache.get(pageId, otherKey, "/Docs"))
    }

    @Test
    fun `clearing the cache removes memory and disk`() {
        cache.put(pageId, key, "/Docs", listOf(DavEntry("a.txt", "/Docs/a.txt", false)))
        cache.clear(pageId)
        val reopened = NextcloudFoldersCache(RuntimeEnvironment.getApplication())
        assertNull(reopened.get(pageId, key, "/Docs"))
    }

    @Test
    fun `the base path is normalised on load`() {
        repository.saveBasePath(pageId, "Docs/2026/")
        assertEquals("/Docs/2026", repository.loadBasePath(pageId))
        repository.saveBasePath(pageId, "../..")
        assertEquals("/", repository.loadBasePath(pageId))
    }

    @Test
    fun `download names strip separators and fall back when unsafe`() {
        downloadsDir.mkdirs()
        assertEquals(
            "photo.png",
            uniqueDownloadFile(downloadsDir, "sub/dir/photo.png").name
        )
        assertEquals("file", uniqueDownloadFile(downloadsDir, "  ").name)
        // "." would resolve to the directory itself: the guard catches it.
        assertEquals("file", uniqueDownloadFile(downloadsDir, ".").name)
    }

    @Test
    fun `an existing download name gets a numbered suffix`() {
        downloadsDir.mkdirs()
        File(downloadsDir, "report.pdf").writeText("kept")
        val second = uniqueDownloadFile(downloadsDir, "report.pdf")
        assertEquals("report (2).pdf", second.name)
        assertNotEquals(0, File(downloadsDir, "report.pdf").length())
    }
}
