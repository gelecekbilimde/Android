package org.gelecekbilimde.data.feed

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/**
 * Akıştan "sonra oku" için kaydedilen içerikler (Kaydedilenler > Akış). En yeni başta.
 * Cihazda saklanır; Yedekle / Otomatik yedekle ve Android'in otomatik yedeği bu dosyayı da içerir.
 */
object ReadingList {

    const val PREFS = "okuma_listesi"
    private const val KEY = "items"
    private val gson = Gson()
    private val listType = object : TypeToken<List<FeedItem>>() {}.type

    fun encode(items: List<FeedItem>): String = gson.toJson(items)

    fun decode(json: String?): List<FeedItem> =
        json?.let { runCatching { gson.fromJson<List<FeedItem>>(it, listType) }.getOrNull() }.orEmpty()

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
