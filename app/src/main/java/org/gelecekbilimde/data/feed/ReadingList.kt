package org.gelecekbilimde.data.feed

import android.content.Context
import android.util.Log
import com.google.gson.Gson

/**
 * Akıştan "sonra oku" için kaydedilen içerikler (Kaydedilenler > Akış). En yeni başta.
 * Cihazda saklanır; Yedekle / Otomatik yedekle ve Android'in otomatik yedeği bu dosyayı da içerir.
 */
object ReadingList {

    const val PREFS = "okuma_listesi"
    private const val KEY = "items"
    private val gson = Gson()

    fun encode(items: List<FeedItem>): String = gson.toJson(items.toTypedArray())

    /**
     * Dizi sınıfıyla okunur: Kotlin List'i için TypeToken (List<? extends FeedItem>) Android 6'da
     * okunamıyordu ve kaydedilenler boş görünüyordu.
     */
    fun decode(json: String?): List<FeedItem> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching { gson.fromJson(json, Array<FeedItem>::class.java)?.toList().orEmpty() }
            .onFailure { runCatching { Log.w("GelecekBilimde", "Okuma listesi okunamadı", it) } }
            .getOrDefault(emptyList())
    }

    fun contains(items: List<FeedItem>, item: FeedItem): Boolean = items.any { it.url == item.url }

    /** Kayıtlı değilse başa ekler, kayıtlıysa kaldırır. */
    fun toggled(items: List<FeedItem>, item: FeedItem): List<FeedItem> =
        if (contains(items, item)) items.filterNot { it.url == item.url } else listOf(item) + items

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun all(context: Context): List<FeedItem> = decode(prefs(context).getString(KEY, null))

    fun isSaved(context: Context, item: FeedItem): Boolean = contains(all(context), item)

    /** Kaydeder ya da kaldırır; yeni durum (kayıtlı mı) döner. */
    @Synchronized
    fun toggle(context: Context, item: FeedItem): Boolean {
        val updated = toggled(all(context), item)
        prefs(context).edit().putString(KEY, encode(updated)).apply()
        return contains(updated, item)
    }
}
