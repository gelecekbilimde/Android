package org.gelecekbilimde

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.gelecekbilimde.notification.InstallationId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.xmlpull.v1.XmlPullParser

/** Bildirim kaydındaki kurulum kimliği: kalıcı, sunucunun kabul ettiği biçimde ve yedeğe girmiyor. */
@RunWith(AndroidJUnit4::class)
class InstallationIdTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun kurulum_kimligi_kalici_ve_sunucunun_bicimine_uygun() {
        val first = InstallationId.get(context)
        assertEquals("Kimlik her çağrıda aynı olmalı", first, InstallationId.get(context))
        // push-worker isValidInstallation ile aynı kural.
        assertTrue("Biçim: $first", Regex("^[A-Za-z0-9-]{8,64}$").matches(first))
    }

    @Test
    fun kurulum_kimligi_yedege_girmez() {
        // Başka telefona taşınırsa iki cihaz aynı kimliği paylaşır ve biri bildirim almaz.
        for (res in listOf(R.xml.backup_rules, R.xml.data_extraction_rules)) {
            val parser = context.resources.getXml(res)
            while (parser.next() != XmlPullParser.END_DOCUMENT) {
                if (parser.eventType == XmlPullParser.START_TAG && parser.name == "include") {
                    assertFalse("kurulum.xml yedeğe girmemeli", parser.getAttributeValue(null, "path") == "kurulum.xml")
                }
            }
        }
    }
}
