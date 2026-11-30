package org.gelecekbilimde.data.interest

import java.util.Locale
import kotlin.math.sqrt

/**
 * Kişisel akışın ilgi modeli: kelime, yazar ve konu ağırlıkları. Tamamen cihazda çalışır; hesap ve sunucu yok.
 * Okunan, indirilen, "daha fazla / daha az böyle" denen içeriklerden ve içe aktarılan Zotero kitaplığından öğrenir.
 */
class InterestEngine(
    val weights: MutableMap<String, Float> = HashMap(),
    /** Öğrenilen içerik sayısı ve bunlardan tepki verilenler */
    var learned: Int = 0,
    var reacted: Int = 0,
    /** url → verilen tepki (+1 / -1) ve açılan içerikler; aynı içerik iki kez sayılmaz */
    val reactions: MutableMap<String, Int> = HashMap(),
    val seen: MutableSet<String> = HashSet()
) {
    val isEmpty: Boolean get() = weights.isEmpty()

    /** Bir içeriği [weight] kadar öğrenir (eksi değer "daha az böyle"). */
    fun learn(text: String, authors: List<String> = emptyList(), category: String? = null, weight: Float) {
        for (term in terms(text, authors, category)) {
            val updated = (weights[term] ?: 0f) + weight
            if (updated == 0f) weights.remove(term) else weights[term] = updated.coerceIn(-MAX_WEIGHT, MAX_WEIGHT)
        }
    }

    /** İçeriğin ilgi puanı: eşleşen terim ağırlıklarının toplamı, metin uzunluğuna göre dengelenir. */
    fun score(text: String, authors: List<String> = emptyList(), category: String? = null): Float {
        val terms = terms(text, authors, category)
        if (terms.isEmpty() || weights.isEmpty()) return 0f
        var sum = 0f
        for (term in terms) sum += weights[term] ?: 0f
        return sum / sqrt(terms.size.toFloat())
    }

    /** Puanı en çok yükselten kelimeler (kartta "eşleşen: …" olarak gösterilir). */
    fun reasons(text: String, limit: Int = 2): List<String> =
        tokenize(text).distinct()
            .mapNotNull { token -> weights[token]?.takeIf { it >= MIN_REASON_WEIGHT }?.let { token to it } }
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }

    /** "Daha fazla / daha az böyle": önceki tepki geri alınır, yenisi uygulanır. [reaction] 0 ise tepki kaldırılır. */
    fun react(id: String, reaction: Int, text: String, authors: List<String>, category: String?) {
        val previous = reactions[id] ?: 0
        if (previous == reaction) return
        if (previous != 0) learn(text, authors, category, -previous * REACTION_WEIGHT)
        if (reaction != 0) learn(text, authors, category, reaction * REACTION_WEIGHT)
        if (previous == 0 && reaction != 0) {
            reacted++
            if (seen.add(id)) learned++
        } else if (previous != 0 && reaction == 0) {
            reacted = (reacted - 1).coerceAtLeast(0)
        }
        if (reaction == 0) reactions.remove(id) else reactions[id] = reaction
    }

    /** Açılan / indirilen içerik: zayıf olumlu işaret; aynı içerik bir kez sayılır. */
    fun noteRead(id: String, text: String, authors: List<String>, category: String?, weight: Float = OPEN_WEIGHT) {
        if (!seen.add(id)) return
        learned++
        learn(text, authors, category, weight)
    }

    /** İçe aktarılan kitaplık (Zotero): okumayı seçtiğin yayınlar en güçlü işarettir. */
    fun importLibrary(entries: List<BibEntry>): Int {
        var count = 0
        for (entry in entries) {
            val id = "bib:" + entry.title.lowercase(Locale.ROOT).trim()
            if (entry.title.isBlank() || !seen.add(id)) continue
            learn(listOf(entry.title, entry.abstract, entry.keywords.joinToString(" ")).joinToString(" "), entry.authors, null, LIBRARY_WEIGHT)
            learned++
            count++
        }
        return count
    }

    fun reset() {
        weights.clear(); reactions.clear(); seen.clear()
        learned = 0; reacted = 0
    }

    companion object {
        const val REACTION_WEIGHT = 3f
        const val OPEN_WEIGHT = 0.5f
        const val DOWNLOAD_WEIGHT = 1.5f
        const val LIBRARY_WEIGHT = 2f
        private const val MAX_WEIGHT = 30f
        private const val MIN_REASON_WEIGHT = 1f

        private val SPLIT = Regex("[^\\p{L}\\p{N}]+")

        /** Anlam taşımayan sık kelimeler (İngilizce + Türkçe). */
        private val STOPWORDS = setOf(
            "the", "and", "for", "with", "from", "that", "this", "are", "was", "were", "has", "have", "had", "but", "not",
            "can", "may", "its", "their", "our", "into", "than", "then", "also", "these", "those", "which", "while",
            "using", "used", "use", "based", "between", "over", "under", "about", "such", "how", "why", "what", "when",
            "where", "who", "will", "new", "study", "studies", "paper", "results", "result", "show", "shows", "shown",
            "present", "find", "found", "via", "more", "most", "less", "one", "two", "three", "first", "all", "any",
            "both", "each", "been", "being", "does", "here", "there", "they", "them", "you", "your", "his", "her",
            "bir", "bu", "ve", "ile", "için", "icin", "gibi", "daha", "çok", "cok", "olan", "olarak", "ama", "veya",
            "her", "ise", "kadar", "sonra", "önce", "nasıl", "neden", "nedir", "hangi", "yeni", "göre", "üzerine",
            "üzerinde", "değil", "var", "yok", "mi", "mı", "mu", "mü", "de", "da", "ki", "ne", "en"
        )

        fun tokenize(text: String): List<String> =
            text.lowercase(Locale.ROOT).split(SPLIT)
                .filter { it.length >= 3 && it !in STOPWORDS && !it.all(Char::isDigit) }

        /** Kelimeler + "a:soyad" yazar terimleri + "c:KONU" terimi. */
        fun terms(text: String, authors: List<String>, category: String?): Set<String> {
            val terms = LinkedHashSet(tokenize(text))
            for (author in authors) {
                surname(author)?.let { terms.add("a:$it") }
            }
            if (!category.isNullOrBlank() && category != "GENERAL") terms.add("c:$category")
            return terms
        }

        /** "Aalia, I. U." ve "I. U. Aalia" → "aalia" */
        fun surname(author: String): String? {
            val name = author.trim()
            val surname = if (name.contains(',')) name.substringBefore(',') else name.substringAfterLast(' ')
            return surname.trim().lowercase(Locale.ROOT).takeIf { it.length >= 2 }
        }
    }
}

