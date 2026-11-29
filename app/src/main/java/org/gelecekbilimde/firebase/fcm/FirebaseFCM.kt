package org.gelecekbilimde.firebase.fcm

import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.util.Log
import androidx.annotation.DrawableRes
import androidx.annotation.Keep
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import org.gelecekbilimde.data.model.Channel
import org.gelecekbilimde.data.model.PushNotification

@Keep
class FirebaseFCM {

    private var pushNotificationConfig = PushNotification()

    companion object {
        private var mInstance: FirebaseFCM? = null

        val instance: FirebaseFCM
            get() {
                if (mInstance == null) {
                    mInstance = FirebaseFCM()
                }
                return mInstance as FirebaseFCM
            }
    }

    fun initializePushNotification(
        activity: Activity,
        @DrawableRes smallIcon: Int,
        channelList: List<Channel>
    ) {
        try {
            FirebaseApp.initializeApp(activity.applicationContext)
            // Bildirim izni artık açılışta değil, kullanıcı YouTube bildirimlerini
            // seçtiğinde isteniyor (NotificationPreferences).
            channelList.forEach {
                createNotificationChannel(activity.applicationContext, it.id, it.name)
            }
            this.pushNotificationConfig = PushNotification(
                smallIcon = smallIcon,
                channelList = channelList
            )
        } catch (e: Exception) {
            Log.i(TAG, e.message.toString())
        }
    }

    fun getNotificationConfig(): PushNotification {
        return this.pushNotificationConfig
    }

    fun subscribeToTopic(topic: String) {
        FirebaseMessaging.getInstance().subscribeToTopic(topic)
    }

    fun removeFCMTopic(topic: String) {
        FirebaseMessaging.getInstance().unsubscribeFromTopic(topic)
    }

    private fun createNotificationChannel(context: Context, channelId: String, channelName: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(
                NotificationChannel(
                    channelId,
                    channelName,
                    NotificationManager.IMPORTANCE_DEFAULT
                )
            )
        }
    }
}