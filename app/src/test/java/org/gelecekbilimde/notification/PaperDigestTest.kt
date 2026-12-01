package org.gelecekbilimde.notification

import org.gelecekbilimde.data.feed.FeedItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PaperDigestTest {

    private fun paper(title: String, source: String = "arXiv", reason: String? = null, tag: String? = "astro-ph.GA") = FeedItem(
        id = title, type = "PAPER", title = title, summary = null, url = "https://arxiv.org/abs/$title", imageUrl = null,
        language = "en", category = "SPACE", categoryLabel = "Uzay ve Astronomi", sourceName = source, publishedAt = null,
        eventStartAt = null, eventEndAt = null, eventCity = null, online = null, reason = reason, tags = tag?.let { listOf(it) }
    )

    @Test
    fun single_paper_shows_source_tag_and_title() {
        val item = paper("Black hole lensing")
        val digest = PaperDigest.build(listOf(item), ranked = emptyList())
        assertEquals("arXiv · astro-ph.GA", digest.title)
        assertEquals("Black hole lensing", digest.text)
        assertEquals(item, digest.open)
    }

    @Test
    fun many_papers_lead_with_the_best_match_and_its_reason() {
        val a = paper("A"); val b = paper("Rotating black-bounce lensing"); val c = paper("C", source = "Nature")
        val ranked = listOf(b.copy(reason = "rotating, gravity"))
        val digest = PaperDigest.build(listOf(a, b, c), ranked)
        assertEquals("Günün yayınları · 3 yeni", digest.title)
        assertEquals("Rotating black-bounce lensing", digest.text)
        assertTrue(digest.bigText.startsWith("Rotating black-bounce lensing\nİlgine en uygun olanı; eşleşen: rotating, gravity"))
        assertTrue(digest.bigText.contains("• Nature: C"))
        assertEquals("Rotating black-bounce lensing", digest.open?.title)
    }

    @Test
    fun many_papers_without_a_model_list_the_newest() {
        val digest = PaperDigest.build(listOf(paper("A"), paper("B")), ranked = emptyList())
        assertEquals("Günün yayınları · 2 yeni", digest.title)
        assertEquals("A", digest.text)
        assertNull(digest.open)
        assertTrue(digest.bigText.contains("• arXiv: A") && digest.bigText.contains("• arXiv: B"))
    }
}
