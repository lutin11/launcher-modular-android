package io.github.lutin11.launchermodular.data

import android.net.Uri
import android.util.Xml
import java.net.URI
import java.net.URLEncoder
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.UUID
import java.util.concurrent.TimeUnit
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.xmlpull.v1.XmlPullParser

data class NcCalendar(val href: String, val name: String)

data class NcEvent(
    val summary: String,
    val description: String,
    val location: String,
    val start: Long,
    val end: Long,
    val allDay: Boolean,
    val calendarName: String
)

// Internal (not private) so the CalDAV conversation and the ICS reader can be
// tested against a fake server; nothing outside this module sees it.
internal class NextcloudCalendarClient(
    calendarHomeUrl: String,
    private val user: String,
    private val password: String
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(false)
        .addInterceptor(SameHostRedirectGuard())
        .build()

    private val calendarHome = calendarHomeUrl.trim().trimEnd('/') + "/"

    fun listCalendars(): List<NcCalendar> {
        val (code, body) = request(
            "PROPFIND",
            calendarHome,
            PROPFIND_BODY,
            mapOf("Depth" to "1", "Content-Type" to "application/xml; charset=utf-8")
        )
        if (code != 207 && code != 200)
            throw IllegalStateException("HTTP $code")
        val calendars = parseCalendars(body)
        if (calendars.isNotEmpty())
            return calendars
        // A direct calendar address rather than a calendar home.
        val (directCode, directBody) = request(
            "PROPFIND",
            calendarHome,
            PROPFIND_BODY,
            mapOf("Depth" to "0", "Content-Type" to "application/xml; charset=utf-8")
        )
        if (directCode != 207 && directCode != 200)
            throw IllegalStateException("HTTP $directCode")
        return parseCalendars(directBody)
    }

    fun createEvent(
        calendar: NcCalendar,
        summary: String,
        description: String,
        location: String,
        start: Long,
        end: Long,
        allDay: Boolean = false
    ): Boolean {
        if (summary.isBlank())
            return false
        val uid = UUID.randomUUID().toString()
        val base = resolveHref(calendar.href).trimEnd('/') + "/"
        val url = base + uid + ".ics"
        val body = buildString {
            append("BEGIN:VCALENDAR\r\n")
            append("VERSION:2.0\r\n")
            append("PRODID:-//Launcher Modular//Android//EN\r\n")
            append("BEGIN:VEVENT\r\n")
            append("UID:").append(uid).append("\r\n")
            append("DTSTAMP:").append(utcStamp(System.currentTimeMillis())).append("\r\n")
            if (allDay) {
                append("DTSTART;VALUE=DATE:").append(dateStamp(start)).append("\r\n")
                append("DTEND;VALUE=DATE:").append(dateStamp(end)).append("\r\n")
            } else {
                append("DTSTART:").append(utcStamp(start)).append("\r\n")
                append("DTEND:").append(utcStamp(end)).append("\r\n")
            }
            append("SUMMARY:").append(escapeIcs(summary)).append("\r\n")
            if (location.isNotBlank())
                append("LOCATION:").append(escapeIcs(location)).append("\r\n")
            if (description.isNotBlank())
                append("DESCRIPTION:").append(escapeIcs(description)).append("\r\n")
            append("END:VEVENT\r\n")
            append("END:VCALENDAR\r\n")
        }
        val (code, _) = request(
            "PUT",
            url,
            body,
            mapOf(
                "Content-Type" to "text/calendar; charset=utf-8",
                "If-None-Match" to "*"
            )
        )
        return code in 200..299
    }

    fun queryEvents(calendars: List<NcCalendar>, start: Long, end: Long): List<NcEvent> {
        val result = mutableListOf<NcEvent>()
        calendars.forEach { calendar ->
            val url = resolveHref(calendar.href)
            val (code, body) = request(
                "REPORT",
                url,
                REPORT_BODY.format(utcStamp(start), utcStamp(end)),
                mapOf("Depth" to "1", "Content-Type" to "application/xml; charset=utf-8")
            )
            if (code != 207 && code != 200)
                throw IllegalStateException("HTTP $code")
            parseCalendarData(body, calendar.name, result)
        }
        return result.sortedBy { it.start }
    }

    private fun parseCalendars(xml: String): List<NcCalendar> {
        val result = mutableListOf<NcCalendar>()
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(java.io.StringReader(xml))
        var event = parser.eventType
        var inResponse = false
        var href = ""
        var displayName = ""
        var isCalendar = false
        while (event != XmlPullParser.END_DOCUMENT) {
            val name = parser.name?.substringAfter(':').orEmpty()
            when (event) {
                XmlPullParser.START_TAG -> when (name) {
                    "response" -> {
                        inResponse = true
                        href = ""
                        displayName = ""
                        isCalendar = false
                    }
                    "href" -> if (inResponse) href = parser.nextText()
                    "displayname" -> if (inResponse) displayName = parser.nextText()
                    "calendar" -> if (inResponse) isCalendar = true
                }
                XmlPullParser.END_TAG -> if (name == "response") {
                    if (inResponse && isCalendar && href.isNotBlank()) {
                        val decoded = Uri.decode(href)
                        result.add(
                            NcCalendar(
                                href = decoded,
                                name = displayName.ifBlank {
                                    decoded.trimEnd('/').substringAfterLast('/')
                                }
                            )
                        )
                    }
                    inResponse = false
                }
            }
            event = parser.next()
        }
        return result
    }

    private fun parseCalendarData(xml: String, calendarName: String, output: MutableList<NcEvent>) {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(java.io.StringReader(xml))
        var event = parser.eventType
        var inData = false
        while (event != XmlPullParser.END_DOCUMENT) {
            val name = parser.name?.substringAfter(':').orEmpty()
            when (event) {
                XmlPullParser.START_TAG -> if (name == "calendar-data") {
                    inData = true
                    val data = parser.nextText()
                    output.addAll(parseIcs(data, calendarName))
                }
                XmlPullParser.END_TAG -> if (name == "calendar-data") inData = false
            }
            event = parser.next()
        }
    }

    private fun parseIcs(data: String, calendarName: String): List<NcEvent> {
        val result = mutableListOf<NcEvent>()
        var inEvent = false
        var summary = ""
        var description = ""
        var location = ""
        var startValue = ""
        var endValue = ""
        data.replace("\r\n ", "").replace("\r\n\t", "")
            .replace("\n ", "").replace("\n\t", "")
            .lines()
            .forEach { line ->
                when {
                    line == "BEGIN:VEVENT" -> {
                        inEvent = true
                        summary = ""
                        description = ""
                        location = ""
                        startValue = ""
                        endValue = ""
                    }
                    line == "END:VEVENT" -> {
                        if (inEvent && startValue.isNotBlank()) {
                            val start = parseIcsDate(startValue)
                            val allDay = !startValue.contains('T')
                            val end = if (endValue.isNotBlank())
                                parseIcsDate(endValue)
                            else if (allDay)
                                start + 24L * 60 * 60 * 1000
                            else
                                start + 60L * 60 * 1000
                            if (start > 0)
                                result.add(
                                    NcEvent(
                                        summary = unescape(summary),
                                        description = unescape(description),
                                        location = unescape(location),
                                        start = start,
                                        end = end,
                                        allDay = allDay,
                                        calendarName = calendarName
                                    )
                                )
                        }
                        inEvent = false
                    }
                    inEvent -> {
                        val key = line.substringBefore(':').substringBefore(';')
                        val value = line.substringAfter(':', "")
                        when (key) {
                            "SUMMARY" -> summary = value
                            "DESCRIPTION" -> description = value
                            "LOCATION" -> location = value
                            "DTSTART" -> startValue = value
                            "DTEND" -> endValue = value
                        }
                    }
                }
            }
        return result
    }

    private fun request(
        method: String,
        url: String,
        body: String,
        headers: Map<String, String>
    ): Pair<Int, String> {
        val builder = Request.Builder()
            .url(url)
            .header("Authorization", Credentials.basic(user, password))
            .header("User-Agent", "LauncherModular-Android")
        headers.forEach { (key, value) ->
            if (!key.equals("Content-Type", true)) builder.header(key, value)
        }
        val contentType = headers["Content-Type"]?.toMediaTypeOrNull()
        val request = builder.method(method, body.toRequestBody(contentType)).build()
        client.newCall(request).execute().use { response ->
            return response.code to response.body?.string().orEmpty()
        }
    }

    private fun resolveHref(href: String): String {
        if (href.startsWith("http://") || href.startsWith("https://"))
            return href
        return runCatching { URI(calendarHome).resolve(href).toString() }.getOrDefault(href)
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private fun utcStamp(millis: Long): String =
        DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
            .withZone(ZoneOffset.UTC)
            .format(java.time.Instant.ofEpochMilli(millis))

    /**
     * iCalendar DATE value, in UTC like [parseIcsDate]: an all-day event is
     * stored and displayed as a UTC day, never shifted by the local zone.
     */
    private fun dateStamp(millis: Long): String =
        DateTimeFormatter.ofPattern("yyyyMMdd")
            .withZone(ZoneOffset.UTC)
            .format(java.time.Instant.ofEpochMilli(millis))

    private fun parseIcsDate(value: String): Long {
        val formats = listOf(
            "yyyyMMdd'T'HHmmss'Z'" to ZoneOffset.UTC,
            "yyyyMMdd'T'HHmmss" to ZoneId.systemDefault(),
            "yyyyMMdd" to ZoneOffset.UTC
        )
        formats.forEach { (pattern, zone) ->
            val parsed = runCatching {
                LocalDateTime.parse(value, DateTimeFormatter.ofPattern(pattern))
                    .atZone(zone).toInstant().toEpochMilli()
            }.getOrNull()
            if (parsed != null) return parsed
            if (pattern == "yyyyMMdd") {
                val date = runCatching {
                    LocalDate.parse(value, DateTimeFormatter.ofPattern(pattern))
                        .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
                }.getOrNull()
                if (date != null) return date
            }
        }
        return 0L
    }

    private fun escapeIcs(value: String): String = value
        .replace("\\", "\\\\")
        .replace(";", "\\;")
        .replace(",", "\\,")
        .replace("\r\n", "\\n")
        .replace("\n", "\\n")

    private fun unescape(value: String): String = value
        .replace("\\n", "\n")
        .replace("\\N", "\n")
        .replace("\\,", ",")
        .replace("\\;", ";")
        .replace("\\\\", "\\")

    private companion object {
        const val PROPFIND_BODY = """<?xml version="1.0" encoding="utf-8" ?>
<d:propfind xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav">
  <d:prop><d:displayname/><d:resourcetype/></d:prop>
</d:propfind>"""

        const val REPORT_BODY = """<?xml version="1.0" encoding="utf-8" ?>
<c:calendar-query xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav">
  <d:prop><d:getetag/><c:calendar-data/></d:prop>
  <c:filter>
    <c:comp-filter name="VCALENDAR">
      <c:comp-filter name="VEVENT">
        <c:time-range start="%s" end="%s"/>
      </c:comp-filter>
    </c:comp-filter>
  </c:filter>
</c:calendar-query>"""
    }
}
