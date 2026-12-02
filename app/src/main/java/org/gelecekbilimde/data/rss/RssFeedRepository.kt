package org.gelecekbilimde.data.rss

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import okhttp3.Request
import org.gelecekbilimde.data.feed.FeedFilters
import org.gelecekbilimde.data.feed.FeedItem
import org.gelecekbilimde.data.feed.FeedOption
import org.gelecekbilimde.data.feed.FeedQuery
import org.gelecekbilimde.data.feed.FeedSource
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Backend adresi yokken bilim akışını kaynakların RSS/Atom akışlarından doğrudan, cihazda oluşturur.
 * Sonuçlar 10 dakika önbellekte tutulur; filtreleme ve sayfalama cihazda yapılır.
 */
@Singleton
class RssFeedRepository @Inject constructor(
    okHttpClient: OkHttpClient,
    @ApplicationContext private val context: Context
) {

    private val client = okHttpClient.newBuilder()
        .callTimeout(12, TimeUnit.SECONDS)
        .build()

    // arXiv'in günlük akışı büyük olabilir (birkaç yüz kayıt); daha uzun süre tanınır.
    private val arxivClient = client.newBuilder().callTimeout(30, TimeUnit.SECONDS).build()

    private val mutex = Mutex()
    private var cache: List<FeedItem> = emptyList()
    private var cachedAt = 0L
    private var cachedSourcesKey: String? = null

    /** Tüm kaynaklardan öğeler (en yeni önce). Hiçbir kaynağa ulaşılamazsa IOException fırlatır. */
    suspend fun items(forceRefresh: Boolean = false): List<FeedItem> = mutex.withLock {
        // Seçilen arXiv alanları ya da DergiPark dergileri değişince önbellek geçersizdir.
        val sources = RssSources.all(context)
        val sourcesKey = ArxivFields.feedUrl(context) + "\n" + sources.joinToString("\n") { it.url }
        val sourcesChanged = sourcesKey != cachedSourcesKey
        cachedSourcesKey = sourcesKey
        if (!forceRefresh && !sourcesChanged && cache.isNotEmpty() && System.currentTimeMillis() - cachedAt < CACHE_MILLIS) {
            return cache
        }
        val results = coroutineScope {
            // Aynı anda en fazla 6 kaynak: yavaş cihazlarda arayüzü dondurmamak için.
            val limit = Semaphore(6)
            sources.map { source ->
                async(Dispatchers.IO) { limit.withPermit { runCatching { fetch(source) } } }
            }.awaitAll()
        }
        if (results.all { it.isFailure }) {
            throw IOException("Hiçbir akış kaynağına ulaşılamadı", results.firstOrNull()?.exceptionOrNull())
        }
        cache = results.flatMap { it.getOrDefault(emptyList()) }
            .distinctBy { it.url }
            .sortedByDescending { it.publishedAt.orEmpty() }
        cachedAt = System.currentTimeMillis()
        cache
    }

    suspend fun search(query: FeedQuery, forceRefresh: Boolean = false): List<FeedItem> {
        val search = query.search?.trim()?.lowercase(TURKISH)?.takeIf { it.isNotEmpty() }
        return items(forceRefresh).filter { item ->
            (query.type.value == null || item.type == query.type.value) &&
                (query.category.isNullOrEmpty() || item.category == query.category) &&
                (query.language.isNullOrEmpty() || item.language == query.language) &&
                (item.sourceName !in query.excludedSources) &&
                (search == null || item.title.lowercase(TURKISH).contains(search) ||
                    item.summary.orEmpty().lowercase(TURKISH).contains(search))
        }
    }

    /** Gelecek Bilimde YouTube kanalının son videoları (RSS, API anahtarı gerektirmez; en fazla 15 video). */
    suspend fun youtubeVideos(): List<RssEntry> = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(RssSources.YOUTUBE_FEED_URL).header("User-Agent", USER_AGENT).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("YouTube RSS: HTTP ${response.code}")
            RssParser.parse(response.body?.byteStream() ?: throw IOException("YouTube RSS: empty body"))
                .filter { it.videoId != null }
        }
    }

    fun filters(): FeedFilters = FeedFilters(
        categories = RssCategory.values().map { FeedOption(it.name, it.label) },
        languages = RssSources.LANGUAGE_LABELS.map { (code, label) -> FeedOption(code, label) },
        eventCities = emptyList(),
        sources = RssSources.all(context).map { FeedSource(null, it.name) }
    )

    private val arxivCache by lazy { ArxivCache(File(context.noBackupFilesDir, "arxiv")) }

    /**
     * arXiv günlük akışı: dolu yanıt cihaza kaydedilir; akış boşsa (hafta sonu) ya da istek düşerse
     * aynı alan seçimine ait son liste gösterilir.
     */
    private fun fetchArxiv(source: RssSource): List<FeedItem> {
        val url = ArxivFields.feedUrl(context)
        fun pick(bytes: ByteArray) = ArxivFields.pick(RssParser.parse(bytes.inputStream(), ArxivFields.MAX_PARSE), MAX_ARXIV_ITEMS)
        val fresh = runCatching {
            val request = Request.Builder().url(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/rss+xml, application/atom+xml, application/xml, text/xml;q=0.9, */*;q=0.8")
                .build()
            arxivClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("${source.name}: HTTP ${response.code}")
                val bytes = response.body?.bytes() ?: throw IOException("${source.name}: empty body")
                pick(bytes).also { if (it.isNotEmpty()) arxivCache.save(url, bytes) }
            }
        }
        val entries = fresh.getOrNull()?.takeIf { it.isNotEmpty() }
            ?: arxivCache.load(url)?.let { runCatching { pick(it) }.getOrNull() }?.takeIf { it.isNotEmpty() }
            ?: run {
                fresh.getOrThrow() // istek düştüyse ve kayıtlı liste yoksa hata yukarı iletilir
                return emptyList()
            }
        return entries.map { entry -> toItem(source, entry) }
    }

    private suspend fun fetch(source: RssSource): List<FeedItem> = withContext(Dispatchers.IO) {
        if (source.categoryFromSource) return@withContext fetchArxiv(source)
        val request = Request.Builder()
            .url(source.url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/rss+xml, application/atom+xml, application/xml, text/xml;q=0.9, */*;q=0.8")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("${source.name}: HTTP ${response.code}")
            val body = response.body ?: throw IOException("${source.name}: empty body")
            RssParser.parse(body.byteStream(), MAX_ITEMS_PER_SOURCE).map { entry -> toItem(source, entry) }
        }
    }

    private fun toItem(source: RssSource, entry: RssEntry): FeedItem = RssItems.toItem(source, entry)

    companion object {
        private const val CACHE_MILLIS = 10 * 60 * 1000L
        private const val MAX_ITEMS_PER_SOURCE = 20
        private const val MAX_ARXIV_ITEMS = 40
        private val TURKISH = Locale("tr")
        const val USER_AGENT = "Mozilla/5.0 (Linux; Android 14) GelecekBilimde/2.3 (+https://www.gelecekbilimde.net)"
    }
}

