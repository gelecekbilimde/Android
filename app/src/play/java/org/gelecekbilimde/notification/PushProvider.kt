package org.gelecekbilimde.notification

import android.app.Activity
import org.gelecekbilimde.BuildConfig
import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import org.gelecekbilimde.util.GeneralUtil

/**
 * Google Play sürümü: bildirimler Firebase Cloud Messaging konuları üzerinden gelir.
 * (fdroid sürümünde aynı adlı nesne UnifiedPush kullanır.)
 */
object PushProvider {

    private const val TAG = "PushProvider"

    fun initialize(activity: Activity) {
        if (GeneralUtil().isGooglePlayServicesAvailable(activity)) {
            FirebaseApp.initializeApp(activity.applicationContext)
        }
    }

    fun sync(context: Context, topics: Map<String, Boolean>) {
        val messaging = try {
            FirebaseMessaging.getInstance()
        } catch (exception: IllegalStateException) {
            Log.w(TAG, "Firebase is not initialized", exception)
            return
        }
        topics.forEach { (name, enabled) ->
            // Test sürümünde "test-" önekli konular (test sunucusu); sürümde önek yok.
            val topic = BuildConfig.FCM_TOPIC_PREFIX + name
            val task = if (enabled) messaging.subscribeToTopic(topic) else messaging.unsubscribeFromTopic(topic)
            task.addOnFailureListener { Log.w(TAG, "Topic $topic update failed", it) }
        }
    }

    fun onNotificationsEnabled(activity: Activity) = Unit
}
