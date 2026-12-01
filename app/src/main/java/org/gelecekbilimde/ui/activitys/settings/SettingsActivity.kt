package org.gelecekbilimde.ui.activitys.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import org.gelecekbilimde.R
import org.gelecekbilimde.data.backup.BackupManager
import androidx.activity.result.contract.ActivityResultContracts
import org.gelecekbilimde.data.rss.ArxivFields
import org.gelecekbilimde.data.rss.DergiPark
import org.gelecekbilimde.data.rss.FeedSettings
import org.gelecekbilimde.data.rss.RssCategory
import org.gelecekbilimde.data.rss.RssSources
import org.gelecekbilimde.notification.NewPapersWorker
import org.gelecekbilimde.notification.NotificationPreferences
import org.gelecekbilimde.theme.ThemePreferences
import org.gelecekbilimde.ui.activitys.personal.PersonalFeedActivity
import org.gelecekbilimde.ui.dialogs.AppInfoSheet
import javax.inject.Inject

/**
 * Ayarlar: görünüm, akış (kaynaklar, DergiPark dergileri, arXiv alanları, kişisel akış ve Zotero),
 * bildirimler ve uygulama hakkında. Her satır kendi seçim penceresini ya da sayfasını açar.
 */
@AndroidEntryPoint
class SettingsActivity : AppCompatActivity() {

    @Inject lateinit var okHttpClient: OkHttpClient
    @Inject lateinit var backupManager: BackupManager
    private lateinit var list: LinearLayout

