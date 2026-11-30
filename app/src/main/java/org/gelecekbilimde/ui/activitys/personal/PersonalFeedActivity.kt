package org.gelecekbilimde.ui.activitys.personal

import android.net.Uri
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.gelecekbilimde.data.interest.InterestModel
import org.gelecekbilimde.data.interest.ZoteroExport
import org.gelecekbilimde.data.paper.PaperStore
import android.widget.Toast
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import org.gelecekbilimde.data.rss.ArxivFields
import org.gelecekbilimde.notification.NewPapersWorker
import org.gelecekbilimde.data.rss.RssCategory
import org.gelecekbilimde.databinding.ActivityPersonalFeedBinding
import javax.inject.Inject

/** Kişisel akış ayarları: Zotero kitaplığını (.bib / .ris) içe aktarma, modelin durumu ve sıfırlama. */
@AndroidEntryPoint
class PersonalFeedActivity : AppCompatActivity() {

    @Inject lateinit var interestModel: InterestModel
    @Inject lateinit var paperStore: PaperStore
    private lateinit var binding: ActivityPersonalFeedBinding

    private val pickFile = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) import(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPersonalFeedBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.backButton.setOnClickListener { finish() }
        binding.importButton.setOnClickListener { pickFile.launch("*/*") }
        binding.exportButton.setOnClickListener {
            val papers = paperStore.list()
            if (papers.isEmpty()) {
                Toast.makeText(this, "Henüz indirilmiş yayın yok.", Toast.LENGTH_LONG).show()
            } else {
                ZoteroExport.shareRis(this, papers)
            }
        }
        binding.resetButton.setOnClickListener {
            MaterialAlertDialogBuilder(this)
                .setTitle("Model sıfırlansın mı?")
                .setMessage("Öğrenilen her şey ve verdiğin tepkiler silinir. İndirdiğin yayınlar silinmez.")
                .setPositiveButton("Sıfırla") { _, _ ->
                    interestModel.reset()
                    binding.importResult.text = ""
                    showStats()
                }
                .setNegativeButton("Vazgeç", null)
                .show()
        }
        setupArxiv()
        showStats()
    }

    /** arXiv alan seçimi (Akış'taki arXiv içeriğini ve arXiv bildirimlerini belirler). */
    private fun setupArxiv() {
        showArxivFields()
        binding.arxivFieldsButton.setOnClickListener {
            val fields = ArxivFields.ALL
            pickMany("arXiv alanları", fields.map { "${it.label} (${it.code})" }, fields.map { it.code }, ArxivFields.selected(this)) {
                ArxivFields.setSelected(this, it)
                showArxivFields()
            }
        }
        setupNotifications()
    }

    private fun showArxivFields() {
        val selected = ArxivFields.selected(this)
        binding.arxivFields.text = if (selected.isEmpty()) {
            "Seçim yok: uzay, kuantum, biyoloji, yapay zekâ ve matematikten yayınlar gösteriliyor. Kendi alanlarını seçersen Akış'taki arXiv yayınları ve arXiv bildirimleri onlara göre gelir."
        } else {
            "Seçili: " + ArxivFields.ALL.filter { it.code in selected }.joinToString(", ") { it.code }
        }
    }

    /** Yeni yayın bildirimleri: tüm bilimsel yayın kaynakları (arXiv, Nature, bioRxiv, medRxiv) ve konular. */
    private fun setupNotifications() {
        binding.notifySwitch.isChecked = ArxivFields.notify(this)
        showNotifySummary()
        binding.notifySwitch.setOnCheckedChangeListener { _, isChecked ->
            ArxivFields.setNotify(this, isChecked)
            if (isChecked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 41)
            }
            NewPapersWorker.sync(this)
            showNotifySummary()
        }
        binding.notifySourcesButton.setOnClickListener {
            val names = ArxivFields.paperSources.map { it.name }
            // Boş seçim "hepsi" demektir; pencerede hepsi işaretli görünür.
            val current = ArxivFields.notifySources(this).ifEmpty { names.toSet() }
            pickMany("Bildirim kaynakları", names, names, current) {
                ArxivFields.setNotifySources(this, if (it.size == names.size) emptySet() else it)
                showNotifySummary()
            }
        }
        binding.notifyTopicsButton.setOnClickListener {
            val topics = RssCategory.values().toList()
            val current = ArxivFields.notifyTopics(this).ifEmpty { topics.map { it.name }.toSet() }
            pickMany("Bildirim konuları", topics.map { it.label }, topics.map { it.name }, current) {
                ArxivFields.setNotifyTopics(this, if (it.size == topics.size) emptySet() else it)
                showNotifySummary()
            }
        }
    }

    private fun showNotifySummary() {
        val sources = ArxivFields.notifySources(this)
        val topics = ArxivFields.notifyTopics(this)
        val sourceText = if (sources.isEmpty()) ArxivFields.paperSources.joinToString(", ") { it.name } else sources.joinToString(", ")
        val topicText = if (topics.isEmpty()) "tüm konular" else RssCategory.values().filter { it.name in topics }.joinToString(", ") { it.label }
        binding.notifySummary.text = "Kaynaklar: $sourceText\nKonular: $topicText\nGünde birkaç kez denetlenir; yeni yayınlar tek bildirimde toplanır."
    }

    /** Çoklu seçim penceresi; seçilen değerleri döner. */
    private fun pickMany(title: String, labels: List<String>, values: List<String>, current: Set<String>, onPicked: (Set<String>) -> Unit) {
        val checked = BooleanArray(values.size) { values[it] in current }
        MaterialAlertDialogBuilder(this)
            .setTitle(title)
            .setMultiChoiceItems(labels.toTypedArray(), checked) { _, which, isChecked -> checked[which] = isChecked }
            .setPositiveButton("Uygula") { _, _ ->
                onPicked(values.filterIndexed { index, _ -> checked[index] }.toSet())
                NewPapersWorker.sync(this)
            }
            .setNegativeButton("Vazgeç", null)
            .show()
    }

    private fun showStats() {
        val learned = interestModel.learned
        binding.modelStats.text = if (learned == 0) {
            "Henüz bir şey öğrenmedi. Yazıları açtıkça, indirdikçe ve “Daha fazla böyle / Daha az böyle” dedikçe öğrenir."
        } else {
            "$learned içerikten öğrendi; ${interestModel.reacted} tanesine tepki verdin. Kalanı açtıkların, indirdiklerin ve içe aktardıkların."
        }
        binding.resetButton.isEnabled = learned > 0
    }

    private fun import(uri: Uri) {
        binding.importButton.isEnabled = false
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val text = contentResolver.openInputStream(uri)?.use { input ->
                        // Çok büyük dosyalarda belleği korumak için en fazla 20 MB okunur.
                        input.readBytes().let { if (it.size > MAX_BYTES) it.copyOf(MAX_BYTES) else it }.toString(Charsets.UTF_8)
                    }.orEmpty()
                    interestModel.importLibrary(text)
                }
            }
            binding.importButton.isEnabled = true
            binding.importResult.text = result.fold(
                onSuccess = { count ->
                    if (count > 0) "$count yayın içe aktarıldı." else "Dosyada yeni yayın bulunamadı. BibTeX (.bib) ya da RIS (.ris) dışa aktarımı olmalı."
                },
                onFailure = { "Dosya okunamadı." }
            )
            showStats()
        }
    }

    private companion object {
        const val MAX_BYTES = 20 * 1024 * 1024
    }
}
