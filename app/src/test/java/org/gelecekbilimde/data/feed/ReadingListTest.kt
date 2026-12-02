package org.gelecekbilimde.data.feed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingListTest {

    private fun item(url: String) = FeedItem(
        id = url, type = "PAPER", title = "Başlık $url", summary = null, url = url, imageUrl = null, language = "en",
        category = null, categoryLabel = null, sourceName = "arXiv", publishedAt = null, eventStartAt = null,
        eventEndAt = null, eventCity = null, online = null
    )

    @Test
    fun kaydedilen_basa_eklenir_tekrar_basinca_kaldirilir() {
        val a = item("https://arxiv.org/abs/1")
        val b = item("https://arxiv.org/abs/2")
        var list = ReadingList.toggled(emptyList(), a)
        list = ReadingList.toggled(list, b)
        assertEquals(listOf(b.url, a.url), list.map { it.url })
        assertTrue(ReadingList.contains(list, a))
        list = ReadingList.toggled(list, a)
        assertEquals(listOf(b.url), list.map { it.url })
        assertFalse(ReadingList.contains(list, a))
    }

    @Test
    fun liste_json_olarak_saklanip_geri_okunur() {
        val list = listOf(item("https://www.nature.com/articles/x"), item("https://arxiv.org/abs/2"))
        assertEquals(list, ReadingList.decode(ReadingList.encode(list)))
        assertEquals(emptyList<FeedItem>(), ReadingList.decode("bozuk"))
        assertEquals(emptyList<FeedItem>(), ReadingList.decode(null))
    }
}
