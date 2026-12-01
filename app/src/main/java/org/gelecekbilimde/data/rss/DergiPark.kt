package org.gelecekbilimde.data.rss

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * DergiPark (TÜBİTAK ULAKBİM) dergileri. DergiPark'ın tek bir akışı yok; her derginin kendi
 * "Güncel Sayı" RSS'i var. Seçilen dergiler Akış'a bilimsel yayın kaynağı olarak eklenir.
 */
object DergiPark {

    data class Journal(val slug: String, val name: String, val category: String = "GENERAL")

    /** Akış'ta varsayılan olarak açık dergiler (adreslerin hepsi denendi). */
    val CURATED = listOf(
        Journal("tjaa", "Turkish Journal of Astronomy and Astrophysics", "SPACE"),
        Journal("par", "Physics and Astronomy Reports", "PHYSICS"),
        Journal("csj", "Cumhuriyet Science Journal", "GENERAL"),
        Journal("commagene", "Kommagene Biyoloji Dergisi", "BIOLOGY"),
        Journal("jotcsa", "Journal of the Turkish Chemical Society A", "CHEMISTRY"),
        Journal("turkjac", "Turkish Journal of Analytical Chemistry", "CHEMISTRY"),
        Journal("cams", "Communications in Advanced Mathematical Sciences", "MATHEMATICS"),
        Journal("tjb", "Türkiye Jeoloji Bülteni", "EARTH"),
        Journal("turkpsikoloji", "Türk Psikoloji Dergisi", "BRAIN"),
        Journal("jista", "Zeki Sistemler Teori ve Uygulamaları Dergisi", "TECHNOLOGY"),
        Journal("bitad", "Bilim Tarihi ve Felsefesi Araştırmaları Dergisi", "GENERAL")
    )

    const val SOURCE_PREFIX = "DergiPark · "
    private const val PREFS = "dergipark"
    private const val KEY_DISABLED = "disabled"
    private const val KEY_CUSTOM = "custom"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun feedUrl(slug: String) = "https://dergipark.org.tr/tr/pub/$slug/rss/lastissue/tr"

    /** Kullanıcının bağlantısıyla eklediği dergiler. */
    fun custom(context: Context): List<Journal> =
        prefs(context).getStringSet(KEY_CUSTOM, emptySet()).orEmpty().mapNotNull { value ->
            val parts = value.split('|')
            if (parts.size >= 2) Journal(parts[0], parts[1], parts.getOrElse(2) { "GENERAL" }) else null
        }.sortedBy { it.name }

    fun journals(context: Context): List<Journal> = CURATED + custom(context).filter { c -> CURATED.none { it.slug == c.slug } }

    fun disabled(context: Context): Set<String> = prefs(context).getStringSet(KEY_DISABLED, emptySet()).orEmpty().toSet()

    fun enabled(context: Context): List<Journal> {
        val off = disabled(context)
        return journals(context).filter { it.slug !in off }
    }

    fun setEnabled(context: Context, slugs: Set<String>) {
        val off = journals(context).map { it.slug }.filter { it !in slugs }.toSet()
        prefs(context).edit().putStringSet(KEY_DISABLED, off).apply()
        FeedSettings.changed()
    }

    fun addCustom(context: Context, journal: Journal) {
        val current = prefs(context).getStringSet(KEY_CUSTOM, emptySet()).orEmpty()
            .filterNot { it.substringBefore('|') == journal.slug }.toMutableSet()
        current.add("${journal.slug}|${journal.name.replace('|', ' ')}|${journal.category}")
        val off = disabled(context) - journal.slug
        prefs(context).edit().putStringSet(KEY_CUSTOM, current).putStringSet(KEY_DISABLED, off).apply()
        FeedSettings.changed()
    }

    fun removeCustom(context: Context, slug: String) {
        val current = prefs(context).getStringSet(KEY_CUSTOM, emptySet()).orEmpty()
            .filterNot { it.substringBefore('|') == slug }.toSet()
        prefs(context).edit().putStringSet(KEY_CUSTOM, current).apply()
        FeedSettings.changed()
    }

    /** Akış kaynakları: seçili dergiler. Dil, yayının başlığına göre belirlenir (DergiPark'ta ikisi de var). */
    fun sources(context: Context): List<RssSource> = enabled(context).map {
        RssSource(SOURCE_PREFIX + it.name, feedUrl(it.slug), RssSources.LANGUAGE_AUTO, "PAPER", it.category)
    }

    private val SLUG_IN_URL = Regex("dergipark\\.org\\.tr/(?:tr|en)/pub/([A-Za-z0-9_-]+)", RegexOption.IGNORE_CASE)
    private val PLAIN_SLUG = Regex("^[A-Za-z0-9_-]{2,40}$")

    /** "https://dergipark.org.tr/tr/pub/tjaa/issue/…" ya da yalnızca "tjaa" → "tjaa" */
    fun slugFrom(input: String): String? {
        val text = input.trim()
        SLUG_IN_URL.find(text)?.let { return it.groupValues[1].lowercase() }
        return text.takeIf { PLAIN_SLUG.matches(it) }?.lowercase()
    }

    private val CHANNEL_TITLE = Regex("<channel>\\s*<title>([^<]+)</title>", RegexOption.IGNORE_CASE)

    /** Derginin akışını dener; varsa adıyla döner, yoksa null. */
    suspend fun lookup(client: OkHttpClient, slug: String): Journal? = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(feedUrl(slug)).header("User-Agent", RssFeedRepository.USER_AGENT).build()
        runCatching {
            client.newBuilder().callTimeout(20, TimeUnit.SECONDS).build().newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val text = response.body?.string().orEmpty()
                if (!text.contains("<rss")) return@use null
                // "Turkish Journal of Astronomy and Astrophysics , Cilt 7" → derginin adı
                val title = CHANNEL_TITLE.find(text)?.groupValues?.get(1)?.trim()
                    ?.replace(Regex("\\s*,\\s*(Cilt|Volume|Sayı|Issue)\\b.*$", RegexOption.IGNORE_CASE), "")
                    ?.replace("&amp;", "&")?.trim()
                Journal(slug, title?.takeIf { it.isNotEmpty() } ?: slug)
            }
        }.getOrNull()
    }
}

/** Akış ayarları değişince (kaynaklar, dergiler, alanlar) açık ekranlar yenilensin diye sayaç. */
object FeedSettings {
    @Volatile
    var version: Int = 0
        private set

    fun changed() {
        version++
    }
}
