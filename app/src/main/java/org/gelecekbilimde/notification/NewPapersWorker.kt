package org.gelecekbilimde.notification

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.gelecekbilimde.R
import org.gelecekbilimde.data.feed.FeedItem
import org.gelecekbilimde.data.rss.ArxivFields
import org.gelecekbilimde.data.rss.RssFeedRepository
import org.gelecekbilimde.data.rss.RssItems
import org.gelecekbilimde.data.rss.RssParser
import org.gelecekbilimde.ui.activitys.MainActivity
import org.gelecekbilimde.ui.activitys.feed.FeedItemActivity
import java.util.concurrent.TimeUnit

/**
 * Bilimsel yayın kaynaklarında (arXiv, Nature, bioRxiv, medRxiv…) seçilen konularda yeni yayın var mı diye
 * günde birkaç kez bakar ve bildirim gösterir. Sunucu gerekmez; kaynakların açık akışlarını kullanır.
 * İlk denetim yalnızca mevcut yayınları "görüldü" sayar, bildirim göndermez.
 */
class NewPapersWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val context = applicationContext
        if (!ArxivFields.notify(context)) return@withContext Result.success()
        val wantedSources = ArxivFields.notifySources(context)
        val wantedTopics = ArxivFields.notifyTopics(context)
        val sources = ArxivFields.paperSources(context).filter { wantedSources.isEmpty() || it.name in wantedSources }
        val client = OkHttpClient.Builder().callTimeout(30, TimeUnit.SECONDS).build()
        val results = sources.map { source -> runCatching { fetch(client, context, source) } }
        if (results.isNotEmpty() && results.all { it.isFailure }) return@withContext Result.retry()
        val items = results.flatMap { it.getOrDefault(emptyList()) }
        // Görüldü listesi konu süzgecinden önce güncellenir; konu sonradan değişirse eski yayınlar bildirilmez.
        val fresh = newItems(context, items)
            .filter { it.notice == null && (wantedTopics.isEmpty() || it.category in wantedTopics) }
        if (fresh.isNotEmpty()) {
            // Kişisel akış modeli varsa en uygun yayın başa alınır ("Günün yayınları").
            val ranked = runCatching { org.gelecekbilimde.data.interest.InterestModel(context).rank(fresh) { null } }.getOrDefault(emptyList())
            show(context, fresh, ranked)
        }
        Result.success()
    }

    private fun fetch(client: OkHttpClient, context: Context, source: org.gelecekbilimde.data.rss.RssSource): List<FeedItem> {
        val url = if (source.categoryFromSource) ArxivFields.feedUrl(context) else source.url
        val request = Request.Builder().url(url).header("User-Agent", RssFeedRepository.USER_AGENT).build()
        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw java.io.IOException("HTTP ${response.code}")
            val entries = if (source.categoryFromSource) {
                ArxivFields.pick(RssParser.parse(response.body!!.byteStream(), ArxivFields.MAX_PARSE), 25)
            } else {
                RssParser.parse(response.body!!.byteStream(), 25)
            }
            entries.map { RssItems.toItem(source, it) }
        }
    }

    companion object {
        /** Ayrı bildirim kanalı: kullanıcı yeni yayın bildirimlerini telefon ayarlarından ayrıca yönetebilir. */
        fun createChannel(context: Context) {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                manager.createNotificationChannel(
                    android.app.NotificationChannel(CHANNEL_ID, "Yeni bilimsel yayınlar", NotificationManager.IMPORTANCE_DEFAULT)
                        .apply { description = "Seçtiğin kaynak ve konulardaki yeni yayınlar; günün yayınları özeti" }
                )
            }
        }

        private const val WORK_NAME = "new-papers"
        private const val SEED_WORK_NAME = "new-papers-seed"
        private const val CHANNEL_ID = "new-papers"
        private const val NOTIFICATION_ID = 4107
        private const val MAX_SEEN = 1000

        /** Bildirim açık ve alan seçiliyse 6 saatte bir denetler; değilse denetimi durdurur. */
        fun sync(context: Context) {
            val manager = WorkManager.getInstance(context)
            if (!ArxivFields.notify(context)) {
                manager.cancelUniqueWork(WORK_NAME)
                return
            }
            val request = PeriodicWorkRequestBuilder<NewPapersWorker>(6, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            manager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
            // Açılır açılmaz bir denetim: mevcut yayınlar "görüldü" sayılır, böylece ilk düzenli denetim
            // (6 saat içinde) yeni çıkanları bildirebilir. Görüldü listesi zaten varsa yeni yayınları bildirir.
            val now = OneTimeWorkRequestBuilder<NewPapersWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            manager.enqueueUniqueWork(SEED_WORK_NAME, ExistingWorkPolicy.KEEP, now)
        }

        /** Daha önce görülmemiş yayınlar. İlk çağrıda (liste boşken) hepsini görüldü sayar ve boş döner. */
        fun newItems(context: Context, items: List<FeedItem>): List<FeedItem> {
            val prefs = ArxivFields.prefs(context)
            val seen = prefs.getString(ArxivFields.KEY_SEEN, null)?.split('\n')?.filter { it.isNotEmpty() }
            val ids = items.map { it.paperInfo ?: it.url }
            val known = seen?.toHashSet()
            val fresh = if (known == null) emptyList() else items.filter { (it.paperInfo ?: it.url) !in known }
            val updated = (ids + seen.orEmpty()).distinct().take(MAX_SEEN)
            prefs.edit().putString(ArxivFields.KEY_SEEN, updated.joinToString("\n")).apply()
            return fresh
        }

        fun show(context: Context, items: List<FeedItem>, ranked: List<FeedItem> = emptyList()) {
            createChannel(context)
            val digest = PaperDigest.build(items, ranked)
            val intent = (digest.open?.let { FeedItemActivity.intent(context, it) }
                ?: Intent(context, MainActivity::class.java).putExtra("open_feed", true))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val pending = PendingIntent.getActivity(
                context, NOTIFICATION_ID, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(NotificationDisplay.SMALL_ICON)
                .setColor(androidx.core.content.ContextCompat.getColor(context, R.color.gb_green))
                .setContentTitle(digest.title)
                .setContentText(digest.text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(digest.bigText))
                .setAutoCancel(true)
                .setContentIntent(pending)
                .build()
            try {
                (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(NOTIFICATION_ID, notification)
            } catch (_: SecurityException) {
                // Android 13+: bildirim izni verilmemiş.
            }
        }
    }
}
