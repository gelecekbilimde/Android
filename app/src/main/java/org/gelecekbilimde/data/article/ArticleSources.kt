package org.gelecekbilimde.data.article

import android.text.TextUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.gelecekbilimde.data.rss.RssFeedRepository
import org.jsoup.Jsoup
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Yazının kaynakçası. Sitenin teması (Jannah) kaynakları yazı gövdesinin dışında, ayrı bir
 * alanda (#post-bottom-source) gösteriyor ve bu alan WordPress REST yanıtında yok; bu yüzden
 * sitedeki sayfadan okunur.
 */
object ArticleSources {

    data class Source(val text: String, val url: String?)

    private const val SITE = "https://gelecekbilimde.net"

    private val client = OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS).build()
    private val cache = ConcurrentHashMap<Int, List<Source>>()

    suspend fun load(postId: Int): List<Source> = withContext(Dispatchers.IO) {
        cache[postId]?.let { return@withContext it }
        val request = Request.Builder()
            .url("$SITE/?p=$postId")
            .header("User-Agent", RssFeedRepository.USER_AGENT)
            .build()
        val html = client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@withContext emptyList()
            response.body?.string().orEmpty()
        }
        parse(html).also { cache[postId] = it }
    }

    internal fun parse(html: String): List<Source> {
        val box = Jsoup.parse(html, SITE).getElementById("post-bottom-source") ?: return emptyList()
        val links = box.select("a")
        return if (links.isNotEmpty()) {
            links.map { Source(it.text().trim(), it.absUrl("href").ifBlank { null }) }.filter { it.text.isNotBlank() }
        } else {
            box.select(".post-bottom-meta-title").remove()
            box.text().split(Regex("(?=\\[\\d+])")).map { it.trim() }.filter { it.isNotBlank() }.map { Source(it, null) }
        }
    }

    /** Sayfaya eklenecek "Kaynakça" bölümü. */
    fun toHtml(title: String, sources: List<Source>): String = buildString {
        append("<h2>").append(TextUtils.htmlEncode(title)).append("</h2>")
        append("<ul style=\"list-style:none;padding-left:0\">")
        for (s in sources) {
            append("<li style=\"margin-bottom:.6em;word-break:break-word\">")
            if (s.url != null) {
                append("<a href=\"").append(TextUtils.htmlEncode(s.url)).append("\">")
                    .append(TextUtils.htmlEncode(s.text)).append("</a>")
            } else {
                append(TextUtils.htmlEncode(s.text))
            }
            append("</li>")
        }
        append("</ul>")
    }
}
