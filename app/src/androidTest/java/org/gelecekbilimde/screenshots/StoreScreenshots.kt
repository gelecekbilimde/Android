package org.gelecekbilimde.screenshots

import android.content.Intent
import android.util.Log
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.gelecekbilimde.notification.NotificationPreferences
import org.gelecekbilimde.ui.activitys.MainActivity
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.regex.Pattern

/**
 * Mağaza (F-Droid / Play) ekran görüntüleri. Normal E2E çalışmasında atlanır; yalnızca
 * "Store Screenshots" iş akışı `screenshots=true` argümanıyla çalıştırır. Bir ekran gelmezse o
 * görüntü atlanır, diğerleri çekilir. Görüntüler uygulamanın harici dosyalar klasörüne yazılır ve
 * iş akışı onları store-screenshots dalına gönderir.
 */
@RunWith(AndroidJUnit4::class)
class StoreScreenshots {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)
    private val context = instrumentation.targetContext
    private val outDir = File(context.getExternalFilesDir(null), "screenshots").apply { mkdirs() }
    private var index = 0

    @Test
    fun takeStoreScreenshots() {
        assumeTrue("Yalnızca Store Screenshots iş akışında çalışır", InstrumentationRegistry.getArguments().getString("screenshots") == "true")
        NotificationPreferences.save(context, newArticles = false, newVideos = false, liveStreams = false)
        val scenario = ActivityScenario.launch<MainActivity>(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        wait(id("bottomNavigationView"), 30_000)
        settle()

        // Makaleler ve yazı okuyucu
        step("makaleler") {
            tab("articleFragment")
            // Site yavaş yanıt verebilir: yazılar gelene kadar birkaç kez bekle, gerekirse sekmeyi yeniden aç.
            var loaded = false
            var tries = 0
            while (!loaded && tries++ < 3) {
                loaded = device.wait(Until.hasObject(By.res(Pattern.compile(".*:id/article_list")).hasChild(By.clickable(true))), NETWORK)
                if (!loaded) { tab("feedFragment"); tab("articleFragment") }
            }
            settle(5_000)
            shot()
        }
        step("yazi") {
            val list = wait(id("article_list"))
            (list.children.firstOrNull { it.isClickable } ?: list.children.first()).click()
            wait(id("article_title"), NETWORK)
            settle(6_000)
            shot()
            device.findObject(id("toc_button"))?.let {
                it.click(); settle(1_500); shot(); device.pressBack(); settle()
            }
            backToMain()
        }

        // Bilim Akışı, bilimsel yayınlar ve okuma sayfası
        step("akis") {
            tab("feedFragment")
            wait(id("title"), NETWORK)
            // Mağaza için Türkçe yazılar (Gelecek Bilimde, Evrim Ağacı, Bilim ve Teknik …).
            device.findObject(By.text("Makale"))?.click()
            wait(id("title"), NETWORK)
            settle(4_000)
            shot()
            device.findObject(By.text("Tümü"))?.click(); settle()
        }
        step("yayinlar") {
            device.findObject(By.text("Bilimsel Yayın"))?.click()
            wait(id("title"), NETWORK)
            settle(3_000)
            shot()
            // Okuma sayfası için bir arXiv yayını (özet, alan etiketi ve "İndir ve oku" görünsün).
            var paper = device.findObject(By.textContains("· arXiv ·"))
            var scrolls = 0
            while (paper == null && scrolls++ < 6) {
                device.findObject(id("feed_list"))?.scroll(Direction.DOWN, 0.8f)
                settle(500)
                paper = device.findObject(By.textContains("· arXiv ·"))
            }
            (paper ?: device.findObject(id("title"))).click()
            wait(id("feed_item_screen"))
            settle(2_000)
            shot()
            backToMain()
            device.findObject(By.text("Tümü"))?.click(); settle()
        }
        step("filtreler") {
            wait(id("filter_button")).click()
            settle(1_000)
            shot()
            device.pressBack(); settle()
        }

        // Videolar
        step("videolar") {
            tab("videosFregment")
            device.wait(Until.hasObject(By.res(Pattern.compile(".*:id/article_list")).hasChild(By.clickable(true))), NETWORK)
            settle(4_000)
            shot()
            // Video sayfası emülatörde oynatıcıyı çizemiyor (siyah); mağaza için yalnızca liste.
        }

        // Podcast
        step("podcast") {
            tab("podcastFragment")
            wait(id("episode_title"), NETWORK)
            settle(3_000)
            shot()
            device.findObject(id("episode_title")).click()
            wait(id("podcast_name"))
            settle(3_000)
            shot()
            // Sonraki ekranlarda mini oynatıcı görünmesin.
            device.findObject(id("play_pause"))?.click()
            settle(500)
            backToMain()
            device.findObject(id("mini_close"))?.click()
        }

        // Ayarlar ve DergiPark
        step("ayarlar") {
            tab("feedFragment")
            wait(id("settings_button")).click()
            wait(id("settings_screen"))
            settle(1_000)
            shot()
            device.findObject(id("settings_list")).scroll(Direction.DOWN, 1f)
            settle(1_000)
            shot()
            device.findObject(id("settings_list")).scroll(Direction.UP, 1f)
            wait(id("setting_dergipark")).click()
            settle(1_500)
            shot()
            device.pressBack(); settle()
            backToMain()
        }

        // Hakkında
        step("hakkinda") {
            wait(id("about_button")).click()
            wait(id("volunteer_button"))
            settle(2_000)
            shot()
            device.pressBack(); settle()
        }
        scenario.close()
        Log.i(TAG, "${index} ekran görüntüsü: ${outDir.absolutePath}")
    }

    private fun step(name: String, block: () -> Unit) {
        backToMain()
        runCatching(block).onFailure { Log.w(TAG, "Atlandı: $name — ${it.message}") }
    }

    /** Ana ekrana (gezinme çubuğu görünene kadar) geri döner; açık sayfa ve pencereleri kapatır. */
    private fun backToMain() {
        var tries = 0
        while (!device.hasObject(id("bottomNavigationView")) && tries++ < 5) {
            device.pressBack()
            settle(500)
        }
    }

    private fun shot() {
        index++
        val file = File(outDir, "%02d.png".format(index))
        device.takeScreenshot(file)
        Log.i(TAG, "Kaydedildi: ${file.name}")
    }

    private fun tab(menuId: String) {
        wait(id(menuId)).click()
        settle()
    }

    private fun settle(extra: Long = 800) {
        device.wait(Until.gone(id("progressAnimationView")), NETWORK)
        device.waitForIdle()
        Thread.sleep(extra)
    }

    private fun id(name: String): BySelector = By.res(Pattern.compile(".*:id/$name"))

    private fun wait(selector: BySelector, timeout: Long = 15_000): UiObject2 =
        device.wait(Until.findObject(selector), timeout) ?: throw AssertionError("Bulunamadı: $selector")

    private companion object {
        const val TAG = "StoreScreenshots"
        const val NETWORK = 45_000L
    }
}
