package org.gelecekbilimde.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import org.gelecekbilimde.R
import org.gelecekbilimde.ui.activitys.videoplayer.VideoPlayer

/**
 * Gelen bildirimi (FCM ya da UnifiedPush fark etmeksizin) gösterir. Tıklanınca YouTube videosunu,
 * sitedeki yazıyı ya da Kick yayınını; adres yoksa uygulamayı açar.
 */
object NotificationDisplay {

    /** Durum çubuğu simgesi: saydam arka planlı, tek renk logo (Android yalnızca saydamlığını kullanır). */
    val SMALL_ICON = R.drawable.ic_stat_gb

    private const val CHANNEL_ID = "1"
    private const val CHANNEL_NAME = "General"

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
    }

    fun show(context: Context, title: String, body: String, url: String?) {
        // Aynı bildirim (ör. aynı canlı yayın) tekrar gelirse yeniden gösterilmez.
        if (!NotificationDedup.claim(context, title, body, url)) return
        createChannel(context)
        val youtubeId = VideoPlayer.youtubeIdOf(url)
        val intent = if (youtubeId != null) {
            // YouTube videoları uygulamanın kendi oynatıcısında açılır.
            Intent(context, VideoPlayer::class.java).putExtra(VideoPlayer.EXTRA_YOUTUBE_ID, youtubeId)
        } else if (NotificationPreferences.isArticleUrl(url)) {
            // Yazılar uygulamanın içinde açılır (MainActivity → Custom Tabs).
            Intent(context, org.gelecekbilimde.ui.activitys.MainActivity::class.java)
                .putExtra("url", url)
                .putExtra("title", body)
        } else if (url != null && NotificationPreferences.isOpenableUrl(url)) {
            Intent(Intent.ACTION_VIEW, Uri.parse(url))
        } else {
            context.packageManager.getLaunchIntentForPackage(context.packageName)
        } ?: return
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

        val notificationId = NotificationDedup.id(NotificationDedup.key(title, body, url))
        val pendingIntent = PendingIntent.getActivity(
            context, notificationId, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(SMALL_ICON)
            .setColor(ContextCompat.getColor(context, R.color.gb_green))
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))
            .setContentIntent(pendingIntent)
            .build()

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        try {
            manager.notify(notificationId, notification)
        } catch (exception: SecurityException) {
            // Android 13+: bildirim izni verilmemiş.
        }
    }
}
