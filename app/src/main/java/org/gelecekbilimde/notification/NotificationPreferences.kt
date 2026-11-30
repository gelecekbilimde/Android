package org.gelecekbilimde.notification

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.gelecekbilimde.R

/**
 * Bildirim tercihleri (sitedeki yeni yazılar, YouTube yeni videolar, Kick ve YouTube canlı yayınlar). Seçimler cihazda saklanır
 * ve [PushProvider] üzerinden konu aboneliklerine yansıtılır:
 * - play sürümü: Firebase Cloud Messaging konuları
 * - fdroid sürümü: UnifiedPush (Sunup, ntfy, NextPush…) + backend aboneliği
 */
object NotificationPreferences {

    const val TOPIC_NEW_VIDEO = "youtube-yeni-video"
    const val TOPIC_LIVE_STREAM = "youtube-canli-yayin"
    const val TOPIC_KICK_LIVE_STREAM = "kick-canli-yayin"
    const val TOPIC_NEW_ARTICLE = "yeni-makale"

    private const val SITE_URL_PREFIX = "https://gelecekbilimde.net/"

    /** Bildirime tıklanınca açılmasına izin verilen adresler. */
    private val ALLOWED_URL_PREFIXES = listOf(
        "https://www.youtube.com/",
        "https://kick.com/",
        SITE_URL_PREFIX
    )

    private const val PREFS = "notification_preferences"
    private const val KEY_HAS_CHOSEN = "has_chosen"
    private const val KEY_NEW_VIDEOS = "new_videos"
    private const val KEY_LIVE_STREAMS = "live_streams"
    private const val KEY_NEW_ARTICLES = "new_articles"
    private const val PERMISSION_REQUEST_CODE = 1000

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun hasChosen(context: Context): Boolean = prefs(context).getBoolean(KEY_HAS_CHOSEN, false)
    fun newVideos(context: Context): Boolean = prefs(context).getBoolean(KEY_NEW_VIDEOS, true)
    fun liveStreams(context: Context): Boolean = prefs(context).getBoolean(KEY_LIVE_STREAMS, true)

    /**
     * Yeni yazı bildirimi sonradan eklendi. Daha önce seçim yapmış ve en az bir bildirimi açık olan
     * kullanıcılarda varsayılan olarak açık; bildirimleri tümden kapatmış olanlarda kapalı.
     */
    fun newArticles(context: Context): Boolean {
        val p = prefs(context)
        val default = !hasChosen(context) || newVideos(context) || liveStreams(context)
        return p.getBoolean(KEY_NEW_ARTICLES, default)
    }

    fun save(context: Context, newArticles: Boolean, newVideos: Boolean, liveStreams: Boolean) {
        prefs(context).edit()
            .putBoolean(KEY_HAS_CHOSEN, true)
            .putBoolean(KEY_NEW_ARTICLES, newArticles)
            .putBoolean(KEY_NEW_VIDEOS, newVideos)
            .putBoolean(KEY_LIVE_STREAMS, liveStreams)
            .apply()
        syncTopics(context)
    }

    /**
     * Konu → abone olunsun mu? "Canlı yayınlar" tercihi hem Kick hem YouTube yayınlarını kapsar; böylece
     * daha önce seçim yapmış kullanıcılar da Kick bildirimlerini otomatik alır.
     */
    fun topics(context: Context): Map<String, Boolean> = mapOf(
        TOPIC_NEW_ARTICLE to newArticles(context),
        TOPIC_NEW_VIDEO to newVideos(context),
        TOPIC_LIVE_STREAM to liveStreams(context),
        TOPIC_KICK_LIVE_STREAM to liveStreams(context)
    )

    fun wantsAnyNotification(context: Context): Boolean =
        hasChosen(context) && topics(context).values.any { it }

    /** Kayıtlı tercihleri aboneliklere uygular. Token/uç nokta yenilenince de çağrılır. */
    fun syncTopics(context: Context) {
        if (!hasChosen(context)) return
        PushProvider.sync(context.applicationContext, topics(context))
    }

    /** Bildirimdeki adres YouTube videosu, Kick yayını ya da sitedeki bir yazıysa true. */
    fun isOpenableUrl(url: String?): Boolean =
        url != null && ALLOWED_URL_PREFIXES.any { url.startsWith(it) }

    /** gelecekbilimde.net'teki bir yazının adresi mi? */
    fun isArticleUrl(url: String?): Boolean = url != null && url.startsWith(SITE_URL_PREFIX)

    /**
     * Tercih penceresini gösterir. [isOnboarding] true ise "Şimdi değil" seçeneği
     * bildirimleri kapatır; değilse pencere mevcut ayarlarla açılır.
     */
    fun showDialog(activity: AppCompatActivity, isOnboarding: Boolean) {
        val checked = booleanArrayOf(newArticles(activity), newVideos(activity), liveStreams(activity))
        val builder = MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.notification_dialog_title)
            .setMultiChoiceItems(
                arrayOf(
                    activity.getString(R.string.notification_new_articles),
                    activity.getString(R.string.notification_new_videos),
                    activity.getString(R.string.notification_live_streams)
                ),
                checked
            ) { _, which, isChecked -> checked[which] = isChecked }
            .setCancelable(!isOnboarding)
            .setPositiveButton(R.string.notification_dialog_save) { _, _ ->
                save(activity, checked[0], checked[1], checked[2])
                if (checked.any { it }) {
                    requestPermission(activity)
                    // fdroid: dağıtıcı seçimi/kaydı burada yapılır (play'de ek işlem yok).
                    PushProvider.onNotificationsEnabled(activity)
                }
            }

        if (isOnboarding) {
            builder.setNegativeButton(R.string.notification_dialog_not_now) { _, _ ->
                save(activity, newArticles = false, newVideos = false, liveStreams = false)
            }
        } else {
            builder.setNegativeButton(android.R.string.cancel, null)
        }
        builder.show()
    }

    private fun requestPermission(activity: AppCompatActivity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                activity,
                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                PERMISSION_REQUEST_CODE
            )
        }
    }
}
