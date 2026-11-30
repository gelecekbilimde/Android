package org.gelecekbilimde.data.article

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleSourcesTest {

    @Test
    fun sitedeki_kaynak_alani_okunur() {
        val html = """
            <html><body><div class="entry-content">
            <p>Yazı</p>
            <div id="post-bottom-source" class="post-bottom-meta post-bottom-source">
              <div class="post-bottom-meta-title"><span class="tie-icon-link"></span> Kaynak</div>
              <span class="tagcloud">
                <a href="https://www.who.int/news-room/fact-sheets/detail/rabies">[1] World Health Organization: WHO. (2024, June 5). Rabies.</a>
                <a href="https://doi.org/10.1038/nrmicro2260">[2] Schnell, M. J. et al. (2010). The cell biology of rabies virus.</a>
              </span>
            </div></div></body></html>
        """.trimIndent()
        val sources = ArticleSources.parse(html)
        assertEquals(2, sources.size)
        assertTrue(sources[0].text.startsWith("[1] World Health Organization"))
        assertEquals("https://doi.org/10.1038/nrmicro2260", sources[1].url)
    }

    @Test
    fun kaynak_alani_yoksa_bos_doner() {
        assertTrue(ArticleSources.parse("<html><body><p>Kaynaksız yazı</p></body></html>").isEmpty())
    }
}
