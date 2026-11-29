package org.gelecekbilimde

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import dagger.hilt.android.HiltAndroidApp

/**
 *
 * @author ferhatozcelik
 * @since 2023-04-02
 */

@HiltAndroidApp
class App: Application() {

    override fun onCreate() {
        super.onCreate()
        // Uygulama, cihaz dili ne olursa olsun Türkçe gösterilir (kütüphane ve sistem metinleri dahil).
        if (AppCompatDelegate.getApplicationLocales().toLanguageTags() != "tr") {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("tr"))
        }
    }
}
