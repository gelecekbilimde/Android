package org.gelecekbilimde

import androidx.test.ext.junit.runners.AndroidJUnit4
import okhttp3.OkHttpClient
import okhttp3.Request
import org.gelecekbilimde.data.rss.ArxivFields
import org.gelecekbilimde.data.rss.RssFeedRepository
import org.gelecekbilimde.data.rss.RssParser
import org.gelecekbilimde.data.rss.RssSources
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.TimeUnit

/**
 * 3.4.0'da görülen hata: arXiv API (export.arxiv.org/api/query) uygulamanın isteklerini 403 ile reddediyordu;
 * hata yutulduğu için arXiv yayınları Akış'tan ve "Günün yayınları" bildirimlerinden sessizce kayboluyordu.
 */
@RunWith(AndroidJUnit4::class)
class ArxivFeedTest {

    @Test
    fun arxiv_kaynagi_istegi_reddetmez() {
        val client = OkHttpClient.Builder().callTimeout(40, TimeUnit.SECONDS).build()
        for (url in listOf(ArxivFields.feedUrl(emptySet()), ArxivFields.feedUrl(setOf("astro-ph.GA", "quant-ph")))) {
            val request = Request.Builder().url(url).header("User-Agent", RssFeedRepository.USER_AGENT).build()
            client.newCall(request).execute().use { response ->
                assertTrue("arXiv isteği reddedildi: HTTP ${response.code} ($url)", response.isSuccessful)
                val body = response.body!!.string()
                assertTrue("arXiv yanıtı RSS/Atom değil ($url): ${body.take(200)}", body.contains("<rss") || body.contains("<feed"))
            }
        }
    }

    @Test
    fun arxiv_rss_kaydi_ayristirilir() {
        val xml = """
            <?xml version='1.0' encoding='UTF-8'?>
            <rss xmlns:arxiv="http://arxiv.org/schemas/atom" xmlns:dc="http://purl.org/dc/elements/1.1/" version="2.0">
              <channel>
                <title>astro-ph.GA updates on arXiv.org</title>
                <item>
                  <title>A new view of galaxy discs</title>
                  <link>https://arxiv.org/abs/2612.01234</link>
                  <description>arXiv:2612.01234v1 Announce Type: new 
            Abstract: We study galaxy discs.</description>
                  <guid isPermaLink="false">oai:arXiv.org:2612.01234v1</guid>
                  <category>astro-ph.GA</category>
                  <category>astro-ph.CO</category>
                  <pubDate>Wed, 02 Dec 2026 00:00:00 -0500</pubDate>
                  <arxiv:announce_type>new</arxiv:announce_type>
                  <dc:creator>Ayşe Yılmaz, John Smith</dc:creator>
                </item>
                <item>
                  <title>An old paper, revised</title>
                  <link>https://arxiv.org/abs/2401.00001</link>
                  <description>arXiv:2401.00001v3 Announce Type: replace 
            Abstract: Revised.</description>
                  <category>quant-ph</category>
                  <pubDate>Wed, 02 Dec 2026 00:00:00 -0500</pubDate>
                  <arxiv:announce_type>replace</arxiv:announce_type>
                </item>
              </channel>
            </rss>
        """.trimIndent()
        val entries = RssParser.parse(xml.byteInputStream())
        assertEquals(2, entries.size)
        val first = entries[0]
        assertEquals("https://arxiv.org/abs/2612.01234", first.link)
        assertEquals(listOf("astro-ph.GA", "astro-ph.CO"), first.categories)
        assertEquals("new", first.announceType)
        assertEquals("We study galaxy discs.", RssSources.cleanSummary(first.summary))
        assertEquals("replace", entries[1].announceType)
        // Güncellenen eski yayınlar akışa alınmaz.
        assertEquals(listOf(first.link), ArxivFields.pick(entries, 10).map { it.link })
    }
}
