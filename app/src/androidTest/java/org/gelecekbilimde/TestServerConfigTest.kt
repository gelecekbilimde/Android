package org.gelecekbilimde

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Test sürümü (GB Test, debug) bildirimleri test sunucusundan alır: denemeler gerçek kullanıcılara bildirim
 * göndermesin, test bildirimleri de canlı uygulamaya gelmesin. E2E testleri debug derlemesinde koşar.
 */
@RunWith(AndroidJUnit4::class)
class TestServerConfigTest {

    @Test
    fun test_surumu_test_bildirim_sunucusunu_ve_onekli_konulari_kullanir() {
        assertTrue("Test sürümü test sunucusuna kayıt olmalı: ${BuildConfig.PUSH_API_BASE_URL}",
            BuildConfig.PUSH_API_BASE_URL.startsWith("https://gelecekbilimde-push-test."))
        assertEquals("Test sürümünün FCM konuları önekli olmalı", "test-", BuildConfig.FCM_TOPIC_PREFIX)
    }
}
