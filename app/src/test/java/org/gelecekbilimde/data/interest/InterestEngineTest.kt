package org.gelecekbilimde.data.interest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InterestEngineTest {

    private val galaxy = "A stellar metallicity relation for galaxies and star formation"
    private val software = "Amazon takes another shot at productivity software"

    @Test
    fun bos_model_puan_vermez() {
        assertEquals(0f, InterestEngine().score(galaxy), 0f)
    }

    @Test
    fun begenilene_benzeyen_icerik_daha_yuksek_puan_alir() {
        val engine = InterestEngine()
        engine.react("1", 1, "Galaxies and star formation in the early universe", emptyList(), "SPACE")
        assertTrue(engine.score(galaxy, category = "SPACE") > engine.score(software, category = "TECHNOLOGY"))
        assertTrue(engine.reasons(galaxy).contains("galaxies"))
    }

    @Test
    fun daha_az_boyle_puani_eksiye_ceker_ve_tepki_geri_alinabilir() {
        val engine = InterestEngine()
        engine.react("1", -1, software, emptyList(), null)
        assertTrue(engine.score(software) < 0f)
        engine.react("1", 0, software, emptyList(), null)
        assertTrue(engine.isEmpty)
        assertEquals(0, engine.reacted)
    }

    @Test
    fun ayni_icerik_iki_kez_sayilmaz() {
        val engine = InterestEngine()
        engine.noteRead("1", galaxy, emptyList(), null)
        val once = engine.score(galaxy)
        engine.noteRead("1", galaxy, emptyList(), null)
        assertEquals(once, engine.score(galaxy), 0f)
        assertEquals(1, engine.learned)
    }

    @Test
    fun yazar_eslesmesi_puani_arttirir() {
        val engine = InterestEngine()
        engine.importLibrary(listOf(BibEntry("Metallicity of dwarf systems", authors = listOf("Mattolini, D."))))
        assertTrue(engine.score("Unrelated title", listOf("D. Mattolini")) > 0f)
    }

    @Test
    fun bibtex_okunur() {
        val bib = """
            @article{aalia_magpi_2026,
              title = {The {MAGPI} Survey: Investigating Properties of He {II} Emitters},
              author = {Aalia, I. U. and Zafar, T. and Mukherjee, T.},
              abstract = {We present a spectroscopic sample of emitting galaxies.},
              keywords = {galaxies, spectroscopy},
              year = {2026}
            }
            @comment{ignored}
            @book{sagan_cosmos_1980, title = "Cosmos", author = "Sagan, Carl"}
        """.trimIndent()
        val entries = BibParser.parse(bib)
        assertEquals(2, entries.size)
        assertEquals("The MAGPI Survey: Investigating Properties of He II Emitters", entries[0].title)
        assertEquals(listOf("Aalia, I. U.", "Zafar, T.", "Mukherjee, T."), entries[0].authors)
        assertEquals(listOf("galaxies", "spectroscopy"), entries[0].keywords)
        assertEquals("Cosmos", entries[1].title)
    }

    @Test
    fun ris_okunur() {
        val ris = """
            TY  - JOUR
            TI  - Planetary biotechnospheres
            AU  - Romanovskaya, Irina
            AB  - The concept of planetary intelligence.
            KW  - astrobiology
            KW  - SETI
            ER  - 
            TY  - JOUR
            T1  - Second paper
            ER  - 
        """.trimIndent()
        val entries = BibParser.parse(ris)
        assertEquals(2, entries.size)
        assertEquals("Planetary biotechnospheres", entries[0].title)
        assertEquals(listOf("astrobiology", "SETI"), entries[0].keywords)
        assertEquals("Second paper", entries[1].title)
    }

    @Test
    fun ris_yazilir_ve_geri_okunur() {
        val item = org.gelecekbilimde.data.feed.FeedItem(
            id = "1", type = "PAPER", title = "The MAGPI Survey", summary = "We present a sample.",
            url = "https://arxiv.org/abs/2611.35552v1", imageUrl = null, language = "en", category = "SPACE",
            categoryLabel = null, sourceName = "arXiv", publishedAt = "2026-11-26T10:00:00Z", eventStartAt = null,
            eventEndAt = null, eventCity = null, online = null, authors = "I. U. Aalia, T. Zafar",
            paperInfo = "2611.35552", tags = listOf("astro-ph.GA")
        )
        val ris = RisWriter.write(listOf(item))
        assertTrue(ris.contains("TY  - UNPB"))
        assertTrue(ris.contains("UR  - https://arxiv.org/abs/2611.35552v1"))
        assertTrue(ris.contains("DA  - 2026/11/26"))
        val parsed = BibParser.parse(ris).single()
        assertEquals("The MAGPI Survey", parsed.title)
        assertEquals(listOf("I. U. Aalia", "T. Zafar"), parsed.authors)
        assertEquals(listOf("astro-ph.GA"), parsed.keywords)
    }

    @Test
    fun kitaplik_ayni_yayini_iki_kez_almaz() {
        val engine = InterestEngine()
        val entries = listOf(BibEntry("Cosmos"), BibEntry("cosmos"))
        assertEquals(1, engine.importLibrary(entries))
        assertEquals(0, engine.importLibrary(entries))
    }
}
