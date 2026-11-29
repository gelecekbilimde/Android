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
import android.text.TextUtils
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.content.ContextCompat
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.progressindicator.LinearProgressIndicator
import org.gelecekbilimde.R
import org.gelecekbilimde.ui.activitys.videoplayer.VideoPlayer

/**
 * Bilim Akışı'ndaki haber ve makaleleri uygulamadan çıkmadan açar.
 *
 * Önce kullanıcının kendi tarayıcısını Custom Tabs ile uygulamanın içinde açar; böylece
 * tarayıcıda açılan her site burada da açılır (aynı ağ ayarları, çerezler, reklam engelleyici).
 * Custom Tabs destekleyen tarayıcı yoksa yerleşik WebView'a düşer.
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
            setTitleTextColor(ContextCompat.getColor(context, R.color.on_primary))
            setSubtitleTextColor(ContextCompat.getColor(context, R.color.on_primary))
            navigationIcon = ContextCompat.getDrawable(context, R.drawable.baseline_arrow_back_white_24dp)
            navigationContentDescription = getString(R.string.browser_close)
            setNavigationOnClickListener { finish() }
        }
        setSupportActionBar(toolbar)
        toolbar.overflowIcon?.setTint(ContextCompat.getColor(this, R.color.on_primary))
        toolbar.navigationIcon?.setTint(ContextCompat.getColor(this, R.color.on_primary))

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
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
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

    private var failedUrl: String? = null

    private fun originalUrl(): String = intent.getStringExtra(EXTRA_URL).orEmpty()

    private fun loadOriginal() {
        val url = failedUrl ?: originalUrl()
        failedUrl = null
        webView.loadUrl(url)
    }

    /** Android'in İngilizce "Webpage not available" sayfası yerine Türkçe hata sayfası. */
    private fun showError(url: String) {
        val host = TextUtils.htmlEncode(Uri.parse(url).host ?: url)
        val title = TextUtils.htmlEncode(getString(R.string.browser_error_title))
        val message = TextUtils.htmlEncode(getString(R.string.browser_error_message, "\u0000")).replace("\u0000", "<b>$host</b>")
        val retry = TextUtils.htmlEncode(getString(R.string.browser_error_retry))
        val external = TextUtils.htmlEncode(getString(R.string.browser_open_in_browser))
        val html = """
            <!DOCTYPE html><html lang="tr"><head><meta charset="utf-8">
            <meta name="viewport" content="width=device-width,initial-scale=1">
            <style>
              body{font-family:sans-serif;margin:0;padding:32px 24px;color:#1b1b1b;background:#fff}
              @media (prefers-color-scheme:dark){body{color:#eee;background:#121212}}
              h1{font-size:22px;margin:0 0 12px} p{line-height:1.5;margin:0 0 24px}
              a{display:block;text-align:center;padding:14px;margin:0 0 12px;border-radius:24px;
                text-decoration:none;font-weight:bold;background:#0b6a83;color:#fff}
              a.ikincil{background:transparent;color:#0b6a83;border:1px solid #0b6a83}
            </style></head><body>
            <h1>$title</h1><p>$message</p>
            <a href="$SCHEME_RETRY://">$retry</a>
            <a class="ikincil" href="$SCHEME_EXTERNAL://">$external</a>
            </body></html>
        """.trimIndent()
        toolbar.title = getString(R.string.browser_error_title)
        webView.loadDataWithBaseURL(null, html, "text/html", "utf-8", url)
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
            when (request.url.scheme) {
                SCHEME_RETRY -> { loadOriginal(); return true }
                SCHEME_EXTERNAL -> { openExternally(failedUrl ?: originalUrl()); return true }
            }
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
            if (!url.startsWith("data:")) toolbar.subtitle = Uri.parse(url).host
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (!request.isForMainFrame) return
            failedUrl = request.url.toString()
            showError(failedUrl!!)
        }
    }

    companion object {
        private const val EXTRA_URL = "url"
        private const val EXTRA_TITLE = "title"
        private const val MENU_REFRESH = 1
        private const val MENU_SHARE = 2
        private const val MENU_OPEN_EXTERNAL = 3
        private const val SCHEME_RETRY = "gb-tekrar-dene"
        private const val SCHEME_EXTERNAL = "gb-tarayicida-ac"

        /** YouTube videoları oynatıcıda, diğer bağlantılar uygulama içi tarayıcıda açılır. */
        fun open(context: Context, url: String, title: String? = null) {
            val youtubeId = VideoPlayer.youtubeIdOf(url)
            if (youtubeId != null) {
                context.startActivity(Intent(context, VideoPlayer::class.java).putExtra(VideoPlayer.EXTRA_YOUTUBE_ID, youtubeId))
                return
            }
            if (openInCustomTab(context, url)) return
            context.startActivity(Intent(context, InAppBrowserActivity::class.java).putExtra(EXTRA_URL, url).putExtra(EXTRA_TITLE, title))
        }

        private fun openInCustomTab(context: Context, url: String): Boolean {
            val uri = Uri.parse(url)
            val scheme = uri.scheme?.lowercase()
            if (scheme != "http" && scheme != "https") return false
            val browserPackage = CustomTabsClient.getPackageName(context, null) ?: return false
            val color = ContextCompat.getColor(context, R.color.color_primary)
            val tab = CustomTabsIntent.Builder()
                .setDefaultColorSchemeParams(CustomTabColorSchemeParams.Builder().setToolbarColor(color).build())
                .setShowTitle(true)
                .setShareState(CustomTabsIntent.SHARE_STATE_ON)
                .build()
            tab.intent.setPackage(browserPackage)
            return try {
                tab.launchUrl(context, uri)
                true
            } catch (_: ActivityNotFoundException) {
                false
            }
        }
    }
}