/** RSS/Atom kaydını akış öğesine çevirir (akış ve arXiv bildirimleri ortak kullanır). */
object RssItems {

    fun toItem(source: RssSource, entry: RssEntry): FeedItem {
        val summary = RssSources.cleanSummary(entry.summary)
        val sourceCategory = if (source.categoryFromSource) RssSources.arxivCategory(entry.categories.firstOrNull()) else null
        val category = sourceCategory ?: RssCategory.categorize(
            listOf(entry.title, summary.orEmpty(), entry.categories.joinToString(" ")).joinToString(" "),
            RssCategory.of(source.defaultCategory)
        )
        val image = RssSources.absoluteUrl(entry.imageUrl, entry.link) ?: entry.videoId?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" }
        return FeedItem(
            id = entry.link,
            type = source.type,
            title = entry.title,
            summary = summary,
            url = entry.link,
            imageUrl = image,
            language = if (source.language == RssSources.LANGUAGE_AUTO) RssSources.detectLanguage(entry.title) else source.language,
            category = category.name,
            categoryLabel = category.label,
            sourceName = source.name,
            publishedAt = RssParser.formatIso(entry.published),
            eventStartAt = null,
            eventEndAt = null,
            eventCity = null,
            online = null,
            author = authorLine(entry.authors),
            notice = RssSources.noticeLabel(entry.title),
            authors = entry.authors.distinct().takeIf { it.isNotEmpty() }?.joinToString(", "),
            content = RssSources.cleanSummary(entry.content),
            paperInfo = if (source.categoryFromSource) RssSources.arxivId(entry.link) else null,
            tags = entry.categories.map { it.trim() }.filter { it.isNotEmpty() && it.length <= 40 }.distinct()
                .take(if (source.categoryFromSource) 5 else 3).takeIf { it.isNotEmpty() },
            comment = entry.comment
        )
    }

    /** "Ayşe Yılmaz", "A ve B", çok yazarlıysa "Mattolini vd." */
    private fun authorLine(authors: List<String>): String? {
        val names = authors.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        return when (names.size) {
            0 -> null
            1 -> names[0]
            2 -> "${names[0]} ve ${names[1]}"
            else -> names[0].substringAfterLast(' ') + " vd."
        }
    }
}
