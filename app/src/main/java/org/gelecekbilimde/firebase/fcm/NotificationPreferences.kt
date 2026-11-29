package org.gelecekbilimde.firebase.fcm

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.firebase.messaging.FirebaseMessaging
import org.gelecekbilimde.R

/**
 * Bildirim tercihleri (YouTube yeni videolar, Kick ve YouTube canlı yayınlar). Seçimler cihazda saklanır ve FCM konu
 * aboneliklerine yansıtılır; backend bu konulara bildirim gönderir.
 */
object NotificationPreferences {

    const val TOPIC_NEW_VIDEO = "youtube-yeni-video"
    const val TOPIC_LIVE_STREAM = "youtube-canli-yayin"
    const val TOPIC_KICK_LIVE_STREAM = "kick-canli-yayin"

    /** Bildirime tıklanınca açılmasına izin verilen adresler. */
    private val ALLOWED_URL_PREFIXES = listOf(
        "https://www.youtube.com/",
        "https://kick.com/"
    )

    private const val PREFS = "notification_preferences"
    private const val KEY_HAS_CHOSEN = "has_chosen"
    private const val KEY_NEW_VIDEOS = "new_videos"
    private const val KEY_LIVE_STREAMS = "live_streams"
    private const val PERMISSION_REQUEST_CODE = 1000

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun hasChosen(context: Context): Boolean = prefs(context).getBoolean(KEY_HAS_CHOSEN, false)
    fun newVideos(context: Context): Boolean = prefs(context).getBoolean(KEY_NEW_VIDEOS, true)
    fun liveStreams(context: Context): Boolean = prefs(context).getBoolean(KEY_LIVE_STREAMS, true)

    fun save(context: Context, newVideos: Boolean, liveStreams: Boolean) {
        prefs(context).edit()
            .putBoolean(KEY_HAS_CHOSEN, true)
            .putBoolean(KEY_NEW_VIDEOS, newVideos)
            .putBoolean(KEY_LIVE_STREAMS, liveStreams)
            .apply()
        syncTopics(context)
    }

    /** Kayıtlı tercihleri FCM konu aboneliklerine uygular. Token yenilenince de çağrılır. */
    fun syncTopics(context: Context) {
        if (!hasChosen(context)) return
        setSubscription(TOPIC_NEW_VIDEO, newVideos(context))
        // "Canlı yayınlar" tercihi hem Kick hem YouTube yayınlarını kapsar; böylece
        // daha önce seçim yapmış kullanıcılar da Kick bildirimlerini otomatik alır.
        setSubscription(TOPIC_LIVE_STREAM, liveStreams(context))
        setSubscription(TOPIC_KICK_LIVE_STREAM, liveStreams(context))
    }

    /** Bildirimdeki adres YouTube videosu ya da Kick yayınıysa true. */
    fun isOpenableUrl(url: String?): Boolean =
        url != null && ALLOWED_URL_PREFIXES.any { url.startsWith(it) }

    /**
     * Tercih penceresini gösterir. [isOnboarding] true ise "Şimdi değil" seçeneği
     * bildirimleri kapatır; değilse pencere mevcut ayarlarla açılır.
     */
    fun showDialog(activity: AppCompatActivity, isOnboarding: Boolean) {
        val checked = booleanArrayOf(newVideos(activity), liveStreams(activity))
        val builder = MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.notification_dialog_title)
            .setMultiChoiceItems(
                arrayOf(
                    activity.getString(R.string.notification_new_videos),
                    activity.getString(R.string.notification_live_streams)
                ),
                checked
            ) { _, which, isChecked -> checked[which] = isChecked }
            .setCancelable(!isOnboarding)
            .setPositiveButton(R.string.notification_dialog_save) { _, _ ->
                save(activity, checked[0], checked[1])
                if (checked[0] || checked[1]) {
                    requestPermission(activity)
                }
            }

        if (isOnboarding) {
            builder.setNegativeButton(R.string.notification_dialog_not_now) { _, _ ->
                save(activity, newVideos = false, liveStreams = false)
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

    private fun setSubscription(topic: String, enabled: Boolean) {
        val messaging = FirebaseMessaging.getInstance()
        val task = if (enabled) messaging.subscribeToTopic(topic) else messaging.unsubscribeFromTopic(topic)
        task.addOnFailureListener { Log.w(TAG, "Topic $topic update failed", it) }
    }
}
