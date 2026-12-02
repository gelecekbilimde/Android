package org.gelecekbilimde.data.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArxivGroupsTest {

    @Test
    fun her_alan_bir_gruptadir_ve_kodlar_essizdir() {
        val codes = ArxivFields.ALL.map { it.code }
        assertEquals("Aynı kod iki kez var", codes.size, codes.toSet().size)
        assertEquals(codes.toSet(), ArxivFields.groups().flatMap { it.fields }.map { it.code }.toSet())
        // Eski sürümlerde seçilebilen alanlar korunur (kullanıcının seçimi kaybolmasın).
        listOf("astro-ph.GA", "quant-ph", "q-bio.NC", "cs.AI", "math.HO", "stat.ML", "econ.GN").forEach {
            assertTrue("$it listeden çıkmış", it in codes)
        }
    }

    @Test
    fun astronomi_fizik_grubunun_icindedir() {
        val names = ArxivFields.groups().map { it.name }
        assertTrue("Astronomi ayrı grup olmamalı: $names", "Astronomi" !in names)
        val physics = ArxivFields.groups().first { it.name == "Fizik" }.fields.map { it.code }
        assertTrue(physics.containsAll(listOf("astro-ph.GA", "astro-ph.CO", "quant-ph")))
    }

    @Test
    fun alan_adi_kodla_birlikte_gosterilir() {
        val field = ArxivFields.ALL.first { it.code == "astro-ph.GA" }
        assertEquals("Gök adaları · astro-ph.GA", field.display)
    }

    @Test
    fun arama_ad_kod_ve_grupta_calisir() {
        fun codes(q: String) = ArxivFields.search(q).flatMap { it.fields }.map { it.code }
        assertEquals(listOf("astro-ph.GA"), codes("astro-ph.ga"))
        assertTrue(codes("astro-ph").all { it.startsWith("astro-ph") } && codes("astro-ph").size >= 6)
        assertTrue("kuantum" + codes("kuantum"), "quant-ph" in codes("KUANTUM"))
        assertTrue("Alt başlıkla arama", codes("astronomi").containsAll(listOf("astro-ph.GA", "astro-ph.CO")))
        assertTrue("Grup adıyla arama", codes("fizik").containsAll(listOf("quant-ph", "astro-ph.GA")))
        assertEquals(ArxivFields.groups().size, ArxivFields.search("  ").size)
    }

    @Test
    fun secili_sayisi_grup_basliginda_gorunur() {
        val group = ArxivFields.groups().first { g -> g.fields.any { it.code == "astro-ph.GA" } }
        assertEquals("${group.fields.size} alan", group.summary(emptySet()))
        assertEquals("3 seçili", group.summary(setOf("astro-ph.GA", "astro-ph.CO", "quant-ph", "cs.AI")))
    }
}
