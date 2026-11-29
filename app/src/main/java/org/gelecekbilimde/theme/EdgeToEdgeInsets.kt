package org.gelecekbilimde.theme

import android.app.Activity
import android.app.Application
import android.os.Build
import android.os.Bundle
import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/**
 * Android 15+ uygulamaları kenardan kenara çizer; Android 16'yı (API 36) hedefleyince
 * bundan çıkma seçeneği (windowOptOutEdgeToEdgeEnforcement) yok sayılır.
 * İçeriğin durum çubuğu, gezinme çubuğu, kamera çentiği ve klavye altında kalmaması için
 * her ekranın içerik görünümüne sistem çubukları kadar iç boşluk verilir.
 */
object EdgeToEdgeInsets : Application.ActivityLifecycleCallbacks {

    private val types = WindowInsetsCompat.Type.systemBars() or
        WindowInsetsCompat.Type.displayCutout() or
        WindowInsetsCompat.Type.ime()

    fun register(app: Application) {
        if (Build.VERSION.SDK_INT >= 35) app.registerActivityLifecycleCallbacks(this)
    }

    override fun onActivityPostCreated(activity: Activity, savedInstanceState: Bundle?) {
        val content = activity.findViewById<View>(android.R.id.content) ?: return
        ViewCompat.setOnApplyWindowInsetsListener(content) { view, insets ->
            val bars = insets.getInsets(types)
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            WindowInsetsCompat.CONSUMED
        }
        ViewCompat.requestApplyInsets(content)
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityStarted(activity: Activity) = Unit
    override fun onActivityResumed(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivityStopped(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}
