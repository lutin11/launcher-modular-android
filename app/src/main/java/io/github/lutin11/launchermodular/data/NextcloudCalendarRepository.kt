package io.github.lutin11.launchermodular.data

import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Data source of the Nextcloud calendar page: the per-page CalDAV config
 * (with the shared account as fallback), the events cache and the CalDAV
 * calls. Extracted from the composable so a ViewModel can drive it
 * (audit P1-2).
 */
class NextcloudCalendarRepository(
    private val configStore: PageConfigStore,
    private val accountStore: NextcloudAccountStore,
    private val cache: NextcloudCalendarCache
) {

    /** Saved endpoint, calendar selection and saved display names. */
    data class CalendarConfig(
        val endpoint: CalendarEndpoint,
        val selected: Set<String>,
        val calendarNames: Map<String, String>
    )

    /** The page config, falling back to the shared account like the page. */
    fun loadConfig(pageId: String): CalendarConfig {
        val config = configStore.load(pageId)
        val fallback = defaultEndpoint()
        val endpoint = CalendarEndpoint(
            url = config.optString("caldav_url", fallback.url),
            user = config.optString("caldav_user", fallback.user),
            password = config.optString("caldav_password", fallback.password)
        )
        val selected = buildSet {
            val array = config.optJSONArray("calendars")
            if (array != null) {
                for (index in 0 until array.length())
                    add(array.optString(index))
            }
        }
        return CalendarConfig(endpoint, selected, calendarNamesFromConfig(config))
    }

    /** Rewrites the page config with the same fields the dialog wrote. */
    fun saveConfig(
        pageId: String,
        endpoint: CalendarEndpoint,
        chosen: Set<String>,
        available: List<NcCalendar>
    ) {
        val names = JSONObject()
        available
            .filter { it.href in chosen }
            .forEach { names.put(it.href, it.name) }
        configStore.save(
            pageId,
            JSONObject()
                .put("caldav_url", endpoint.url)
                .put("caldav_user", endpoint.user)
                .put("caldav_password", endpoint.password)
                .put("calendars", JSONArray(chosen.toList()))
                .put("calendar_names", names)
        )
    }

    fun cachedEvents(
        pageId: String,
        endpoint: CalendarEndpoint,
        selected: Set<String>
    ): List<NcEvent>? = cache.get(CalendarCacheKey(pageId, endpoint, selected))

    fun putCachedEvents(
        pageId: String,
        endpoint: CalendarEndpoint,
        selected: Set<String>,
        events: List<NcEvent>
    ) = cache.put(CalendarCacheKey(pageId, endpoint, selected), events)

    /**
     * One REPORT per selected calendar, concurrently, like the page did.
     * The client is built per operation, as before.
     */
    suspend fun queryEvents(
        endpoint: CalendarEndpoint,
        calendars: List<NcCalendar>,
        start: Long,
        end: Long
    ): Result<List<NcEvent>> = withContext(Dispatchers.IO) {
        runCatching {
            val client = NextcloudCalendarClient(
                endpoint.url,
                endpoint.user,
                endpoint.password
            )
            coroutineScope {
                calendars.map { calendar ->
                    async { client.queryEvents(listOf(calendar), start, end) }
                }.awaitAll()
                    .flatten()
                    .sortedBy { it.start }
            }
        }
    }

    suspend fun createEvent(
        endpoint: CalendarEndpoint,
        calendar: NcCalendar,
        summary: String,
        description: String,
        location: String,
        start: Long,
        end: Long,
        allDay: Boolean = false
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            NextcloudCalendarClient(
                endpoint.url,
                endpoint.user,
                endpoint.password
            ).createEvent(
                calendar = calendar,
                summary = summary,
                description = description,
                location = location,
                start = start,
                end = end,
                allDay = allDay
            )
        }
    }

    /** Calendar home derived from the shared Nextcloud account. */
    private fun defaultEndpoint(): CalendarEndpoint {
        val shared = accountStore.load()
        if (!shared.configured)
            return CalendarEndpoint("", "", "")
        val base = shared.url.trim().trimEnd('/').substringBefore("/remote.php/")
        val encodedUser = URLEncoder.encode(shared.user, "UTF-8").replace("+", "%20")
        val url = if (shared.url.contains("/remote.php/dav/calendars/"))
            shared.url.trim().trimEnd('/') + "/"
        else
            "$base/remote.php/dav/calendars/$encodedUser/"
        return CalendarEndpoint(url, shared.user, shared.password)
    }
}

internal fun calendarNameFromHref(href: String): String =
    href.trimEnd('/').substringAfterLast('/').ifBlank { href }

private fun calendarNamesFromConfig(config: JSONObject): Map<String, String> {
    val names = config.optJSONObject("calendar_names") ?: return emptyMap()
    val result = mutableMapOf<String, String>()
    names.keys().forEach { href ->
        val name = names.optString(href)
        if (name.isNotBlank())
            result[href] = name
    }
    return result
}
