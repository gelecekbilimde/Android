package org.gelecekbilimde.data.feed

import androidx.annotation.Keep

/** Backend'in tüm başarılı yanıtlarını saran zarf. */
@Keep
data class FeedEnvelope<T>(
    val isSuccess: Boolean?,
    val result: T?
)

@Keep
data class FeedPage(
    val content: List<FeedItem>?,
    val pageNumber: Int?,
    val totalPageCount: Int?
)

@Keep
data class FeedItem(
    val id: String,
    val type: String,
    val title: String,
    val summary: String?,
    val url: String,
    val imageUrl: String?,
    val language: String?,
    val category: String?,
    val categoryLabel: String?,
    val sourceName: String?,
    val publishedAt: String?,
    val eventStartAt: String?,
    val eventEndAt: String?,
    val eventCity: String?,
    val online: Boolean?,
    /** Yazar(lar), ör. "Mattolini vd." (yalnız RSS kipinde; backend göndermezse boş) */
    val author: String? = null,
    /** Dergi duyurusuysa "Düzeltme" / "Geri çekme" */
    val notice: String? = null,
    /** Okuma sayfası: tüm yazarlar ve paragraflı tam metin (yalnız RSS kipinde) */
    val authors: String? = null,
    val content: String? = null,
    /** Yayın künyesi, ör. "2611.35552 · astro-ph.GA" ve yazarın notu ("18 pages, 7 figures") */
    val paperInfo: String? = null,
    val comment: String? = null,
    /** Sana göre akışında: puanı yükselten kelimeler ("galaxies, star formation") */
    val reason: String? = null,
    /** Kaynağın kendi etiketleri, ör. arXiv alanları: "astro-ph.GA", "astro-ph.CO" */
    val tags: List<String>? = null
)

@Keep
data class FeedOption(
    val value: String,
    val label: String
)

@Keep
data class FeedSource(
    val id: String?,
    val name: String
)

@Keep
data class FeedFilters(
    val categories: List<FeedOption>?,
    val languages: List<FeedOption>?,
    val eventCities: List<String>?,
    val sources: List<FeedSource>? = null
)

/** Akış içerik türleri (backend'deki FeedItemType ile aynı). */
enum class FeedType(val value: String?, val label: String) {
    ALL(null, "Tümü"),
    ARTICLE("ARTICLE", "Makale"),
    NEWS("NEWS", "Haber"),
    PAPER("PAPER", "Bilimsel Yayın"),
    VIDEO("VIDEO", "Video"),
    EVENT("EVENT", "Etkinlik");

    companion object {
        fun labelOf(value: String): String = values().firstOrNull { it.value == value }?.label ?: value
    }
}

data class FeedQuery(
    val type: FeedType = FeedType.ALL,
    val category: String? = null,
    val language: String? = null,
    val city: String? = null,
    val onlineOnly: Boolean = false,
    val search: String? = null,
    /** Akışta gösterilmeyecek kaynakların adları (boşsa tüm kaynaklar). Seçim cihazda saklanır. */
    val excludedSources: Set<String> = emptySet(),
    /** Yalnızca cihaza indirilen yayınlar (çevrim dışı çalışır). */
    val downloadedOnly: Boolean = false,
    /** Sana göre: içerikler ilgi modeline göre sıralanır. */
    val forYou: Boolean = false
)
