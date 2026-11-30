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
    /** Bölüm notları (HTML). */
    val description: String,
    val episodeNumber: Int? = null,
    val season: Int? = null,
)

/** Podcast'in kendisi: AntennaPod'daki akış sayfası gibi başlık, yapımcı, açıklama ve kapak. */
data class PodcastFeed(
    val title: String,
    val author: String?,
    /** HTML olabilir. */
    val description: String,
    val imageUrl: String?,
    val link: String?,
    val episodes: List<PodcastEpisode>,
)

/** Gelecek Bilimde podcast akışı (Spotify for Creators / anchor.fm RSS). */
object PodcastRepository {

    const val FEED_URL = "https://anchor.fm/s/7138470/podcast/rss"

    private val client = OkHttpClient.Builder().callTimeout(30, TimeUnit.SECONDS).build()

    @Volatile
    private var cache: PodcastFeed? = null

    suspend fun feed(forceRefresh: Boolean = false): PodcastFeed = withContext(Dispatchers.IO) {
        if (!forceRefresh) cache?.let { return@withContext it }
        val request = Request.Builder().url(FEED_URL).header("User-Agent", RssFeedRepository.USER_AGENT).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw java.io.IOException("Podcast HTTP ${response.code}")
            parse(response.body!!.byteStream()).also { cache = it }
        }
    }

    suspend fun episodes(forceRefresh: Boolean = false): List<PodcastEpisode> = feed(forceRefresh).episodes

    internal fun parse(input: InputStream): PodcastFeed {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(input, null)
        val out = mutableListOf<PodcastEpisode>()
        var channelTitle = ""
        var channelAuthor: String? = null
        var channelDescription = ""
        var channelImage: String? = null
        var channelLink: String? = null
        var inItem = false
        var title = ""; var guid = ""; var audio = ""; var date: Date? = null
        var duration: Long? = null; var image: String? = null; var description = ""
        var number: Int? = null; var season: Int? = null
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType == XmlPullParser.START_TAG) {
                // rss (1) > channel (2) > kanal alanları (3); parser.depth START_TAG'de etiketin derinliğidir.
                val name = parser.name
                if (name == "item") {
                    inItem = true
                    title = ""; guid = ""; audio = ""; date = null; duration = null; image = null
                    description = ""; number = null; season = null
                } else if (inItem) {
                    when (name) {
                        "itunes:image" -> image = parser.getAttributeValue(null, "href")
                        "enclosure" -> audio = parser.getAttributeValue(null, "url").orEmpty()
                        "title" -> title = parser.nextText().trim()
                        "guid" -> guid = parser.nextText().trim()
                        "pubDate" -> date = parseDate(parser.nextText().trim())
                        "itunes:duration" -> duration = parseDuration(parser.nextText().trim())
                        "itunes:episode" -> number = parser.nextText().trim().toIntOrNull()
                        "itunes:season" -> season = parser.nextText().trim().toIntOrNull()
                        // content:encoded varsa daha zengindir; yoksa description.
                        "content:encoded" -> parser.nextText().trim().let { if (it.isNotBlank()) description = it }
                        "description" -> parser.nextText().trim().let { if (description.isBlank()) description = it }
                    }
                } else {
                    val top = parser.depth == 3
                    when {
                        name == "itunes:image" && channelImage == null -> channelImage = parser.getAttributeValue(null, "href")
                        name == "url" && channelImage == null -> channelImage = parser.nextText().trim()
                        name == "itunes:author" && channelAuthor == null -> channelAuthor = parser.nextText().trim()
                        top && name == "title" && channelTitle.isBlank() -> channelTitle = parser.nextText().trim()
                        top && name == "description" && channelDescription.isBlank() -> channelDescription = parser.nextText().trim()
                        top && name == "link" && channelLink == null -> channelLink = parser.nextText().trim()
                    }
                }
            } else if (parser.eventType == XmlPullParser.END_TAG && parser.name == "item") {
                inItem = false
                if (audio.isNotBlank() && title.isNotBlank()) {
                    out += PodcastEpisode(guid.ifBlank { audio }, title, audio, date, duration, image, description, number, season)
                }
            }
        }
        return PodcastFeed(
            title = channelTitle,
            author = channelAuthor,
            description = channelDescription,
            imageUrl = channelImage,
            link = channelLink,
            episodes = out.map { if (it.imageUrl == null) it.copy(imageUrl = channelImage) else it },
        )
    }

    private fun parseDate(text: String): Date? =
        runCatching { SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", Locale.US).parse(text) }.getOrNull()

    /** "05:27:05", "27:05" ya da saniye. */
    private fun parseDuration(text: String): Long? {
        val parts = text.split(":").map { it.toLongOrNull() ?: return null }
        return parts.fold(0L) { acc, v -> acc * 60 + v }
    }
}
