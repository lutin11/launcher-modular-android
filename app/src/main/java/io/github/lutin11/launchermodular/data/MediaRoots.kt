package io.github.lutin11.launchermodular.data

import android.content.Context
import android.os.Environment
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.core.content.edit
import androidx.core.net.toUri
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
 * Root folder configured for a page.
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
 * [treeUri] is the Storage Access Framework tree returned by the system
 * folder picker. It is required by the folders page, which browses arbitrary
 * files, and is kept for pages that can work with the volume and the path.
 * A document provider other than the external storage one has no volume or
 * path: such a root is identified by its tree URI alone.
 *
 * @property volume storage volume identifier, blank for a non-external
 *     document provider
 * @property path folder path relative to the volume root, without slashes
 * @property treeUri persisted SAF tree URI, or null for a default root
 */
data class MediaRoot(
    val volume: String,
    val path: String,
    val treeUri: String? = null
) {

    /** Stable key used by the page cache and the comparison. */
    val key: String
        get() = when {
            volume.isNotBlank() || path.isNotBlank() ->
                "${normalizeVolume(volume)}/$path"
            else -> treeUri.orEmpty()
        }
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
 * Persistent root folders of the folders, music, pictures and videos pages.
 *
 * Each page type keeps its own list in the `launcher_media_roots`
 * preference file, as JSON objects holding a volume, a relative path and an
 * optional SAF tree. A page that was never configured starts with
 * [defaultRoots] on the internal storage and on every mounted SD card; the
 * folders page starts empty because only the system picker can grant a tree.
 * The user may remove every entry, in which case the page stays empty until
 * a folder is added. Roots written by the first version of this store (bare
 * path strings) are read as internal-storage roots.
 *
 * The preference file starts with `launcher_`, so [SettingsBackup] exports
 * and restores it without any extra registration.
 */
class MediaRootsStore(context: Context) {

    private val context = context.applicationContext

    private val preferences = this.context
        .getSharedPreferences("launcher_media_roots", Context.MODE_PRIVATE)

    /**
     * Returns the configured roots of [pageType].
     *
     * The default list is written and returned when the key is absent. An
     * empty stored array means the user removed every folder and is kept as
     * is. Unreadable JSON is logged and falls back to the defaults without
     * overwriting the stored value.
     *
     * The folders page has no preconfigured default: Android cannot grant
     * access to a SAF tree the user never picked. Its previous single tree is
     * migrated to a one-entry list on the first load.
     *
     * @param pageType page whose roots are read
     * @return configured roots, possibly empty, in saved order
     */
    fun load(pageType: PageType): List<MediaRoot> {
        val stored = preferences.getString(pageType.key, null)
        if (stored == null) {
            val migrated = if (pageType == PageType.FOLDERS)
                listOfNotNull(legacyFolderRoot(context))
            else
                emptyList()
            val roots = migrated.ifEmpty {
                defaultRoots(pageType, mountedVolumeIds(context))
            }
            save(pageType, roots)
            return roots
        }
        return runCatching { decode(stored) }.getOrElse {
            AppLog.warn("MediaRoots", it)
            defaultRoots(pageType, mountedVolumeIds(context))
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
            val entry = JSONObject()
                .put("volume", normalizeVolume(root.volume))
                .put("path", normalizeRootPath(root.path))
            if (!root.treeUri.isNullOrBlank())
                entry.put("tree", root.treeUri)
            array.put(entry)
        }
        preferences.edit { putString(pageType.key, array.toString()) }
    }

    private fun decode(raw: String): List<MediaRoot> {
        val array = JSONArray(raw)
        val roots = mutableListOf<MediaRoot>()
        for (index in 0 until array.length()) {
            when (val entry = array.get(index)) {
                is JSONObject -> {
                    val tree = entry.optString("tree").takeIf { it.isNotBlank() }
                    val path = normalizeRootPath(entry.optString("path"))
                    // A tree-only root is a document provider without a
                    // storage volume; it is valid for the folders page.
                    if (path.isEmpty() && tree == null)
                        continue
                    val volume = normalizeVolume(
                        entry.optString("volume").ifBlank {
                            if (tree == null) PRIMARY_VOLUME else ""
                        }
                    )
                    roots += MediaRoot(volume, path, tree)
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
         * The same standard folders are configured on the internal storage
         * and on every mounted removable volume, so an SD card is searched
         * without any manual step. The folders page has no default because
         * only the system picker can grant access to a SAF tree.
         *
         * @param pageType page whose defaults are wanted
         * @param volumes mounted volume identifiers, internal first
         * @return roots in volume order; empty for the folders page
         */
        fun defaultRoots(
            pageType: PageType,
            volumes: List<String> = listOf(PRIMARY_VOLUME)
        ): List<MediaRoot> {
            val folders = when (pageType) {
                PageType.PICTURE -> listOf("DCIM", "Pictures")
                PageType.VIDEOS -> listOf("DCIM", "Movies")
                PageType.MUSIC -> listOf("Music")
                else -> emptyList()
            }
            return volumes
                .map(::normalizeVolume)
                .filter { it.isNotBlank() }
                .distinct()
                .flatMap { volume -> folders.map { MediaRoot(volume, it) } }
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
 * Authority of the system document provider exposing the shared storage
 * volumes and the SD cards.
 */
internal const val EXTERNAL_STORAGE_DOCUMENTS_AUTHORITY =
    "com.android.externalstorage.documents"

/**
 * Converts a tree URI returned by the system folder picker into a root.
 *
 * The external storage provider encodes the volume and the relative path in
 * its document identifier (`primary:DCIM/Camera`, `1234-5678:Music`), which
 * maps directly to the MediaStore model. Any other provider is kept as a
 * tree-only root for the folders page, because it has no MediaStore volume.
 *
 * @param treeUri persisted tree URI of the picked folder, non null
 * @return the matching root, or null when [treeUri] is blank or malformed
 */
internal fun rootFromTreeUri(treeUri: String): MediaRoot? {
    if (treeUri.isBlank())
        return null
    val uri = runCatching { treeUri.toUri() }.getOrNull() ?: return null
    if (!DocumentsContract.isTreeUri(uri))
        return null
    if (uri.authority != EXTERNAL_STORAGE_DOCUMENTS_AUTHORITY)
        return MediaRoot("", "", treeUri)
    val documentId = runCatching { DocumentsContract.getTreeDocumentId(uri) }
        .getOrNull()
        ?.takeIf { it.isNotBlank() }
        ?: return null
    val rawVolume = documentId.substringBefore(':', "")
    val path = normalizeRootPath(documentId.substringAfter(':', ""))
    val volume = if (rawVolume.isBlank() ||
        rawVolume.equals("primary", ignoreCase = true)
    )
        PRIMARY_VOLUME
    else
        normalizeVolume(rawVolume)
    return MediaRoot(volume, path, treeUri)
}

/**
 * Reads the single tree URI stored by the previous folders page.
 *
 * @param context context used to reach the old preference file
 * @return the migrated root, or null when no valid tree was stored
 */
private fun legacyFolderRoot(context: Context): MediaRoot? =
    FoldersStore(context).treeUri()
        ?.takeIf { it.isNotBlank() }
        ?.let(::rootFromTreeUri)

/**
 * Lists the mounted storage volumes, internal storage first.
 *
 * A removable volume is identified by the UUID MediaStore exposes, the same
 * identifier used by [MediaRoot.volume]. A volume that is physically present
 * but not mounted is skipped, so its roots simply do not match anything.
 *
 * @param context context used to reach the storage manager
 * @return mounted volume identifiers, always containing [PRIMARY_VOLUME]
 */
@Suppress("DEPRECATION")
internal fun mountedVolumeIds(context: Context): List<String> {
    val manager = context.getSystemService(StorageManager::class.java)
    val removable = manager?.storageVolumes.orEmpty()
        .asSequence()
        .filter { !it.isPrimary && it.state == Environment.MEDIA_MOUNTED }
        .mapNotNull { volume ->
            volume.uuid?.takeIf { it.isNotBlank() }?.let(::normalizeVolume)
        }
        .distinct()
        .toList()
    return (listOf(PRIMARY_VOLUME) + removable).distinct()
}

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
