package org.gelecekbilimde.notification

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.gelecekbilimde.BuildConfig
import org.gelecekbilimde.R
import org.unifiedpush.android.connector.UnifiedPush
import java.util.concurrent.Executors

/**
 * F-Droid sürümü: bildirimler Google servisleri olmadan gelir. İki kip vardır:
 * - Bildirim servisi (PUSH_API_BASE_URL) veya backend (FEED_API_BASE_URL) tanımlıysa UnifiedPush: kullanıcı cihazına bir dağıtıcı
 *   (Sunup, ntfy, NextPush…) kurar; uygulama ona kaydolur ve uç noktayı backend'e bildirir.
 * - Tanımlı değilse sunucusuz kip: [UpdateCheckWorker] 15 dakikada bir YouTube RSS ve Kick'i kontrol eder.
 * (play sürümünde aynı adlı nesne FCM kullanır.)
 */
object PushProvider {

    private const val TAG = "PushProvider"
    private const val SUNUP_URL = "https://f-droid.org/packages/org.unifiedpush.distributor.sunup/"
    private val executor = Executors.newSingleThreadExecutor()

    /** Backend yoksa UnifiedPush'a kayıt edilecek bir sunucu da yoktur; cihaz kendisi kontrol eder. */
    private val usesUnifiedPush: Boolean
        get() = BuildConfig.PUSH_API_BASE_URL.isNotBlank() || BuildConfig.FEED_API_BASE_URL.isNotBlank()

    /** Daha önce bir dağıtıcı seçildiyse kaydı tazeler (uç nokta değişmiş olabilir). Soru sormaz. */
    fun initialize(activity: Activity) {
        val context = activity.applicationContext
        if (!usesUnifiedPush) {
            // Sunucu yokken UnifiedPush'a bildirim gönderen kimse yoktur; eski sürümden kalan
            // (Sunup/ntfy listesinde boş duran) kaydı temizle.
            if (UnifiedPush.getAckDistributor(context) != null || UnifiedPush.getSavedDistributor(context) != null) {
                runCatching { UnifiedPush.unregister(context) }
            }
            if (NotificationPreferences.wantsAnyNotification(context)) UpdateCheckWorker.schedule(context)
            return
        }
        if (!NotificationPreferences.wantsAnyNotification(context)) return
        if (UnifiedPush.getAckDistributor(context) != null) {
            register(context)
        } else {
            // Dağıtıcı yok (Sunup/ntfy kurulu değil): periyodik kontrolle devam et.
            UpdateCheckWorker.schedule(context)
        }
    }

    fun sync(context: Context, topics: Map<String, Boolean>) {
        if (!usesUnifiedPush) {
            if (topics.values.any { it }) UpdateCheckWorker.schedule(context) else UpdateCheckWorker.cancel(context)
            return
        }
        if (topics.values.none { it }) {
            // Tüm bildirimler kapatıldı: backend aboneliğini ve dağıtıcı kaydını sil.
            UnifiedPushBackend.upload(context, topics)
            if (UnifiedPush.getAckDistributor(context) != null) {
                UnifiedPush.unregister(context)
            }
            return
        }
        UnifiedPushBackend.upload(context, topics)
    }

    /** Kullanıcı bildirimleri açtığında: dağıtıcı seç (gerekirse sor) ve kaydol. */
    fun onNotificationsEnabled(activity: Activity) {
        if (!usesUnifiedPush) {
            UpdateCheckWorker.schedule(activity.applicationContext)
            return
        }
        UnifiedPush.tryUseCurrentOrDefaultDistributor(activity) { success ->
            if (success) {
                register(activity.applicationContext)
            } else {
                chooseDistributor(activity)
            }
        }
    }

    private fun chooseDistributor(activity: Activity) {
        if (activity.isFinishing) return
        // Dağıtıcı seçilene kadar bildirimler yine de gelsin: periyodik kontrol yedek olarak çalışır.
        UpdateCheckWorker.schedule(activity.applicationContext)
        val distributors = UnifiedPush.getDistributors(activity)
        when {
            distributors.isEmpty() -> showInstallDistributorDialog(activity)
            distributors.size == 1 -> useDistributor(activity, distributors.first())
            else -> {
                val labels = distributors.map { appLabel(activity.packageManager, it) }.toTypedArray()
                MaterialAlertDialogBuilder(activity)
                    .setTitle(R.string.unifiedpush_choose_distributor)
                    .setItems(labels) { _, which -> useDistributor(activity, distributors[which]) }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
            }
        }
    }

    private fun useDistributor(activity: Activity, distributor: String) {
        UnifiedPush.saveDistributor(activity, distributor)
        register(activity.applicationContext)
    }

    private fun showInstallDistributorDialog(activity: Activity) {
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.unifiedpush_no_distributor_title)
            .setMessage(R.string.unifiedpush_no_distributor_message)
            .setPositiveButton(R.string.unifiedpush_install_sunup) { _, _ ->
                try {
                    activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(SUNUP_URL)))
                } catch (exception: ActivityNotFoundException) {
                    Log.w(TAG, "No app can open $SUNUP_URL", exception)
                }
            }
            .setNegativeButton(R.string.notification_dialog_not_now, null)
            .show()
    }

    private fun register(context: Context) {
        executor.execute {
            val vapid = UnifiedPushBackend.fetchVapidKey()
            val message = context.getString(R.string.app_name)
            try {
                UnifiedPush.register(context, messageForDistributor = message, vapid = vapid)
            } catch (exception: Exception) {
                // Geçersiz VAPID anahtarı vb.: VAPID'siz dene.
                Log.w(TAG, "Registration with VAPID failed, retrying without it", exception)
                UnifiedPush.register(context, messageForDistributor = message)
            }
        }
    }

    private fun appLabel(packageManager: PackageManager, packageName: String): String = try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0)).toString()
    } catch (exception: PackageManager.NameNotFoundException) {
        packageName
    }
}
