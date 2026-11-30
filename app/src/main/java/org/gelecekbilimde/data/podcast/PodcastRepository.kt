package org.gelecekbilimde.data.podcast

import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.gelecekbilimde.data.rss.RssFeedRepository
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

data class PodcastEpisode(
    val id: String,
    val title: String,
    val audioUrl: String,
    val publishedAt: Date?,
    val durationSeconds: Long?,
    val imageUrl: String?,
    val description: String,
)

/** Gelecek Bilimde podcast akışı (Spotify for Creators / anchor.fm RSS). */
object PodcastRepository {

    const val FEED_URL = "https://anchor.fm/s/7138470/podcast/rss"

    private val client = OkHttpClient.Builder().callTimeout(30, TimeUnit.SECONDS).build()

    @Volatile
    private var cache: List<PodcastEpisode>? = null

    suspend fun episodes(forceRefresh: Boolean = false): List<PodcastEpisode> = withContext(Dispatchers.IO) {
        if (!forceRefresh) cache?.let { return@withContext it }
        val request = Request.Builder().url(FEED_URL).header("User-Agent", RssFeedRepository.USER_AGENT).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw java.io.IOException("Podcast HTTP ${response.code}")
            parse(response.body!!.byteStream()).also { cache = it }
        }
    }

    internal fun parse(input: InputStream): List<PodcastEpisode> {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(input, null)
        val out = mutableListOf<PodcastEpisode>()
        var channelImage: String? = null
        var inItem = false
        var title = ""; var guid = ""; var audio = ""; var date: Date? = null
        var duration: Long? = null; var image: String? = null; var description = ""
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "item" -> {
                        inItem = true
                        title = ""; guid = ""; audio = ""; date = null; duration = null; image = null; description = ""
                    }
                    "itunes:image" -> parser.getAttributeValue(null, "href")?.let { if (inItem) image = it else channelImage = channelImage ?: it }
                    "enclosure" -> if (inItem) audio = parser.getAttributeValue(null, "url").orEmpty()
                    "title" -> if (inItem) title = parser.nextText().trim()
                    "guid" -> if (inItem) guid = parser.nextText().trim()
                    "pubDate" -> if (inItem) date = parseDate(parser.nextText().trim())
                    "itunes:duration" -> if (inItem) duration = parseDuration(parser.nextText().trim())
                    "description" -> if (inItem) description = parser.nextText().trim()
                }
            } else if (parser.eventType == XmlPullParser.END_TAG && parser.name == "item") {
                inItem = false
                if (audio.isNotBlank() && title.isNotBlank()) {
                    out += PodcastEpisode(guid.ifBlank { audio }, title, audio, date, duration, image ?: channelImage, description)
                }
            }
        }
        return out
    }

    private fun parseDate(text: String): Date? =
        runCatching { SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", Locale.US).parse(text) }.getOrNull()

    /** "05:27:05", "27:05" ya da saniye. */
    private fun parseDuration(text: String): Long? {
        val parts = text.split(":").map { it.toLongOrNull() ?: return null }
        return parts.fold(0L) { acc, v -> acc * 60 + v }
    }
}
