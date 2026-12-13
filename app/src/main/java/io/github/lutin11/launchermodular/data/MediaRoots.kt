package io.github.lutin11.launchermodular.data

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import android.provider.MediaStore
import androidx.core.content.edit
import io.github.lutin11.launchermodular.AppLog
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Volume name of the internal (emulated) shared storage.
 *
 * Equal to `MediaStore.VOLUME_EXTERNAL_PRIMARY`, repeated here so the
 * constant can be used below API 29, where it does not exist.
 */
internal const val PRIMARY_VOLUME = "external_primary"

/**
 * Root folder searched by a local media page.
 *
 * A root belongs to one storage volume so two folders called `DCIM`, one on
 * the internal storage and one on an SD card, stay distinct. The stored
 * volumes are stable across API levels and installs:
 *
 * - [PRIMARY_VOLUME] for the internal shared storage;
 * - the volume identifier exposed by MediaStore for a removable volume,
 *   which is also the last segment of its mount point (`/storage/1234-5678`)
 *   before API 29.
 *
 * @property volume storage volume identifier, never blank
 * @property path folder path relative to the volume root, without slashes
 */
data class MediaRoot(val volume: String, val path: String) {

    /** Stable key used by the page cache and the comparison. */
    val key: String
        get() = "${normalizeVolume(volume)}/$path"
}

/**
 * Normalises a storage volume identifier.
 *
 * MediaStore names a removable volume with the lower-case form of its UUID
 * from API 29, while the mount point (`/storage/ABCD-1234`) keeps the case
 * written by the filesystem before API 29. Storing the lower-case form
 * keeps a root configured on Android 8 or 9 valid after the upgrade.
 *
 * @param volume volume identifier, possibly blank
 * @return [volume] trimmed and lower-cased
 */
internal fun normalizeVolume(volume: String): String =
    volume.trim().lowercase(Locale.ROOT)

/**
 * Persistent root folders of the pictures and videos pages.
 *
 * Each page type keeps its own list in the `launcher_media_roots`
 * preference file, as JSON objects holding a volume and a relative path.
 * A page that was never configured starts with [defaultRoots] on the
 * internal storage; the user may remove every entry, in which case the page
 * stays empty until a folder is added. Roots written by the first version of
 * this store (bare path strings) are read as internal-storage roots.
 *
 * The preference file starts with `launcher_`, so [SettingsBackup] exports
 * and restores it without any extra registration.
 */
class MediaRootsStore(context: Context) {

    private val preferences = context.applicationContext
        .getSharedPreferences("launcher_media_roots", Context.MODE_PRIVATE)

    /**
     * Returns the configured roots of [pageType].
     *
     * The default list is written and returned when the key is absent. An
     * empty stored array means the user removed every folder and is kept as
     * is. Unreadable JSON is logged and falls back to the defaults without
     * overwriting the stored value.
     *
     * @param pageType page whose roots are read; only [PageType.PICTURE] and
     *     [PageType.VIDEOS] have defaults
     * @return configured roots, possibly empty, in saved order
     */
    fun load(pageType: PageType): List<MediaRoot> {
        val stored = preferences.getString(pageType.key, null)
        if (stored == null) {
            val defaults = defaultRoots(pageType)
            save(pageType, defaults)
            return defaults
        }
        return runCatching { decode(stored) }.getOrElse {
            AppLog.warn("MediaRoots", it)
            defaultRoots(pageType)
        }
    }

    /**
     * Replaces the roots of [pageType].
     *
     * @param pageType page whose roots are written
     * @param roots roots to keep; an empty list is stored on purpose so the
     *     defaults are not seeded again
     */
    fun save(pageType: PageType, roots: List<MediaRoot>) {
        val array = JSONArray()
        roots.forEach { root ->
            array.put(
                JSONObject()
                    .put("volume", normalizeVolume(root.volume))
                    .put("path", root.path)
            )
        }
        preferences.edit { putString(pageType.key, array.toString()) }
    }

    private fun decode(raw: String): List<MediaRoot> {
        val array = JSONArray(raw)
        val roots = mutableListOf<MediaRoot>()
        for (index in 0 until array.length()) {
            when (val entry = array.get(index)) {
                is JSONObject -> {
                    val path = normalizeRootPath(entry.optString("path"))
                    if (path.isEmpty())
                        continue
                    val volume = normalizeVolume(
                        entry.optString("volume").ifBlank { PRIMARY_VOLUME }
                    )
                    roots += MediaRoot(volume, path)
                }
                // First version of the store: a bare path meant "any volume
                // MediaStore could see"; it now reads as internal storage.
                is String -> {
                    val path = normalizeRootPath(entry)
                    if (path.isNotEmpty())
                        roots += MediaRoot(PRIMARY_VOLUME, path)
                }
            }
        }
        if (roots.isEmpty() && array.length() > 0)
            throw IllegalArgumentException("no usable media root")
        return roots.distinct()
    }