    private val createBackup = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) writeBackup(uri)
    }
    private val pickAutoBackupFolder = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching { org.gelecekbilimde.data.backup.AutoBackup.enable(this, uri) }
                .onFailure { toast("Bu klasöre yazılamıyor. Başka bir klasör seç.") }
        }
        render()
    }

    private val openBackup = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) confirmRestore(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), 0, dp(20), dp(32))
        }
        val back = MaterialButton(this, null, androidx.appcompat.R.attr.borderlessButtonStyle).apply {
            text = getString(R.string.settings_back)
            textSize = 16f
            setOnClickListener { finish() }
        }
        setContentView(LinearLayout(this).apply {
            id = R.id.settings_screen
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            addView(back, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginStart = dp(4); topMargin = dp(4)
            })
            addView(ScrollView(context).apply {
                id = R.id.settings_list
                addView(list)
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        })
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    /** Satırları güncel değerleriyle yeniden çizer. */
    private fun render() {
        list.removeAllViews()
        list.addView(TextView(this).apply {
            text = getString(R.string.settings_title)
            textSize = 28f
            setTextColor(color(com.google.android.material.R.attr.colorOnSurface))
            setPadding(0, dp(4), 0, dp(8))
        })

        section("Görünüm")
        row(R.id.setting_theme, "Tema", ThemePreferences.nightModeLabel(this)) {
            ThemePreferences.showNightModeDialog(this) { render() }
        }
        if (ThemePreferences.isMaterialYouAvailable()) {
            row(R.id.setting_colors, "Renkler", ThemePreferences.colorLabel(this)) {
                ThemePreferences.showColorDialog(this) { render() }
            }
        } else {
            row(R.id.setting_colors, "Renkler", "Klasik (Material You renkleri Android 12 ve sonrasında)", null)
        }

        section("Akış")
        val sources = RssSources.all(this).map { it.name }
        val excluded = excludedSources()
        val shown = sources.count { it !in excluded }
        row(R.id.setting_sources, "Kaynaklar", if (shown == sources.size) "Tümü (${sources.size})" else "$shown / ${sources.size} kaynak") {
            pickMany("Kaynaklar", sources, sources, sources.filter { it !in excluded }.toSet()) { picked ->
                val off = sources.filter { it !in picked }.toSet()
                // Hepsi kapatılırsa akış boş kalmasın: tümü gösterilir.
                setExcludedSources(if (off.size == sources.size) emptySet() else off)
            }
        }
        val journals = DergiPark.journals(this)
        val enabledJournals = DergiPark.enabled(this)
        row(R.id.setting_dergipark, "DergiPark dergileri", "${enabledJournals.size} / ${journals.size} dergi · bağlantıyla dergi ekleyebilirsin") {
            showDergiParkDialog()
        }
        val fields = ArxivFields.selected(this)
        row(
            R.id.setting_arxiv, "arXiv alanları",
            if (fields.isEmpty()) "Varsayılan: uzay, kuantum, biyoloji, yapay zekâ, matematik" else fields.joinToString(", ")
        ) {
            val all = ArxivFields.ALL
            pickMany("arXiv alanları", all.map { "${it.label} (${it.code})" }, all.map { it.code }, fields) {
                ArxivFields.setSelected(this, it)
                NewPapersWorker.sync(this)
            }
        }
        row(R.id.setting_personal, "Kişisel akış ve Zotero", "“Sana göre” sıralaması, Zotero içe ve dışa aktarma, model") {
            startActivity(Intent(this, PersonalFeedActivity::class.java))
        }

        section("Bildirimler")
        row(R.id.setting_site_notifications, "Yazı, video ve canlı yayın", "Gelecek Bilimde'nin yeni yazı, video ve yayın bildirimleri") {
            NotificationPreferences.showDialog(this, isOnboarding = false)
        }
        switchRow(R.id.setting_paper_notify, "Yeni bilimsel yayınlar", notifySummary(), ArxivFields.notify(this)) { enabled ->
            ArxivFields.setNotify(this, enabled)
            if (enabled) requestNotificationPermission()
            NewPapersWorker.sync(this)
            render()
        }
        if (ArxivFields.notify(this)) {
            val paperSources = ArxivFields.paperSources(this).map { it.name }
            row(R.id.setting_notify_sources, "Bildirim kaynakları", notifySourcesLabel(paperSources)) {
                val current = ArxivFields.notifySources(this).ifEmpty { paperSources.toSet() }
                pickMany("Bildirim kaynakları", paperSources, paperSources, current) {
                    ArxivFields.setNotifySources(this, if (it.size == paperSources.size) emptySet() else it)
                }
            }
            val topics = RssCategory.values().toList()
            val wanted = ArxivFields.notifyTopics(this)
            row(
                R.id.setting_notify_topics, "Bildirim konuları",
                if (wanted.isEmpty()) "Tüm konular" else topics.filter { it.name in wanted }.joinToString(", ") { it.label }
            ) {
                pickMany("Bildirim konuları", topics.map { it.label }, topics.map { it.name }, wanted.ifEmpty { topics.map { it.name }.toSet() }) {
                    ArxivFields.setNotifyTopics(this, if (it.size == topics.size) emptySet() else it)
                }
            }
        }

        section("Yedekle ve geri yükle")
        row(R.id.setting_backup, "Yedekle", "Ayarlar, kişisel akış modeli ve Kaydedilenler tek bir dosyada. Başka bir telefona taşıyıp geri yükleyebilirsin.") {
            val date = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
            createBackup.launch("gelecek-bilimde-yedek-$date.json")
        }
        val autoBackup = org.gelecekbilimde.data.backup.AutoBackup
        switchRow(
            R.id.setting_auto_backup, "Otomatik yedekle",
            if (autoBackup.isEnabled(this)) autoBackup.status(autoBackup.folderName(this), autoBackup.lastBackup(this), autoBackup.lastFailed(this))
            else "Seçtiğin bir klasöre (ör. Belgeler ya da bulut klasörün) her gün yedek yazılır. Uygulama silinse de kalır; Geri yükle ile geri alırsın.",
            autoBackup.isEnabled(this)
        ) { enabled ->
            if (enabled) pickAutoBackupFolder.launch(null) else { autoBackup.disable(this); render() }
        }
        if (autoBackup.isEnabled(this)) {
            row(R.id.setting_auto_backup_now, "Şimdi yedekle", "Otomatik yedek dosyasını hemen güncelle (${autoBackup.FILE_NAME})") {
                autoBackup.runNow(this)
                toast("Yedekleniyor…")
                list.postDelayed({ if (!isFinishing) render() }, 3000)
            }
        }
        row(R.id.setting_restore, "Geri yükle", "Yedek dosyasını seç. Ayarlar ve model yedektekiyle değişir; Kaydedilenler birleştirilir.") {
            openBackup.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
        }

        section("Uygulama")
        val crashes = org.gelecekbilimde.data.crash.CrashLog.read(this)
        row(
            R.id.setting_crash_log, "Hata günlüğü",
            if (crashes.isEmpty()) "Kayıt yok. Uygulama çökerse ayrıntılar yalnızca bu cihazda saklanır; hiçbir şey kendiliğinden gönderilmez."
            else "${crashes.size} çökme kaydı. Görüp istersen bize gönderebilirsin."
        ) { showCrashLog() }
        row(R.id.setting_about, "Uygulama hakkında", "Sürüm, geliştiriciler, kaynak kodu") {
            AppInfoSheet().show(supportFragmentManager, "app_info")
        }
    }

    // ---- Akış ayarları ----

    private fun feedPrefs() = getSharedPreferences(FEED_PREFS, Context.MODE_PRIVATE)

    private fun excludedSources(): Set<String> = feedPrefs().getStringSet(KEY_EXCLUDED_SOURCES, emptySet()).orEmpty().toSet()

    private fun setExcludedSources(names: Set<String>) {
        feedPrefs().edit().putStringSet(KEY_EXCLUDED_SOURCES, names).apply()
        FeedSettings.changed()
    }

    private fun showDergiParkDialog() {
        val journals = DergiPark.journals(this)
        val custom = DergiPark.custom(this).map { it.slug }.toSet()
        val enabled = DergiPark.enabled(this).map { it.slug }.toSet()
        val checked = BooleanArray(journals.size) { journals[it].slug in enabled }
        val labels = journals.map { if (it.slug in custom) "${it.name} (eklendi)" else it.name }
        MaterialAlertDialogBuilder(this)
            .setTitle("DergiPark dergileri")
            .setMultiChoiceItems(labels.toTypedArray(), checked) { _, which, isChecked -> checked[which] = isChecked }
            .setPositiveButton("Uygula") { _, _ ->
                DergiPark.setEnabled(this, journals.filterIndexed { index, _ -> checked[index] }.map { it.slug }.toSet())
                NewPapersWorker.sync(this)
                render()
            }
            .setNeutralButton("Dergi ekle") { _, _ -> showAddJournalDialog() }
            .setNegativeButton("Vazgeç", null)
            .show()
    }

    /** DergiPark'taki bir derginin adresi (ya da kısa adı) ile akışa dergi ekler. */
    private fun showAddJournalDialog() {
        val input = EditText(this).apply {
            id = R.id.dergipark_input
            hint = "https://dergipark.org.tr/tr/pub/…"
            inputType = InputType.TYPE_TEXT_VARIATION_URI
            setSingleLine()
        }
        val container = FrameLayout(this).apply {
            setPadding(dp(24), dp(8), dp(24), 0)
            addView(input)
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("Dergi ekle")
            .setMessage("DergiPark'ta derginin sayfasını aç ve adresini buraya yapıştır.")
            .setView(container)
            .setPositiveButton("Ekle") { _, _ ->
                val slug = DergiPark.slugFrom(input.text.toString())
                if (slug == null) {
                    toast("Bu bir DergiPark dergi adresi değil.")
                    return@setPositiveButton
                }
                lifecycleScope.launch {
                    val journal = DergiPark.lookup(okHttpClient, slug)
                    if (journal == null) {
                        toast("Bu adreste DergiPark dergisi bulunamadı.")
                    } else {
                        DergiPark.addCustom(this@SettingsActivity, journal)
                        toast("${journal.name} eklendi.")
                        render()
                    }
                }
            }
            .setNegativeButton("Vazgeç", null)
            .show()
    }

    // ---- Yedekle ve geri yükle ----

    private fun writeBackup(uri: android.net.Uri) {
        lifecycleScope.launch {
            val result = runCatching {
                val json = backupManager.export()
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    contentResolver.openOutputStream(uri, "wt")?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                        ?: throw java.io.IOException("Dosya yazılamadı")
                }
            }
            toast(if (result.isSuccess) "Yedek kaydedildi." else "Yedek kaydedilemedi.")
        }
    }

    private fun confirmRestore(uri: android.net.Uri) {
        MaterialAlertDialogBuilder(this)
            .setTitle("Yedek geri yüklensin mi?")
            .setMessage("Ayarların ve kişisel akış modelin yedektekiyle değiştirilir. Kaydedilenler mevcutlarla birleştirilir.")
            .setPositiveButton("Geri yükle") { _, _ -> restoreBackup(uri) }
            .setNegativeButton("Vazgeç", null)
            .show()
    }

    private fun restoreBackup(uri: android.net.Uri) {
        lifecycleScope.launch {
            val result = runCatching {
                val text = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    contentResolver.openInputStream(uri)?.use { input ->
                        input.readBytes().let { if (it.size > MAX_BACKUP_BYTES) throw java.io.IOException("Dosya çok büyük") else it }
                    }?.toString(Charsets.UTF_8) ?: throw java.io.IOException("Dosya okunamadı")
                }
                backupManager.restore(text)
            }
            result.onSuccess { summary ->
                // Geri yüklenen ayarları uygula: tema, bildirim konuları, yeni yayın denetimi, akış.
                NotificationPreferences.syncTopics(this@SettingsActivity)
                NewPapersWorker.sync(this@SettingsActivity)
                FeedSettings.changed()
                toast("Geri yüklendi: ${summary.settings} ayar, ${summary.articles} yazı ve ${summary.videos} video" +
                    if (summary.model) ", kişisel akış modeli." else ".")
                render()
                androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(ThemePreferences.nightMode(this@SettingsActivity))
                recreate()
            }.onFailure {
                toast(it.message?.takeIf { message -> message.isNotBlank() } ?: "Yedek geri yüklenemedi.")
            }
        }
    }

    // ---- Bildirimler ----

    private fun notifySummary(): String =
        "arXiv, Nature, bioRxiv, medRxiv ve DergiPark'ta yeni yayın çıkınca bildirir; günde birkaç kez denetlenir."

    private fun notifySourcesLabel(all: List<String>): String {
        val picked = ArxivFields.notifySources(this)
        return if (picked.isEmpty()) "Tüm yayın kaynakları (${all.size})" else "${picked.size} kaynak"
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 42)
        }
    }

    // ---- Görünüm parçaları ----

    private fun section(title: String) {
        list.addView(TextView(this).apply {
            text = title
            textSize = 14f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(color(androidx.appcompat.R.attr.colorPrimary))
            setPadding(0, dp(20), 0, dp(4))
        })
    }

    private fun row(id: Int, title: String, summary: String, onClick: (() -> Unit)?) {
        val row = LinearLayout(this).apply {
            this.id = id
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(12), 0, dp(12))
            minimumHeight = dp(56)
            if (onClick != null) {
                isClickable = true
                isFocusable = true
                foreground = ContextCompat.getDrawable(context, selectableBackground())
                setOnClickListener { onClick() }
            } else {
                alpha = 0.6f
            }
            addView(TextView(context).apply {
                text = title
                textSize = 17f
                setTextColor(color(com.google.android.material.R.attr.colorOnSurface))
            })
            addView(TextView(context).apply {
                text = summary
                textSize = 14f
                alpha = 0.75f
                setTextColor(color(com.google.android.material.R.attr.colorOnSurface))
            })
        }
        list.addView(row)
        list.addView(divider())
    }

    private fun switchRow(id: Int, title: String, summary: String, checked: Boolean, onChanged: (Boolean) -> Unit) {
        val switch = MaterialSwitch(this).apply {
            this.id = id
            text = title
            textSize = 17f
            isChecked = checked
            setTextColor(color(com.google.android.material.R.attr.colorOnSurface))
            setOnCheckedChangeListener { _, isChecked -> onChanged(isChecked) }
        }
        list.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(8), 0, dp(12))
            addView(switch, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(TextView(context).apply {
                text = summary
                textSize = 14f
                alpha = 0.75f
                setTextColor(color(com.google.android.material.R.attr.colorOnSurface))
            })
        })
        list.addView(divider())
    }

    private fun divider() = View(this).apply {
        setBackgroundColor(color(com.google.android.material.R.attr.colorOutlineVariant))
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1).coerceAtLeast(1))
    }

    private fun pickMany(title: String, labels: List<String>, values: List<String>, current: Set<String>, onPicked: (Set<String>) -> Unit) {
        val checked = BooleanArray(values.size) { values[it] in current }
        MaterialAlertDialogBuilder(this)
            .setTitle(title)
            .setMultiChoiceItems(labels.toTypedArray(), checked) { _, which, isChecked -> checked[which] = isChecked }
            .setPositiveButton("Uygula") { _, _ ->
                onPicked(values.filterIndexed { index, _ -> checked[index] }.toSet())
                render()
            }
            .setNegativeButton("Vazgeç", null)
            .show()
    }

    private fun selectableBackground(): Int {
        val value = android.util.TypedValue()
        theme.resolveAttribute(android.R.attr.selectableItemBackground, value, true)
        return value.resourceId
    }

    private fun color(attr: Int): Int {
        val value = android.util.TypedValue()
        theme.resolveAttribute(attr, value, true)
        return if (value.resourceId != 0) ContextCompat.getColor(this, value.resourceId) else value.data
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    /** Hata günlüğü: kayıtlar gösterilir; paylaşmak kullanıcının seçimidir. */
    private fun showCrashLog() {
        val crashes = org.gelecekbilimde.data.crash.CrashLog.read(this)
        if (crashes.isEmpty()) {
            MaterialAlertDialogBuilder(this)
                .setTitle("Hata günlüğü")
                .setMessage("Kayıt yok. Uygulama çökerse hatanın türü ve kod satırları yalnızca bu cihazda saklanır; kişisel bilgi yazılmaz ve hiçbir şey kendiliğinden gönderilmez.")
                .setPositiveButton("Tamam", null)
                .show()
            return
        }
        val text = crashes.joinToString("\n\n----------\n\n")
        val view = android.widget.ScrollView(this).apply {
            setPadding(dp(24), dp(8), dp(24), 0)
            addView(TextView(context).apply {
                this.text = text
                textSize = 12f
                typeface = android.graphics.Typeface.MONOSPACE
                setTextIsSelectable(true)
                id = R.id.crash_log_text
            })
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("Hata günlüğü")
            .setView(view)
            .setPositiveButton("Gönder") { _, _ ->
                val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(android.content.Intent.EXTRA_EMAIL, arrayOf("info@gelecekbilimde.net"))
                    putExtra(android.content.Intent.EXTRA_SUBJECT, "Gelecek Bilimde Android hata günlüğü")
                    putExtra(android.content.Intent.EXTRA_TEXT, text)
                }
                startActivity(android.content.Intent.createChooser(send, "Hata günlüğünü gönder"))
            }
            .setNeutralButton("Sil") { _, _ ->
                org.gelecekbilimde.data.crash.CrashLog.clear(this)
                render()
            }
            .setNegativeButton("Kapat", null)
            .show()
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    companion object {
        /** FeedViewModel ile aynı tercih dosyası ve anahtar. */
        const val FEED_PREFS = "feed"
        const val KEY_EXCLUDED_SOURCES = "excluded_sources"
        private const val MAX_BACKUP_BYTES = 20 * 1024 * 1024
    }
}
