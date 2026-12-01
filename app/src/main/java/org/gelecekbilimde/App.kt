package org.gelecekbilimde

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import dagger.hilt.android.HiltAndroidApp
import org.gelecekbilimde.theme.EdgeToEdgeInsets
import org.gelecekbilimde.theme.ThemePreferences

/**
 *
 * @author ferhatozcelik
 * @since 2023-04-02
 */

@HiltAndroidApp
class App: Application() {

    override fun onCreate() {
        super.onCreate()
        // Çökmeler yalnızca cihazda kaydedilir (Ayarlar > Hata günlüğü); hiçbir şey gönderilmez.
        org.gelecekbilimde.data.crash.CrashLog.install(this)
        // Uygulama, cihaz dili ne olursa olsun Türkçe gösterilir (kütüphane ve sistem metinleri dahil).
        if (AppCompatDelegate.getApplicationLocales().toLanguageTags() != "tr") {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("tr"))
        }
        // Açık / koyu tema ve Material You renkleri
        ThemePreferences.apply(this)
        // Android 15+ kenardan kenara: içerik sistem çubuklarının altında kalmasın
        EdgeToEdgeInsets.register(this)
        // Yeni bilimsel yayın bildirimi açıksa denetimi sürdür.
        runCatching { org.gelecekbilimde.notification.NewPapersWorker.sync(this) }
        // Otomatik yedek açıksa günlük yedeği sürdür.
        runCatching { org.gelecekbilimde.data.backup.AutoBackup.schedule(this) }
    }
}