    companion object {

        /**
         * Default roots for [pageType], meant to be removed by the user.
         *
         * @param pageType page whose defaults are wanted
         * @return `DCIM` plus `Pictures` or `Movies` on the internal storage;
         *     empty for other pages
         */
        fun defaultRoots(pageType: PageType): List<MediaRoot> = when (pageType) {
            PageType.PICTURE -> listOf(
                MediaRoot(PRIMARY_VOLUME, "DCIM"),
                MediaRoot(PRIMARY_VOLUME, "Pictures")
            )
            PageType.VIDEOS -> listOf(
                MediaRoot(PRIMARY_VOLUME, "DCIM"),
                MediaRoot(PRIMARY_VOLUME, "Movies")
            )
            else -> emptyList()
        }
    }
}

/**
 * Normalises a stored folder path.
 *
 * @param path any stored path
 * @return [path] trimmed, without leading or trailing slash
 */
internal fun normalizeRootPath(path: String): String = path.trim().trim('/')

/**
 * Returns the platform description of [volumeId].
 *
 * @param context context used to reach the storage manager
 * @param volumeId `MediaRoot` volume identifier
 * @return the description shown by the system settings, or null
 */
@Suppress("DEPRECATION")
internal fun mediaVolumeLabel(context: Context, volumeId: String): String? =
    context.getSystemService(StorageManager::class.java)
        ?.storageVolumes
        ?.firstOrNull { volume ->
            if (normalizeVolume(volumeId) == PRIMARY_VOLUME)
                volume.isPrimary
            else
                normalizeVolume(volume.uuid.orEmpty()) == normalizeVolume(volumeId)
        }
        ?.getDescription(context)

/**
 * Maps every attached volume to its absolute mount point.
 *
 * Only needed before API 29, where MediaStore stores absolute paths.
 *
 * @param context context used to reach the shared storage directories
 * @return volume identifier to mount point, internal storage first
 */
internal fun legacyVolumeRoots(context: Context): Map<String, String> {
    val primary = Environment.getExternalStorageDirectory().absolutePath
    val roots = linkedMapOf(PRIMARY_VOLUME to primary)
    context.getExternalFilesDirs(null)
        .filterNotNull()
        .forEach { directory ->
            val root = directory.absolutePath.substringBefore("/Android/")
            if (root.isNotEmpty() && root != primary)
                roots[normalizeVolume(root.substringAfterLast('/'))] = root
        }
    return roots
}

/**
 * Builds the MediaStore selection restricting the volumes and folders of
 * [roots], for API 29 and later.
 *
 * Each root is matched with `VOLUME_NAME` and `RELATIVE_PATH`, so a folder
 * on the SD card never pulls in the folder with the same name kept on the
 * internal storage. A root matches its own files and every descendant,
 * because the generated argument ends with `/%`.
 *
 * @param roots configured roots; blank paths are ignored
 * @return selection and its arguments, or null when no usable root remains
 */
internal fun mediaRelativeSelection(roots: List<MediaRoot>): Pair<String, Array<String>>? {
    val pairs = roots.mapNotNull { root ->
        val path = normalizeRootPath(root.path)
        if (path.isEmpty())
            return@mapNotNull null
        val volume = normalizeVolume(root.volume).ifBlank { PRIMARY_VOLUME }
        volume to escapeLike("$path/") + "%"
    }.distinct()
    if (pairs.isEmpty())
        return null
    val selection = pairs.joinToString(" OR ") {
        "(${MediaStore.MediaColumns.VOLUME_NAME} = ? AND " +
            "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? ESCAPE '\\')"
    }
    return selection to pairs.flatMap { (volume, match) -> listOf(volume, match) }
        .toTypedArray()
}

/**
 * Builds the MediaStore selection restricting the folders of [roots], for
 * API 26 to 28.
 *
 * The absolute path of each root is rebuilt from its volume mount point, so
 * files stored on an SD card are matched with their real path. Roots whose
 * volume is not mounted are skipped.
 *
 * @param roots configured roots; blank paths are ignored
 * @param volumeRoots volume identifier to absolute mount point
 * @return selection and its arguments, or null when no usable root remains
 */
internal fun mediaAbsoluteSelection(
    roots: List<MediaRoot>,
    volumeRoots: Map<String, String>
): Pair<String, Array<String>>? {
    val arguments = roots.mapNotNull { root ->
        val mount = volumeRoots[normalizeVolume(root.volume)] ?: return@mapNotNull null
        val path = normalizeRootPath(root.path)
        if (path.isEmpty())
            null
        else
            escapeLike("${mount.trimEnd('/')}/$path/") + "%"
    }.distinct()
    if (arguments.isEmpty())
        return null
    val selection = arguments.joinToString(" OR ") {
        "${MediaStore.MediaColumns.DATA} LIKE ? ESCAPE '\\'"
    }
    return selection to arguments.toTypedArray()
}

