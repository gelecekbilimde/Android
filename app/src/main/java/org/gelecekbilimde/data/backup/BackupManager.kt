package org.gelecekbilimde.data.backup

import android.content.Context
import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import dagger.hilt.android.qualifiers.ApplicationContext
import org.gelecekbilimde.data.entity.MarkedArticle
import org.gelecekbilimde.data.entity.MarkedVideo
import org.gelecekbilimde.data.interest.InterestModel
import org.gelecekbilimde.data.local.MarkedArticleDao
import org.gelecekbilimde.data.local.MarkedVideoDao
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Yedekle / geri yükle: ayarlar, kişisel akış modeli ve Kaydedilenler tek bir JSON dosyasında.
 * Hesap ve sunucu yok; dosya başka bir telefona taşınarak her şey geri yüklenir.
 * İndirilen PDF'ler yedeğe girmez (yeniden indirilebilir).
 */
@Singleton
class BackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val markedArticleDao: MarkedArticleDao,
    private val markedVideoDao: MarkedVideoDao,
    private val interestModel: InterestModel
) {
    // Tarihler cihaz diline bağlı olmasın diye sabit biçimde yazılır.
    private val gson = GsonBuilder().setDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSZ").create()

    data class Summary(val settings: Int, val articles: Int, val videos: Int, val model: Boolean)

    suspend fun export(): String {
        val root = JsonObject()
        root.addProperty("app", APP_ID)
        root.addProperty("format", FORMAT_VERSION)
        root.addProperty("createdAt", System.currentTimeMillis())

        val prefs = JsonObject()
        for (name in PREF_FILES) {
            val values = context.getSharedPreferences(name, Context.MODE_PRIVATE).all
            val file = JsonObject()
            for ((key, value) in values) {
                if (key in SKIPPED_KEYS[name].orEmpty()) continue
                encode(value)?.let { file.add(key, it) }
            }
            if (file.size() > 0) prefs.add(name, file)
        }
        root.add("prefs", prefs)

        interestModel.exportJson()?.let { root.add("interestModel", JsonParser.parseString(it)) }

        val bookmarks = JsonObject()
        bookmarks.add("articles", gson.toJsonTree(markedArticleDao.getAll()))
        bookmarks.add("videos", gson.toJsonTree(markedVideoDao.getAll()))
        root.add("bookmarks", bookmarks)
        return GsonBuilder().setPrettyPrinting().create().toJson(root)
    }

    /** Yedeği geri yükler: ayarlar ve model yedektekiyle değiştirilir, Kaydedilenler birleştirilir. */
    suspend fun restore(text: String): Summary {
        val root = runCatching { JsonParser.parseString(text).asJsonObject }.getOrNull()
            ?: throw IllegalArgumentException("Yedek dosyası okunamadı")
        if (root.get("app")?.asString != APP_ID) throw IllegalArgumentException("Bu bir Gelecek Bilimde yedeği değil")

        var settings = 0
        root.getAsJsonObject("prefs")?.let { prefs ->
            for (name in PREF_FILES) {
                val file = prefs.getAsJsonObject(name) ?: continue
                val editor = context.getSharedPreferences(name, Context.MODE_PRIVATE).edit()
                // Yedekte olmayan eski değerler kalmasın; atlanan iç anahtarlar korunur.
                val current = context.getSharedPreferences(name, Context.MODE_PRIVATE).all.keys
                current.filter { it !in SKIPPED_KEYS[name].orEmpty() }.forEach { editor.remove(it) }
                for ((key, element) in file.entrySet()) {
                    if (key in SKIPPED_KEYS[name].orEmpty() || !element.isJsonObject) continue
                    if (decode(editor, key, element.asJsonObject)) settings++
                }
                editor.commit()
            }
        }

        val model = root.get("interestModel")?.takeIf { it.isJsonObject }?.let { interestModel.importJson(it.toString()) } ?: false

        var articles = 0
        var videos = 0
        root.getAsJsonObject("bookmarks")?.let { bookmarks ->
            bookmarks.getAsJsonArray("articles")?.forEach { element ->
                runCatching { gson.fromJson(element, MarkedArticle::class.java) }.getOrNull()?.let {
                    markedArticleDao.insert(it); articles++
                }
            }
            bookmarks.getAsJsonArray("videos")?.forEach { element ->
                runCatching { gson.fromJson(element, MarkedVideo::class.java) }.getOrNull()?.let {
                    // Aynı video iki kez eklenmesin: yerel kimlik yeniden üretilir, videoId'ye göre değiştirilir.
                    markedVideoDao.deleteById(it.videoId)
                    markedVideoDao.insert(it.copy(id = null)); videos++
                }
            }
        }
        return Summary(settings, articles, videos, model)
    }

    private fun encode(value: Any?): JsonObject? {
        val json = JsonObject()
        when (value) {
            is Boolean -> { json.addProperty("t", "b"); json.addProperty("v", value) }
            is Int -> { json.addProperty("t", "i"); json.addProperty("v", value) }
            is Long -> { json.addProperty("t", "l"); json.addProperty("v", value) }
            is Float -> { json.addProperty("t", "f"); json.addProperty("v", value) }
            is String -> { json.addProperty("t", "s"); json.addProperty("v", value) }
            is Set<*> -> {
                json.addProperty("t", "set")
                json.add("v", JsonArray().apply { value.filterIsInstance<String>().forEach { add(it) } })
            }
            else -> return null
        }
        return json
    }

    private fun decode(editor: android.content.SharedPreferences.Editor, key: String, json: JsonObject): Boolean {
        val value = json.get("v") ?: return false
        runCatching {
            when (json.get("t")?.asString) {
                "b" -> editor.putBoolean(key, value.asBoolean)
                "i" -> editor.putInt(key, value.asInt)
                "l" -> editor.putLong(key, value.asLong)
                "f" -> editor.putFloat(key, value.asFloat)
                "s" -> editor.putString(key, value.asString)
                "set" -> editor.putStringSet(key, value.asJsonArray.map { it.asString }.toSet())
                else -> return false
            }
        }.onFailure { return false }
        return true
    }

    companion object {
        const val APP_ID = "gelecekbilimde"
        const val FORMAT_VERSION = 1

        /** Yedeklenen ayar dosyaları: akış, arXiv, DergiPark, görünüm, okuma ve bildirim tercihleri. */
        val PREF_FILES = listOf("feed", "arxiv", "dergipark", "gorunum", "okuma_ayarlari", "notification_preferences", "okuma_listesi")

        /** Cihaza özgü iç durum: yedeklenmez, geri yüklemede silinmez. */
        val SKIPPED_KEYS = mapOf("arxiv" to setOf("seen"))
    }
}
