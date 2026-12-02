package org.gelecekbilimde.data.rss

import androidx.core.text.HtmlCompat
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** RSS 2.0 / Atom kaydı (YouTube kanal akışı dahil). */
data class RssEntry(
    val title: String,
    val link: String,
    val summary: String?,
    val imageUrl: String?,
    val published: Date?,
    /** Yalnızca YouTube akışlarında: <yt:videoId> */
    val videoId: String? = null,
    val categories: List<String> = emptyList(),
    /** Atom <author><name>, RSS <dc:creator> */
    val authors: List<String> = emptyList(),
    /** Okuma sayfası için paragrafları korunmuş tam metin (content:encoded, Atom content ya da özetin tamamı) */
    val content: String? = null,
    /** arXiv <arxiv:comment>: "Accepted for publication in …. 18 pages, 7 figures" */
    val comment: String? = null,
    /** arXiv RSS <arxiv:announce_type>: new, cross, replace, replace-cross */
    val announceType: String? = null
)

/** Bağımlılıksız, hataya dayanıklı RSS/Atom ayrıştırıcı. */
object RssParser {

    /** [maxEntries]: bu kadar kayıttan sonra okumayı bırakır (büyük akışlarda işlemciyi yormamak için). */
    fun parse(input: InputStream, maxEntries: Int = Int.MAX_VALUE): List<RssEntry> {
        val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }.newPullParser()
        parser.setInput(input, null)

