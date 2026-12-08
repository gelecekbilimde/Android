package org.gelecekbilimde.notification

import android.content.Context
import android.util.Log
import org.gelecekbilimde.BuildConfig
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * UnifiedPush uç noktasını cihazda saklar ve Gelecek Bilimde backend'ine
 * (`/api/v1/push/unifiedpush`) konu tercihleriyle birlikte kaydeder.
 */
internal object UnifiedPushBackend {

    private const val TAG = "UnifiedPushBackend"
    private const val PREFS = "unifiedpush"
    private const val KEY_ENDPOINT = "endpoint"
    private const val KEY_P256DH = "p256dh"
    private const val KEY_AUTH = "auth"
    private const val PATH = "api/v1/push/unifiedpush"

    private val executor = Executors.newSingleThreadExecutor()

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun baseUrl(): String? {
        val configured = BuildConfig.PUSH_API_BASE_URL.trim().ifEmpty { BuildConfig.FEED_API_BASE_URL.trim() }
        if (configured.isEmpty()) return null
        return if (configured.endsWith("/")) configured else "$configured/"
    }

    /** Yeni uç noktayı kaydeder; değiştiyse eskisini backend'den siler. */
    fun saveEndpoint(context: Context, endpoint: String, p256dh: String, auth: String) {
        val previous = prefs(context).getString(KEY_ENDPOINT, null)
        prefs(context).edit()
            .putString(KEY_ENDPOINT, endpoint)
            .putString(KEY_P256DH, p256dh)
            .putString(KEY_AUTH, auth)
            .apply()
        if (previous != null && previous != endpoint) {
            executor.execute { delete(previous) }
        }
    }

    /** Dağıtıcı kaydı sildiğinde: yerel kaydı temizle ve backend'den sil. */
    fun clearEndpoint(context: Context) {
        val previous = prefs(context).getString(KEY_ENDPOINT, null) ?: return
        prefs(context).edit().clear().apply()
        executor.execute { delete(previous) }
    }

    /** Seçili konuları backend'e gönderir; hiçbiri seçili değilse abonelik silinir. */
    fun upload(context: Context, topics: Map<String, Boolean>) {
        val prefs = prefs(context)
        val endpoint = prefs.getString(KEY_ENDPOINT, null) ?: return
        val p256dh = prefs.getString(KEY_P256DH, null) ?: return
        val auth = prefs.getString(KEY_AUTH, null) ?: return
        val enabled = topics.filterValues { it }.keys
        executor.execute {
            val body = JSONObject()
                .put("endpoint", endpoint)
                .put("p256dh", p256dh)
                .put("auth", auth)
                .put("topics", JSONArray(enabled.toList()))
                // Sunucu aynı kurulumun eski uç noktasını siler: cihaz başına tek kayıt (aynı bildirim bir kez gelir).
                .put("installation", InstallationId.get(context))
            request("POST", PATH, body)
        }
    }

    /** Sunucunun VAPID anahtarı (alınamazsa null; kayıt VAPID'siz yapılır). Ağ çağrısıdır, ana thread'de çağırmayın. */
    fun fetchVapidKey(): String? {
        val response = request("GET", "$PATH/vapid-key", null) ?: return null
        return try {
            // SuccessResponse: {"isSuccess": true, "result": {"publicKey": "..."}}
            JSONObject(response).optJSONObject("result")?.optString("publicKey")?.takeIf { it.isNotBlank() }
        } catch (exception: Exception) {
            Log.w(TAG, "VAPID key response could not be parsed", exception)
            null
        }
    }

    private fun delete(endpoint: String) {
        request("DELETE", PATH, JSONObject().put("endpoint", endpoint))
    }

    private fun request(method: String, path: String, body: JSONObject?): String? {
        val base = baseUrl() ?: run {
            Log.w(TAG, "PUSH_API_BASE_URL / FEED_API_BASE_URL is not configured, skipping UnifiedPush backend call")
            return null
        }
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(base + path).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 15_000
                readTimeout = 15_000
                setRequestProperty("Accept", "application/json")
                if (body != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                }
            }
            val code = connection.responseCode
            if (code !in 200..299) {
                Log.w(TAG, "$method $path failed with HTTP $code")
                null
            } else {
                connection.inputStream.bufferedReader().use { it.readText() }
            }
        } catch (exception: Exception) {
            Log.w(TAG, "$method $path failed", exception)
            null
        } finally {
            connection?.disconnect()
        }
    }
}
