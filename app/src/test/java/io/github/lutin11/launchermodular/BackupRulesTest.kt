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
 * with Robolectric; the `sharedpref` exclusions are collected per section, so
 * `cloud-backup` and `device-transfer` are checked independently.
 *
 * Expected: `launcher_home.xml` is no longer excluded, so the favourites,
 * the calendar tile, the weather city, icon style and API key survive a
 * cloud backup or a device-to-device transfer; the files holding account
 * passwords and notification texts stay excluded from both mechanisms.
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
        BACKUP_SECTIONS.forEach { section ->
            assertFalse(
                "launcher_home.xml must not be excluded from $section",
                excludedPaths(R.xml.data_extraction_rules, section)
                    .contains("launcher_home.xml")
            )
        }
    }

    @Test
    fun `secret preference files stay excluded`() {
        assertTrue(excludedPaths(R.xml.backup_rules).containsAll(secretFiles))
        BACKUP_SECTIONS.forEach { section ->
            val excluded = excludedPaths(R.xml.data_extraction_rules, section)
            assertTrue(
                "missing exclusions in $section: ${secretFiles - excluded}",
                excluded.containsAll(secretFiles)
            )
        }
    }

    /**
     * Collects the `sharedpref` exclusions of one XML resource.
     *
     * @param xmlRes resource to parse
     * @param section when set, only the exclusions inside that section are
     *     returned; when null, every section is merged
     * @return the excluded preference file names
     */
    private fun excludedPaths(xmlRes: Int, section: String? = null): Set<String> {
        val parser = RuntimeEnvironment.getApplication()
            .resources
            .getXml(xmlRes)
        val excluded = mutableSetOf<String>()
        var currentSection: String? = null
        try {
            while (parser.eventType != XmlResourceParser.END_DOCUMENT) {
                when {
                    parser.eventType == XmlResourceParser.START_TAG &&
                        parser.name in BACKUP_SECTIONS ->
                        currentSection = parser.name

                    parser.eventType == XmlResourceParser.START_TAG &&
                        parser.name == "exclude" &&
                        parser.getAttributeValue(null, "domain") == "sharedpref" &&
                        (section == null || currentSection == section) ->
                        parser.getAttributeValue(null, "path")?.let(excluded::add)

                    parser.eventType == XmlResourceParser.END_TAG &&
                        parser.name == currentSection ->
                        currentSection = null
                }
                parser.next()
            }
        } finally {
            parser.close()
        }
        return excluded
    }

    private companion object {
        val BACKUP_SECTIONS = listOf("cloud-backup", "device-transfer")
    }
}
