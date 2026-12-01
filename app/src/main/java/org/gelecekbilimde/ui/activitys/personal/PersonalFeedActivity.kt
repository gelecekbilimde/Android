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
                    org.gelecekbilimde.data.rss.FeedSettings.changed()
                    binding.importResult.text = ""
                    showStats()
                }
                .setNegativeButton("Vazgeç", null)
                .show()
        }
        showStats()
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
                    interestModel.importLibrary(text).also { if (it > 0) org.gelecekbilimde.data.rss.FeedSettings.changed() }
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
