package org.gelecekbilimde.data.rss

import android.content.Context
import java.util.Locale

/**
 * Backend olmadan çalışırken kullanılan bilim akışı kaynakları (backend'deki V3__feed.sql ile aynı).
 * Yeni kaynak eklemek için listeye satır eklemek yeterli.
 */
data class RssSource(
    val name: String,
    val url: String,
    val language: String,
    val type: String,
    val defaultCategory: String,
    /** arXiv gibi kendi konu sınıflandırması güvenilir kaynaklar: konu anahtar kelimelerden değil, kaynaktan gelir. */
    val categoryFromSource: Boolean = false
)

object RssSources {

    const val YOUTUBE_CHANNEL_ID = "UC03cpKIZShIWoSBhfVE5bog"
    const val YOUTUBE_FEED_URL = "https://www.youtube.com/feeds/videos.xml?channel_id=$YOUTUBE_CHANNEL_ID"

    /**
     * arXiv API (Atom): uzay, kuantum fiziği, biyoloji, yapay zekâ ve genel matematik alanlarındaki son ön baskılar.
     * Tek istek; arXiv API saniyede birden fazla istek istemiyor.
     */
    const val ARXIV_URL = "https://export.arxiv.org/api/query?search_query=" +
        "cat:astro-ph*+OR+cat:quant-ph+OR+cat:q-bio*+OR+cat:cs.AI+OR+cat:math.HO" +
        "&sortBy=submittedDate&sortOrder=descending&max_results=40"

    val ALL = listOf(
        // Türkçe
        RssSource("Gelecek Bilimde", "https://www.gelecekbilimde.net/feed/", "tr", "ARTICLE", "GENERAL"),
        RssSource("Gelecek Bilimde YouTube", YOUTUBE_FEED_URL, "tr", "VIDEO", "GENERAL"),
        RssSource("Evrim Ağacı", "https://evrimagaci.org/rss.xml", "tr", "ARTICLE", "GENERAL"),
        RssSource("Bilim ve Teknik", "https://bilimteknik.tubitak.gov.tr/feed/", "tr", "ARTICLE", "GENERAL"),
        RssSource("Bilim Genç", "https://bilimgenc.tubitak.gov.tr/rss.xml", "tr", "ARTICLE", "GENERAL"),
        RssSource("Herkese Bilim Teknoloji", "https://www.herkesebilimteknoloji.com/feed", "tr", "NEWS", "GENERAL"),
        RssSource("Popular Science Türkiye", "https://popsci.com.tr/feed/", "tr", "ARTICLE", "GENERAL"),
        // Haber
        RssSource("ScienceDaily", "https://www.sciencedaily.com/rss/all.xml", "en", "NEWS", "GENERAL"),
        RssSource("Phys.org", "https://phys.org/rss-feed/", "en", "NEWS", "GENERAL"),
        RssSource("Science News", "https://www.sciencenews.org/feed", "en", "NEWS", "GENERAL"),
        RssSource("Science", "https://www.science.org/rss/news_current.xml", "en", "NEWS", "GENERAL"),
        RssSource("New Scientist", "https://www.newscientist.com/feed/home/", "en", "NEWS", "GENERAL"),
        RssSource("Live Science", "https://www.livescience.com/feeds.xml", "en", "NEWS", "GENERAL"),
        RssSource("ScienceAlert", "https://www.sciencealert.com/feed", "en", "NEWS", "GENERAL"),
        RssSource("Ars Technica", "https://feeds.arstechnica.com/arstechnica/science", "en", "NEWS", "GENERAL"),
        RssSource("MIT Technology Review", "https://www.technologyreview.com/feed/", "en", "NEWS", "TECHNOLOGY"),
        // Uzay ve fizik
        RssSource("NASA", "https://www.nasa.gov/news-release/feed/", "en", "NEWS", "SPACE"),
        RssSource("ESA", "https://www.esa.int/rssfeed/TopNews", "en", "NEWS", "SPACE"),
        RssSource("Space.com", "https://www.space.com/feeds.xml", "en", "NEWS", "SPACE"),
        RssSource("Universe Today", "https://www.universetoday.com/rss.xml", "en", "NEWS", "SPACE"),
        RssSource("Sky & Telescope", "https://skyandtelescope.org/feed/", "en", "NEWS", "SPACE"),
        RssSource("Astrobites", "https://astrobites.org/feed/", "en", "ARTICLE", "SPACE"),
        RssSource("Physics World", "https://physicsworld.com/feed/", "en", "NEWS", "PHYSICS"),
        // Dergi ve uzun yazı
        RssSource("Quanta Magazine", "https://api.quantamagazine.org/feed/", "en", "ARTICLE", "GENERAL"),
        RssSource("Scientific American", "https://www.scientificamerican.com/platform/syndication/rss/", "en", "ARTICLE", "GENERAL"),
        RssSource("The Conversation", "https://theconversation.com/us/technology/articles.atom", "en", "ARTICLE", "GENERAL"),
        RssSource("Smithsonian", "https://www.smithsonianmag.com/rss/science-nature/", "en", "ARTICLE", "GENERAL"),
        RssSource("Knowable Magazine", "https://knowablemagazine.org/rss", "en", "ARTICLE", "GENERAL"),
        RssSource("Nautilus", "https://nautil.us/feed/", "en", "ARTICLE", "GENERAL"),
        // Bilimsel yayın
        RssSource("Nature", "https://www.nature.com/nature.rss", "en", "PAPER", "GENERAL"),
        RssSource("arXiv", ARXIV_URL, "en", "PAPER", "GENERAL", categoryFromSource = true),
        RssSource("bioRxiv", "https://connect.biorxiv.org/biorxiv_xml.php?subject=all", "en", "PAPER", "BIOLOGY"),
        RssSource("medRxiv", "https://connect.medrxiv.org/medrxiv_xml.php?subject=all", "en", "PAPER", "HEALTH")
    )

