package org.gelecekbilimde.data.rss

import android.content.Context

/** Takip edilebilen arXiv alanları ve kullanıcının seçimi. Seçim hem Akış'taki arXiv içeriğini hem bildirimleri belirler. */
object ArxivFields {

    /** [topic]: aramada eşleşen alt başlık, ör. Fizik içindeki "Astronomi". */
    data class Field(val code: String, val label: String, val group: String, val topic: String = "") {
        /** Listede ve çiplerde: "Gök adaları · astro-ph.GA" */
        val display: String get() = "$label · $code"
    }

    data class Group(val name: String, val fields: List<Field>) {
        /** Grup başlığının sağı: seçim yoksa alan sayısı, varsa "N seçili". */
        fun summary(selected: Set<String>): String {
            val count = fields.count { it.code in selected }
            return if (count == 0) "${fields.size} alan" else "$count seçili"
        }
    }

    private const val PHYSICS = "Fizik"
    private const val BIO = "Biyoloji"
    private const val CS = "Bilgisayar bilimi"
    private const val MATH = "Matematik"
    private const val STAT = "İstatistik"
    private const val ENG = "Mühendislik"
    private const val ECON = "Ekonomi ve finans"

    val ALL = listOf(
        Field("astro-ph.GA", "Gök adaları", PHYSICS, "Astronomi"),
        Field("astro-ph.CO", "Kozmoloji", PHYSICS, "Astronomi"),
        Field("astro-ph.EP", "Gezegenler ve ötegezegenler", PHYSICS, "Astronomi"),
        Field("astro-ph.SR", "Güneş ve yıldızlar", PHYSICS, "Astronomi"),
        Field("astro-ph.HE", "Yüksek enerji astrofiziği", PHYSICS, "Astronomi"),
        Field("astro-ph.IM", "Astronomi araç ve yöntemleri", PHYSICS, "Astronomi"),
        Field("gr-qc", "Genel görelilik ve kütleçekim", PHYSICS),
        Field("quant-ph", "Kuantum fiziği", PHYSICS),
        Field("hep-ph", "Parçacık fiziği (fenomenoloji)", PHYSICS),
        Field("hep-th", "Parçacık fiziği (kuram)", PHYSICS),
        Field("hep-ex", "Parçacık fiziği (deney)", PHYSICS),
        Field("hep-lat", "Örgü alan kuramı", PHYSICS),
        Field("nucl-th", "Çekirdek fiziği (kuram)", PHYSICS),
        Field("nucl-ex", "Çekirdek fiziği (deney)", PHYSICS),
        Field("cond-mat.supr-con", "Süperiletkenlik", PHYSICS),
        Field("cond-mat.mtrl-sci", "Malzeme bilimi", PHYSICS),
        Field("cond-mat.soft", "Yumuşak madde", PHYSICS),
        Field("cond-mat.stat-mech", "İstatistik mekanik", PHYSICS),
        Field("physics.optics", "Optik ve fotonik", PHYSICS),
        Field("physics.plasm-ph", "Plazma ve füzyon", PHYSICS),
        Field("physics.atom-ph", "Atom ve molekül fiziği", PHYSICS),
        Field("physics.flu-dyn", "Akışkanlar dinamiği", PHYSICS),
        Field("physics.pop-ph", "Popüler fizik", PHYSICS),
        Field("physics.ao-ph", "Atmosfer ve okyanus fiziği", PHYSICS),
        Field("physics.geo-ph", "Yer fiziği", PHYSICS),
        Field("physics.bio-ph", "Biyofizik", PHYSICS),
        Field("physics.chem-ph", "Kimyasal fizik", PHYSICS),
        Field("physics.med-ph", "Tıp fiziği", PHYSICS),
        Field("physics.hist-ph", "Fizik tarihi ve felsefesi", PHYSICS),
        Field("math-ph", "Matematiksel fizik", PHYSICS),
        Field("q-bio.NC", "Nörobilim", BIO),
        Field("q-bio.PE", "Evrim ve popülasyonlar", BIO),
        Field("q-bio.GN", "Genomik", BIO),
        Field("q-bio.BM", "Biyomoleküller", BIO),
        Field("q-bio.CB", "Hücre biyolojisi", BIO),
        Field("q-bio.QM", "Biyolojide nicel yöntemler", BIO),
        Field("cs.AI", "Yapay zekâ", CS),
        Field("cs.LG", "Makine öğrenmesi", CS),
        Field("cs.CL", "Dil işleme", CS),
        Field("cs.CV", "Bilgisayarlı görü", CS),
        Field("cs.RO", "Robotik", CS),
        Field("cs.CR", "Güvenlik ve kriptografi", CS),
        Field("cs.HC", "İnsan-bilgisayar etkileşimi", CS),
        Field("cs.NE", "Sinir ağları ve evrimsel hesaplama", CS),
        Field("cs.CY", "Bilgisayar ve toplum", CS),
        Field("math.HO", "Matematik tarihi ve genel", MATH),
        Field("math.NT", "Sayılar teorisi", MATH),
        Field("math.PR", "Olasılık", MATH),
        Field("math.CO", "Kombinatorik", MATH),
        Field("math.AG", "Cebirsel geometri", MATH),
        Field("math.DS", "Dinamik sistemler", MATH),
        Field("math.NA", "Sayısal analiz", MATH),
        Field("stat.ML", "İstatistiksel öğrenme", STAT),
        Field("stat.AP", "Uygulamalı istatistik", STAT),
        Field("stat.ME", "İstatistik yöntemleri", STAT),
        Field("eess.SP", "Sinyal işleme", ENG),
        Field("eess.SY", "Sistemler ve kontrol", ENG),
        Field("eess.IV", "Görüntü ve video işleme", ENG),
        Field("eess.AS", "Ses ve konuşma işleme", ENG),
        Field("econ.GN", "Ekonomi", ECON),
        Field("econ.EM", "Ekonometri", ECON),
        Field("q-fin.GN", "Finans", ECON)
    )

    /** Ayarlar > arXiv alanları ekranındaki gruplar (listedeki sırayla). */
    fun groups(): List<Group> = ALL.groupBy { it.group }.map { (name, fields) -> Group(name, fields) }

    private val TR = java.util.Locale("tr")

    /** Ad, kod ya da grup adında arar; boş sorguda tüm gruplar. Eşleşmeyen gruplar çıkar. */
    fun search(query: String): List<Group> {
        val q = query.trim().lowercase(TR)
        if (q.isEmpty()) return groups()
        return groups().mapNotNull { group ->
            val fields = if (group.name.lowercase(TR).contains(q)) group.fields
            else group.fields.filter {
                it.label.lowercase(TR).contains(q) || it.code.lowercase(TR).contains(q) || it.topic.lowercase(TR).contains(q)
            }
            fields.takeIf { it.isNotEmpty() }?.let { Group(group.name, it) }
        }
    }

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
