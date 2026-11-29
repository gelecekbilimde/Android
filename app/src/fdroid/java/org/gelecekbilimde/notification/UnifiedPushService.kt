package org.gelecekbilimde.notification

import android.util.Log
import org.json.JSONObject
import org.unifiedpush.android.connector.FailedReason
import org.unifiedpush.android.connector.PushService
import org.unifiedpush.android.connector.data.PushEndpoint
import org.unifiedpush.android.connector.data.PushMessage

/** UnifiedPush dağıtıcısından gelen olayları alır (yeni uç nokta, bildirim, kayıt silme). */
class UnifiedPushService : PushService() {

    override fun onNewEndpoint(endpoint: PushEndpoint, instance: String) {
        val keys = endpoint.pubKeySet
        if (keys == null) {
            // Web Push şifrelemesi için cihaz anahtarları gerekli.
            Log.w(TAG, "Endpoint without Web Push keys, ignoring")
            return
        }
        UnifiedPushBackend.saveEndpoint(this, endpoint.url, keys.pubKey, keys.auth)
        NotificationPreferences.syncTopics(this)
        // Anlık bildirim kanalı hazır: yedek periyodik kontrole gerek yok.
        UpdateCheckWorker.cancel(this)
    }

    override fun onMessage(message: PushMessage, instance: String) {
        if (!message.decrypted) {
            Log.w(TAG, "Ignoring message that could not be decrypted")
            return
        }
        try {
            val json = JSONObject(String(message.content, Charsets.UTF_8))
            val title = json.optString("title")
            val body = json.optString("message")
            if (title.isBlank() || body.isBlank()) return
            NotificationDisplay.show(this, title, body, json.optString("url").ifBlank { null })
        } catch (exception: Exception) {
            Log.w(TAG, "Invalid push message", exception)
        }
    }

    override fun onRegistrationFailed(reason: FailedReason, instance: String) {
        Log.w(TAG, "UnifiedPush registration failed: $reason")
        // Anlık kanal kurulamadı: bildirimler periyodik kontrolle gelmeye devam etsin.
        if (NotificationPreferences.wantsAnyNotification(this)) UpdateCheckWorker.schedule(this)
    }

    override fun onUnregistered(instance: String) {
        UnifiedPushBackend.clearEndpoint(this)
        if (NotificationPreferences.wantsAnyNotification(this)) UpdateCheckWorker.schedule(this)
    }

    private companion object {
        const val TAG = "UnifiedPushService"
    }
}
