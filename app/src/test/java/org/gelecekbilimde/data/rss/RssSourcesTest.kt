package org.gelecekbilimde.data.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RssSourcesTest {

    @Test
    fun duzeltme_ve_geri_cekme_duyurulari_ayiklanir() {
        assertTrue(RssSources.isNotice("Author Correction: A cell identity switch allows residual BCC to survive"))
        assertTrue(RssSources.isNotice("Publisher Correction: Something"))
        assertTrue(RssSources.isNotice("Retraction Note: Something"))
        assertFalse(RssSources.isNotice("Biologists are learning to love quantum computers. Here’s why"))
    }

    @Test
    fun nature_kunyesi_ozetten_silinir() {
        val summary = "Nature, Published online: 30 November 2026; doi:10.1038/d41586-026-03882-7 " +
            "Quantum computing is starting to assist drug discovery."
        assertEquals("Quantum computing is starting to assist drug discovery.", RssSources.cleanSummary(summary))
    }

    @Test
    fun arxiv_onekleri_ozetten_silinir() {
        val summary = "arXiv:2611.01234v1 Announce Type: new Abstract: We investigate star formation."
        assertEquals("We investigate star formation.", RssSources.cleanSummary(summary))
    }

    @Test
    fun konular_dogru_atanir() {
        fun cat(text: String) = RssCategory.categorize(text, RssCategory.GENERAL)
        assertEquals(RssCategory.BRAIN, cat("Assembly of functionally integrated human forebrain spheroids"))
        assertEquals(RssCategory.SPACE, cat("A stellar metallicity relation for galaxies and star formation"))
        assertEquals(RssCategory.EARTH, cat("Fisheries are smarter, but will they be sustainable?"))
        assertEquals(RssCategory.TECHNOLOGY, cat("Amazon takes another shot at productivity software with AI agents"))
    }

    @Test
    fun kisa_anahtar_kelimeler_tam_kelime_eslesir() {
        // "ai" → "air", "aşı" → "aşırı" eşleşmemeli
        assertEquals(RssCategory.GENERAL, RssCategory.categorize("Fresh air in the city", RssCategory.GENERAL))
        assertEquals(RssCategory.GENERAL, RssCategory.categorize("Aşırı sıcak bir gün", RssCategory.GENERAL))
        assertEquals(RssCategory.HEALTH, RssCategory.categorize("Yeni aşı denemesi", RssCategory.GENERAL))
    }

    @Test
    fun arxiv_alanlari_konuya_esler() {
        assertEquals(RssCategory.SPACE, RssSources.arxivCategory("astro-ph.GA"))
        assertEquals(RssCategory.PHYSICS, RssSources.arxivCategory("quant-ph"))
        assertEquals(RssCategory.BRAIN, RssSources.arxivCategory("q-bio.NC"))
        assertEquals(RssCategory.BIOLOGY, RssSources.arxivCategory("q-bio.PE"))
        assertEquals(RssCategory.TECHNOLOGY, RssSources.arxivCategory("cs.AI"))
        assertEquals(RssCategory.MATHEMATICS, RssSources.arxivCategory("math.HO"))
    }
}
