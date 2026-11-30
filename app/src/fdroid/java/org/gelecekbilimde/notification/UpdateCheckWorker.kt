package org.gelecekbilimde.notification

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.gelecekbilimde.data.rss.RssFeedRepository
import org.gelecekbilimde.data.rss.RssParser
import org.gelecekbilimde.data.rss.RssSources
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Sunucusuz bildirim kipi (F-Droid, backend adresi yokken): 15 dakikada bir
 * - gelecekbilimde.net'te yeni yazı var mı,
 * - YouTube kanal RSS akışında yeni video var mı,
 * - Kick kanalı canlı yayında mı
 * diye bakar ve kullanıcının tercihlerine göre bildirim gösterir.
 */
class UpdateCheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val context = applicationContext
        if (!NotificationPreferences.wantsAnyNotification(context)) return@withContext Result.success()
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        if (NotificationPreferences.newArticles(context)) {
            runCatching { checkArticles(context, prefs) }.onFailure { Log.w(TAG, "Article check failed", it) }
        }
        if (NotificationPreferences.newVideos(context)) {
            runCatching { checkYoutube(context, prefs) }.onFailure { Log.w(TAG, "YouTube check failed", it) }
        }
        if (NotificationPreferences.liveStreams(context)) {
            runCatching { checkKick(context, prefs) }.onFailure { Log.w(TAG, "Kick check failed", it) }
        }
        Result.success()
    }

    private fun checkYoutube(context: Context, prefs: android.content.SharedPreferences) {
        val entries = get(RssSources.YOUTUBE_FEED_URL) { RssParser.parse(it) }.filter { it.videoId != null }
        val newest = entries.firstOrNull() ?: return
        val lastSeen = prefs.getString(KEY_LAST_VIDEO, null)
        prefs.edit().putString(KEY_LAST_VIDEO, newest.videoId).apply()
        if (lastSeen == null) return // İlk çalıştırma: eski videolar için bildirim gösterme.

        entries.takeWhile { it.videoId != lastSeen }.take(MAX_VIDEO_NOTIFICATIONS).reversed().forEach { video ->
            NotificationDisplay.show(
                context,
                "Yeni Video Yayınlandı!",
                video.title,
                "https://www.youtube.com/watch?v=${video.videoId}"
            )
        }
    }

    private fun checkArticles(context: Context, prefs: android.content.SharedPreferences) {
        val posts = get(ARTICLES_URL) { org.json.JSONArray(it.bufferedReader().readText()) }
        val items = (0 until posts.length()).mapNotNull { posts.optJSONObject(it) }
            .map { Triple(it.optInt("id"), it.optString("link"), it.optJSONObject("title")?.optString("rendered").orEmpty()) }
            .filter { it.first > 0 && NotificationPreferences.isArticleUrl(it.second) }
        val newest = items.firstOrNull() ?: return
        val lastSeen = prefs.getInt(KEY_LAST_ARTICLE, -1)
        prefs.edit().putInt(KEY_LAST_ARTICLE, newest.first).apply()
        if (lastSeen == -1) return // İlk çalıştırma: eski yazılar için bildirim gösterme.

        items.takeWhile { it.first != lastSeen }.take(MAX_VIDEO_NOTIFICATIONS).reversed().forEach { (_, link, title) ->
            val text = androidx.core.text.HtmlCompat.fromHtml(title, androidx.core.text.HtmlCompat.FROM_HTML_MODE_LEGACY).toString()
            NotificationDisplay.show(context, "Yeni yazı yayımlandı", text.ifBlank { "Gelecek Bilimde" }, link)
        }
    }

    private fun checkKick(context: Context, prefs: android.content.SharedPreferences) {
        val json = get("https://kick.com/api/v2/channels/$KICK_CHANNEL") { JSONObject(it.bufferedReader().readText()) }
        val livestream = json.optJSONObject("livestream")
        val isLive = livestream != null && livestream.optBoolean("is_live", true)
        val streamId = livestream?.opt("id")?.toString()
        val lastNotified = prefs.getString(KEY_LAST_KICK, null)
        val initialized = prefs.getBoolean(KEY_KICK_INITIALIZED, false)
        prefs.edit().putBoolean(KEY_KICK_INITIALIZED, true).apply()

        if (!isLive || streamId == null || streamId == lastNotified) return
        prefs.edit().putString(KEY_LAST_KICK, streamId).apply()
        // İlk kontrolde zaten süren yayın için bildirim gösterme.
        if (!initialized) return

        val title = livestream?.optString("session_title")
            ?.takeIf { it.isNotBlank() }
            ?: "Gelecek Bilimde şimdi Kick'te canlı yayında."
        NotificationDisplay.show(context, "Şimdi Kick'te canlı yayındayız!", title, "https://kick.com/$KICK_CHANNEL")
    }

    private fun <T> get(url: String, read: (java.io.InputStream) -> T): T {
        val request = Request.Builder().url(url)
            .header("User-Agent", RssFeedRepository.USER_AGENT)
            .header("Accept", "application/json, application/xml;q=0.9, */*;q=0.8")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw java.io.IOException("$url: HTTP ${response.code}")
            return read(response.body?.byteStream() ?: throw java.io.IOException("$url: empty body"))
        }
    }

    companion object {
        private const val TAG = "UpdateCheckWorker"
        private const val WORK_NAME = "gelecekbilimde-update-check"
        private const val PREFS = "update_check"
        private const val KEY_LAST_VIDEO = "last_video_id"
        private const val KEY_LAST_ARTICLE = "last_article_id"
        private const val ARTICLES_URL =
            "https://gelecekbilimde.net/wp-json/wp/v2/posts?per_page=10&status=publish&_fields=id,link,title"
        private const val KEY_LAST_KICK = "last_kick_stream_id"
        private const val KEY_KICK_INITIALIZED = "kick_initialized"
        private const val KICK_CHANNEL = "gelecekbilimde"
        private const val MAX_VIDEO_NOTIFICATIONS = 3

        private val client = OkHttpClient.Builder()
            .callTimeout(30, TimeUnit.SECONDS)
            .build()

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(WORK_NAME)
        }
    }
}
