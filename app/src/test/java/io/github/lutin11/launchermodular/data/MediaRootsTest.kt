package io.github.lutin11.launchermodular.data

import android.content.Context
import android.provider.MediaStore
import androidx.core.content.edit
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
 * What: the root folders of the pictures and video pages, with the storage
 * volume each one belongs to.
 *
 * How: a real Robolectric context reads and writes [MediaRootsStore], then
 * the pure selection and path helpers are fed explicit volumes and paths,
 * including a simulated SD card mounted at `/storage/1234-5678`.
 *
 * Expected: each page starts with its own internal-storage defaults, a
 * folder on the SD card stays distinct from the internal folder with the
 * same name, the generated selection carries the volume, and both API
 * branches (relative and absolute) only match the configured folders and
 * their children.
 *
 * Why: mixing volumes would show every `DCIM` of the device when the user
 * selected one, and a wrong absolute prefix would hide the SD card entirely
 * on Android 8 and 9.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MediaRootsTest {

    private val context: Context
        get() = RuntimeEnvironment.getApplication()

    private val sdCard = "1234-5678"
    private val mounts = mapOf(
        PRIMARY_VOLUME to "/storage/emulated/0",
        sdCard to "/storage/1234-5678"
    )

    @Before
    fun clearPreferences() {
        context.getSharedPreferences("launcher_media_roots", Context.MODE_PRIVATE)
            .edit { clear() }
        context.getSharedPreferences("launcher_folders", Context.MODE_PRIVATE)
            .edit { clear() }
    }

    // ----- Store ---------------------------------------------------------

    @Test
    fun `each page starts with internal storage default folders`() {
        val store = MediaRootsStore(context)
        val primary = PRIMARY_VOLUME

        assertEquals(
            listOf(MediaRoot(primary, "DCIM"), MediaRoot(primary, "Pictures")),
            store.load(PageType.PICTURE)
        )
        assertEquals(
            listOf(MediaRoot(primary, "DCIM"), MediaRoot(primary, "Movies")),
            store.load(PageType.VIDEOS)
        )
    }

    @Test
    fun `the defaults are written back so a later load is stable`() {
        val store = MediaRootsStore(context)
        store.load(PageType.PICTURE)

        val reloaded = MediaRootsStore(context).load(PageType.PICTURE)

        assertEquals(
            listOf(
                MediaRoot(PRIMARY_VOLUME, "DCIM"),
                MediaRoot(PRIMARY_VOLUME, "Pictures")
            ),
            reloaded
        )
    }

    @Test
    fun `a root on the SD card keeps its volume`() {
        val store = MediaRootsStore(context)
        val roots = listOf(
            MediaRoot(PRIMARY_VOLUME, "DCIM"),
            MediaRoot(sdCard, "DCIM")
        )
        store.save(PageType.PICTURE, roots)

        assertEquals(roots, MediaRootsStore(context).load(PageType.PICTURE))
    }

    @Test
    fun `an upper case UUID is stored lower case`() {
        val store = MediaRootsStore(context)
        store.save(PageType.PICTURE, listOf(MediaRoot("ABCD-1234", "DCIM")))

        assertEquals(
            listOf(MediaRoot("abcd-1234", "DCIM")),
            MediaRootsStore(context).load(PageType.PICTURE)
        )
    }

    @Test
    fun `a stored upper case volume is read lower case`() {
        context.getSharedPreferences("launcher_media_roots", Context.MODE_PRIVATE)
            .edit {
                putString(
                    PageType.PICTURE.key,
                    """[{"volume":"ABCD-1234","path":"DCIM"}]"""
                )
            }

        assertEquals(
            listOf(MediaRoot("abcd-1234", "DCIM")),
            MediaRootsStore(context).load(PageType.PICTURE)
        )
    }

    @Test
    fun `an empty list is kept instead of restoring the defaults`() {
        val store = MediaRootsStore(context)
        store.save(PageType.VIDEOS, emptyList())

        assertTrue(MediaRootsStore(context).load(PageType.VIDEOS).isEmpty())
    }

    @Test
    fun `pages do not share their configuration`() {
        val store = MediaRootsStore(context)
        store.save(PageType.PICTURE, listOf(MediaRoot(sdCard, "Photos")))

        assertEquals(
            listOf(MediaRoot(sdCard, "Photos")),
            store.load(PageType.PICTURE)
        )
        assertEquals(
            listOf(
                MediaRoot(PRIMARY_VOLUME, "DCIM"),
                MediaRoot(PRIMARY_VOLUME, "Movies")
            ),
            store.load(PageType.VIDEOS)
        )
    }

    @Test
    fun `bare paths written by the previous store read as internal storage`() {
        context.getSharedPreferences("launcher_media_roots", Context.MODE_PRIVATE)
            .edit { putString(PageType.PICTURE.key, """["DCIM","Pictures/"]""") }

        assertEquals(
            listOf(
                MediaRoot(PRIMARY_VOLUME, "DCIM"),
                MediaRoot(PRIMARY_VOLUME, "Pictures")
            ),
            MediaRootsStore(context).load(PageType.PICTURE)
        )
    }

    @Test
    fun `damaged JSON falls back to the defaults`() {
        context.getSharedPreferences("launcher_media_roots", Context.MODE_PRIVATE)
            .edit { putString(PageType.PICTURE.key, "{not an array") }

        assertEquals(
            listOf(
                MediaRoot(PRIMARY_VOLUME, "DCIM"),
                MediaRoot(PRIMARY_VOLUME, "Pictures")
            ),
            MediaRootsStore(context).load(PageType.PICTURE)
        )
    }

    @Test
    fun `an array without any usable root falls back to the defaults`() {
        context.getSharedPreferences("launcher_media_roots", Context.MODE_PRIVATE)
            .edit { putString(PageType.PICTURE.key, """[{"volume":"x","path":"  "},42]""") }

        assertEquals(
            listOf(
                MediaRoot(PRIMARY_VOLUME, "DCIM"),
                MediaRoot(PRIMARY_VOLUME, "Pictures")
            ),
            MediaRootsStore(context).load(PageType.PICTURE)
        )
    }

    // ----- Relative selection (API 29+) -----------------------------------

    @Test
    fun `a relative selection carries the volume and the folder`() {
        val selection = mediaRelativeSelection(listOf(MediaRoot(PRIMARY_VOLUME, "DCIM")))

        assertEquals(
            "(${MediaStore.MediaColumns.VOLUME_NAME} = ? AND " +
                "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? ESCAPE '\\')",
            selection?.first
        )
        assertEquals(
            listOf(PRIMARY_VOLUME, "DCIM/%"),
            selection?.second?.toList()
        )
    }

    @Test
    fun `the same folder on two volumes stays distinct`() {
        val selection = mediaRelativeSelection(
            listOf(
                MediaRoot(PRIMARY_VOLUME, "DCIM"),
                MediaRoot(sdCard, "DCIM")
            )
        )

        assertEquals(
            listOf(PRIMARY_VOLUME, "DCIM/%", sdCard, "DCIM/%"),
            selection?.second?.toList()
        )
        assertEquals(
            "(${MediaStore.MediaColumns.VOLUME_NAME} = ? AND " +
                "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? ESCAPE '\\') OR " +
                "(${MediaStore.MediaColumns.VOLUME_NAME} = ? AND " +
                "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? ESCAPE '\\')",
            selection?.first
        )
    }

    @Test
    fun `a relative selection normalises the volume case`() {
        val selection = mediaRelativeSelection(
            listOf(MediaRoot("ABCD-1234", "DCIM"))
        )

        assertEquals(
            listOf("abcd-1234", "DCIM/%"),
            selection?.second?.toList()
        )
    }

    @Test
    fun `several roots of one volume are joined by OR`() {        val selection = mediaRelativeSelection(
            listOf(
                MediaRoot(PRIMARY_VOLUME, "DCIM"),
                MediaRoot(PRIMARY_VOLUME, "Pictures")
            )
        )

        assertEquals(
            listOf(PRIMARY_VOLUME, "DCIM/%", PRIMARY_VOLUME, "Pictures/%"),
            selection?.second?.toList()
        )
        assertEquals(
            "(${MediaStore.MediaColumns.VOLUME_NAME} = ? AND " +
                "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? ESCAPE '\\') OR " +
                "(${MediaStore.MediaColumns.VOLUME_NAME} = ? AND " +
                "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? ESCAPE '\\')",
            selection?.first
        )
    }

    @Test
    fun `LIKE wildcards in a folder name are escaped`() {
        val selection = mediaRelativeSelection(
            listOf(MediaRoot(PRIMARY_VOLUME, "100%_done\\x"))
        )

        assertEquals(
            listOf(PRIMARY_VOLUME, "100\\%\\_done\\\\x/%"),
            selection?.second?.toList()
        )
    }

    @Test
    fun `blank paths and duplicates are ignored`() {
        val selection = mediaRelativeSelection(
            listOf(
                MediaRoot(PRIMARY_VOLUME, "DCIM"),
                MediaRoot(PRIMARY_VOLUME, " "),
                MediaRoot(PRIMARY_VOLUME, "DCIM/"),
                MediaRoot(PRIMARY_VOLUME, "")
            )
        )

        assertEquals(listOf(PRIMARY_VOLUME, "DCIM/%"), selection?.second?.toList())
    }

    @Test
    fun `no usable root produces no relative selection`() {
        assertNull(mediaRelativeSelection(emptyList()))
        assertNull(mediaRelativeSelection(listOf(MediaRoot(PRIMARY_VOLUME, "  "))))
    }

    // ----- Absolute selection (API 26 to 28) ------------------------------

    @Test
    fun `an absolute selection rebuilds the mount point of each root`() {
        val selection = mediaAbsoluteSelection(
            listOf(
                MediaRoot(PRIMARY_VOLUME, "DCIM"),
                MediaRoot(sdCard, "Movies")
            ),
            mounts
        )

        assertEquals(
            listOf("/storage/emulated/0/DCIM/%", "/storage/1234-5678/Movies/%"),
            selection?.second?.toList()
        )
        assertEquals(
            "${MediaStore.MediaColumns.DATA} LIKE ? ESCAPE '\\' OR " +
                "${MediaStore.MediaColumns.DATA} LIKE ? ESCAPE '\\'",
            selection?.first
        )
    }

    @Test
    fun `a root whose volume is unmounted is skipped`() {
        val selection = mediaAbsoluteSelection(
            listOf(
                MediaRoot("EFGH-0000", "DCIM"),
                MediaRoot(PRIMARY_VOLUME, "Pictures")
            ),
            mounts
        )

        assertEquals(
            listOf("/storage/emulated/0/Pictures/%"),
            selection?.second?.toList()
        )
    }

    @Test
    fun `an absolute selection matches a mount point whatever the case`() {
        val selection = mediaAbsoluteSelection(
            listOf(MediaRoot("ABCD-1234", "DCIM")),
            mapOf("abcd-1234" to "/storage/ABCD-1234")
        )

        assertEquals(
            listOf("/storage/ABCD-1234/DCIM/%"),
            selection?.second?.toList()
        )
    }

    @Test
    fun `an absolute folder name is escaped`() {
        val selection = mediaAbsoluteSelection(
            listOf(MediaRoot(sdCard, "100%_done")),
            mounts
        )

        assertEquals(
            listOf("/storage/1234-5678/100\\%\\_done/%"),
            selection?.second?.toList()
        )
    }

    @Test
    fun `no mounted root produces no absolute selection`() {
        assertNull(mediaAbsoluteSelection(emptyList(), mounts))
        assertNull(
            mediaAbsoluteSelection(listOf(MediaRoot("EFGH-0000", "DCIM")), mounts)
        )
    }

    // ----- Defaults on every mounted volume -------------------------------

    @Test
    fun `the defaults are duplicated on the internal storage and the SD card`() {
        assertEquals(
            listOf(
                MediaRoot(PRIMARY_VOLUME, "DCIM"),
                MediaRoot(PRIMARY_VOLUME, "Pictures"),
                MediaRoot(sdCard, "DCIM"),
                MediaRoot(sdCard, "Pictures")
            ),
            MediaRootsStore.defaultRoots(
                PageType.PICTURE,
                listOf(PRIMARY_VOLUME, sdCard)
            )
        )
        assertEquals(
            listOf(
                MediaRoot(PRIMARY_VOLUME, "Music"),
                MediaRoot(sdCard, "Music")
            ),
            MediaRootsStore.defaultRoots(
                PageType.MUSIC,
                listOf(PRIMARY_VOLUME, sdCard)
            )
        )
    }

    @Test
    fun `the folders page has no default tree`() {
        assertTrue(
            MediaRootsStore.defaultRoots(
                PageType.FOLDERS,
                listOf(PRIMARY_VOLUME, sdCard)
            ).isEmpty()
        )
    }

    // ----- SAF tree conversion -------------------------------------------

    @Test
    fun `an internal storage tree becomes a volume and a relative path`() {
        val tree = "content://com.android.externalstorage.documents/tree/primary%3ADCIM"

        assertEquals(
            MediaRoot(PRIMARY_VOLUME, "DCIM", tree),
            rootFromTreeUri(tree)
        )
    }

    @Test
    fun `an SD card tree keeps the volume identifier`() {
        val tree =
            "content://com.android.externalstorage.documents/tree/1234-5678%3AMusic"

        assertEquals(
            MediaRoot(sdCard, "Music", tree),
            rootFromTreeUri(tree)
        )
    }

    @Test
    fun `a volume root tree is accepted with an empty path`() {
        val tree = "content://com.android.externalstorage.documents/tree/primary%3A"

        assertEquals(
            MediaRoot(PRIMARY_VOLUME, "", tree),
            rootFromTreeUri(tree)
        )
    }

    @Test
    fun `a foreign document provider keeps its tree only`() {
        val tree = "content://com.android.providers.downloads.documents/tree/raw%3A1"

        assertEquals(
            MediaRoot("", "", tree),
            rootFromTreeUri(tree)
        )
    }

    @Test
    fun `a blank or malformed tree is rejected`() {
        assertNull(rootFromTreeUri(" "))
        assertNull(rootFromTreeUri("not a tree uri"))
    }

    @Test
    fun `a tree URI and a tree-only root round trip through the store`() {
        val store = MediaRootsStore(context)
        val roots = listOf(
            MediaRoot(PRIMARY_VOLUME, "DCIM", "content://tree/1"),
            MediaRoot("", "", "content://provider/tree/2")
        )

        store.save(PageType.FOLDERS, roots)

        assertEquals(roots, MediaRootsStore(context).load(PageType.FOLDERS))
    }

    @Test
    fun `the previous single folders tree is migrated to a root list`() {
        context.getSharedPreferences("launcher_folders", Context.MODE_PRIVATE)
            .edit {
                putString(
                    "tree_uri",
                    "content://com.android.externalstorage.documents/tree/primary%3ADocuments"
                )
            }

        assertEquals(
            listOf(
                MediaRoot(
                    PRIMARY_VOLUME,
                    "Documents",
                    "content://com.android.externalstorage.documents/tree/primary%3ADocuments"
                )
            ),
            MediaRootsStore(context).load(PageType.FOLDERS)
        )
    }
}
