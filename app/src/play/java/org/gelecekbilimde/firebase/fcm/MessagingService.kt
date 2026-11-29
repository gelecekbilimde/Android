package org.gelecekbilimde.firebase.fcm

import android.util.Log
import androidx.annotation.Keep
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import org.gelecekbilimde.firebase.analytics.Analytics
import org.gelecekbilimde.notification.NotificationDisplay
import org.gelecekbilimde.notification.NotificationPreferences

private const val TAG = "FCMService"

@Keep
class MessagingService : FirebaseMessagingService() {

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        val notification = remoteMessage.notification ?: return
        val title = notification.title
        val body = notification.body
        if (title.isNullOrEmpty() || body.isNullOrEmpty()) return

        Analytics(this).sendEventAnalytics("push_notification", "push_notification_received")
        NotificationDisplay.show(this, title, body, remoteMessage.data["url"])
    }

    override fun onNewToken(token: String) {
        Log.d(TAG, "FCM token refreshed")
        // Token yenilenince konu aboneliklerini tekrar uygula.
        NotificationPreferences.syncTopics(applicationContext)
    }
}
