package org.gelecekbilimde.theme

import android.app.Activity
import android.app.Application
import android.os.Build
import android.os.Bundle
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import org.gelecekbilimde.R

/**
 * Uygulama tüm Android sürümlerinde kenardan kenara çizilir (Android 15+'ta zorunlu,
 * API 36'yı hedefleyince çıkma seçeneği yok sayılıyor). Durum ve gezinme çubukları saydamdır.
 *
 * Varsayılan olarak her ekranın içerik görünümüne sistem çubukları, çentik ve klavye kadar iç boşluk
 * verilir. Boşluğu kendisi yöneten ekranlar (ör. alt gezinme çubuğu olan ana ekran) [HandlesOwnInsets]
 * arayüzünü uygular.
 */
object EdgeToEdgeInsets : Application.ActivityLifecycleCallbacks {

    /** Sistem çubuğu boşluklarını kendisi uygulayan etkinlikler. */
    interface HandlesOwnInsets

    val types = WindowInsetsCompat.Type.systemBars() or
        WindowInsetsCompat.Type.displayCutout() or
        WindowInsetsCompat.Type.ime()

    fun register(app: Application) = app.registerActivityLifecycleCallbacks(this)

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
        if (activity is ComponentActivity && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // Google'ın önerdiği yol (Play Console uyarısı, #67): saydam çubuklar, simge renkleri açık/koyu
            // temaya göre. Android 10+ ile sınırlı: Android 6'da (API 23) enableEdgeToEdge'in pencere
            // ayarları erişilebilirlik ağacının sekme geçişlerinde tazelenmemesine yol açtı (E2E Hakkında
            // testleri, API 23). Uyarının konusu Android 15+; eski sürümlerde önceki, denenmiş yol kalır.
            activity.enableEdgeToEdge()
        } else {
            WindowCompat.setDecorFitsSystemWindows(activity.window, false)
        }
    }

    override fun onActivityStarted(activity: Activity) {
        if (activity is HandlesOwnInsets) return
        val content = activity.findViewById<View>(android.R.id.content) ?: return
        if (content.getTag(R.id.gb_edge_to_edge) == true) return
        content.setTag(R.id.gb_edge_to_edge, true)
        ViewCompat.setOnApplyWindowInsetsListener(content) { view, insets ->
            val bars = insets.getInsets(types)
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            WindowInsetsCompat.CONSUMED
        }
        ViewCompat.requestApplyInsets(content)
    }

    override fun onActivityResumed(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivityStopped(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit

}
