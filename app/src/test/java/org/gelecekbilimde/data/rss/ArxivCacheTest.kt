package org.gelecekbilimde.data.rss

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ArxivCacheTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun son_arxiv_listesi_ayni_alan_secimi_icin_geri_okunur() {
        val cache = ArxivCache(folder.newFolder("arxiv"))
        assertNull(cache.load("https://rss.arxiv.org/rss/astro-ph.GA"))
        val bytes = "<rss><channel><item/></channel></rss>".toByteArray()
        cache.save("https://rss.arxiv.org/rss/astro-ph.GA", bytes)
        assertArrayEquals(bytes, cache.load("https://rss.arxiv.org/rss/astro-ph.GA"))
        // Alan seçimi değişince eski liste gösterilmez.
        assertNull(cache.load("https://rss.arxiv.org/rss/quant-ph"))
    }
}
