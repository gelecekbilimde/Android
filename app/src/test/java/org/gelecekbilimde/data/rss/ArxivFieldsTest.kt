package org.gelecekbilimde.data.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArxivFieldsTest {

    private fun entry(id: String, category: String, type: String = "new") = RssEntry(
        title = "Paper $id", link = "https://arxiv.org/abs/$id", summary = null, imageUrl = null, published = null,
        categories = listOf(category), announceType = type
    )

    @Test
    fun arxiv_rss_adresi_secilen_alanlardan_kurulur() {
        assertTrue(ArxivFields.feedUrl(emptySet()).startsWith("https://rss.arxiv.org/rss/"))
        assertEquals("https://rss.arxiv.org/rss/astro-ph.GA+quant-ph", ArxivFields.feedUrl(setOf("quant-ph", "astro-ph.GA", "bilinmeyen")))
    }

    @Test
    fun guncellenen_yayinlar_atlanir_ve_alanlar_sirayla_karisir() {
        val entries = listOf(
            entry("1", "astro-ph.GA"), entry("2", "astro-ph.GA"), entry("3", "astro-ph.GA"),
            entry("4", "quant-ph"), entry("5", "quant-ph", "replace"), entry("6", "cs.AI", "cross"),
            entry("7", "cs.AI", "replace-cross")
        )
        assertEquals(listOf("1", "4", "6", "2"), ArxivFields.pick(entries, 4).map { it.link.substringAfterLast('/') })
    }
}
