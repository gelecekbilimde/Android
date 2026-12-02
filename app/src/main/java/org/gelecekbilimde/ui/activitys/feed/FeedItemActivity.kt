package org.gelecekbilimde.ui.activitys.feed

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import com.bumptech.glide.Glide
import com.google.gson.Gson
import org.gelecekbilimde.data.feed.FeedItem
import org.gelecekbilimde.data.feed.FeedType
import org.gelecekbilimde.data.feed.ReadingList
import org.gelecekbilimde.R
import org.gelecekbilimde.databinding.ActivityFeedItemBinding
import org.gelecekbilimde.ui.activitys.browser.InAppBrowserActivity
import org.gelecekbilimde.ui.activitys.pdf.PdfViewerActivity
import org.gelecekbilimde.data.paper.PaperStore
import org.gelecekbilimde.data.interest.ZoteroExport
import com.google.android.material.chip.Chip
import org.gelecekbilimde.data.interest.InterestModel
import dagger.hilt.android.AndroidEntryPoint
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import javax.inject.Inject
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Bilim Akışı öğesinin okuma sayfası: başlık, yazarlar, künye ve kaynağın akışta paylaştığı metin
 * (arXiv'de özetin tamamı, bazı dergilerde yazının tamamı). Altta kaynağına, paylaşmaya ve tarayıcıya
 * giden düğmeler.
 */
@AndroidEntryPoint
class FeedItemActivity : AppCompatActivity() {

    @Inject lateinit var paperStore: PaperStore
    @Inject lateinit var interestModel: InterestModel
    private lateinit var binding: ActivityFeedItemBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val item = intent.getStringExtra(EXTRA_ITEM)?.let { runCatching { Gson().fromJson(it, FeedItem::class.java) }.getOrNull() }
        if (item == null) {
            finish()
            return
        }
        binding = ActivityFeedItemBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.meta.text = listOfNotNull(item.notice, item.categoryLabel, FeedType.labelOf(item.type)).joinToString(" · ")
        binding.title.text = item.title
        val authors = item.authors ?: item.author
        binding.authors.text = authors.orEmpty()
        binding.authors.visibility = if (authors.isNullOrBlank()) View.GONE else View.VISIBLE
        binding.source.text = listOfNotNull(item.paperInfo, item.sourceName, formatDate(item.publishedAt)).joinToString(" · ")
        binding.comment.text = item.comment.orEmpty()
        binding.comment.visibility = if (item.comment.isNullOrBlank()) View.GONE else View.VISIBLE
        setupDownload(item)
        binding.tags.removeAllViews()
        item.tags.orEmpty().forEach { tag ->
            binding.tags.addView(Chip(this).apply {
                text = tag
                isClickable = false
                isCheckable = false
            })
        }
        binding.tags.visibility = if (item.tags.isNullOrEmpty()) View.GONE else View.VISIBLE
        binding.zoteroButton.setOnClickListener { ZoteroExport.offer(this, listOf(item)) }

        // Kişisel akış: açılan içerik zayıf bir ilgi işaretidir; tepkiler güçlü.
        interestModel.noteOpened(item)
        when (interestModel.reactionFor(item)) {
            1 -> binding.reactionGroup.check(binding.moreButton.id)
            -1 -> binding.reactionGroup.check(binding.lessButton.id)
        }
        binding.reactionGroup.addOnButtonCheckedListener { group, _, _ ->
            interestModel.react(
                item,
                when (group.checkedButtonId) {
                    binding.moreButton.id -> 1
                    binding.lessButton.id -> -1
                    else -> 0
                }
            )
        }

        val body = item.content ?: item.summary
        binding.body.text = body.orEmpty()
        binding.body.visibility = if (body.isNullOrBlank()) View.GONE else View.VISIBLE
        // Kısa metinler (akıştaki özet) için kaynağa yönlendiren not.
        binding.excerptNote.visibility = if ((body?.length ?: 0) < 1500 && item.type != FeedType.PAPER.value) View.VISIBLE else View.GONE

        if (item.imageUrl.isNullOrBlank()) {
            binding.image.visibility = View.GONE
        } else {
            Glide.with(binding.image).load(item.imageUrl).into(binding.image)
        }

        binding.backButton.setOnClickListener { finish() }
        refreshSaved(ReadingList.isSaved(this, item))
        binding.saveButton.setOnClickListener {
            val saved = ReadingList.toggle(this, item)
            if (saved) interestModel.noteSaved(item)
            refreshSaved(saved)
            Toast.makeText(this, if (saved) "Kaydedilenler'e eklendi" else "Kaydedilenler'den kaldırıldı", Toast.LENGTH_SHORT).show()
        }
        binding.shareButton.setOnClickListener { share(item) }
        binding.shareChip.setOnClickListener { share(item) }
        binding.readButton.setOnClickListener { InAppBrowserActivity.open(this, item.url, item.title) }
        binding.browserButton.setOnClickListener {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.url)))
            } catch (_: ActivityNotFoundException) {
                InAppBrowserActivity.open(this, item.url, item.title)
            }
        }
    }

    /** Açık erişimli yayınlarda (arXiv, bioRxiv, medRxiv) PDF'i indirip uygulamada açar. */
    private fun setupDownload(item: FeedItem) {
        val available = PaperStore.pdfUrl(item.url) != null || paperStore.isDownloaded(item)
        val visibility = if (available) View.VISIBLE else View.GONE
        binding.downloadButton.visibility = visibility
        binding.downloadNote.visibility = visibility
        if (!available) {
            binding.deleteDownloadButton.visibility = View.GONE
            return
        }
        // İndirilebilen yayında asıl düğme indirme; kaynağa gitmek ikincil.
        refreshDownloadState(item)
        binding.downloadButton.setOnClickListener {
            binding.downloadButton.isEnabled = false
            binding.downloadButton.text = "İndiriliyor…"
            lifecycleScope.launch {
                val alreadyDownloaded = paperStore.isDownloaded(item)
                val result = runCatching { paperStore.download(item) }
                binding.downloadButton.isEnabled = true
                refreshDownloadState(item)
                result.onSuccess {
                    if (!alreadyDownloaded) interestModel.noteDownloaded(item)
                    PdfViewerActivity.open(this@FeedItemActivity, it, item.title)
                }
                    .onFailure {
                        Toast.makeText(
                            this@FeedItemActivity,
                            "İndirilemedi. İnternet bağlantını kontrol et ya da kaynağında oku.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
            }
        }
        binding.deleteDownloadButton.setOnClickListener {
            paperStore.delete(item)
            refreshDownloadState(item)
        }
    }

    private fun refreshSaved(saved: Boolean) {
        binding.saveButton.setImageResource(if (saved) R.drawable.ic_bookmark_24 else R.drawable.ic_bookmark_border_24)
        binding.saveButton.contentDescription = if (saved) "Kaydedildi" else "Kaydet"
    }

    private fun refreshDownloadState(item: FeedItem) {
        val downloaded = paperStore.isDownloaded(item)
        binding.downloadButton.text = if (downloaded) "Oku (indirildi)" else "İndir ve oku"
        binding.downloadNote.text =
            if (downloaded) "Cihazında kayıtlı; çevrim dışı da açılır." else "Bir kez indirilir, çevrim dışı da açılır."
        binding.deleteDownloadButton.visibility = if (downloaded) View.VISIBLE else View.GONE
    }

    private fun share(item: FeedItem) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, item.title)
            putExtra(Intent.EXTRA_TEXT, "${item.title}\n${item.url}")
        }
        startActivity(Intent.createChooser(intent, "Paylaş"))
    }

    private fun formatDate(value: String?): String? {
        if (value.isNullOrBlank()) return null
        val date = listOf("yyyy-MM-dd'T'HH:mm:ss'Z'", "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").firstNotNullOfOrNull { pattern ->
            runCatching { SimpleDateFormat(pattern, Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.parse(value) }.getOrNull()
        } ?: return null
        return SimpleDateFormat("d MMMM yyyy", Locale("tr")).format(date)
    }

    companion object {
        private const val EXTRA_ITEM = "feed_item"

        fun intent(context: Context, item: FeedItem): Intent =
            Intent(context, FeedItemActivity::class.java).putExtra(EXTRA_ITEM, Gson().toJson(item))

        fun open(context: Context, item: FeedItem) {
            context.startActivity(intent(context, item))
        }
    }
}