/** Zotero'dan dışa aktarılan bir kaynakça kaydı. */
data class BibEntry(
    val title: String,
    val abstract: String = "",
    val keywords: List<String> = emptyList(),
    val authors: List<String> = emptyList()
)

/** Zotero'nun BibTeX (.bib) ve RIS (.ris) dışa aktarımlarını okur. */
object BibParser {

    fun parse(text: String): List<BibEntry> {
        val trimmed = text.trimStart('﻿', ' ', '\n', '\r', '\t')
        return if (RIS_TAG.containsMatchIn(trimmed.take(2000)) && !trimmed.startsWith("@")) parseRis(trimmed) else parseBibTex(trimmed)
    }

    private val RIS_TAG = Regex("(?m)^TY\\s{1,2}-\\s")
    private val RIS_LINE = Regex("^([A-Z][A-Z0-9])\\s{1,2}-\\s?(.*)$")

    fun parseRis(text: String): List<BibEntry> {
        val entries = mutableListOf<BibEntry>()
        var title = ""; var abstract = ""
        val keywords = mutableListOf<String>(); val authors = mutableListOf<String>()
        fun flush() {
            if (title.isNotBlank()) entries.add(BibEntry(title.trim(), abstract.trim(), keywords.toList(), authors.toList()))
            title = ""; abstract = ""; keywords.clear(); authors.clear()
        }
        for (line in text.lineSequence()) {
            val match = RIS_LINE.find(line.trimEnd()) ?: continue
            val value = match.groupValues[2].trim()
            when (match.groupValues[1]) {
                "TY" -> flush()
                "TI", "T1" -> if (title.isBlank()) title = value
                "AB", "N2" -> if (abstract.isBlank()) abstract = value
                "KW" -> if (value.isNotBlank()) keywords.add(value)
                "AU", "A1" -> if (value.isNotBlank()) authors.add(value)
                "ER" -> flush()
            }
        }
        flush()
        return entries
    }

    private val BIB_ENTRY = Regex("@(\\w+)\\s*\\{")

    fun parseBibTex(text: String): List<BibEntry> {
        val entries = mutableListOf<BibEntry>()
        for (match in BIB_ENTRY.findAll(text)) {
            val kind = match.groupValues[1].lowercase(Locale.ROOT)
            if (kind == "comment" || kind == "string" || kind == "preamble") continue
            val start = match.range.last + 1
            val end = matchingBrace(text, start - 1) ?: continue
            val body = text.substring(start, end)
            val title = clean(field(body, "title"))
            if (title.isBlank()) continue
            entries.add(
                BibEntry(
                    title = title,
                    abstract = clean(field(body, "abstract")),
                    keywords = clean(field(body, "keywords")).split(',', ';').map { it.trim() }.filter { it.isNotEmpty() },
                    authors = clean(field(body, "author")).split(Regex("\\s+and\\s+")).map { it.trim() }.filter { it.isNotEmpty() }
                )
            )
        }
        return entries
    }

    /** [open] konumundaki "{" ile eşleşen "}" konumu. */
    private fun matchingBrace(text: String, open: Int): Int? {
        var depth = 0
        var index = open
        while (index < text.length) {
            when (text[index]) {
                '\\' -> index++
                '{' -> depth++
                '}' -> { depth--; if (depth == 0) return index }
            }
            index++
        }
        return null
    }

    /** `name = {…}`, `name = "…"` ya da `name = değer,` alanının ham değeri. */
    private fun field(body: String, name: String): String {
        val match = Regex("(?i)(?:^|[,\\s])" + name + "\\s*=\\s*").find(body) ?: return ""
        var index = match.range.last + 1
        if (index >= body.length) return ""
        return when (body[index]) {
            '{' -> matchingBrace(body, index)?.let { body.substring(index + 1, it) } ?: ""
            '"' -> {
                val start = ++index
                while (index < body.length && !(body[index] == '"' && body[index - 1] != '\\')) index++
                body.substring(start, index.coerceAtMost(body.length))
            }
            else -> body.substring(index).substringBefore(',').substringBefore('\n')
        }
    }

    /** LaTeX süslerini atar: {Galaxy} → Galaxy, \textit{x} → x, \& → & */
    private fun clean(value: String): String =
        value.replace(Regex("\\\\[a-zA-Z]+\\s*"), "")
            .replace(Regex("\\\\(.)"), "$1")
            .replace("{", "").replace("}", "")
            .replace(Regex("\\s+"), " ")
            .trim()
}
