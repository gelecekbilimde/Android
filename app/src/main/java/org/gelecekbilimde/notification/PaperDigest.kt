package org.gelecekbilimde.notification

import org.gelecekbilimde.data.feed.FeedItem

/**
 * Yeni yayın bildiriminin metni. Tek yayında kaynak · etiket ve başlık; birden çok yayında "Günün yayınları":
 * kişisel akış modeline en uygun olan başta ve neden seçildiği ("eşleşen: …"), ardından diğerleri.
 */
object PaperDigest {

    data class Digest(
        val title: String,
        /** Kapalı bildirimde görünen satır */
        val text: String,
        /** Açık bildirimdeki tam metin */
        val bigText: String,
        /** Dokununca açılacak yayın (yoksa Akış açılır) */
        val open: FeedItem?
    )

    private const val MAX_LINES = 6

    /** [ranked]: kişisel akış modelinin sıraladığı yeni yayınlar (model boşsa ya da eşleşme yoksa boş). */
    fun build(fresh: List<FeedItem>, ranked: List<FeedItem>): Digest {
        val single = fresh.singleOrNull()
        if (single != null) {
            val title = listOfNotNull(single.sourceName, single.tags?.firstOrNull() ?: single.categoryLabel).joinToString(" · ")
            return Digest(title, single.title, single.title, single)
        }
        val best = ranked.firstOrNull()
        val title = "Günün yayınları · ${fresh.size} yeni"
        val others = fresh.filter { it.url != best?.url }.take(if (best != null) MAX_LINES - 1 else MAX_LINES)
            .joinToString("\n") { "• ${it.sourceName}: ${it.title}" }
        return if (best != null) {
            val why = best.reason?.let { "İlgine en uygun olanı; eşleşen: $it" } ?: "İlgine en uygun olanı"
            Digest(title, best.title, listOf(best.title, why, others).filter { it.isNotEmpty() }.joinToString("\n"), best)
        } else {
            Digest(title, fresh.first().title, others, null)
        }
    }
}
