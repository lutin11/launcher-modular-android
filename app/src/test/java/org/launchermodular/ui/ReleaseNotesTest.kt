package org.launchermodular.ui

import org.launchermodular.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests that the in-app release notes follow the built application version.
 *
 * The notes are looked up by the version name shown by Android. The test
 * asks for the notes of `BuildConfig.VERSION_NAME`, the value generated from
 * `gradle.properties`: a version bump without a matching entry would return
 * null and the "What's new" screen would fall back to its empty state.
 *
 * Expected: an entry exists for the current version.
 */
class ReleaseNotesTest {

    @Test
    fun `current version has release notes`() {
        assertNotNull(releaseNotesFor(BuildConfig.VERSION_NAME))
    }

    /**
     * Tests the version scheme: `gradle.properties` holds a publication date
     * with a hotfix counter (`AA.MM.JJ.H`), and the version code is the same
     * digits without the separators. Stores order releases by version code, so
     * a month or a day out of range would publish a version sorting after (or
     * before) releases it should not.
     *
     * Expected: the built version name matches the scheme, and the built
     * version code is that name without its separators.
     */
    @Test
    fun `version follows the publication date scheme`() {
        assertTrue(
            BuildConfig.VERSION_NAME,
            BuildConfig.VERSION_NAME.matches(
                Regex("""\d{2}\.(0[1-9]|1[0-2])\.(0[1-9]|[12]\d|3[01])\.\d""")
            )
        )
        assertEquals(
            BuildConfig.VERSION_NAME.replace(".", ""),
            BuildConfig.VERSION_CODE.toString()
        )
    }
}
