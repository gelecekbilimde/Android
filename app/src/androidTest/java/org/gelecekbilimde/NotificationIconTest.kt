package org.gelecekbilimde

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.core.content.ContextCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.gelecekbilimde.notification.NotificationDisplay
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 3.4.0'da görülen hata: bildirim çubuğunda logo yerine düz beyaz bir yuvarlak görünüyordu. Android küçük bildirim
 * simgesinin yalnızca saydamlığını kullanır; arka planı dolu renkli bir resim beyaz bir leke olur.
 * Küçük simge saydam arka planlı ve tek renk (beyaz) olmalı.
 */
@RunWith(AndroidJUnit4::class)
class NotificationIconTest {

    @Test
    fun bildirim_kucuk_simgesi_saydam_ve_tek_renk() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val drawable = ContextCompat.getDrawable(context, NotificationDisplay.SMALL_ICON)!!
        val size = 96
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        drawable.setBounds(0, 0, size, size)
        drawable.draw(Canvas(bitmap))
        val pixels = IntArray(size * size).also { bitmap.getPixels(it, 0, size, 0, 0, size, size) }
        val transparent = pixels.count { Color.alpha(it) < 16 }
        val opaque = pixels.filter { Color.alpha(it) > 200 }
        assertTrue("Simgede saydam alan çok az ($transparent / ${pixels.size}): durum çubuğunda dolu leke olur",
            transparent > pixels.size / 2)
        assertTrue("Simge boş", opaque.isNotEmpty())
        val colored = opaque.count { Color.red(it) < 200 || Color.green(it) < 200 || Color.blue(it) < 200 }
        assertTrue("Simgede renkli pikseller var ($colored): küçük simge tek renk (beyaz) olmalı", colored < opaque.size / 20)
    }
}
