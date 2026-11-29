package org.gelecekbilimde.ui.activitys.browser

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.progressindicator.LinearProgressIndicator
import org.gelecekbilimde.R
import org.gelecekbilimde.ui.activitys.videoplayer.VideoPlayer

/**
 * Bilim Akışı'ndaki haber ve makaleleri uygulamadan çıkmadan açan basit tarayıcı.
 * YouTube bağlantıları uygulamanın video oynatıcısına yönlendirilir.
 */
class InAppBrowserActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var toolbar: MaterialToolbar
    private lateinit var progressBar: LinearProgressIndicator

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val url = intent.getStringExtra(EXTRA_URL)
        if (url.isNullOrBlank()) {
            finish()
            return
        }

        toolbar = MaterialToolbar(this).apply {
            title = intent.getStringExtra(EXTRA_TITLE) ?: Uri.parse(url).host
            subtitle = Uri.parse(url).host
            setBackgroundColor(ContextCompat.getColor(context, R.color.color_primary))
            setTitleTextColor(ContextCompat.getColor(context, R.color.white))
            setSubtitleTextColor(ContextCompat.getColor(context, R.color.white))
            navigationIcon = ContextCompat.getDrawable(context, R.drawable.baseline_arrow_back_white_24dp)
            navigationContentDescription = getString(R.string.browser_close)
            setNavigationOnClickListener { finish() }
        }
        setSupportActionBar(toolbar)
        toolbar.overflowIcon?.setTint(ContextCompat.getColor(this, R.color.white))

        progressBar = LinearProgressIndicator(this).apply {
            isIndeterminate = false
            max = 100
        }

        webView = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            webViewClient = BrowserClient()
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView, newProgress: Int) {
                    progressBar.setProgressCompat(newProgress, true)
                    progressBar.visibility = if (newProgress >= 100) View.GONE else View.VISIBLE
                }

                override fun onReceivedTitle(view: WebView, title: String?) {
                    if (!title.isNullOrBlank()) toolbar.title = title
                }
            }
        }

        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(toolbar, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            addView(progressBar, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            addView(webView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        })

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (webView.canGoBack()) webView.goBack() else finish()
            }
        })

        if (savedInstanceState != null) webView.restoreState(savedInstanceState) else webView.loadUrl(url)
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menu.add(Menu.NONE, MENU_REFRESH, Menu.NONE, R.string.browser_refresh)
        menu.add(Menu.NONE, MENU_SHARE, Menu.NONE, R.string.browser_share)
        menu.add(Menu.NONE, MENU_OPEN_EXTERNAL, Menu.NONE, R.string.browser_open_in_browser)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        val current = webView.url ?: intent.getStringExtra(EXTRA_URL) ?: return false
        when (item.itemId) {
            MENU_REFRESH -> webView.reload()
            MENU_SHARE -> startActivity(Intent.createChooser(
                Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_SUBJECT, toolbar.title?.toString())
                    .putExtra(Intent.EXTRA_TEXT, current),
                getString(R.string.browser_share)
            ))
            MENU_OPEN_EXTERNAL -> openExternally(current)
            else -> return super.onOptionsItemSelected(item)
        }
        return true
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (::webView.isInitialized) webView.saveState(outState)
    }

    override fun onDestroy() {
        if (::webView.isInitialized) {
            webView.stopLoading()
            webView.destroy()
        }
        super.onDestroy()
    }

    private fun openExternally(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: ActivityNotFoundException) {
        }
    }

    private inner class BrowserClient : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val target = request.url.toString()
            VideoPlayer.youtubeIdOf(target)?.let { id ->
                startActivity(Intent(this@InAppBrowserActivity, VideoPlayer::class.java)
                    .putExtra(VideoPlayer.EXTRA_YOUTUBE_ID, id))
                return true
            }
            val scheme = request.url.scheme?.lowercase()
            if (scheme == "http" || scheme == "https") return false
            // mailto:, tel:, intent: vb. bağlantılar ilgili uygulamada açılır.
            openExternally(target)
            return true
        }

        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
            toolbar.subtitle = Uri.parse(url).host
        }
    }

    companion object {
        private const val EXTRA_URL = "url"
        private const val EXTRA_TITLE = "title"
        private const val MENU_REFRESH = 1
        private const val MENU_SHARE = 2
        private const val MENU_OPEN_EXTERNAL = 3

        /** YouTube videoları oynatıcıda, diğer bağlantılar uygulama içi tarayıcıda açılır. */
        fun open(context: Context, url: String, title: String? = null) {
            val youtubeId = VideoPlayer.youtubeIdOf(url)
            val intent = if (youtubeId != null) {
                Intent(context, VideoPlayer::class.java).putExtra(VideoPlayer.EXTRA_YOUTUBE_ID, youtubeId)
            } else {
                Intent(context, InAppBrowserActivity::class.java).putExtra(EXTRA_URL, url).putExtra(EXTRA_TITLE, title)
            }
            context.startActivity(intent)
        }
    }
}
