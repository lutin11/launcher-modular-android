package io.github.lutin11.launchermodular.data

import android.content.Context
import androidx.core.content.edit
import io.github.lutin11.launchermodular.AppLog
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class RssFeed(
    val id: String,
    val url: String,
    val title: String = ""
)

data class RssArticle(
    val title: String,
    val link: String,
    val feedTitle: String,
    val date: Long
)

class RssStore(context: Context) {
    private val appContext = context.applicationContext
    private val preferences =
        context.getSharedPreferences("launcher_rss", Context.MODE_PRIVATE)

    fun load(): List<RssFeed> {
        val raw = preferences.getString("feeds", null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.getJSONObject(index)
                    add(
                        RssFeed(
                            id = item.getString("id"),
                            url = item.getString("url"),
                            title = item.optString("title")
                        )
                    )
                }
            }
        } catch (error: Exception) {
            AppLog.warn("RssStore", error)
            emptyList()
        }
    }

    fun save(feeds: List<RssFeed>) {
        val array = JSONArray()
        feeds.forEach {
            array.put(
                JSONObject()
                    .put("id", it.id)
                    .put("url", it.url)
                    .put("title", it.title)
            )
        }
        preferences.edit { putString("feeds", array.toString()) }
    }

    /**
     * Last fetched articles, or null when the cache does not exist yet or
     * belongs to another list of feeds.
     */
    fun loadArticles(feedUrls: Set<String>): List<RssArticle>? = runCatching<List<RssArticle>?> {
        val file = articlesFile()
        if (!file.exists())
            return@runCatching null
        val root = JSONObject(file.readText(Charsets.UTF_8))
        if (root.optInt("version", 0) != 1)
            return@runCatching null
        val storedFeeds = root.optJSONArray("feeds") ?: return@runCatching null
        val urls = buildSet {
            for (index in 0 until storedFeeds.length())
                add(storedFeeds.optString(index))
        }
        if (urls != feedUrls)
            return@runCatching null
        val array = root.optJSONArray("articles") ?: return@runCatching null
        buildList<RssArticle> {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                add(
                    RssArticle(
                        title = item.optString("title"),
                        link = item.optString("link"),
                        feedTitle = item.optString("feedTitle"),
                        date = item.optLong("date")
                    )
                )
            }
        }
    }.getOrNull()

    fun saveArticles(feedUrls: Set<String>, articles: List<RssArticle>) {
        try {
            val array = JSONArray()
            articles.forEach {
                array.put(
                    JSONObject()
                        .put("title", it.title)
                        .put("link", it.link)
                        .put("feedTitle", it.feedTitle)
                        .put("date", it.date)
                )
            }
            val root = JSONObject()
                .put("version", 1)
                .put("feeds", JSONArray(feedUrls.toList()))
                .put("articles", array)
            val file = articlesFile()
            val temp = File(file.parentFile ?: appContext.filesDir, "${file.name}.tmp")
            temp.writeText(root.toString(), Charsets.UTF_8)
            if (!temp.renameTo(file)) {
                file.writeText(root.toString(), Charsets.UTF_8)
                temp.delete()
            }
        } catch (error: Exception) {
            // L'écriture du cache est facultative : le prochain
            // rafraîchissement le reconstruira.
            AppLog.warn("RssStore", error)
        }
    }

    fun clearArticles() {
        try {
            articlesFile().delete()
        } catch (error: Exception) {
            AppLog.warn("RssStore", error)
        }
    }

    private fun articlesFile(): File = File(appContext.filesDir, "rss_articles.json")
}

