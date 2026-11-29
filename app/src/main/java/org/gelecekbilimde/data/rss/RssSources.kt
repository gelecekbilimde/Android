package org.gelecekbilimde.data.rss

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
    val defaultCategory: String
)

object RssSources {

    const val YOUTUBE_CHANNEL_ID = "UC03cpKIZShIWoSBhfVE5bog"
    const val YOUTUBE_FEED_URL = "https://www.youtube.com/feeds/videos.xml?channel_id=$YOUTUBE_CHANNEL_ID"

    val ALL = listOf(
        RssSource("Gelecek Bilimde", "https://www.gelecekbilimde.net/feed/", "tr", "ARTICLE", "GENERAL"),
        RssSource("Gelecek Bilimde YouTube", YOUTUBE_FEED_URL, "tr", "VIDEO", "GENERAL"),
        RssSource("Evrim Ağacı", "https://evrimagaci.org/rss.xml", "tr", "ARTICLE", "GENERAL"),
        RssSource("ScienceDaily", "https://www.sciencedaily.com/rss/all.xml", "en", "NEWS", "GENERAL"),
        RssSource("NASA", "https://www.nasa.gov/news-release/feed/", "en", "NEWS", "SPACE"),
        RssSource("Nature", "https://www.nature.com/nature.rss", "en", "PAPER", "GENERAL"),
        RssSource("Quanta Magazine", "https://api.quantamagazine.org/feed/", "en", "ARTICLE", "GENERAL"),
        RssSource("Phys.org", "https://phys.org/rss-feed/", "en", "NEWS", "GENERAL")
    )

    val LANGUAGE_LABELS = linkedMapOf("tr" to "Türkçe", "en" to "İngilizce")
}

/** Backend'deki FeedCategory / FeedCategorizer ile aynı konular ve anahtar kelimeler. */
enum class RssCategory(val label: String, val keywords: List<String>) {
    SPACE("Uzay ve Astronomi", listOf(
        "uzay", "astronom", "gezegen", "galaksi", "yıldız", "kara delik", "karadelik", "mars", "güneş sistemi",
        "teleskop", "nasa", "roket", "uydu", "kozmik", "evren",
        "space", "planet", "galaxy", "black hole", "telescope", "rocket", "satellite", "cosmic",
        "universe", "asteroid", "comet", "exoplanet", "moon", "lunar", "orbit"
    )),
    PHYSICS("Fizik", listOf(
        "fizik", "kuantum", "parçacık", "atom", "görelilik",
        "physics", "quantum", "particle", "photon", "relativity", "laser", "superconduct", "neutrino"
    )),
    BIOLOGY("Biyoloji ve Evrim", listOf(
        "biyoloji", "evrim", "genetik", "dna", "hücre", "hayvan", "bitki", "fosil", "ekoloji",
        "biology", "evolution", "genetic", "gene", "cell", "species", "animal", "plant", "fossil", "ecolog",
        "bacteria", "microb", "dinosaur"
    )),
    HEALTH("Sağlık ve Tıp", listOf(
        "sağlık", "tıp", "hastalık", "kanser", "aşı", "virüs", "ilaç", "tedavi", "beslenme",
        "health", "medic", "disease", "cancer", "vaccine", "virus", "drug", "therapy", "patient", "clinical",
        "alzheimer", "diabetes", "infection"
    )),
    BRAIN("Psikoloji ve Nörobilim", listOf(
        "psikoloji", "beyin", "nöro", "zihin", "davranış", "bilinç",
        "psycholog", "brain", "neuro", "mind", "behavio", "conscious", "memory", "sleep"
    )),
    EARTH("Yer Bilimleri ve İklim", listOf(
        "iklim", "deprem", "volkan", "okyanus", "atmosfer", "jeoloji", "küresel ısınma", "çevre",
        "climate", "earthquake", "volcano", "ocean", "atmospher", "geolog", "warming", "environment", "glacier",
        "carbon", "weather"
    )),
    CHEMISTRY("Kimya", listOf(
        "kimya", "molekül", "element", "reaksiyon",
        "chemistry", "chemical", "molecule", "catalyst", "reaction"
    )),
    TECHNOLOGY("Teknoloji ve Yapay Zekâ", listOf(
        "teknoloji", "yapay zeka", "yapay zekâ", "robot", "bilgisayar", "yazılım", "algoritma",
        "technology", "artificial intelligence", "computer", "software", "algorithm",
        "machine learning", "battery", "semiconductor", "chip"
    )),
    MATHEMATICS("Matematik", listOf(
        "matematik", "teorem", "geometri",
        "mathemat", "theorem", "geometry", "equation", "topology"
    )),
    GENERAL("Genel Bilim", emptyList());

    companion object {
        private val TURKISH = Locale("tr")
        private val patterns = HashMap<String, Regex>()

        private fun pattern(keyword: String): Regex = synchronized(patterns) {
            patterns.getOrPut(keyword) { Regex("(?<![\\p{L}\\p{N}])" + Regex.escape(keyword)) }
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
