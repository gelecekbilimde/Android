package org.gelecekbilimde

import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.gelecekbilimde.notification.NotificationDisplay
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 3.4.1'de görülen hata: aynı canlı yayın bildirimi 5 kez gelince durum çubuğunda 5 ayrı bildirim yığıldı.
 * Aynı başlık/metin/adresle gelen bildirim bir kez görünmeli.
 */
@RunWith(AndroidJUnit4::class)
class NotificationDuplicateTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val title = "Şimdi canlı yayındayız! (test ${System.nanoTime()})"

    @Before
    fun setUp() {
        if (Build.VERSION.SDK_INT >= 33) {
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, "android.permission.POST_NOTIFICATIONS")
        }
        manager.cancelAll()
    }

    @After
    fun tearDown() = manager.cancelAll()

    @Test
    fun ayni_bildirim_bes_kez_gelince_tek_bildirim_gorunur() {
        repeat(5) { NotificationDisplay.show(context, title, "Evren Hiç Bu Kadar Yakın Olmamıştı!", "https://gelecekbilimde.net") }
        instrumentation.waitForIdleSync()
        Thread.sleep(500)
        val shown = manager.activeNotifications.count { it.notification.extras.getString("android.title") == title }
        assertEquals("Aynı bildirim $shown kez gösterildi", 1, shown)
    }
}
