package io.github.lutin11.launchermodular.data

import io.github.lutin11.launchermodular.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

/**
 * Data source of the Nextcloud folders page: the shared account, the page's
 * starting folder, the listing cache and the WebDAV downloads. Extracted
 * from the composable so a ViewModel can drive it (audit P1-2).
 *
 * The WebDAV client stays constructed per operation, as the page built it:
 * it is bound to the account and the starting folder of the call. Saving
 * the account is global — the other Nextcloud pages share it through
 * [NextcloudAccountStore], exactly as before.
 */
class NextcloudFoldersRepository(
    private val accountStore: NextcloudAccountStore,
    private val configStore: PageConfigStore,
    private val cache: NextcloudFoldersCache,
    private val downloadsDir: File
) {

    fun loadAccount(): NextcloudAccount = accountStore.load()

    fun saveAccount(account: NextcloudAccount) = accountStore.save(account)

    fun loadBasePath(pageId: String): String =
        normalizeDavPath(configStore.load(pageId).optString("basePath", "/"))

    fun saveBasePath(pageId: String, basePath: String) {
        configStore.save(pageId, JSONObject().put("basePath", basePath))
    }

    fun listCached(
        pageId: String,
        key: FoldersCacheKey,
        path: String
    ): List<DavEntry>? = cache.get(pageId, key, path)

    fun putCached(
        pageId: String,
        key: FoldersCacheKey,
        path: String,
        entries: List<DavEntry>
    ) = cache.put(pageId, key, path, entries)

    fun clearCache(pageId: String) = cache.clear(pageId)

    /** Blocking PROPFIND moved off the caller thread. */
    suspend fun list(
        account: NextcloudAccount,
        basePath: String,
        path: String
    ): FoldersResult = withContext(Dispatchers.IO) {
        NextcloudFoldersClient(account, basePath).list(path)
    }

    /**
     * Zips [entry] into the downloads directory; returns the file, or null
     * on failure with any partial file already deleted.
     */
    suspend fun downloadFolderZip(
        account: NextcloudAccount,
        basePath: String,
        entry: DavEntry
    ): File? = withContext(Dispatchers.IO) {
        downloadsDir.mkdirs()
        val target = uniqueDownloadFile(downloadsDir, "${entry.name}.zip")
        val result = NextcloudFoldersClient(account, basePath).downloadFolder(entry, target)
        if (result.success && target.isFile)
            target
        else {
            try {
                target.delete()
            } catch (error: Exception) {
                AppLog.warn("NextcloudFolders", error)
            }
            null
        }
    }

    /** Downloads the selected files after purging the directory. */
    suspend fun downloadFiles(
        account: NextcloudAccount,
        basePath: String,
        chosen: List<DavEntry>
    ): Pair<List<File>, Boolean> = withContext(Dispatchers.IO) {
        downloadsDir.mkdirs()
        downloadsDir.listFiles()?.forEach { it.delete() }
        val files = mutableListOf<File>()
        var failed = false
        val client = NextcloudFoldersClient(account, basePath)
        chosen.forEach { entry ->
            val target = uniqueDownloadFile(downloadsDir, entry.name)
            if (client.download(entry, target).success)
                files.add(target)
            else
                failed = true
        }
        files to failed
    }
}

/**
 * A writable file in [directory] named after [rawName]: path separators and
 * control characters become dashes, a name that would escape the directory
 * (or stays blank) falls back to "file", an existing name gets a " (2)"
 * suffix. Reached from tests to pin the escape guard.
 */
internal fun uniqueDownloadFile(directory: File, rawName: String): File {
    val cleaned = rawName.substringAfterLast('/')
        .replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001f]"), "-")
        .trim()
        .ifBlank { "file" }
        .take(120)
    var file = File(directory, cleaned)
    if (!file.canonicalPath.startsWith(directory.canonicalPath + File.separator))
        file = File(directory, "file")
    if (!file.exists())
        return file
    val dot = cleaned.lastIndexOf('.')
    val stem = if (dot > 0) cleaned.substring(0, dot) else cleaned
    val extension = if (dot > 0) cleaned.substring(dot) else ""
    var index = 2
    while (true) {
        val candidate = File(directory, "$stem ($index)$extension")
        if (!candidate.exists())
            return candidate
        index++
    }
}
