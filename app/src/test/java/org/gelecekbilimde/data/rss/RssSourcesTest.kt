package org.gelecekbilimde.data.rss

import org.gelecekbilimde.data.paper.PaperStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RssSourcesTest {

    @Test
    fun duzeltme_ve_geri_cekme_duyurulari_etiketlenir() {
        assertEquals("Düzeltme", RssSources.noticeLabel("Author Correction: A cell identity switch allows residual BCC to survive"))
        assertEquals("Düzeltme", RssSources.noticeLabel("Publisher Correction: Something"))
        assertEquals("Geri çekme", RssSources.noticeLabel("Retraction Note: Something"))
        assertEquals(null, RssSources.noticeLabel("Biologists are learning to love quantum computers. Here’s why"))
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
    fun pdf_adresi_acik_erisimli_yayinlarda_bulunur() {
        assertEquals("https://arxiv.org/pdf/2611.35552v1", PaperStore.pdfUrl("https://arxiv.org/abs/2611.35552v1"))
        assertEquals(
            "https://www.biorxiv.org/content/10.1101/2026.11.27.123456v1.full.pdf",
            PaperStore.pdfUrl("https://www.biorxiv.org/content/10.1101/2026.11.27.123456v1?rss=1")
        )
        assertEquals(
            "https://www.medrxiv.org/content/10.1101/2026.11.27.654321v2.full.pdf",
            PaperStore.pdfUrl("http://medrxiv.org/content/10.1101/2026.11.27.654321v2")
        )
        assertEquals(null, PaperStore.pdfUrl("https://www.nature.com/articles/d41586-026-03882-7"))
        assertEquals("2611.35552", RssSources.arxivId("https://arxiv.org/abs/2611.35552v1"))
    }

    @Test
    fun arxiv_adresi_secilen_alanlardan_kurulur() {
        assertEquals(RssSources.ARXIV_URL, ArxivFields.feedUrl(emptySet()))
        val url = ArxivFields.feedUrl(setOf("astro-ph.GA", "quant-ph", "bilinmeyen"), maxResults = 25)
        assertTrue(url.contains("search_query=cat:astro-ph.GA+OR+cat:quant-ph&"))
        assertTrue(url.endsWith("max_results=25"))
    }

    @Test
    fun dergipark_adresinden_dergi_kisa_adi_cikarilir() {
        assertEquals("tjaa", DergiPark.slugFrom("https://dergipark.org.tr/tr/pub/tjaa"))
        assertEquals("jotcsa", DergiPark.slugFrom("https://dergipark.org.tr/en/pub/jotcsa/issue/12345"))
        assertEquals("csj", DergiPark.slugFrom("  CSJ "))
        assertEquals(null, DergiPark.slugFrom("https://www.nature.com/nature"))
        assertEquals("https://dergipark.org.tr/tr/pub/tjaa/rss/lastissue/tr", DergiPark.feedUrl("tjaa"))
    }

    @Test
    fun rss_yazar_satiri_ayrilir_ve_dil_bulunur() {
        assertEquals(listOf("Ceren Eyvaz", "Sahra Kurt", "Yasemin Aladağ"), RssParser.rssAuthors(" Ceren Eyvaz, Sahra Kurt, Yasemin Aladağ "))
        assertEquals(listOf("Ayşe Yılmaz"), RssParser.rssAuthors("ayse@ornek.org (Ayşe Yılmaz)"))
        assertEquals(emptyList<String>(), RssParser.rssAuthors("editor@ornek.org"))
        assertEquals("tr", RssSources.detectLanguage("Seçilmiş Ortak Zarf Sonrası Çift Yıldızlar"))
        assertEquals("en", RssSources.detectLanguage("Physics and Astronomy Reports"))
    }

    @Test
    fun goreli_gorsel_adresi_yazinin_adresine_gore_cozulur() {
        assertEquals(
            "https://bilimgenc.tubitak.gov.tr/sites/default/files/uranus.jpg",
            RssSources.absoluteUrl("/sites/default/files/uranus.jpg", "http://bilimgenc.tubitak.gov.tr/makale/aralik-2026da-gokyuzu")
        )
        assertEquals("https://cdn.ornek.org/a.png", RssSources.absoluteUrl("//cdn.ornek.org/a.png", "https://ornek.org/yazi"))
        assertEquals("https://ornek.org/a.png", RssSources.absoluteUrl("https://ornek.org/a.png", "https://baska.org/"))
        assertEquals("https://ornek.org/b.jpg", RssSources.absoluteUrl("http://ornek.org/b.jpg", "https://ornek.org/"))
        assertEquals(null, RssSources.absoluteUrl("  ", "https://ornek.org/"))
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
