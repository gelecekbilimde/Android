package org.gelecekbilimde.notification

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 3.4.1'de görülen hata: aynı canlı yayın bildirimi bir cihaza 5 kez geldi ve 5 ayrı bildirim olarak yığıldı
 * (aynı cihaza bağlı eski UnifiedPush uç noktaları ya da sunucunun tekrar göndermesi). Aynı içerik bir kez gösterilmeli.
 */
class NotificationDedupTest {

    private val hour = 60 * 60 * 1000L
    private val live = NotificationDedup.key("Şimdi canlı yayındayız!", "Evren Hiç Bu Kadar Yakın Olmamıştı!", "https://youtu.be/abc")

    @Test
    fun ayni_bildirim_tekrar_gelince_gosterilmez() {
        var seen = emptyMap<String, Long>()
        assertTrue(NotificationDedup.shouldShow(live, 0, seen))
        seen = NotificationDedup.remember(seen, live, 0)
        repeat(4) { assertFalse("${it + 2}. kopya gösterildi", NotificationDedup.shouldShow(live, 1000L * it, seen)) }
    }

    @Test
    fun farkli_icerik_gosterilir() {
        val seen = NotificationDedup.remember(emptyMap(), live, 0)
        val other = NotificationDedup.key("Yeni video", "Kara delikler", "https://youtu.be/xyz")
        assertTrue(NotificationDedup.shouldShow(other, 1000, seen))
    }

    @Test
    fun sure_gecince_ayni_icerik_yine_gosterilir_ve_eski_kayitlar_silinir() {
        val seen = NotificationDedup.remember(emptyMap(), live, 0)
        val later = NotificationDedup.WINDOW_MS + hour
        assertTrue(NotificationDedup.shouldShow(live, later, seen))
        val other = NotificationDedup.key("a", "b", null)
        assertEquals(setOf(other), NotificationDedup.remember(seen, other, later).keys)
    }

    @Test
    fun ayni_icerik_ayni_bildirim_kimligini_kullanir() {
        // Yarış durumunda iki kopya da geçse bile ikincisi yeni bildirim açmaz, ilkinin yerine geçer.
        val again = NotificationDedup.key("Şimdi canlı yayındayız!", "Evren Hiç Bu Kadar Yakın Olmamıştı!", "https://youtu.be/abc")
        assertEquals(NotificationDedup.id(live), NotificationDedup.id(again))
        assertTrue(NotificationDedup.id(live) >= 0)
    }
}
