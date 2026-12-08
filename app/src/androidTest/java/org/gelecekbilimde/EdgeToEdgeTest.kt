package org.gelecekbilimde

import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.gelecekbilimde.ui.activitys.settings.SettingsActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Uçtan uca ekran (#67, enableEdgeToEdge): pencere sistem çubuklarının arkasına kadar çizilir, içerik ise
 * durum ve gezinme çubuğu kadar iç boşlukla başlar; hiçbir şey çubukların altında kalmaz.
 */
@RunWith(AndroidJUnit4::class)
class EdgeToEdgeTest {

    @Test
    fun ekran_kenardan_kenara_cizilir_icerik_cubuklarin_altinda_kalmaz() {
        ActivityScenario.launch(SettingsActivity::class.java).use { scenario ->
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { activity ->
                val content = activity.findViewById<View>(android.R.id.content)
                val insets = ViewCompat.getRootWindowInsets(content)!!.getInsets(WindowInsetsCompat.Type.systemBars())
                assertTrue("Durum çubuğu yüksekliği alınamadı", insets.top > 0)
                val location = IntArray(2).also { content.getLocationOnScreen(it) }
                assertEquals("İçerik görünümü ekranın en üstünden (durum çubuğunun arkasından) başlamalı", 0, location[1])
                assertTrue("Üst boşluk ${content.paddingTop} < durum çubuğu ${insets.top}", content.paddingTop >= insets.top)
                assertTrue("Alt boşluk ${content.paddingBottom} < gezinme çubuğu ${insets.bottom}", content.paddingBottom >= insets.bottom)
            }
        }
    }
}
