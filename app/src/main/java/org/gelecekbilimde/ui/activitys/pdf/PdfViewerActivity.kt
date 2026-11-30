package org.gelecekbilimde.ui.activitys.pdf

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.appbar.MaterialToolbar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.gelecekbilimde.R
import org.gelecekbilimde.data.paper.PaperStore
import java.io.File

/** İndirilen yayınları (PDF) uygulamanın içinde, çevrim dışı gösterir. Yalnızca uygulamanın indirdiği dosyaları açar. */
class PdfViewerActivity : AppCompatActivity() {

    private var renderer: PdfRenderer? = null
    private var descriptor: ParcelFileDescriptor? = null
    private val renderLock = Mutex()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val file = intent.getStringExtra(EXTRA_PATH)?.let { File(it) }
        val allowedDir = PaperStore.papersDir(this).canonicalPath + File.separator
        if (file == null || !file.exists() || !file.canonicalPath.startsWith(allowedDir)) {
            finish()
            return
        }
        val opened = runCatching {
            descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            renderer = PdfRenderer(descriptor!!)
        }
        if (opened.isFailure) {
            Toast.makeText(this, "PDF açılamadı", Toast.LENGTH_LONG).show()
            finish()
            return
        }

        val toolbar = MaterialToolbar(this).apply {
            title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
            setNavigationIcon(R.drawable.ic_close_24)
            navigationContentDescription = "Kapat"
            setNavigationOnClickListener { finish() }
        }
        val list = RecyclerView(this).apply {
            id = R.id.pdf_pages
            layoutManager = LinearLayoutManager(context)
            adapter = PageAdapter()
            setBackgroundColor(Color.DKGRAY)
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            addView(toolbar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(list, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        })
    }

    override fun onDestroy() {
        super.onDestroy()
        val toClose = renderer
        val fd = descriptor
        renderer = null
        descriptor = null
        // Süren bir sayfa çizimi bitince kapat.
        Thread {
            kotlinx.coroutines.runBlocking {
                renderLock.withLock {
                    runCatching { toClose?.close() }
                    runCatching { fd?.close() }
                }
            }
        }.start()
    }

    private suspend fun renderPage(index: Int, width: Int): Bitmap? = withContext(Dispatchers.IO) {
        renderLock.withLock {
            val pdf = renderer ?: return@withLock null
            runCatching {
                val page = pdf.openPage(index)
                try {
                    val height = (width.toFloat() * page.height / page.width).toInt().coerceAtLeast(1)
                    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bitmap
                } finally {
                    page.close()
                }
            }.getOrNull()
        }
    }

    private inner class PageHolder(val image: ImageView) : RecyclerView.ViewHolder(image) {
        var job: Job? = null
    }

    private inner class PageAdapter : RecyclerView.Adapter<PageHolder>() {
        private val pageWidth = resources.displayMetrics.widthPixels.coerceAtMost(1440)
        private val gap = (resources.displayMetrics.density * 6).toInt()

        override fun getItemCount(): Int = renderer?.pageCount ?: 0

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PageHolder {
            val image = ImageView(parent.context).apply {
                id = R.id.pdf_page
                adjustViewBounds = true
                setBackgroundColor(Color.WHITE)
                // Çizilene kadar yaklaşık A4 oranında yer tut.
                minimumHeight = (resources.displayMetrics.widthPixels * 1.3f).toInt()
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = gap }
            }
            return PageHolder(image)
        }

        override fun onBindViewHolder(holder: PageHolder, position: Int) {
            holder.job?.cancel()
            holder.image.setImageDrawable(null)
            holder.image.contentDescription = "Sayfa ${position + 1}"
            holder.job = lifecycleScope.launch {
                val bitmap = renderPage(position, pageWidth)
                if (bitmap != null) {
                    holder.image.minimumHeight = 0
                    holder.image.setImageBitmap(bitmap)
                }
            }
        }

        override fun onViewRecycled(holder: PageHolder) {
            holder.job?.cancel()
            holder.image.setImageDrawable(null)
        }
    }

    companion object {
        private const val EXTRA_PATH = "path"
        private const val EXTRA_TITLE = "title"

        fun open(context: Context, file: File, title: String?) {
            context.startActivity(
                Intent(context, PdfViewerActivity::class.java)
                    .putExtra(EXTRA_PATH, file.absolutePath)
                    .putExtra(EXTRA_TITLE, title)
            )
        }
    }
}
