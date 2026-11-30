package org.gelecekbilimde.data.interest

import org.gelecekbilimde.data.feed.FeedItem

/** Akış öğelerini Zotero'nun içe aktardığı RIS biçiminde yazar. */
object RisWriter {

    fun write(items: List<FeedItem>): String = items.joinToString("\n") { entry(it) }

    private fun entry(item: FeedItem): String {
        val lines = mutableListOf<String>()
        fun add(tag: String, value: String?) {
            val text = value?.replace(Regex("\\s+"), " ")?.trim()
            if (!text.isNullOrEmpty()) lines.add("$tag  - $text")
        }
        add("TY", when (item.type) {
            "PAPER" -> if (item.paperInfo != null) "UNPB" else "JOUR"
            "NEWS" -> "NEWS"
            "VIDEO" -> "VIDEO"
            else -> "ELEC"
        })
        add("TI", item.title)
        (item.authors ?: item.author)?.split(", ")?.forEach { add("AU", it) }
        add("AB", item.content ?: item.summary)
        add("T2", item.sourceName)
        add("DA", item.publishedAt?.take(10)?.replace('-', '/'))
        add("PY", item.publishedAt?.take(4))
        item.tags.orEmpty().forEach { add("KW", it) }
        item.paperInfo?.let { add("M1", "arXiv:$it") }
        add("N1", item.comment)
        add("UR", item.url)
        lines.add("ER  - ")
        return lines.joinToString("\n") + "\n"
    }
}
