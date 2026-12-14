package io.github.lutin11.launchermodular.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * What: the mapping of the configured music roots to real folders.
 *
 * How: the pure [musicRoots] variant is fed explicit volume mount points,
 * including a simulated SD card, and a label function standing for the
 * system volume descriptions.
 *
 * Expected: each root resolves below its own mount point, an unmounted
 * volume is skipped, and a tree-only root is not browsable by the file API.
 *
 * Why: mixing the internal and SD mount points would play a file from the
 * wrong volume, and keeping a root whose card was removed would show an
 * error instead of the remaining roots.
 */
class MusicRootsTest {

    private val internalVolume = PRIMARY_VOLUME
    private val sdCard = "1234-5678"
    private val mounts = mapOf(
        internalVolume to "/storage/emulated/0",
        sdCard to "/storage/1234-5678"
    )

    @Test
    fun `each root resolves below its own volume mount point`() {
        val roots = musicRoots(
            listOf(
                MediaRoot(internalVolume, "Music"),
                MediaRoot(sdCard, "Music")
            ),
            mounts
        ) { volume -> if (volume == internalVolume) "Internal" else "SD card" }

        assertEquals(2, roots.size)
        assertEquals(File("/storage/emulated/0/Music"), roots[0].directory)
        assertEquals("Internal · Music", roots[0].label)
        assertEquals(File("/storage/1234-5678/Music"), roots[1].directory)
        assertEquals("SD card · Music", roots[1].label)
    }

    @Test
    fun `a volume root maps to the mount point itself`() {
        val roots = musicRoots(
            listOf(MediaRoot(sdCard, "")),
            mounts
        )

        assertEquals(File("/storage/1234-5678"), roots.single().directory)
        assertEquals(sdCard, roots.single().label)
    }

    @Test
    fun `an unmounted volume is skipped`() {
        val roots = musicRoots(
            listOf(
                MediaRoot("EFGH-0000", "Music"),
                MediaRoot(internalVolume, "Music")
            ),
            mounts
        )

        assertEquals(
            listOf(File("/storage/emulated/0/Music")),
            roots.map { it.directory }
        )
    }

    @Test
    fun `a tree-only root cannot be browsed with the file API`() {
        val roots = musicRoots(
            listOf(MediaRoot("", "", "content://provider/tree/1")),
            mounts
        )

        assertTrue(roots.isEmpty())
    }
}
