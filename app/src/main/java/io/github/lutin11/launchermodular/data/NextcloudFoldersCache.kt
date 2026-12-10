package io.github.lutin11.launchermodular.data

import android.content.Context
import io.github.lutin11.launchermodular.AppLog
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Identifies the account and starting folder a listing was fetched for. */
data class FoldersCacheKey(
    val accountUrl: String,
    val accountUser: String,
    val basePath: String
)

/**
 * Keeps the last listing of every visited folder, in memory and on disk, so
 * that coming back to the page shows the files immediately instead of asking
 * the server again. The account and the starting folder are part of the key:
 * changing them invalidates the cached listing.
 *
 * Moved from a global `object` in the page file to a plain class held by
 * [AppContainer] (audit P1-2, pattern C): one instance per process, a JVM
 * test can construct it, and the memory map no longer outlives the graph
 * that owns it.
 */
class NextcloudFoldersCache(context: Context) {

    private val filesContext = context.applicationContext

    private val version = 1
    private val pages =
        mutableMapOf<String, Pair<FoldersCacheKey, MutableMap<String, List<DavEntry>>>>()

    @Synchronized
    fun get(pageId: String, key: FoldersCacheKey, path: String): List<DavEntry>? =
        folders(pageId, key)[path]

    @Synchronized
    fun put(
        pageId: String,
        key: FoldersCacheKey,
        path: String,
        entries: List<DavEntry>
    ) {
        val folders = folders(pageId, key)
        folders[path] = entries
        write(pageId, key, folders)
    }

    @Synchronized
    fun clear(pageId: String) {
        pages.remove(pageId)
        try {
            cacheFile(pageId).delete()
        } catch (error: Exception) {
            AppLog.warn("NextcloudFolders", error)
        }
    }

    private fun folders(
        pageId: String,
        key: FoldersCacheKey
    ): MutableMap<String, List<DavEntry>> {
        pages[pageId]?.let { (storedKey, folders) ->
            if (storedKey == key)
                return folders
        }
        val folders = read(pageId, key) ?: mutableMapOf()
        pages[pageId] = key to folders
        return folders
    }

    private fun cacheFile(pageId: String): File {
        val safeName = pageId
            .map { if (it.isLetterOrDigit() || it == '-' || it == '_') it else '_' }
            .joinToString("")
        val directory = File(
            filesContext.filesDir,
            "nextcloud_folders_cache"
        )
        if (!directory.exists())
            directory.mkdirs()
        return File(directory, "$safeName.json")
    }

    private fun write(
        pageId: String,
        key: FoldersCacheKey,
        folders: Map<String, List<DavEntry>>
    ) {
        try {
            val folderObject = JSONObject()
            folders.forEach { (path, entries) ->
                val array = JSONArray()
                entries.forEach { entry ->
                    array.put(
                        JSONObject()
                            .put("name", entry.name)
                            .put("path", entry.path)
                            .put("folder", entry.isFolder)
                            .put("size", entry.size)
                    )
                }
                folderObject.put(path, array)
            }
            val root = JSONObject()
                .put("version", version)
                .put("url", key.accountUrl)
                .put("user", key.accountUser)
                .put("base", key.basePath)
                .put("folders", folderObject)
            val file = cacheFile(pageId)
            val temp = File(
                file.parentFile ?: filesContext.filesDir,
                "${file.name}.tmp"
            )
            temp.writeText(root.toString(), Charsets.UTF_8)
            if (!temp.renameTo(file)) {
                file.writeText(root.toString(), Charsets.UTF_8)
                temp.delete()
            }
        } catch (error: Exception) {
            // L'écriture du cache est facultative : la prochaine
            // navigation le reconstruira.
            AppLog.warn("NextcloudFolders", error)
        }
    }

    private fun read(
        pageId: String,
        key: FoldersCacheKey
    ): MutableMap<String, List<DavEntry>>? = runCatching {
        val file = cacheFile(pageId)
        if (!file.exists())
            return@runCatching null
        val root = JSONObject(file.readText(Charsets.UTF_8))
        if (root.optInt("version", 0) != version)
            return@runCatching null
        if (root.optString("url") != key.accountUrl)
            return@runCatching null
        if (root.optString("user") != key.accountUser)
            return@runCatching null
        if (root.optString("base") != key.basePath)
            return@runCatching null
        val folders = root.optJSONObject("folders") ?: return@runCatching null
        val result = mutableMapOf<String, List<DavEntry>>()
        folders.keys().forEach { path ->
            val array = folders.optJSONArray(path) ?: return@forEach
            val entries = buildList {
                for (index in 0 until array.length()) {
                    val value = array.optJSONObject(index) ?: continue
                    add(
                        DavEntry(
                            name = value.optString("name"),
                            path = value.optString("path"),
                            isFolder = value.optBoolean("folder"),
                            size = value.optLong("size")
                        )
                    )
                }
            }
            result[path] = entries
        }
        result
    }.getOrNull()
}
