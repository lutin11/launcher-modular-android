package io.github.lutin11.launchermodular

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import io.github.lutin11.launchermodular.data.TvGuideStore
import io.github.lutin11.launchermodular.data.TvProgramme

/**
 * Checks that the Robolectric setup really provides the Android pieces the
 * parser and store tests rely on: a working XmlPullParser, a real Uri.decode,
 * SharedPreferences, the application files directory and android.util.Log
 * behind the AppLog guard.
 *
 * The same APIs are exercised the way production uses them (`Xml` for the
 * XMLTV and WebDAV readers, `Uri.decode` for the WebDAV hrefs, a store writing
 * a JSON file under `filesDir`). If this test fails, every other Android test
 * is meaningless, which is why it is kept as a separate case.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AndroidEnvironmentSmokeTest {

    @Test
    fun `android xml parser reads a document`() {
        val parser = android.util.Xml.newPullParser()
        parser.setFeature(org.xmlpull.v1.XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(java.io.StringReader("<tv><channel id=\"a\"/></tv>"))
        var id = ""
        var event = parser.eventType
        while (event != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
            if (event == org.xmlpull.v1.XmlPullParser.START_TAG && parser.name == "channel")
                id = parser.getAttributeValue(null, "id").orEmpty()
            event = parser.next()
        }
        assertEquals("a", id)
    }

    @Test
    fun `uri decode unescapes a webdav href`() {
        // WebDAV answers percent-encoded hrefs, including spaces and accents.
        assertEquals(
            "/remote.php/dav/files/alice/Notes/mon note.md",
            android.net.Uri.decode("/remote.php/dav/files/alice/Notes/mon%20note.md")
        )
    }

    @Test
    fun `store writes and reads through shared preferences and files dir`() {
        val context = RuntimeEnvironment.getApplication()
        val store = TvGuideStore(context)

        assertEquals(0L, store.lastFetchedAt())
        store.saveProgrammes(
            listOf(
                TvProgramme(
                    channelId = "canal.un",
                    title = "Journal",
                    subtitle = "",
                    description = "",
                    category = "",
                    start = 1_000L,
                    stop = 2_000L
                )
            ),
            fetchedAt = 123_456L
        )

        assertEquals(123_456L, store.lastFetchedAt())
        val loaded = store.loadProgrammes()
        assertEquals(1, loaded.size)
        assertEquals("Journal", loaded.first().title)
        assertTrue(store.rawFile().parentFile!!.isDirectory)
    }

    @Test
    fun `the swallowed-error funnel logs without throwing`() {
        // What: AppLog, the single debug-only funnel of the audit P3-10.
        // How: call warn through the public API on the Robolectric runtime,
        // where android.util.Log works and BuildConfig.DEBUG is true for
        // the debug variant under test.
        // Expected: the call completes; logging never turns a swallowed
        // error into a crash, whatever the guard answers.
        // Why: 23 catch sites now call this funnel; a throwing logger
        // would break every quiet fallback at once.
        AppLog.warn("SmokeTest", RuntimeException("quiet"))
    }
}
