package org.gelecekbilimde.notification

import android.content.Context
import org.json.JSONObject

/**
 * Aynı bildirimin tekrarlarını eler. Aynı cihaza birden çok UnifiedPush uç noktası bağlı kalırsa (yeniden kurulum,
 * silinemeyen eski kayıt) ya da sunucu bir bildirimi tekrar gönderirse, aynı içerik art arda gelir; 3.4.1'de bir
 * canlı yayın bildirimi 5 kez yığılmıştı. Aynı başlık + metin + adres [WINDOW_MS] içinde yalnızca bir kez gösterilir.
 */
internal object NotificationDedup {

    const val WINDOW_MS = 12 * 60 * 60 * 1000L
    private const val PREFS = "bildirim_gecmisi"
    private const val KEY = "gorulenler"

    fun key(title: String, body: String, url: String?): String = "$title\n$body\n${url.orEmpty()}"

    /** Aynı içerik her zaman aynı kimliği alır: yarışta iki kopya geçse bile ikincisi ilkinin yerine geçer. */
    fun id(key: String): Int = key.hashCode() and Int.MAX_VALUE

    fun shouldShow(key: String, now: Long, seen: Map<String, Long>): Boolean {
        val last = seen[key] ?: return true
        return now - last !in 0 until WINDOW_MS
    }

    /** Süresi geçenleri atar, bu içeriği ekler. */
    fun remember(seen: Map<String, Long>, key: String, now: Long): Map<String, Long> =
        seen.filterValues { now - it in 0 until WINDOW_MS } + (key to now)

    /**
     * Gösterilmeli mi; gösterilecekse geçmişe yazar. FCM/UnifiedPush mesajları aynı anda farklı iş parçacıklarında
     * gelebildiği için denetim ve yazma tek kilit altında.
     */
    @Synchronized
    fun claim(context: Context, title: String, body: String, url: String?, now: Long = System.currentTimeMillis()): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val seen = decode(prefs.getString(KEY, null))
        val key = digest(key(title, body, url))
        if (!shouldShow(key, now, seen)) return false
        prefs.edit().putString(KEY, encode(remember(seen, key, now))).commit()
        return true
    }

    /** Geçmişte metnin kendisi değil kısa özeti saklanır. */
    private fun digest(key: String): String = Integer.toHexString(key.hashCode()) + ":" + key.length

    private fun decode(json: String?): Map<String, Long> {
        if (json.isNullOrBlank()) return emptyMap()
        return try {
            val obj = JSONObject(json)
            obj.keys().asSequence().associateWith { obj.optLong(it) }
        } catch (exception: Exception) {
            emptyMap()
        }
    }

    private fun encode(seen: Map<String, Long>): String = JSONObject().apply { seen.forEach { (k, v) -> put(k, v) } }.toString()
}
