package io.github.lutin11.launchermodular.data

import android.content.Context
import io.github.lutin11.launchermodular.AppLog
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/** A CalDAV calendar home with its credentials. */
data class CalendarEndpoint(
    val url: String,
    val user: String,
    val password: String
) {
    val configured: Boolean
        get() = url.isNotBlank() && user.isNotBlank() && password.isNotBlank()
}

/** Identifies a cached listing: page, endpoint and calendar selection. */
data class CalendarCacheKey(
    val pageId: String,
    val endpoint: CalendarEndpoint,
    val selected: Set<String>
)

/**
 * Keeps the last events in memory and on disk so returning to the page shows
 * them immediately instead of querying the server again. The explicit refresh
 * action bypasses the cache.
 */
class NextcloudCalendarCache(context: Context) {

    private val filesDir = context.applicationContext.filesDir
    private val entries = mutableMapOf<String, Pair<CalendarCacheKey, List<NcEvent>>>()

    private companion object {
        const val VERSION = 1
    }

    fun get(key: CalendarCacheKey): List<NcEvent>? {
        entries[key.pageId]?.takeIf { it.first == key }?.let { return it.second }
        val cached = read(key) ?: return null
        entries[key.pageId] = key to cached
        return cached
    }

    fun put(key: CalendarCacheKey, events: List<NcEvent>) {
        entries[key.pageId] = key to events
        write(key, events)
    }

    fun clear(pageId: String) {
        entries.remove(pageId)
        try {
            cacheFile(pageId).delete()
        } catch (error: Exception) {
            AppLog.warn("NextcloudCalendar", error)
        }
    }

    private fun cacheFile(pageId: String): File {
        val safeName = pageId
            .map { if (it.isLetterOrDigit() || it == '-' || it == '_') it else '_' }
            .joinToString("")
        val directory = File(filesDir, "nextcloud_calendar_cache")
        if (!directory.exists())
            directory.mkdirs()
        return File(directory, "$safeName.json")
    }

    private fun write(key: CalendarCacheKey, events: List<NcEvent>) {
        try {
            val eventArray = JSONArray()
            events.forEach { event ->
                eventArray.put(
                    JSONObject()
                        .put("summary", event.summary)
                        .put("description", event.description)
                        .put("location", event.location)
                        .put("start", event.start)
                        .put("end", event.end)
                        .put("allDay", event.allDay)
                        .put("calendarName", event.calendarName)
                )
            }
            val root = JSONObject()
                .put("version", VERSION)
                .put("url", key.endpoint.url)
                .put("user", key.endpoint.user)
                .put("selected", JSONArray(key.selected.toList()))
                .put("events", eventArray)
            val file = cacheFile(key.pageId)
            val temp = File(file.parentFile ?: filesDir, "${file.name}.tmp")
            temp.writeText(root.toString(), Charsets.UTF_8)
            if (!temp.renameTo(file)) {
                file.writeText(root.toString(), Charsets.UTF_8)
                temp.delete()
            }
        } catch (error: Exception) {
            // L'écriture du cache est facultative : le prochain
            // rechargement le reconstruira.
            AppLog.warn("NextcloudCalendar", error)
        }
    }

    private fun read(key: CalendarCacheKey): List<NcEvent>? = runCatching {
        val file = cacheFile(key.pageId)
        if (!file.exists())
            return@runCatching null
        val root = JSONObject(file.readText(Charsets.UTF_8))
        if (root.optInt("version", 0) != VERSION)
            return@runCatching null
        if (root.optString("url") != key.endpoint.url)
            return@runCatching null
        if (root.optString("user") != key.endpoint.user)
            return@runCatching null
        val selectedArray = root.optJSONArray("selected") ?: JSONArray()
        val storedSelected = buildSet<String> {
            for (index in 0 until selectedArray.length())
                add(selectedArray.optString(index))
        }
        if (storedSelected != key.selected)
            return@runCatching null
        val eventArray = root.optJSONArray("events") ?: return@runCatching null
        buildList<NcEvent> {
            for (index in 0 until eventArray.length()) {
                val value = eventArray.optJSONObject(index) ?: continue
                add(
                    NcEvent(
                        summary = value.optString("summary"),
                        description = value.optString("description"),
                        location = value.optString("location"),
                        start = value.optLong("start"),
                        end = value.optLong("end"),
                        allDay = value.optBoolean("allDay"),
                        calendarName = value.optString("calendarName")
                    )
                )
            }
        }
    }.getOrNull()
}