    val LANGUAGE_LABELS = linkedMapOf("tr" to "Türkçe", "en" to "İngilizce")

    /** Dili kayda göre belirlenen kaynaklar (DergiPark: Türkçe ve İngilizce yayınlar karışık). */
    const val LANGUAGE_AUTO = "auto"

    /** Sabit kaynaklar ve seçilen DergiPark dergileri. */
    fun all(context: Context): List<RssSource> = ALL + DergiPark.sources(context)

    /**
     * Görsel adresi göreliyse (ör. Bilim Genç: "/sites/default/files/x.jpg") yazının adresine göre tam
     * adrese çevirir; "//alan/yol" ve http adresleri https olur. Çözülemezse null.
     */
    fun absoluteUrl(url: String?, base: String): String? {
        val text = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val absolute = when {
            text.startsWith("http://") || text.startsWith("https://") -> text
            text.startsWith("//") -> "https:$text"
            else -> runCatching { java.net.URI(base.trim()).resolve(text.replace(" ", "%20")).toString() }.getOrNull()
        } ?: return null
        // Android düz HTTP görsellerini yüklemez; kaynaklar görselleri https ile de sunuyor.
        return when {
            absolute.startsWith("https://") -> absolute
            absolute.startsWith("http://") -> "https://" + absolute.removePrefix("http://")
            else -> null
        }
    }

    private val TURKISH_LETTERS = Regex("[çğıöşüÇĞİÖŞÜ]")

    fun detectLanguage(text: String): String = if (TURKISH_LETTERS.containsMatchIn(text)) "tr" else "en"

    /** arXiv alan kodu (ör. "astro-ph.GA", "q-bio.NC") → akış konusu. */
    fun arxivCategory(term: String?): RssCategory? {
        val t = term?.lowercase(Locale.ROOT) ?: return null
        return when {
            t.startsWith("astro-ph") || t.startsWith("gr-qc") -> RssCategory.SPACE
            t.startsWith("q-bio.nc") -> RssCategory.BRAIN
            t.startsWith("q-bio") -> RssCategory.BIOLOGY
            t.startsWith("cs.") || t.startsWith("eess") -> RssCategory.TECHNOLOGY
            t.startsWith("math") -> RssCategory.MATHEMATICS
            t.startsWith("quant-ph") || t.startsWith("physics") || t.startsWith("hep") ||
                t.startsWith("cond-mat") || t.startsWith("nucl") -> RssCategory.PHYSICS
            else -> null
        }
    }

