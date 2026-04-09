package com.mentra.core.dashboard.providers

import com.mentra.core.Bridge
import com.mentra.core.GlassesStore
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicReference

/**
 * Fetches news headlines from RSS feeds.
 * Completely free, no API key required.
 * Default feeds: Ynet (Hebrew), BBC (English).
 * User can configure custom feed URLs.
 */
class NewsProvider {

    data class NewsHeadline(
        val title: String,
        val source: String
    )

    private val cached = AtomicReference<Pair<Long, List<NewsHeadline>>?>(null)
    private val CACHE_DURATION_MS = 15 * 60 * 1000L

    companion object {
        val DEFAULT_FEEDS = listOf(
            "https://www.ynet.co.il/Integration/StoryRss2.xml",
            "https://feeds.bbci.co.uk/news/rss.xml"
        )
    }

    fun getHeadlines(maxCount: Int = 5): List<NewsHeadline> {
        val now = System.currentTimeMillis()
        val cache = cached.get()
        if (cache != null && (now - cache.first) < CACHE_DURATION_MS) {
            return cache.second.take(maxCount)
        }

        return try {
            val feeds = getConfiguredFeeds()
            val headlines = mutableListOf<NewsHeadline>()
            for (feedUrl in feeds) {
                headlines.addAll(fetchRss(feedUrl, maxCount))
                if (headlines.size >= maxCount) break
            }
            val result = headlines.take(maxCount)
            cached.set(Pair(now, result))
            result
        } catch (e: Exception) {
            Bridge.log("NewsProvider: Error: ${e.message}")
            cache?.second?.take(maxCount) ?: emptyList()
        }
    }

    fun formatForDisplay(headlines: List<NewsHeadline>): List<String> {
        return headlines.map { h ->
            val src = h.source.uppercase().take(4)
            "$src: ${h.title}"
        }
    }

    private fun fetchRss(feedUrl: String, maxItems: Int): List<NewsHeadline> {
        val url = URL(feedUrl)
        val conn = url.openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        conn.connectTimeout = 10000
        conn.readTimeout = 10000
        conn.setRequestProperty("User-Agent", "MentraOS/1.0")

        val headlines = mutableListOf<NewsHeadline>()

        try {
            if (conn.responseCode != 200) return emptyList()

            val factory = XmlPullParserFactory.newInstance()
            factory.isNamespaceAware = false
            val parser = factory.newPullParser()
            parser.setInput(InputStreamReader(conn.inputStream, "UTF-8"))

            var inItem = false
            var currentTitle: String? = null
            val sourceName = url.host.removePrefix("www.").removeSuffix(".com").removeSuffix(".co.il")

            var eventType = parser.eventType
            while (eventType != XmlPullParser.END_DOCUMENT && headlines.size < maxItems) {
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        if (parser.name == "item" || parser.name == "entry") {
                            inItem = true
                            currentTitle = null
                        } else if (inItem && parser.name == "title") {
                            currentTitle = parser.nextText()?.trim()
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (parser.name == "item" || parser.name == "entry") {
                            if (inItem && currentTitle != null) {
                                headlines.add(NewsHeadline(currentTitle, sourceName))
                            }
                            inItem = false
                        }
                    }
                }
                eventType = parser.next()
            }
        } finally {
            conn.disconnect()
        }

        return headlines
    }

    @Suppress("UNCHECKED_CAST")
    private fun getConfiguredFeeds(): List<String> {
        val stored = GlassesStore.get("core", "dashboard_rss_feeds")
        if (stored is List<*>) {
            val feeds = stored.filterIsInstance<String>()
            if (feeds.isNotEmpty()) return feeds
        }
        return DEFAULT_FEEDS
    }
}
