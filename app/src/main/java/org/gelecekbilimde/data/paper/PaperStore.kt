package org.gelecekbilimde.data.paper

import android.content.Context
import com.google.gson.Gson
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.gelecekbilimde.data.feed.FeedItem
import org.gelecekbilimde.data.rss.RssFeedRepository
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Açık erişimli bilimsel yayınların (arXiv, bioRxiv, medRxiv) PDF'lerini cihaza indirir.
 * Bir kez indirilen yayın çevrim dışı da açılır; Akış'taki "İndirilenler" bunları listeler.
 */
@Singleton
class PaperStore @Inject constructor(
    @ApplicationContext private val context: Context,
    okHttpClient: OkHttpClient
) {
    private val client = okHttpClient.newBuilder().callTimeout(90, TimeUnit.SECONDS).build()
    private val gson = Gson()

    private val dir: File get() = papersDir(context).apply { mkdirs() }

    fun pdfFile(item: FeedItem): File = File(dir, key(item.url) + ".pdf")
    private fun metaFile(item: FeedItem): File = File(dir, key(item.url) + ".json")

    fun isDownloaded(item: FeedItem): Boolean = pdfFile(item).let { it.exists() && it.length() > 0 }

    /** İndirilen yayınlar, en son indirilen önce. */
    fun list(): List<FeedItem> =
        dir.listFiles { file -> file.name.endsWith(".json") }.orEmpty()
            .sortedByDescending { it.lastModified() }
            .mapNotNull { file -> runCatching { gson.fromJson(file.readText(), FeedItem::class.java) }.getOrNull() }
            .filter { isDownloaded(it) }

    fun delete(item: FeedItem) {
        pdfFile(item).delete()
        metaFile(item).delete()
    }

    /** PDF'i indirir (zaten varsa yeniden indirmez) ve dosyayı döner. */
    suspend fun download(item: FeedItem): File = withContext(Dispatchers.IO) {
        val target = pdfFile(item)
        if (isDownloaded(item)) return@withContext target
        val url = pdfUrl(item.url) ?: throw IOException("Bu yayının PDF'i yok")
        val temp = File(dir, target.name + ".part")
        try {
            val request = Request.Builder().url(url)
                .header("User-Agent", RssFeedRepository.USER_AGENT)
                .header("Accept", "application/pdf")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                val body = response.body ?: throw IOException("Boş yanıt")
                temp.outputStream().use { out -> body.byteStream().copyTo(out) }
            }
            // Bazı siteler PDF yerine doğrulama sayfası döndürür.
            val header = temp.inputStream().use { input -> ByteArray(5).also { input.read(it) } }
            if (String(header, Charsets.US_ASCII) != "%PDF-") throw IOException("PDF değil")
            if (!temp.renameTo(target)) throw IOException("Dosya kaydedilemedi")
            metaFile(item).writeText(gson.toJson(item))
            target
        } finally {
            temp.delete()
        }
    }

    companion object {
        fun papersDir(context: Context): File = File(context.filesDir, "papers")

        private val ARXIV = Regex("^https?://(?:export\\.|www\\.)?arxiv\\.org/abs/([^?#]+)", RegexOption.IGNORE_CASE)
        private val RXIV = Regex("^https?://(?:www\\.|connect\\.)?(biorxiv|medrxiv)\\.org/(content/[^?#]+)", RegexOption.IGNORE_CASE)

        /** Yayının açık erişimli PDF adresi; indirilemeyen kaynaklarda null. */
        fun pdfUrl(url: String): String? {
            ARXIV.find(url)?.let { return "https://arxiv.org/pdf/${it.groupValues[1]}" }
            RXIV.find(url)?.let {
                val path = it.groupValues[2].removeSuffix("/").removeSuffix(".full").removeSuffix(".abstract")
                return "https://www.${it.groupValues[1].lowercase()}.org/$path.full.pdf"
            }
            return null
        }

        private fun key(url: String): String =
            MessageDigest.getInstance("SHA-1").digest(url.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