    private val ARXIV_ID = Regex("arxiv\\.org/abs/([^?#]+?)(v\\d+)?$", RegexOption.IGNORE_CASE)

    /** "https://arxiv.org/abs/2611.35552v1" → "2611.35552" */
    fun arxivId(url: String): String? = ARXIV_ID.find(url)?.groupValues?.get(1)

    /** Dergilerin düzeltme ve geri çekme duyuruları; akışta etiketle gösterilir. */
    private val RETRACTION = Regex(
        "^(retraction note|retraction:|retracted article|expression of concern|editorial expression of concern)",
        RegexOption.IGNORE_CASE
    )
    private val CORRECTION = Regex(
        "^(author correction|publisher correction|correction to|correction:|erratum|addendum)",
        RegexOption.IGNORE_CASE
    )

    /** "Geri çekme", "Düzeltme" ya da duyuru değilse null. */
    fun noticeLabel(title: String): String? {
        val t = title.trim()
        return when {
            RETRACTION.containsMatchIn(t) -> "Geri çekme"
            CORRECTION.containsMatchIn(t) -> "Düzeltme"
            else -> null
        }
    }

    /**
     * Özetin başındaki yayın künyesi: "Nature, Published online: 30 November 2026; doi:10.1038/…" ve
     * arXiv/bioRxiv'in "arXiv:2611.01234v1 Announce Type: new Abstract:" önekleri.
     */
    private val SUMMARY_PREFIXES = listOf(
        Regex("^[^,;]{1,80}, Published online: [^;]{1,40}; doi:\\S+\\s*", RegexOption.IGNORE_CASE),
        Regex("^arXiv:\\S+\\s+Announce Type:\\s*\\S+\\s*(Abstract:)?\\s*", RegexOption.IGNORE_CASE),
        Regex("^Abstract:?\\s*", RegexOption.IGNORE_CASE)
    )

    fun cleanSummary(summary: String?): String? {
        var text = summary?.trim() ?: return null
        for (prefix in SUMMARY_PREFIXES) text = prefix.replace(text, "")
        return text.trim().takeIf { it.isNotEmpty() }
    }
}

