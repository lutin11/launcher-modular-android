package io.github.lutin11.launchermodular.ui

import io.github.lutin11.launchermodular.BuildConfig
import org.junit.Assert.assertNotNull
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
}
