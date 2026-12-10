package io.github.lutin11.launchermodular

import android.content.res.XmlResourceParser
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * What: the Android system backup rules keep the useful settings and hide
 * the real secrets.
 *
 * How: [R.xml.backup_rules] and [R.xml.data_extraction_rules] are parsed
 * with Robolectric and their `sharedpref` exclusions are collected.
 *
 * Expected: `launcher_home.xml` is no longer excluded, so the favourites,
 * the calendar tile, the weather city, icon style and API key survive a
 * cloud backup or a device-to-device transfer; the files holding account
 * passwords and notification texts stay excluded.
 *
 * Why: excluding the whole home file to hide one key silently dropped every
 * home setting when the user moved to a new phone.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackupRulesTest {

    private val secretFiles = setOf(
        "launcher_nextcloud.xml",
        "launcher_notes_sync.xml",
        "launcher_kodi.xml",
        "launcher_tvheadend.xml",
        "launcher_notifications.xml"
    )

    @Test
    fun `home settings are included in every backup`() {
        assertFalse(excludedPaths(R.xml.backup_rules).contains("launcher_home.xml"))
        assertFalse(excludedPaths(R.xml.data_extraction_rules).contains("launcher_home.xml"))
    }

    @Test
    fun `secret preference files stay excluded`() {
        assertTrue(excludedPaths(R.xml.backup_rules).containsAll(secretFiles))
        assertTrue(excludedPaths(R.xml.data_extraction_rules).containsAll(secretFiles))
    }

    private fun excludedPaths(xmlRes: Int): Set<String> {
        val parser = RuntimeEnvironment.getApplication()
            .resources
            .getXml(xmlRes)
        val excluded = mutableSetOf<String>()
        try {
            while (parser.eventType != XmlResourceParser.END_DOCUMENT) {
                if (parser.eventType == XmlResourceParser.START_TAG &&
                    parser.name == "exclude" &&
                    parser.getAttributeValue(null, "domain") == "sharedpref"
                )
                    parser.getAttributeValue(null, "path")?.let(excluded::add)
                parser.next()
            }
        } finally {
            parser.close()
        }
        return excluded
    }
}
