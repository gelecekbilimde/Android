package org.gelecekbilimde.data.interest

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.gelecekbilimde.data.feed.FeedItem
import java.io.File

/**
 * İçerikleri Zotero'ya gönderir. İki yol: bağlantıyı Zotero uygulamasına paylaşmak (Zotero künyeyi kendi
 * çıkarır) ya da künyeyi .ris dosyası olarak paylaşmak (Zotero ve diğer kaynakça yöneticileri içe aktarır).
 */
object ZoteroExport {

    private const val ZOTERO_PACKAGE = "org.zotero.android"

    fun offer(context: Context, items: List<FeedItem>) {
        val single = items.singleOrNull()
        if (single == null) {
            shareRis(context, items)
            return
        }
        MaterialAlertDialogBuilder(context)
            .setTitle("Zotero'ya aktar")
            .setItems(arrayOf("Zotero uygulamasına gönder", "Künye dosyası (.ris) olarak paylaş")) { _, which ->
                if (which == 0) sendToZoteroApp(context, single) else shareRis(context, items)
            }
            .show()
    }

    /** Zotero uygulaması yüklüyse bağlantıyı doğrudan ona, değilse .ris dosyası olarak paylaşır. */
    private fun sendToZoteroApp(context: Context, item: FeedItem) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            setPackage(ZOTERO_PACKAGE)
            putExtra(Intent.EXTRA_SUBJECT, item.title)
            putExtra(Intent.EXTRA_TEXT, item.url)
        }
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            shareRis(context, listOf(item))
        }
    }

    fun shareRis(context: Context, items: List<FeedItem>) {
        val dir = File(context.cacheDir, "export").apply { mkdirs() }
        val file = File(dir, if (items.size == 1) "gelecek-bilimde-kaynak.ris" else "gelecek-bilimde-kaynaklar.ris")
        file.writeText(RisWriter.write(items))
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/x-research-info-systems"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Künyeyi paylaş").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }
}
