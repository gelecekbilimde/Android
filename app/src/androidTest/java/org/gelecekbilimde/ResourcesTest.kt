package org.gelecekbilimde

import android.view.LayoutInflater
import android.widget.FrameLayout
import androidx.appcompat.view.ContextThemeWrapper
import androidx.core.content.ContextCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Uygulamadaki tüm simgeler ve ekran düzenleri cihazda gerçekten açılabiliyor mu?
 * 3.1.0'daki çökme (Android'in okuyamadığı vektör yolları) bu testte yakalanır.
 * Bir simge ya da düzen burada düşerse düzeltme kaynağın kendisinde yapılır; test gevşetilmez.
 */
@RunWith(AndroidJUnit4::class)
class ResourcesTest {

    private val context = ContextThemeWrapper(
        InstrumentationRegistry.getInstrumentation().targetContext, R.style.Theme_GelecekBilimde
    )

    @Test
    fun tum_simgeler_acilir() {
        val failures = R.drawable::class.java.fields.mapNotNull { field ->
            val id = field.getInt(null)
            runCatching { ContextCompat.getDrawable(context, id) }
                .exceptionOrNull()?.let { "${field.name}: ${it.message}" }
        }
        assertTrue("Açılamayan simgeler:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun tum_ekran_duzenleri_acilir() {
        val inflater = LayoutInflater.from(context)
        val parent = FrameLayout(context)
        val failures = mutableListOf<String>()
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            for (field in R.layout::class.java.fields) {
                // NavHostFragment içerir; yalnızca etkinlik içinde açılabilir (ScreensE2ETest kapsar).
                if (field.name in NEEDS_ACTIVITY) continue
                runCatching { inflater.inflate(field.getInt(null), parent, false) }
                    .exceptionOrNull()?.let { failures += "${field.name}: ${it.cause?.message ?: it.message}" }
            }
        }
        assertTrue("Açılamayan düzenler:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    private companion object {
        val NEEDS_ACTIVITY = setOf("activity_main")
    }
}
