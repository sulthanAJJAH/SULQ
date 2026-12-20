package com.example.data.remote

import android.util.Log
import com.example.data.model.NewsArticle
import com.example.data.util.IdxUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

private const val TAG = "RssNewsService"

class RssNewsService {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private data class FeedSource(val name: String, val url: String)

    private val feeds = listOf(
        FeedSource("CNBC Indonesia", "https://www.cnbcindonesia.com/market/rss"),
        FeedSource("Antara Ekonomi", "https://www.antaranews.com/rss/ekonomi-bursa.xml"),
        FeedSource("Kontan Investasi", "https://rss.kontan.co.id/kategori/investasi")
    )

    private val dateFormats = listOf(
        SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", Locale.ENGLISH),
        SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss z", Locale.ENGLISH),
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.ENGLISH),
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.ENGLISH).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
    )

    private val wibOutFormat = SimpleDateFormat("dd MMM yyyy, HH:mm 'WIB'", Locale.forLanguageTag("id-ID")).apply {
        timeZone = IdxUtils.WIB_ZONE
    }

    private val imgRegex = Regex("""<img[^>]+src=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val htmlTagRegex = Regex("""<[^>]*>""")

    suspend fun fetchMarketNews(): Result<List<NewsArticle>> = withContext(Dispatchers.IO) {
        val collected = mutableListOf<NewsArticle>()
        var lastError: Exception? = null

        for (feed in feeds) {
            try {
                val request = Request.Builder()
                    .url(feed.url)
                    .header(
                        "User-Agent",
                        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
                    )
                    .build()

                client.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("HTTP ${resp.code} dari ${feed.name}")
                    }
                    val xml = resp.body?.string().orEmpty()
                    if (xml.isNotBlank()) {
                        collected.addAll(parseRssXml(xml, feed.name))
                    }
                }
            } catch (e: Exception) {
                lastError = e
                Log.w(TAG, "Failed fetching RSS ${feed.name}: ${e.message}")
            }
        }

        if (collected.isEmpty()) {
            Result.failure(lastError ?: IllegalStateException("Tidak dapat memuat feed berita BEI saat ini."))
        } else {
            val deduped = collected
                .distinctBy { it.link.ifBlank { it.title } }
                .sortedByDescending { it.pubEpochMs }
                .take(40)
            Result.success(deduped)
        }
    }

    private fun parseRssXml(xml: String, sourceName: String): List<NewsArticle> {
        val articles = mutableListOf<NewsArticle>()
        val factory = XmlPullParserFactory.newInstance().apply {
            isNamespaceAware = false
        }
        val parser = factory.newPullParser()
        parser.setInput(StringReader(xml))

        var insideItem = false
        var title = ""
        var link = ""
        var pubDateRaw = ""
        var description = ""
        var thumbnailUrl: String? = null
        var currentTag = ""

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    val tag = parser.name.lowercase(Locale.US)
                    currentTag = tag
                    if (tag == "item") {
                        insideItem = true
                        title = ""
                        link = ""
                        pubDateRaw = ""
                        description = ""
                        thumbnailUrl = null
                    } else if (insideItem) {
                        if (tag == "enclosure" || tag == "media:content" || tag == "media:thumbnail") {
                            val urlAttr = parser.getAttributeValue(null, "url")
                            if (!urlAttr.isNullOrBlank() && thumbnailUrl == null) {
                                thumbnailUrl = urlAttr.trim()
                            }
                        }
                    }
                }
                XmlPullParser.TEXT -> {
                    if (insideItem) {
                        val txt = parser.text.orEmpty()
                        when (currentTag) {
                            "title" -> title += txt
                            "link" -> link += txt
                            "pubdate" -> pubDateRaw += txt
                            "description" -> description += txt
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val tag = parser.name.lowercase(Locale.US)
                    if (tag == "item" && insideItem) {
                        insideItem = false
                        val cleanTitle = cleanText(title)
                        val cleanLink = link.trim()
                        val cleanPub = pubDateRaw.trim()
                        // Strictly keep ONLY articles with genuine parseable pubDate!
                        val epochMs = parseRealPubDate(cleanPub)
                        if (cleanTitle.isNotBlank() && epochMs != null) {
                            if (thumbnailUrl == null) {
                                thumbnailUrl = imgRegex.find(description)?.groupValues?.getOrNull(1)
                            }
                            val cleanDesc = cleanText(description)
                            articles.add(
                                NewsArticle(
                                    id = "${sourceName}_${cleanLink.hashCode()}_$epochMs",
                                    title = cleanTitle,
                                    source = sourceName,
                                    link = cleanLink,
                                    pubDateRaw = cleanPub,
                                    pubTimeWib = wibOutFormat.format(Date(epochMs)),
                                    relativeTimeLabel = formatRelativeWib(epochMs),
                                    pubEpochMs = epochMs,
                                    summary = cleanDesc.take(180),
                                    thumbnailUrl = thumbnailUrl?.takeIf { it.startsWith("https://") }
                                )
                            )
                        }
                    }
                    currentTag = ""
                }
            }
            eventType = parser.next()
        }
        return articles
    }

    private fun parseRealPubDate(raw: String): Long? {
        if (raw.isBlank()) return null
        for (fmt in dateFormats) {
            try {
                val d = synchronized(fmt) { fmt.parse(raw) }
                if (d != null) return d.time
            } catch (_: Exception) {
                // try next format
            }
        }
        return null
    }

    private fun formatRelativeWib(epochMs: Long): String {
        val diffMin = ((System.currentTimeMillis() - epochMs) / 60_000L).coerceAtLeast(0L)
        return when {
            diffMin < 1 -> "Baru saja"
            diffMin < 60 -> "$diffMin mnt lalu"
            diffMin < 24 * 60 -> "${diffMin / 60} jam lalu"
            else -> "${diffMin / (24 * 60)} hari lalu"
        }
    }

    private fun cleanText(raw: String): String {
        return raw
            .replace(htmlTagRegex, " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