/**
 * Lists the media folders known to MediaStore for [collection], with the
 * volume they belong to.
 *
 * Parent folders are included so a root can be selected above its
 * subfolders. The volume root itself is never returned, and the result is
 * sorted by volume then by path, ignoring case.
 *
 * @param context context used for the query
 * @param collection `MediaStore` images or video collection
 * @return known roots, possibly empty
 */
internal fun knownMediaFolders(context: Context, collection: Uri): List<MediaRoot> {
    val folders = if (Build.VERSION.SDK_INT >= 29)
        relativeKnownFolders(context, collection)
    else
        absoluteKnownFolders(context, collection)
    return folders
        .distinct()
        .sortedWith(
            compareBy<MediaRoot> { it.volume != PRIMARY_VOLUME }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.volume }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.path }
                .thenBy { it.path }
        )
}

/**
 * Collects the folders of every volume from `VOLUME_NAME` and
 * `RELATIVE_PATH`.
 *
 * @param context context used for the query
 * @param collection collection to read
 * @return folders without their parents, possibly empty
 */
private fun relativeKnownFolders(context: Context, collection: Uri): List<MediaRoot> {
    val folders = mutableSetOf<MediaRoot>()
    context.contentResolver.query(
        collection,
        arrayOf(
            MediaStore.MediaColumns.VOLUME_NAME,
            MediaStore.MediaColumns.RELATIVE_PATH
        ),
        null,
        null,
        null
    )?.use { cursor ->
        while (cursor.moveToNext()) {
            val volume = cursor.getString(0) ?: continue
            val relative = cursor.getString(1) ?: continue
            foldersWithParents(mediaFolderOf(relative)).forEach { folder ->
                folders += MediaRoot(normalizeVolume(volume), folder)
            }
        }
    }
    return folders.toList()
}

/**
 * Collects the folders of every mounted volume from the absolute `DATA`
 * paths.
 *
 * @param context context used for the query and the mount points
 * @param collection collection to read
 * @return folders without their parents, possibly empty
 */
private fun absoluteKnownFolders(context: Context, collection: Uri): List<MediaRoot> {
    val volumeRoots = legacyVolumeRoots(context)
    val folders = mutableSetOf<MediaRoot>()
    context.contentResolver.query(
        collection,
        arrayOf(MediaStore.MediaColumns.DATA),
        null,
        null,
        null
    )?.use { cursor ->
        while (cursor.moveToNext()) {
            val file = cursor.getString(0) ?: continue
            val folder = mediaRootOf(file, volumeRoots) ?: continue
            foldersWithParents(folder.path).forEach { parent ->
                folders += MediaRoot(folder.volume, parent)
            }
        }
    }
    return folders.toList()
}

/**
 * Splits an absolute media path into its volume and its containing folder.
 *
 * @param absoluteFile absolute `DATA` path of a media item
 * @param volumeRoots volume identifier to absolute mount point
 * @return the volume and the folder containing the file, or null when the
 *     path is outside every mounted volume
 */
internal fun mediaRootOf(
    absoluteFile: String,
    volumeRoots: Map<String, String>
): MediaRoot? {
    val match = volumeRoots.entries
        .filter { (_, root) -> absoluteFile.startsWith(root.trimEnd('/') + "/") }
        .maxByOrNull { (_, root) -> root.length }
        ?: return null
    val relative = absoluteFile
        .removePrefix(match.value.trimEnd('/') + "/")
        .substringBeforeLast('/', "")
    return MediaRoot(match.key, relative.trim('/'))
}

/**
 * Returns the containing folder of a `RELATIVE_PATH` value.
 *
 * @param value relative path reported by MediaStore, ending with `/`
 * @return the folder without leading or trailing slash; empty at the volume root
 */
internal fun mediaFolderOf(value: String): String = value.trim('/')

/**
 * Returns [folder] and all its parent folders, without the volume root.
 *
 * @param folder folder path relative to its volume
 * @return the folder, its parents and so on; empty when [folder] is blank
 */
internal fun foldersWithParents(folder: String): Set<String> {
    val normalized = folder.trim('/')
    if (normalized.isEmpty())
        return emptySet()
    val result = mutableSetOf<String>()
    var current = normalized
    while (current.isNotEmpty()) {
        result.add(current)
        current = current.substringBeforeLast('/', "")
    }
    return result
}

/**
 * Escapes the `LIKE` wildcards of [value] for a selection using
 * `ESCAPE '\'`.
 *
 * @param value literal prefix to escape
 * @return [value] with `\`, `%` and `_` prefixed by a backslash
 */
private fun escapeLike(value: String): String = buildString {
    value.forEach { char ->
        when (char) {
            '\\', '%', '_' -> append('\\').append(char)
            else -> append(char)
        }
    }
}