        val entries = mutableListOf<RssEntry>()
        var inItem = false
        var title: String? = null
        var link: String? = null
        var summary: String? = null
        var content: String? = null
        var comment: String? = null
        var image: String? = null
        var date: String? = null
        var videoId: String? = null
        var announceType: String? = null
        val categories = mutableListOf<String>()
        val authors = mutableListOf<String>()
        var isAtom = false

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT && entries.size < maxEntries) {
            val name = parser.name?.lowercase(Locale.ROOT)
            when (event) {
                XmlPullParser.START_TAG -> when {
                    name == "feed" -> isAtom = true
                    name == "item" || name == "entry" -> {
                        inItem = true
                        title = null; link = null; summary = null; content = null; comment = null; image = null; date = null; videoId = null; announceType = null
                        categories.clear()
                        authors.clear()
                    }
                    !inItem -> Unit
                    name == "title" -> title = readText(parser)
                    name == "link" -> {
                        // Atom: <link rel="alternate" href="…"/>, RSS: <link>…</link>
                        val href = parser.getAttributeValue(null, "href")
                        val rel = parser.getAttributeValue(null, "rel")
                        if (href != null) {
                            if (link == null || rel == null || rel == "alternate") link = href
                        } else {
                            readText(parser).takeIf { it.isNotBlank() }?.let { link = it }
                        }
                    }
                    name == "description" || name == "summary" || name == "media:description" -> {
                        val text = readText(parser)
                        if (summary.isNullOrBlank()) summary = text
                        if (image == null) image = firstImage(text)
                    }
                    name == "content:encoded" || name == "content" -> {
                        val text = readText(parser)
                        if (content.isNullOrBlank()) content = text
                        if (image == null) image = firstImage(text)
                    }
                    name == "pubdate" || name == "published" || name == "dc:date" ||
                        (name == "updated" && date == null) -> date = readText(parser)
                    name == "yt:videoid" -> videoId = readText(parser)
                    name == "arxiv:announce_type" -> announceType = readText(parser).trim().lowercase(Locale.ROOT).takeIf { it.isNotEmpty() }
                    name == "arxiv:comment" -> comment = cleanText(readText(parser)).takeIf { it.isNotBlank() }
                    // RSS 2.0 <author>: düz metin, ör. DergiPark "Ayşe Yılmaz, Can Demir". Atom'da <author><name> kullanılır.
                    inItem && name == "author" && !isAtom -> authors.addAll(rssAuthors(readText(parser)))
                    name == "name" || name == "dc:creator" -> {
                        cleanText(readText(parser)).takeIf { it.isNotBlank() && it.length < 120 }?.let { authors.add(it) }
                    }
                    name == "category" -> {
                        (parser.getAttributeValue(null, "term") ?: readText(parser))
                            .takeIf { it.isNotBlank() }?.let { categories.add(it) }
                    }
                    name == "media:thumbnail" || name == "media:content" || name == "enclosure" -> {
                        val url = parser.getAttributeValue(null, "url")
                        val type = parser.getAttributeValue(null, "type")
                        if (url != null && image == null && (type == null || type.startsWith("image"))) image = url
                    }
                }
                XmlPullParser.END_TAG -> if (name == "item" || name == "entry") {
                    inItem = false
                    val itemLink = link?.trim()
                    val itemTitle = title?.let(::cleanText)
                    if (!itemLink.isNullOrBlank() && !itemTitle.isNullOrBlank()) {
                        entries.add(
                            RssEntry(
                                title = itemTitle,
                                link = itemLink,
                                summary = (summary ?: content)?.let(::cleanText)?.let { truncate(it, 300) }?.takeIf { it.isNotBlank() },
                                imageUrl = image,
                                published = parseDate(date),
                                videoId = videoId,
                                categories = categories.toList(),
                                authors = authors.toList(),
                                comment = comment,
                                announceType = announceType,
                                content = (content?.takeIf { it.isNotBlank() } ?: summary)
                                    ?.let(::cleanParagraphs)?.let { truncate(it, 20_000) }?.takeIf { it.isNotBlank() }
                            )
                        )
                    }
                }
            }
            event = parser.next()
        }
        return entries
    }

    /** Etiketin metnini okur; iç içe etiketler (ör. XHTML içerik) atlanır. */
    /** "Ayşe Yılmaz, Can Demir" → iki yazar; "yazar@site.org (Ayşe Yılmaz)" → Ayşe Yılmaz; yalnız e-posta atlanır. */
    internal fun rssAuthors(raw: String): List<String> {
        // XML ayrıştırıcı varlıkları zaten çözer; yazar adında HTML olmaz, yalnız boşluklar sadeleştirilir.
        val text = raw.replace(Regex("\\s+"), " ").trim()
        Regex("^\\S+@\\S+\\s*\\((.+)\\)$").find(text)?.let { return listOf(it.groupValues[1].trim()) }
        return text.split(',', ';').map { it.trim() }
            .filter { it.isNotEmpty() && !it.contains('@') && it.length < 120 }
    }

    private fun readText(parser: XmlPullParser): String {
        val builder = StringBuilder()
        var depth = 1
        while (depth > 0) {
            when (parser.next()) {
                XmlPullParser.TEXT, XmlPullParser.CDSECT -> builder.append(parser.text)
                XmlPullParser.START_TAG -> depth++
                XmlPullParser.END_TAG -> depth--
                XmlPullParser.END_DOCUMENT -> return builder.toString()
            }
        }
        return builder.toString()
    }

    private val IMG = Regex("<img[^>]+src=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)

    private fun firstImage(html: String): String? = IMG.find(html)?.groupValues?.get(1)?.takeIf { it.startsWith("http") }

    fun cleanText(html: String): String =
        HtmlCompat.fromHtml(html, HtmlCompat.FROM_HTML_MODE_LEGACY).toString()
            .replace('￼', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()

    /** HTML'i paragrafları koruyarak düz metne çevirir. */
    fun cleanParagraphs(html: String): String =
        HtmlCompat.fromHtml(html, HtmlCompat.FROM_HTML_MODE_LEGACY).toString()
            .replace('￼', ' ')
            .lines()
            .map { it.replace(Regex("\\s+"), " ").trim() }
            .joinToString("\n")
            .replace(Regex("\n{2,}"), "\n\n")
            .trim()

    private fun truncate(text: String, max: Int): String =
        if (text.length <= max) text else text.substring(0, max).substringBeforeLast(' ').trimEnd() + "…"

    private val DATE_PATTERNS = listOf(
        "EEE, dd MMM yyyy HH:mm:ss Z",
        "EEE, dd MMM yyyy HH:mm:ss zzz",
        "dd MMM yyyy HH:mm:ss Z",
        "yyyy-MM-dd'T'HH:mm:ssXXX",
        "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd"
    )

    fun parseDate(value: String?): Date? {
        val text = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        for (pattern in DATE_PATTERNS) {
            // "XXX" API 24 öncesinde desteklenmez; oluşturma da runCatching içinde.
            runCatching {
                val format = SimpleDateFormat(pattern, Locale.US).apply {
                    isLenient = false
                    if (pattern.endsWith("'Z'") || pattern == "yyyy-MM-dd") timeZone = TimeZone.getTimeZone("UTC")
                }
                return format.parse(text)
            }
        }
        return null
    }

    /** Akış ekranının beklediği UTC ISO-8601 biçimi. */
    fun formatIso(date: Date?): String? = date?.let {
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(it)
    }
}
