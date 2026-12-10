package io.github.lutin11.launchermodular.data

import android.util.Xml
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.net.URI


// Parsing helpers of the feed page. They are internal (not private) so the
// XMLTV/RSS contract can be tested without a device; nothing outside this
// module sees them.
internal fun fetchArticles(client: OkHttpClient, feed: RssFeed): List<RssArticle> {
    val request = Request.Builder()
        .url(feed.url)
        .header("User-Agent", "LauncherModular-Android")
        .build()
    client.newCall(request).execute().use { response ->
        if (!response.isSuccessful)
            throw IllegalStateException("HTTP ${response.code}")
        val body = response.body?.string().orEmpty()
        if (body.length > 2_000_000)
            throw IllegalStateException("Feed too large")
        // An address that points at a web site rather than at a feed answers
        // with a page. Reading it would give no item and the page would say
        // "no articles" instead of reporting a broken feed.
        if (looksLikeHtml(body))
            throw IllegalStateException("Not a feed")
        return parseFeed(body, feed)
    }
}

/** Whether the answer starts like a web page (the shape a wrong URL gives). */
private fun looksLikeHtml(body: String): Boolean {
    val start = body.trimStart().take(512).lowercase(java.util.Locale.ROOT)
    return start.startsWith("<!doctype html") || start.startsWith("<html")
}

internal fun parseFeed(xml: String, feed: RssFeed): List<RssArticle> {
    val parser = Xml.newPullParser()
    parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
    parser.setInput(StringReader(xml))
    var event = parser.eventType
    var channelTitle = feed.title.ifBlank { domainOf(feed.url) }
    var currentTitle: String? = null
    // An item can carry several links: the one the reader opens is the item
    // address (no rel, or rel="alternate"); other relations (self, hub, via,
    // enclosure) only stand in when the item offers nothing better.
    var currentLink: String? = null
    var otherLink: String? = null
    var currentDate: Long = 0L
    var inItem = false
    var channelDepth = -1
    var itemDepth = -1
    val result = mutableListOf<RssArticle>()

    while (event != XmlPullParser.END_DOCUMENT) {
        val name = parser.name?.substringAfter(':').orEmpty()
        val depth = parser.depth
        when (event) {
            XmlPullParser.START_TAG -> when (name) {
                "channel", "feed" -> if (!inItem && channelDepth < 0)
                    channelDepth = depth
                "item", "entry" -> {
                    inItem = true
                    itemDepth = depth
                    currentTitle = null
                    currentLink = null
                    otherLink = null
                    currentDate = 0L
                }
                "title" -> {
                    if (inItem && depth == itemDepth + 1) {
                        val value = parser.nextText()
                        if (value.isNotBlank())
                            currentTitle = value
                    } else if (!inItem && depth == channelDepth + 1) {
                        val value = parser.nextText()
                        if (value.isNotBlank())
                            channelTitle = value
                    }
                }
                "link" -> if (inItem) {
                    val relation = parser.getAttributeValue(null, "rel")
                    val href = parser.getAttributeValue(null, "href")
                    val target = if (!href.isNullOrBlank()) href else parser.nextText()
                    if (relation.isNullOrBlank() ||
                        relation.equals("alternate", ignoreCase = true)
                    ) {
                        if (currentLink.isNullOrBlank())
                            currentLink = target
                    } else if (otherLink.isNullOrBlank()) {
                        otherLink = target
                    }
                }
                "pubDate", "updated", "published", "date" -> if (inItem && depth == itemDepth + 1)
                    currentDate = parseFeedDate(parser.nextText())
            }
            XmlPullParser.END_TAG -> when (name) {
                "item", "entry" -> {
                    if (inItem) {
                        val title = currentTitle.orEmpty()
                        val link = resolveLink(currentLink ?: otherLink, feed.url)
                        if (title.isNotBlank() || link.isNotBlank()) {
                            result.add(
                                RssArticle(
                                    title = title,
                                    link = link,
                                    feedTitle = channelTitle,
                                    date = currentDate
                                )
                            )
                        }
                    }
                    inItem = false
                    itemDepth = -1
                }
            }
        }
        event = parser.next()
    }
    return result
}

internal fun resolveLink(link: String?, base: String): String {
    if (link.isNullOrBlank())
        return ""
    return if (link.startsWith("http://") || link.startsWith("https://"))
        link
    else
        runCatching { URI(base).resolve(link).toString() }.getOrDefault(link)
}

internal fun domainOf(url: String): String =
    runCatching { URI(url).host.orEmpty() }.getOrDefault(url)

internal fun parseFeedDate(value: String): Long {
    // A feed written by an editor puts the value on its own line: the
    // whitespace around it is not part of the date.
    val text = value.trim()
    val formats = listOf(
        "EEE, dd MMM yyyy HH:mm:ss zzz",
        "EEE, dd MMM yyyy HH:mm:ss Z",
        "yyyy-MM-dd'T'HH:mm:ssXXX",
        "yyyy-MM-dd'T'HH:mm:ss.SSSXXX"
    )
    formats.forEach { pattern ->
        val parsed = runCatching {
            java.text.SimpleDateFormat(pattern, java.util.Locale.US)
                .apply { isLenient = true }
                .parse(text)?.time
        }.getOrNull()
        if (parsed != null)
            return parsed
    }
    return 0L
}