/** Backend'deki FeedCategory / FeedCategorizer ile aynı konular ve anahtar kelimeler. */
enum class RssCategory(val label: String, val keywords: List<String>) {
    SPACE("Uzay ve Astronomi", listOf(
        "uzay", "astronom", "gezegen", "galaksi", "gök ada", "gökada", "yıldız", "kara delik", "karadelik", "mars", "güneş sistemi",
        "teleskop", "nasa", "roket", "uydu", "kozmik", "evren", "astronot", "ay yüzeyi", "kuyruklu yıldız",
        "space", "planet", "galax", "black hole", "telescope", "rocket", "satellite", "cosmic", "cosmolog",
        "universe", "asteroid", "comet", "exoplanet", "moon", "lunar", "orbit", "stellar", "supernova",
        "nebula", "astronaut", "spacecraft", "jwst", "webb", "esa"
    )),
    PHYSICS("Fizik", listOf(
        "fizik", "kuantum", "parçacık", "atom", "görelilik",
        "physics", "physicist", "quantum", "particle", "photon", "relativity", "laser", "superconduct", "neutrino",
        "electron", "magnet", "plasma", "fusion", "dark matter", "gravit", "higgs", "collider", "cern"
    )),
    BIOLOGY("Biyoloji ve Evrim", listOf(
        "biyoloji", "evrim", "genetik", "dna", "hücre", "hayvan", "bitki", "fosil", "ekoloji",
        "biolog", "evolution", "evolv", "genetic", "genom", "gene", "cell", "species", "animal", "plant",
        "fossil", "ecolog", "bacteri", "microb", "dinosaur", "protein", "enzyme", "embryo", "organoid",
        "stem cell", "insect", "bird", "fish", "mammal", "primate", "fungi", "fungus", "tree", "forest"
    )),
    HEALTH("Sağlık ve Tıp", listOf(
        "sağlık", "tıp", "hastalık", "kanser", "aşı", "virüs", "ilaç", "tedavi", "beslenme",
        "health", "medic", "disease", "cancer", "vaccine", "virus", "drug", "therapy", "patient", "clinical",
        "alzheimer", "diabetes", "infection", "obesity", "heart", "immun", "antibiot", "pandemic", "covid",
        "hospital", "surgery", "mortality", "tumor", "tumour"
    )),
    BRAIN("Psikoloji ve Nörobilim", listOf(
        "psikoloji", "beyin", "nöro", "zihin", "davranış", "bilinç",
        "psycholog", "brain", "neuro", "mind", "behavio", "conscious", "memory", "sleep", "cognit",
        "forebrain", "cortex", "mental", "emotion", "autism", "depression"
    )),
    EARTH("Yer Bilimleri ve İklim", listOf(
        "iklim", "deprem", "volkan", "okyanus", "atmosfer", "jeoloji", "küresel ısınma", "çevre",
        "climate", "earthquake", "volcan", "ocean", "atmospher", "geolog", "warming", "environment", "glacier",
        "carbon", "weather", "fisher", "sustainab", "pollution", "drought", "flood", "wildfire", "sea level",
        "biodiversity", "emission"
    )),
    CHEMISTRY("Kimya", listOf(
        "kimya", "molekül", "element", "reaksiyon",
        "chemistry", "chemist", "chemical", "molecul", "catalys", "reaction", "polymer", "compound", "crystal"
    )),
    TECHNOLOGY("Teknoloji ve Yapay Zekâ", listOf(
        "teknoloji", "yapay zeka", "yapay zekâ", "robot", "bilgisayar", "yazılım", "algoritma",
        "technology", "artificial intelligence", "computer", "software", "algorithm",
        "machine learning", "battery", "semiconductor", "chip", "ai", "robot", "neural network",
        "language model", "llm", "quantum comput", "engineer", "drone", "solar panel"
    )),
    MATHEMATICS("Matematik", listOf(
        "matematik", "teorem", "geometri",
        "mathemat", "theorem", "geometry", "equation", "topolog", "prime number", "proof", "conjecture",
        "statistic"
    )),
    GENERAL("Genel Bilim", emptyList());

    companion object {
        private val TURKISH = Locale("tr")
        private val patterns = HashMap<String, Regex>()

        private fun pattern(keyword: String): Regex = synchronized(patterns) {
            patterns.getOrPut(keyword) {
                // Kelime başında eşleşir ("astronom" → "astronomy"); 3 harf ve kısası tam kelime olmalı
                // ("ai" "air"de, "aşı" "aşırı"da eşleşmesin).
                val end = if (keyword.length <= 3) "(?![\\p{L}\\p{N}])" else ""
                Regex("(?<![\\p{L}\\p{N}])" + Regex.escape(keyword) + end)
            }
        }

        /** En çok anahtar kelimesi eşleşen konu; hiçbiri yoksa kaynağın varsayılanı. */
        fun categorize(text: String, default: RssCategory): RssCategory {
            if (text.isBlank()) return default
            val normalized = text.lowercase(TURKISH) + " \n " + text.lowercase(Locale.ROOT)
            var best: RssCategory? = null
            var bestScore = 0
            for (category in values()) {
                val score = category.keywords.distinct().count { pattern(it).containsMatchIn(normalized) }
                if (score > bestScore) {
                    best = category
                    bestScore = score
                }
            }
            return best ?: default
        }

        fun of(name: String): RssCategory = values().firstOrNull { it.name == name } ?: GENERAL
    }
}
