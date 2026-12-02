package org.gelecekbilimde.data.rss

import android.content.Context

/** Takip edilebilen arXiv alanları ve kullanıcının seçimi. Seçim hem Akış'taki arXiv içeriğini hem bildirimleri belirler. */
object ArxivFields {

    data class Field(val code: String, val label: String)

    val ALL = listOf(
        Field("astro-ph.GA", "Gök adaları"),
        Field("astro-ph.CO", "Kozmoloji"),
        Field("astro-ph.EP", "Gezegenler ve ötegezegenler"),
        Field("astro-ph.SR", "Güneş ve yıldızlar"),
        Field("astro-ph.HE", "Yüksek enerji astrofiziği"),
        Field("astro-ph.IM", "Astronomi araç ve yöntemleri"),
        Field("gr-qc", "Genel görelilik ve kütleçekim"),
        Field("quant-ph", "Kuantum fiziği"),
        Field("hep-ph", "Parçacık fiziği (fenomenoloji)"),
        Field("hep-th", "Parçacık fiziği (kuram)"),
        Field("hep-ex", "Parçacık fiziği (deney)"),
        Field("nucl-th", "Çekirdek fiziği"),
        Field("cond-mat.supr-con", "Süperiletkenlik"),
        Field("cond-mat.mtrl-sci", "Malzeme bilimi"),
        Field("physics.pop-ph", "Popüler fizik"),
        Field("physics.ao-ph", "Atmosfer ve okyanus fiziği"),
        Field("physics.geo-ph", "Yer fiziği"),
        Field("physics.bio-ph", "Biyofizik"),
        Field("physics.chem-ph", "Kimyasal fizik"),
        Field("q-bio.NC", "Nörobilim"),
        Field("q-bio.PE", "Evrim ve popülasyonlar"),
        Field("q-bio.GN", "Genomik"),
        Field("q-bio.BM", "Biyomoleküller"),
        Field("cs.AI", "Yapay zekâ"),
        Field("cs.LG", "Makine öğrenmesi"),
        Field("cs.CL", "Dil işleme"),
        Field("cs.CV", "Bilgisayarlı görü"),
        Field("cs.RO", "Robotik"),
        Field("cs.CR", "Güvenlik ve kriptografi"),
        Field("math.HO", "Matematik tarihi ve genel"),
        Field("math.NT", "Sayılar teorisi"),
        Field("math.PR", "Olasılık"),
        Field("stat.ML", "İstatistiksel öğrenme"),
        Field("econ.GN", "Ekonomi")
    )

    private const val PREFS = "arxiv"
    private const val KEY_FIELDS = "fields"
    private const val KEY_NOTIFY = "notify"
    const val KEY_SEEN = "seen"
    private const val KEY_NOTIFY_SOURCES = "notify_sources"
    private const val KEY_NOTIFY_TOPICS = "notify_topics"

    fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Seçilen alan kodları; boşsa Akış varsayılan alanları gösterir. */
    fun selected(context: Context): Set<String> = prefs(context).getStringSet(KEY_FIELDS, emptySet()).orEmpty().toSet()

    fun setSelected(context: Context, codes: Set<String>) {
        // Alanlar değişince eski "görüldü" listesi anlamsızlaşır; ilk denetim bildirim göndermeden yeniden doldurur.
        prefs(context).edit().putStringSet(KEY_FIELDS, codes).remove(KEY_SEEN).apply()
        FeedSettings.changed()
    }

    // ---- Yeni yayın bildirimleri: tüm bilimsel yayın kaynakları (arXiv, Nature, bioRxiv, medRxiv…) ----

    /** Bildirim gönderilebilen kaynaklar: türü "Bilimsel Yayın" olanlar. */
    fun paperSources(context: Context): List<RssSource> = RssSources.all(context).filter { it.type == "PAPER" }

    fun notify(context: Context): Boolean = prefs(context).getBoolean(KEY_NOTIFY, false)

    fun setNotify(context: Context, enabled: Boolean) {
        // Açılınca ilk denetim mevcut yayınları görüldü saysın, eskiler için bildirim gelmesin.
        prefs(context).edit().putBoolean(KEY_NOTIFY, enabled).remove(KEY_SEEN).apply()
    }

    /** Bildirim istenen kaynak adları; boşsa tüm yayın kaynakları. */
    fun notifySources(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_NOTIFY_SOURCES, emptySet()).orEmpty().toSet()

    fun setNotifySources(context: Context, names: Set<String>) {
        prefs(context).edit().putStringSet(KEY_NOTIFY_SOURCES, names).remove(KEY_SEEN).apply()
    }

    /** Bildirim istenen konular (RssCategory adları); boşsa tüm konular. */
    fun notifyTopics(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_NOTIFY_TOPICS, emptySet()).orEmpty().toSet()

    fun setNotifyTopics(context: Context, topics: Set<String>) {
        prefs(context).edit().putStringSet(KEY_NOTIFY_TOPICS, topics).apply()
    }

    /** Seçilen alanların arXiv günlük duyuru akışı (RSS); seçim yoksa varsayılan alanlar. */
    fun feedUrl(context: Context): String = feedUrl(selected(context))

    fun feedUrl(codes: Set<String>): String {
        val known = ALL.map { it.code }.filter { it in codes }.sorted()
        if (known.isEmpty()) return RssSources.ARXIV_URL
        return "https://rss.arxiv.org/rss/" + known.joinToString("+")
    }

    /** RSS bir günde yüzlerce kayıt verebilir: bu kadarı okunur, sonra [pick] ile seçilir. */
    const val MAX_PARSE = 400

    /**
     * Akışa/bildirime alınacak kayıtlar: güncellenen eski yayınlar ("replace", "replace-cross") atlanır;
     * kalanlar ana alanlarına göre sırayla karıştırılır (yoğun bir alan, ör. astro-ph, diğerlerini bastırmasın).
     */
    fun pick(entries: List<RssEntry>, max: Int): List<RssEntry> {
        val fresh = entries.filter { it.announceType?.startsWith("replace") != true }
        val groups = fresh.groupBy { it.categories.firstOrNull().orEmpty() }.values.map { it.toMutableList() }
        val result = mutableListOf<RssEntry>()
        var index = 0
        while (result.size < max && groups.any { index < it.size }) {
            for (group in groups) {
                if (index < group.size && result.size < max) result.add(group[index])
            }
            index++
        }
        return result
    }
}
