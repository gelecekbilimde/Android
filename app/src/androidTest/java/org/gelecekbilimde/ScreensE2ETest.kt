package org.gelecekbilimde

import android.content.Intent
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
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.regex.Pattern

/**
 * Uçtan uca ekran testleri: uygulamayı gerçek cihazda/emülatörde açar ve her ekrana gerçek
 * dokunuşlarla gider. Bir ekran açılırken uygulama çökerse ya da beklenen görünüm gelmezse test düşer.
 *
 * ÖNEMLİ: Bu testler uygulamanın beklenen davranışını tanımlar. Bir hata düzeltilirken testler
 * gevşetilmez ya da değiştirilmez; düzeltme uygulama kodunda yapılır. Test yalnızca davranış
 * bilerek değiştirildiğinde (ör. yeni tasarım) güncellenir.
 *
 * Ağ gerektiren adımlar (yazı ayrıntısı, podcast bölümü) içerik gelmezse atlanır (Assume), düşmez.
 */
@RunWith(AndroidJUnit4::class)
class ScreensE2ETest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)
    private val context = instrumentation.targetContext
    private val pkg = context.packageName
    private lateinit var scenario: ActivityScenario<MainActivity>

    @Before
    fun launch() {
        // İlk açılıştaki bildirim tercihi penceresi testleri engellemesin.
        NotificationPreferences.save(context, newArticles = false, newVideos = false, liveStreams = false)
        scenario = ActivityScenario.launch(
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        waitFor(id("bottomNavigationView"), "Ana ekran açılmadı")
        waitForLoadingToFinish()
    }

    @After
    fun close() {
        scenario.close()
    }

    // ------------------------------------------------------------------ sekmeler

    @Test
    fun makaleler_sekmesi_acilir() {
        openTab("articleFragment")
        waitFor(id("article_list"), "Makaleler listesi görünmedi")
        waitFor(id("about_button"), "Hakkında (i) düğmesi görünmedi")
    }

    @Test
    fun akis_sekmesi_acilir() {
        openTab("feedFragment")
        waitFor(id("feed_list"), "Akış listesi görünmedi")
        waitFor(id("about_button"), "Hakkında (i) düğmesi görünmedi")
    }

    @Test
    fun akis_kartlari_yuklenir() {
        openTab("feedFragment")
        waitFor(id("feed_list"), "Akış listesi görünmedi")
        val loaded = device.wait(Until.hasObject(id("title")), 45_000L)
        assumeTrue("Akış yüklenemedi (ağ)", loaded)
        // Her kartta konu satırı, kaynak satırı ve paylaş düğmesi var.
        waitFor(id("meta"), "Akış kartında konu satırı yok")
        waitFor(id("source"), "Akış kartında kaynak satırı yok")
        waitFor(id("share"), "Akış kartında paylaş düğmesi yok")
        // Özetlerde dergi künyesi ("Nature, Published online: …; doi:…") kalmaz.
        val summaries = device.findObjects(id("summary")).mapNotNull { it.text }
        assertEquals("Özette yayın künyesi kaldı: $summaries", false, summaries.any { it.contains("Published online:") })
    }

    @Test
    fun akis_ogesi_okuma_sayfasinda_acilir() {
        openTab("feedFragment")
        waitFor(id("feed_list"), "Akış listesi görünmedi")
        // Haberler okuma sayfasında açılır (videolar doğrudan oynatıcıda).
        waitFor(By.text("Haber"), "Haber filtresi yok").click()
        val loaded = device.wait(Until.hasObject(id("title")), 45_000L)
        assumeTrue("Akış yüklenemedi (ağ)", loaded)
        val title = waitFor(id("title"), "Akış kartı yok").text
        device.findObject(id("title")).click()
        waitFor(id("feed_item_screen"), "Okuma sayfası açılmadı")
        assertEquals("Okuma sayfasında başlık farklı", title, waitFor(id("title"), "Okuma sayfasında başlık yok").text)
        waitFor(id("source"), "Okuma sayfasında kaynak satırı yok")
        // Tepki düğmeleri ve altta kaynağa giden düğme (sayfa uzun olabilir; sonuna kadar kaydır).
        var scrolls = 0
        while (!device.hasObject(id("read_button")) && scrolls++ < 8) {
            device.findObject(id("feed_item_screen")).scroll(Direction.DOWN, 1f)
        }
        waitFor(id("zotero_button"), "Zotero düğmesi yok")
        waitFor(id("more_button"), "Daha fazla böyle düğmesi yok")
        waitFor(id("less_button"), "Daha az böyle düğmesi yok")
        waitFor(id("read_button"), "Kaynağında oku düğmesi yok")
        device.pressBack()
        waitFor(id("feed_list"), "Okuma sayfasından akışa dönülemedi")
    }

    @Test
    fun akis_ogesi_sonra_okumak_icin_kaydedilir() {
        // Akıştan açılan bir içerik okuma sayfasında kaydedilir, Kaydedilenler > Akış'ta görünür, yeniden basınca kaldırılır.
        openTab("feedFragment")
        waitFor(id("feed_list"), "Akış listesi görünmedi")
        waitFor(By.text("Haber"), "Haber filtresi yok").click()
        val loaded = device.wait(Until.hasObject(id("title")), 45_000L)
        assumeTrue("Akış yüklenemedi (ağ)", loaded)
        val title = waitFor(id("title"), "Akış kartı yok").text
        device.findObject(id("title")).click()
        waitFor(id("feed_item_screen"), "Okuma sayfası açılmadı")
        val save = waitFor(id("save_button"), "Okuma sayfasında Kaydet düğmesi yok")
        assertEquals("Kaydet", save.contentDescription)
        save.click()
        assertEquals("Kaydedildi", waitFor(id("save_button"), "Kaydet düğmesi kayboldu").contentDescription)
        device.pressBack()
        openTab("markedFragment")
        waitFor(id("marked_feed"), "Kaydedilenler'de Akış sekmesi yok").click()
        val saved = device.wait(Until.findObject(By.text(title)), TIMEOUT)
            ?: throw AssertionError(
                "Kaydedilen içerik Kaydedilenler > Akış'ta görünmedi: \"$title\". Kayıtlı=" +
                    org.gelecekbilimde.data.feed.ReadingList.all(context).map { it.title.take(40) } +
                    " ham=" + context.getSharedPreferences("okuma_listesi", 0).getString("items", null)?.take(200) +
                    " liste=" + device.findObject(id("marked_list"))?.let { "${it.visibleBounds} çocuk=${it.childCount}" } +
                    " boş=" + device.hasObject(id("no_data_view")) +
                    " gerçek=" + runCatching {
                        var state = "?"
                        scenario.onActivity { activity ->
                            val list = activity.findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.marked_list)
                            val empty = activity.findViewById<android.view.View>(R.id.no_data_view)
                            state = "liste görünür=${list?.visibility == android.view.View.VISIBLE} öğe=${list?.adapter?.itemCount} " +
                                "çocuk=${list?.childCount} yükseklik=${list?.height} boş görünür=${empty?.visibility == android.view.View.VISIBLE}"
                        }
                        state
                    }.getOrElse { "hata: $it" } +
                    " Ekran: ${describeScreen()} yazılar=" +
                    device.findObjects(By.text(Pattern.compile(".+"))).joinToString(" | ") { it.text.take(60) }
            )
        saved.click()
        waitFor(id("feed_item_screen"), "Kaydedilenler'den okuma sayfası açılmadı")
        waitFor(id("save_button"), "Kaydet düğmesi yok").click()
        assertEquals("Kaydet", waitFor(id("save_button"), "Kaydet düğmesi kayboldu").contentDescription)
        device.pressBack()
        waitFor(id("marked_feed"), "Kaydedilenler'e dönülemedi")
        assertEquals("Kaldırılan içerik listede kaldı", false, device.wait(Until.hasObject(By.text(title)), 3_000))
    }

    @Test
    fun akis_filtrelerinde_kaynaklar_secilir() {
        openTab("feedFragment")
        waitFor(id("feed_list"), "Akış listesi görünmedi")
        waitFor(id("filter_button"), "Filtreler düğmesi yok").click()
        waitFor(By.textStartsWith("Konu"), "Filtre menüsünde Konu yok")
        waitFor(By.textStartsWith("Dil"), "Filtre menüsünde Dil yok")
        waitFor(By.textStartsWith("Kaynaklar"), "Filtre menüsünde Kaynaklar yok").click()
        waitFor(By.text("Gelecek Bilimde"), "Kaynak listesi açılmadı")
        waitFor(By.text("Evrim Ağacı"), "Kaynak listesinde Evrim Ağacı yok")
        waitFor(By.text("Uygula"), "Kaynak penceresinde Uygula düğmesi yok")
        device.pressBack()
        waitFor(id("feed_list"), "Kaynak penceresinden akışa dönülemedi")
    }

    @Test
    fun indirilenler_sekmesi_ve_pdf_okuyucu_acilir() {
        openTab("feedFragment")
        waitFor(id("feed_list"), "Akış listesi görünmedi")
        // İndirilmiş bir yayın yokken boş durum mesajı görünür (çökmez).
        val chips = waitFor(id("type_chips"), "Tür çipleri yok")
        var chip = device.findObject(id("downloads_chip"))
        var tries = 0
        while (chip == null && tries++ < 6) {
            chips.scroll(Direction.RIGHT, 1f)
            chip = device.findObject(id("downloads_chip"))
        }
        assertNotNull("İndirilenler çipi yok", chip)
        chip!!.click()
        waitFor(id("feed_list"), "İndirilenler açılınca akış kayboldu")

        // PDF okuyucu, uygulamanın indirdiği bir dosyayı sayfa sayfa gösterir.
        val file = java.io.File(org.gelecekbilimde.data.paper.PaperStore.papersDir(context).apply { mkdirs() }, "e2e-test.pdf")
        val document = android.graphics.pdf.PdfDocument()
        val page = document.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(595, 842, 1).create())
        page.canvas.drawText("Gelecek Bilimde", 72f, 96f, android.graphics.Paint().apply { textSize = 24f })
        document.finishPage(page)
        file.outputStream().use { document.writeTo(it) }
        document.close()
        try {
            org.gelecekbilimde.ui.activitys.pdf.PdfViewerActivity.open(context.applicationContext.let {
                // Uygulama bağlamından açarken yeni görev bayrağı gerekir.
                object : android.content.ContextWrapper(it) {
                    override fun startActivity(intent: Intent) = super.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }, file, "Deneme")
            waitFor(id("pdf_pages"), "PDF okuyucu açılmadı")
            waitFor(id("pdf_page"), "PDF sayfası çizilmedi")
            device.pressBack()
        } finally {
            file.delete()
        }
    }

    @Test
    fun sana_gore_ve_kisisel_akis_ayarlari_acilir() {
        openTab("feedFragment")
        waitFor(id("feed_list"), "Akış listesi görünmedi")
        // Model boşken "Sana göre" açıklama gösterir (çökmez).
        waitFor(id("for_you_chip"), "Sana göre çipi yok").click()
        waitFor(id("feed_list"), "Sana göre açılınca akış kayboldu")
        // Filtreler > Ayarlar > Kişisel akış ve Zotero: içe aktarma, dışa aktarma ve model.
        waitFor(id("filter_button"), "Filtreler düğmesi yok").click()
        waitFor(By.textStartsWith("Ayarlar"), "Filtre menüsünde Ayarlar yok").click()
        waitFor(id("settings_screen"), "Ayarlar açılmadı")
        scrollTo(id("setting_personal"), "Ayarlar'da Kişisel akış ve Zotero yok").click()
        waitFor(id("personal_feed_screen"), "Kişisel akış sayfası açılmadı")
        for ((name, message) in listOf(
            "import_button" to "Dosya seç düğmesi yok",
            "export_button" to "Zotero'ya aktar düğmesi yok",
            "model_stats" to "Model durumu yok",
            "reset_button" to "Modeli sıfırla düğmesi yok"
        )) {
            var scrolled = 0
            while (!device.hasObject(id(name)) && scrolled++ < 8) {
                device.findObject(id("personal_feed_screen")).scroll(Direction.DOWN, 0.4f)
            }
            waitFor(id(name), message)
        }
        device.pressBack()
        waitFor(id("settings_screen"), "Kişisel akış sayfasından Ayarlar'a dönülemedi")
        device.pressBack()
        waitFor(id("feed_list"), "Ayarlar'dan akışa dönülemedi")
    }

    @Test
    fun ayarlar_acilir_ve_dergipark_dergileri_secilir() {
        waitFor(id("settings_button"), "Ayarlar (dişli) düğmesi yok").click()
        waitFor(id("settings_screen"), "Ayarlar açılmadı")
        waitFor(id("setting_theme"), "Ayarlar'da Tema yok")
        waitFor(id("setting_colors"), "Ayarlar'da Renkler yok")
        waitFor(id("setting_sources"), "Ayarlar'da Kaynaklar yok")
        // DergiPark dergileri: seçim penceresi ve "Dergi ekle".
        scrollTo(id("setting_dergipark"), "Ayarlar'da DergiPark dergileri yok").click()
        waitFor(By.text("Turkish Journal of Astronomy and Astrophysics"), "DergiPark dergi listesi açılmadı")
        waitFor(By.text("Dergi ekle"), "Dergi ekle düğmesi yok").click()
        waitFor(id("dergipark_input"), "Dergi adresi kutusu yok")
        waitFor(By.text("Vazgeç"), "Vazgeç düğmesi yok").click()
        scrollTo(id("setting_arxiv"), "Ayarlar'da arXiv alanları yok")
        scrollTo(id("setting_paper_notify"), "Ayarlar'da yeni yayın bildirimleri yok")
        scrollTo(id("setting_backup"), "Ayarlar'da Yedekle yok")
        scrollTo(id("setting_auto_backup"), "Ayarlar'da Otomatik yedekle yok")
        scrollTo(id("setting_restore"), "Ayarlar'da Geri yükle yok")
        // Hata günlüğü: kayıt yokken açıklama penceresi açılır.
        scrollTo(id("setting_crash_log"), "Ayarlar'da Hata günlüğü yok").click()
        waitFor(By.textContains("hiçbir şey kendiliğinden gönderilmez"), "Hata günlüğü penceresi açılmadı")
        waitFor(By.text("Tamam"), "Hata günlüğü penceresinde Tamam yok").click()
        scrollTo(id("setting_about"), "Ayarlar'da Uygulama hakkında yok")
        device.pressBack()
        waitFor(id("about_button"), "Ayarlar'dan ana ekrana dönülemedi")
    }

    @Test
    fun videolar_sekmesi_acilir() {
        openTab("videosFregment")
        waitFor(id("article_list"), "Video listesi görünmedi")
    }

    @Test
    fun podcast_sekmesi_acilir_ve_podcast_bilgisini_gosterir() {
        openTab("podcastFragment")
        waitFor(id("episode_list"), "Podcast bölüm listesi görünmedi")
        waitFor(id("feed_title"), "Podcast başlığı görünmedi")
    }

    @Test
    fun kaydedilenler_sekmesi_acilir() {
        openTab("markedFragment")
        val found = device.wait(Until.hasObject(By.res(Pattern.compile(".*:id/(marked_list|no_data_view)"))), TIMEOUT)
        assertAlive()
        assertEquals("Kaydedilenler ekranı görünmedi", true, found)
    }

    // ------------------------------------------------------------------ Hakkında

    @Test
    fun hakkinda_sayfasi_acilir_ve_sosyal_medya_simgeleri_cizilir() {
        // 3.1.0'daki çökme: (i) düğmesine basınca sosyal medya simgeleri şişirilirken uygulama kapanıyordu.
        waitFor(id("about_button"), "Hakkında (i) düğmesi görünmedi").click()
        waitFor(id("volunteer_button"), "Hakkında sayfası açılmadı")
        scrollTo(id("social_chips"), "Sosyal medya bağlantıları görünmedi")
        assertAlive()
        // Hakkında açıkken (i) düğmesi gizlenir.
        assertEquals(false, device.wait(Until.hasObject(id("about_button")), 1_000))
    }

    @Test
    fun hakkinda_sekme_degisince_kapanir_ve_geri_gelmez() {
        // 3.1.2 testinde görülen hata: Hakkında'yı Akış'tan açıp başka sekmeye geçince,
        // Akış'a dönüldüğünde Akış yerine yine Hakkında açılıyordu.
        openTab("feedFragment")
        waitFor(id("about_button"), "Hakkında (i) düğmesi görünmedi").click()
        waitFor(id("volunteer_button"), "Hakkında sayfası açılmadı")
        openTab("videosFregment")
        waitFor(id("article_list"), "Videolar açılmadı")
        openTab("feedFragment")
        if (!device.wait(Until.hasObject(id("feed_list")), TIMEOUT)) {
            throw AssertionError("Akış'a dönünce Akış açılmadı. Ekran: ${describeScreen()}")
        }
        assertEquals("Akış'a dönünce Hakkında yeniden açıldı", false, device.hasObject(id("volunteer_button")))
    }

    @Test
    fun geri_tusu_ana_sekmeye_doner_ve_gezinme_cubugu_eslesir() {
        // Android 17'de görülen hata: geri hareketinden sonra Makaleler görünüyor ama gezinme
        // çubuğunda önceki sekme seçili kalıyor, (i) düğmesi kayboluyordu.
        openTab("podcastFragment")
        waitFor(id("episode_list"), "Podcast açılmadı")
        device.pressBack()
        waitFor(id("article_list"), "Geri gelince Makaleler açılmadı")
        assertEquals("Makaleler sekmesi seçili değil", true, device.wait(Until.hasObject(id("articleFragment").selected(true)), TIMEOUT))
        waitFor(id("about_button"), "Geri gelince (i) düğmesi kayboldu")
        openTab("videosFregment")
        if (!device.wait(Until.hasObject(id("videosFregment").selected(true)), TIMEOUT)) {
            throw AssertionError("Videolar sekmesi seçili değil. Ekran: ${describeScreen()}")
        }
        waitFor(id("article_list"), "Videolar açılmadı")
    }

    @Test
    fun podcast_hata_iletisi_gezinme_cubugunu_kapatmaz() {
        // Android 6 emülatöründe bulunan hata: podcast yüklenemeyince çıkan "Yeniden dene" iletisi
        // ekranın en altına yerleşip gezinme çubuğunu kapatıyor, sekmeden çıkınca da kalıyordu.
        openTab("podcastFragment")
        device.wait(Until.hasObject(id("snackbar_text")), 5_000)
        openTab("videosFregment")
        if (!device.wait(Until.hasObject(id("videosFregment").selected(true)), TIMEOUT)) {
            throw AssertionError("Podcast'ten sonra Videolar'a geçilemedi. Ekran: ${describeScreen()}")
        }
        assertEquals("Podcast hata iletisi başka sekmede de kaldı", false, device.hasObject(id("snackbar_text")))
    }

    @Test
    fun hakkinda_acikken_ayni_sekmeye_dokununca_sekmeye_doner() {
        openTab("feedFragment")
        waitFor(id("about_button"), "Hakkında (i) düğmesi görünmedi").click()
        waitFor(id("volunteer_button"), "Hakkında sayfası açılmadı")
        openTab("feedFragment")
        waitFor(id("feed_list"), "Seçili sekmeye dokununca sekme açılmadı")
    }

    @Test
    fun gonullu_ol_secenekleri_baglanti_olarak_gorunur() {
        waitFor(id("about_button"), "Hakkında (i) düğmesi görünmedi").click()
        waitFor(id("volunteer_button"), "Gönüllü ol düğmesi görünmedi").click()
        waitFor(By.text("birlikte.gelecekbilimde.net"), "Gönüllü platform bağlantısı görünmedi")
        waitFor(By.text("gelecekbilimde.net"), "Başvuru bağlantısının alan adı görünmedi")
        waitFor(By.text(context.getString(R.string.dialog_cancel)), "Vazgeç düğmesi görünmedi").click()
        assertAlive()
    }

    @Test
    fun bizi_destekle_secenekleri_acilir() {
        waitFor(id("about_button"), "Hakkında (i) düğmesi görünmedi").click()
        waitFor(id("donation_card"), "Bizi destekle düğmesi görünmedi").click()
        waitFor(By.text(context.getString(R.string.donate_patreon)), "Patreon seçeneği görünmedi")
        device.pressBack()
        assertAlive()
    }

    @Test
    fun uygulama_hakkinda_sayfasi_acilir() {
        waitFor(id("about_button"), "Hakkında (i) düğmesi görünmedi").click()
        scrollTo(id("developer_card"), "Uygulama Hakkında satırı bulunamadı").click()
        waitFor(id("project_links"), "Uygulama Hakkında sayfası açılmadı")
        waitFor(By.text(context.getString(R.string.app_info_source)), "Kaynak kodu bağlantısı görünmedi")
        // Satır ekran okuyucuya tek parça okunur; metni değil açıklamayı ara.
        scrollTo(By.desc(context.getString(R.string.made_with_love_description)), "Sevgiyle satırı görünmedi")
        device.pressBack()
        assertAlive()
    }

    @Test
    fun arxiv_alanlari_gruplanmis_ve_aranabilir() {
        // Ayarlar > arXiv alanları: gruplar, alan adının yanında kodu, arama ve "N seçili".
        waitFor(id("settings_button"), "Ayarlar (dişli) düğmesi yok").click()
        waitFor(id("settings_screen"), "Ayarlar açılmadı")
        scrollTo(id("setting_arxiv"), "Ayarlar'da arXiv alanları yok").click()
        waitFor(id("arxiv_fields_screen"), "arXiv alanları ekranı açılmadı")
        waitFor(By.text("Fizik"), "Fizik grubu yok")
        waitFor(id("arxiv_search"), "Konu arama kutusu yok").text = "astro-ph.GA"
        val chip = waitFor(By.text("Gök adaları · astro-ph.GA"), "Arama sonucunda kodlu alan çipi yok")
        chip.click()
        waitFor(By.text("1 seçili"), "Grup başlığında seçili sayısı görünmedi")
        backToSettings()
        waitFor(By.textContains("Gök adaları"), "Ayarlar'da seçilen alan özetlenmedi")
        // Temizlik: seçimi geri al.
        scrollTo(id("setting_arxiv"), "Ayarlar'da arXiv alanları yok").click()
        waitFor(id("arxiv_search"), "Konu arama kutusu yok").text = "astro-ph.GA"
        waitFor(By.text("Gök adaları · astro-ph.GA"), "Seçili çip yok").click()
        backToSettings()
    }

    /** Arama kutusuna yazınca klavye açılır; ilk geri tuşu yalnızca klavyeyi kapatır (Android'in olağan davranışı). */
    private fun backToSettings() {
        var tries = 0
        while (!device.hasObject(id("settings_screen")) && tries++ < 3) {
            device.pressBack()
            device.wait(Until.hasObject(id("settings_screen")), 2_000)
        }
        waitFor(id("settings_screen"), "arXiv alanlarından Ayarlar'a dönülemedi")
    }

    @Test
    fun tema_secimi_acilir() {
        // Tema, renkler ve bildirimler Hakkında'dan Ayarlar'a taşındı.
        waitFor(id("settings_button"), "Ayarlar (dişli) düğmesi görünmedi").click()
        scrollTo(id("setting_theme"), "Tema satırı bulunamadı").click()
        waitFor(By.clazz("android.widget.CheckedTextView"), "Tema seçenekleri görünmedi")
        device.pressBack()
        assertAlive()
    }

    @Test
    fun bildirim_tercihleri_acilir() {
        waitFor(id("settings_button"), "Ayarlar (dişli) düğmesi görünmedi").click()
        scrollTo(id("setting_site_notifications"), "Bildirim tercihleri satırı görünmedi").click()
        waitFor(By.clazz("android.widget.CheckedTextView"), "Bildirim seçenekleri görünmedi")
        device.pressBack()
        assertAlive()
    }

    // ------------------------------------------------------------------ ağ gerektirenler

    @Test
    fun yazi_ayrintisi_acilir() {
        openTab("articleFragment")
        val list = waitFor(id("article_list"), "Makaleler listesi görünmedi")
        val loaded = device.wait(Until.hasObject(By.res(Pattern.compile(".*:id/article_list")).hasChild(By.clickable(true))), NETWORK_TIMEOUT)
        assumeTrue("Yazılar yüklenemedi (ağ)", loaded)
        waitForLoadingToFinish()
        list.children.firstOrNull { it.isClickable }?.click() ?: list.children.first().click()
        val opened = device.wait(Until.hasObject(id("article_title")), NETWORK_TIMEOUT)
        assertAlive()
        assertEquals("Yazı ayrıntısı açılmadı", true, opened)
    }

    @Test
    fun yazi_gorselleri_yuklenir_ve_icindekiler_calisir() {
        // 3.1.2 testinde bulunan hatalar: yazıdaki görseller yüklenmiyordu, içindekiler tıklanmıyordu.
        openTab("articleFragment")
        val loaded = device.wait(Until.hasObject(By.res(Pattern.compile(".*:id/article_list")).hasChild(By.clickable(true))), NETWORK_TIMEOUT)
        assumeTrue("Yazılar yüklenemedi (ağ)", loaded)
        waitForLoadingToFinish()
        val list = waitFor(id("article_list"), "Makaleler listesi görünmedi")
        list.children.firstOrNull { it.isClickable }?.click() ?: list.children.first().click()
        waitFor(id("article_title"), "Yazı açılmadı", NETWORK_TIMEOUT)

        // Görseller: hepsi gerçekten yüklenmiş olmalı (genişliği 0 olan görsel = yüklenmemiş).
        var state = ""
        val deadline = System.currentTimeMillis() + NETWORK_TIMEOUT
        var total = -1
        var ok = 0
        while (System.currentTimeMillis() < deadline) {
            state = js("(function(){var i=Array.prototype.slice.call(document.images);" +
                "return i.length+'/'+i.filter(function(x){return x.complete&&x.naturalWidth>0}).length})()").orEmpty().trim('"')
            val parts = state.split("/")
            total = parts.getOrNull(0)?.toIntOrNull() ?: -1
            ok = parts.getOrNull(1)?.toIntOrNull() ?: 0
            if (total > 0 && ok == total) break
            Thread.sleep(1_000)
        }
        assumeTrue("Yazıda görsel yok", total != 0)
        assertEquals("Yüklenen görsel / toplam: $state", total, ok)

        // İçindekiler: başlığı olan yazıda yüzen düğme görünür ve başlığa kaydırır.
        val headings = js("document.querySelectorAll('h2,h3,h4').length").orEmpty().toIntOrNull() ?: 0
        assumeTrue("Yazıda başlık yok", headings > 0)
        waitFor(id("toc_button"), "İçindekiler düğmesi görünmedi").click()
        waitFor(By.text(context.getString(R.string.toc_title)), "İçindekiler listesi açılmadı")
        val before = scrollY()
        val items = device.findObjects(By.clazz("android.widget.TextView").clickable(true))
        assertNotNull("İçindekilerde başlık yok", items.lastOrNull())
        items.last().click()
        Thread.sleep(1_500)
        assertEquals("Başlığa dokununca yazı kaymadı", true, scrollY() > before)
        assertAlive()
    }

    @Test
    fun podcast_bolumu_oynaticida_bolum_notlariyla_acilir() {
        openTab("podcastFragment")
        val loaded = device.wait(Until.hasObject(id("episode_title")), NETWORK_TIMEOUT)
        assumeTrue("Podcast bölümleri yüklenemedi (ağ)", loaded)
        device.findObject(id("episode_title")).click()
        waitFor(id("podcast_name"), "Oynatıcı açılmadı")
        scrollTo(By.text(context.getString(R.string.player_show_notes)), "Bölüm notları görünmedi")
        waitFor(id("sleep_timer"), "Uyku zamanlayıcısı görünmedi")
        // Çalmayı durdur, sonraki testleri etkilemesin.
        device.findObject(id("play_pause"))?.click()
        device.pressBack()
        assertAlive()
    }

    // ------------------------------------------------------------------ yardımcılar

    private fun id(name: String): BySelector = By.res(Pattern.compile(".*:id/$name"))

    private fun openTab(menuId: String) {
        waitForLoadingToFinish()
        waitFor(id(menuId), "Gezinme çubuğunda $menuId yok").click()
        // Yükleniyor penceresi (GB logolu) dokunuştan hemen sonra açılıp dokunuşu yutabiliyor;
        // pencere kapanınca sekme seçili değilse bir kez daha dokun.
        if (!device.wait(Until.hasObject(id(menuId).selected(true)), 3_000)) {
            waitForLoadingToFinish()
            waitFor(id(menuId), "Gezinme çubuğunda $menuId yok").click()
        }
        waitForLoadingToFinish()
    }

    private fun waitFor(selector: BySelector, message: String, timeout: Long = TIMEOUT): UiObject2 {
        val obj = device.wait(Until.findObject(selector), timeout)
        assertAlive()
        assertNotNull(message, obj)
        return obj!!
    }

    /** Görünür değilse kaydırılabilir alanları (en üstteki pencereden başlayarak) aşağı kaydırarak arar. */
    private fun scrollTo(selector: BySelector, message: String): UiObject2 {
        device.wait(Until.findObject(selector), 2_000)?.let { return it }
        device.wait(Until.hasObject(By.scrollable(true)), TIMEOUT)
        for (scrollable in device.findObjects(By.scrollable(true)).reversed()) {
            val found = runCatching { scrollable.scrollUntil(Direction.DOWN, Until.findObject(selector)) }.getOrNull()
                ?: device.findObject(selector)
            if (found != null) return found
        }
        assertAlive()
        throw AssertionError(message)
    }

    /** Yükleniyor penceresi (GB logolu) dokunuşları engeller; kapanmasını bekle. */
    private fun waitForLoadingToFinish() {
        device.wait(Until.gone(id("progressAnimationView")), NETWORK_TIMEOUT)
        device.waitForIdle()
    }

    /** Yazı sayfasındaki WebView'da JavaScript çalıştır, sonucu döndür. */
    private fun js(script: String): String? {
        val latch = java.util.concurrent.CountDownLatch(1)
        var result: String? = null
        scenario.onActivity { activity ->
            val web = activity.findViewById<android.webkit.WebView>(R.id.article_webview)
            if (web == null) latch.countDown() else web.evaluateJavascript(script) { result = it; latch.countDown() }
        }
        latch.await(10, java.util.concurrent.TimeUnit.SECONDS)
        return result
    }

    private fun scrollY(): Int {
        var y = 0
        scenario.onActivity { activity -> y = activity.findViewById<android.view.View>(R.id.scroll)?.scrollY ?: 0 }
        return y
    }

    /** Hata iletisi için: seçili sekme ve ekrandaki görünüm kimlikleri. */
    private fun describeScreen(): String = runCatching {
        val selected = device.findObjects(By.res(Pattern.compile(".*:id/\\w+(Fragment|Fregment)")).selected(true))
            .joinToString { it.resourceName.substringAfter("/") }
        val ids = device.findObjects(By.res(Pattern.compile(".+"))).map { it.resourceName.substringAfter("/") }.distinct()
        "seçili=[$selected] görünümler=$ids paket=${device.currentPackageName}"
    }.getOrDefault("?")

    /** Uygulama çöktüyse ön plandaki paket değişir. */
    private fun assertAlive() {
        val current = device.currentPackageName
        if (current != pkg) {
            // Ne olduğunu CI kaydında görmek için ekrandaki yazıları da ekle (ör. "uygulama yanıt vermiyor").
            val screen = runCatching {
                device.findObjects(By.text(Pattern.compile(".+"))).joinToString(" | ") { it.text }
            }.getOrDefault("?")
            throw AssertionError("Uygulama çöktü ya da kapandı (ön planda: $current). Ekranda: $screen")
        }
    }

    private companion object {
        const val TIMEOUT = 15_000L
        const val NETWORK_TIMEOUT = 30_000L
    }
}
