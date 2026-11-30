package org.gelecekbilimde.ui.fragments.articledetail

import android.annotation.SuppressLint
import android.os.Bundle
import android.util.Base64
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.JavascriptInterface
import android.webkit.WebResourceResponse
import okhttp3.OkHttpClient
import okhttp3.Request
import android.webkit.WebView
import android.util.TypedValue
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.bottomsheet.BottomSheetDialog
import org.gelecekbilimde.data.article.ArticleSources
import org.json.JSONArray
import android.webkit.WebViewClient
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.findNavController
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.google.android.material.appbar.AppBarLayout
import org.gelecekbilimde.ui.activitys.browser.InAppBrowserActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import android.content.Intent
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import org.gelecekbilimde.player.PlayerConnection
import org.gelecekbilimde.reader.ArticleSpeaker
import org.gelecekbilimde.reader.ReaderPreferences
import org.gelecekbilimde.reader.ReaderSettingsSheet
import org.json.JSONObject
import dagger.hilt.android.AndroidEntryPoint
import org.gelecekbilimde.BuildConfig
import org.gelecekbilimde.R
import org.gelecekbilimde.data.model.SectionType
import org.gelecekbilimde.databinding.FragmentDetailArticleBinding
import org.gelecekbilimde.util.HtmlHelper.htmlInject
import org.gelecekbilimde.util.StringExtension.Companion.capitalize

/**
 *
 * @author ferhatozcelik
 * @since 2023-04-01
 */

@AndroidEntryPoint
class ArticleDetailFragment : Fragment(R.layout.fragment_detail_article), ReaderSettingsSheet.Listener {

    private val viewModel: ArticleDetailViewModel by viewModels()
    private lateinit var binding: FragmentDetailArticleBinding

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        binding = FragmentDetailArticleBinding.inflate(inflater, container, false)

        val articleId = arguments?.getInt("articleId")
        val sectionType = arguments?.getString("sectionType")

        if (sectionType != null && articleId != null) {
            if (sectionType == SectionType.LIVE.toString()) {
                viewModel.getArticleById(articleId).observe(viewLifecycleOwner) {
                    if (it != null){
                        if (it.articleId != null){
                            initData(articleId, it.articleTitle.toString(), it.authorName.toString(), it.articleImageUrl, it.articleContent.toString(), it.articleCreateAtDate)
                        }
                    }
                }

            } else if (sectionType == SectionType.MARKED.toString()) {
                viewModel.getMarkedArticleById(articleId).observe(viewLifecycleOwner) {
                    if (it != null){
                        if (it.articleId != null){
                            initData(articleId, it.articleTitle.toString(), it.authorName.toString(), it.articleImageUrl, it.articleContent.toString(), it.articleCreateAtDate)
                        }
                    }
                }
            }
        }

        return binding.root
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun initData(
        postId: Int,
        itemArticleTitle: String,
        itemAuthorName: String,
        itemArticleImageUrl: String,
        itemArticleContent: String,
        createdAt: Date?,
    ) {
        binding.apply {
            backButton.setOnClickListener {
                activity?.findNavController(R.id.navHostFragment)?.popBackStack()
            }

            val title = itemArticleTitle.capitalize()
            articleTitle.text = title
            authorName.text = itemAuthorName.capitalize()
            articleDate.text = createdAt?.let { SimpleDateFormat("d MMMM yyyy", Locale("tr")).format(it) }.orEmpty()
            articleDate.visibility = if (createdAt == null) View.GONE else View.VISIBLE

            // Kapak kaybolunca başlık araç çubuğunda görünür.
            appBar.addOnOffsetChangedListener(AppBarLayout.OnOffsetChangedListener { bar, offset ->
                val collapsed = abs(offset) >= bar.totalScrollRange - toolbar.height
                toolbar.title = if (collapsed) title else null
            })

            Glide.with(requireContext()).load(itemArticleImageUrl).centerCrop()
                .diskCacheStrategy(DiskCacheStrategy.RESOURCE).into(imageViewContent)

            // Okuma ayarları ve sesli dinleme
            readerButton.setOnClickListener {
                if (childFragmentManager.findFragmentByTag(ReaderSettingsSheet.TAG) == null) {
                    ReaderSettingsSheet().show(childFragmentManager, ReaderSettingsSheet.TAG)
                }
            }
            articleKey = "${arguments?.getString("sectionType")}-${arguments?.getInt("articleId")}"
            listenButton.setOnClickListener {
                onListenClicked(title, itemAuthorName.capitalize(), itemArticleContent, itemArticleImageUrl)
            }
            applyReaderChrome(ReaderPreferences.load(requireContext()))

            val readerStyle = "<style id=\"gb-reader\">" +
                ReaderPreferences.css(requireContext(), ReaderPreferences.load(requireContext())) + "</style>"
            val unencodedHtml = itemArticleContent.htmlInject(requireContext()).replace("</head>", "$readerStyle</head>")

            articleWebview.setBackgroundColor(android.graphics.Color.TRANSPARENT)
            articleWebview.isVerticalScrollBarEnabled = false
            articleWebview.settings.javaScriptEnabled = true
            // Yakınlaştırma düğmeleri metnin üstünde duruyordu; parmakla yakınlaştırma açık kalır.
            articleWebview.settings.builtInZoomControls = true
            articleWebview.settings.displayZoomControls = false
            if (BuildConfig.DEBUG) WebView.setWebContentsDebuggingEnabled(true)
            articleWebview.addJavascriptInterface(ReaderBridge(), "GBReader")
            articleWebview.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String) {
                    articleWebview.visibility = View.VISIBLE
                    loading.visibility = View.GONE
                    pageReady = true
                    appendSourcesIfReady()
                    // Test sürümü: görsel raporu (sayfa yüklendikten birkaç saniye sonra).
                    if (BuildConfig.DEBUG) view.postDelayed({ view.evaluateJavascript("gbImageReport()", null) }, 6_000)
                }

                // Görselleri WebView yerine uygulama kendisi indirir (kapak görsellerini indiren yolla aynı).
                // Bazı cihazlarda WebView'ın kendi istekleri site tarafından reddediliyor ve görseller
                // kırık görünüyordu; liste ekranındaki kapaklar ise aynı cihazda sorunsuz yükleniyor.
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                    val uri = request.url
                    val path = uri.path.orEmpty().lowercase(Locale.US)
                    val isImage = IMAGE_EXTENSIONS.any { path.endsWith(it) }
                    if (request.method != "GET" || !isImage || (uri.scheme != "https" && uri.scheme != "http")) return null
                    return runCatching {
                        val response = imageClient.newCall(
                            Request.Builder().url(uri.toString())
                                .header("User-Agent", IMAGE_USER_AGENT)
                                .header("Accept", "image/avif,image/webp,image/png,image/jpeg,image/*;q=0.8,*/*;q=0.5")
                                .header("Referer", "https://$BASE_HOST/")
                                .build()
                        ).execute()
                        val body = response.body
                        if (!response.isSuccessful || body == null) {
                            response.close()
                            return@runCatching null
                        }
                        val mime = body.contentType()?.let { "${it.type}/${it.subtype}" } ?: "image/*"
                        WebResourceResponse(mime, null, body.byteStream()).apply {
                            responseHeaders = mapOf("Cache-Control" to "max-age=86400", "Access-Control-Allow-Origin" to "*")
                        }
                    }.getOrNull()
                }

                // Dış bağlantılar uygulama içinde (Custom Tabs) açılır; sayfa içi (#) bağlantıları betik işler.
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val uri = request.url
                    if (uri.fragment != null && uri.host == BASE_HOST && (uri.path.isNullOrEmpty() || uri.path == "/")) return true
                    if (uri.scheme == "http" || uri.scheme == "https") {
                        InAppBrowserActivity.open(requireContext(), uri.toString())
                        return true
                    }
                    return false
                }
            }
            tocButton.setOnClickListener { showToc() }
            // Gerçek site adresiyle yüklenir: görseller sitenin kendi sayfasındaki gibi istenir,
            // göreli adresler ve sayfa içi bağlantılar çalışır.
            pageReady = false
            articleWebview.loadDataWithBaseURL("https://$BASE_HOST/", unencodedHtml, "text/html", "UTF-8", null)
            loadSources(postId)
        }
    }


    // ------------------------------------------------------------------ içindekiler ve kaynakça

    private data class TocEntry(val id: String, val level: Int, val text: String)

    private var toc: List<TocEntry> = emptyList()
    private var pageReady = false
    private var sourcesHtml: String? = null
    private var sourcesAppended = false

    /** Sayfadaki betikten (assets/article_reader.js) gelen çağrılar; WebView iş parçacığında çalışır. */
    private inner class ReaderBridge {
        @JavascriptInterface
        fun onToc(json: String) {
            val entries = runCatching {
                val array = JSONArray(json)
                (0 until array.length()).map { i ->
                    val o = array.getJSONObject(i)
                    TocEntry(o.getString("id"), o.optInt("level", 2), o.getString("text"))
                }
            }.getOrDefault(emptyList())
            view?.post {
                toc = entries
                _bindingOrNull()?.tocButton?.let { if (entries.isEmpty()) it.hide() else it.show() }
            }
        }

        @JavascriptInterface
        fun onScrollTarget(cssY: Double) {
            view?.post { scrollToContent(cssY) }
        }

        @JavascriptInterface
        fun onContentLoaded(height: Double) {
            view?.post { _bindingOrNull()?.articleWebview?.requestLayout() }
        }
    }

    private fun showToc() {
        val entries = toc
        if (entries.isEmpty()) return
        val context = requireContext()
        val dialog = BottomSheetDialog(context)
        val density = resources.displayMetrics.density
        val list = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, (8 * density).toInt(), 0, (24 * density).toInt())
        }
        list.addView(TextView(context).apply {
            setText(R.string.toc_title)
            setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleLarge)
            setPadding((24 * density).toInt(), (8 * density).toInt(), (24 * density).toInt(), (12 * density).toInt())
        })
        val minLevel = entries.minOf { it.level }
        val selectable = TypedValue().also { context.theme.resolveAttribute(android.R.attr.selectableItemBackground, it, true) }
        for (entry in entries) {
            list.addView(TextView(context).apply {
                text = entry.text
                setTextAppearance(
                    if (entry.level == minLevel) com.google.android.material.R.style.TextAppearance_Material3_BodyLarge
                    else com.google.android.material.R.style.TextAppearance_Material3_BodyMedium
                )
                val indent = (24 + 16 * (entry.level - minLevel)) * density
                setPadding(indent.toInt(), (12 * density).toInt(), (24 * density).toInt(), (12 * density).toInt())
                setBackgroundResource(selectable.resourceId)
                setOnClickListener {
                    dialog.dismiss()
                    _bindingOrNull()?.articleWebview?.evaluateJavascript("gbScrollTo(${JSONObject.quote(entry.id)})", null)
                }
            })
        }
        dialog.setContentView(androidx.core.widget.NestedScrollView(context).apply { addView(list) })
        dialog.show()
    }

    /** Sayfa içindeki konuma (CSS pikseli) git: WebView kaydırma alanının içinde. */
    private fun scrollToContent(cssY: Double) {
        val b = _bindingOrNull() ?: return
        b.appBar.setExpanded(false, true)
        val target = b.articleWebview.top + (cssY * resources.displayMetrics.density).toInt() -
            (8 * resources.displayMetrics.density).toInt()
        b.scroll.smoothScrollTo(0, target.coerceAtLeast(0))
    }

    private fun loadSources(postId: Int) {
        sourcesHtml = null
        sourcesAppended = false
        viewLifecycleOwner.lifecycleScope.launch {
            val sources = runCatching { ArticleSources.load(postId) }.getOrDefault(emptyList())
            if (sources.isNotEmpty()) {
                sourcesHtml = ArticleSources.toHtml(getString(R.string.article_sources), sources)
                appendSourcesIfReady()
            }
        }
    }

    private fun appendSourcesIfReady() {
        val html = sourcesHtml ?: return
        if (!pageReady || sourcesAppended) return
        sourcesAppended = true
        _bindingOrNull()?.articleWebview?.evaluateJavascript("gbAppendSources(${JSONObject.quote(html)})", null)
    }

    // ------------------------------------------------------------------ okuma ayarları

    override fun onReaderSettingsChanged(settings: ReaderPreferences.Settings) {
        val css = ReaderPreferences.css(requireContext(), settings)
        binding.articleWebview.evaluateJavascript(
            "(function(){var s=document.getElementById('gb-reader');if(s)s.textContent=${JSONObject.quote(css)};})()", null
        )
        applyReaderChrome(settings)
    }

    /** Okuma teması yalnızca metin alanını değil, başlığı ve arka planı da kapsar. */
    private fun applyReaderChrome(settings: ReaderPreferences.Settings) {
        val colors = ReaderPreferences.colors(requireContext(), settings.theme)
        binding.scroll.setBackgroundColor(colors.background)
        binding.articleWebview.setBackgroundColor(colors.background)
        binding.articleTitle.setTextColor(colors.text)
        binding.articleTitle.textSize = 26f * settings.textScale.coerceIn(80, 140) / 100f
    }

    // ------------------------------------------------------------------ sesli dinleme

    private var articleKey: String = ""
    private var controller: MediaController? = null
    private var disconnectPlayer: (() -> Unit)? = null

    private fun onListenClicked(title: String, author: String, html: String, imageUrl: String?) {
        val c = controller
        if (c != null && ArticleSpeaker.isCurrent(c, articleKey)) {
            if (c.isPlaying) c.pause() else c.play()
            return
        }
        ArticleSpeaker.speak(requireContext(), articleKey, title, author, html, imageUrl)
    }

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = updateListenButton()
    }

    private fun updateListenButton() {
        val b = _bindingOrNull() ?: return
        val state = ArticleSpeaker.state.value
        val c = controller
        when {
            state is ArticleSpeaker.State.Preparing && state.articleKey == articleKey -> {
                b.listenButton.isEnabled = false
                b.listenButton.setText(R.string.listen_preparing)
            }
            c != null && ArticleSpeaker.isCurrent(c, articleKey) -> {
                b.listenButton.isEnabled = true
                b.listenButton.setText(if (c.isPlaying) R.string.listen_pause else R.string.listen_resume)
                b.listenButton.setIconResource(if (c.isPlaying) R.drawable.ic_pause_24 else R.drawable.ic_play_24)
            }
            else -> {
                b.listenButton.isEnabled = true
                b.listenButton.setText(R.string.listen)
                b.listenButton.setIconResource(R.drawable.ic_headphones_24)
            }
        }
    }

    private fun _bindingOrNull(): FragmentDetailArticleBinding? = if (::binding.isInitialized && view != null) binding else null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                ArticleSpeaker.state.collect { state ->
                    updateListenButton()
                    if (state is ArticleSpeaker.State.Error && state.articleKey == articleKey) showSpeechError(state.reason)
                }
            }
        }
    }

    private fun showSpeechError(reason: ArticleSpeaker.Reason) {
        ArticleSpeaker.acknowledgeError()
        when (reason) {
            ArticleSpeaker.Reason.NO_TURKISH -> MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.tts_no_turkish_title)
                .setMessage(R.string.tts_no_turkish)
                .setPositiveButton(R.string.tts_install) { _, _ ->
                    runCatching { startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)) }
                }
                .setNegativeButton(R.string.dialog_cancel, null)
                .show()
            ArticleSpeaker.Reason.NO_ENGINE ->
                Toast.makeText(requireContext(), R.string.tts_unavailable, Toast.LENGTH_LONG).show()
            ArticleSpeaker.Reason.FAILED ->
                Toast.makeText(requireContext(), R.string.alert_error, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onStart() {
        super.onStart()
        disconnectPlayer = PlayerConnection.connect(requireContext()) { c ->
            controller = c
            c.addListener(playerListener)
            updateListenButton()
        }
    }

    override fun onStop() {
        controller?.removeListener(playerListener)
        controller = null
        disconnectPlayer?.invoke()
        disconnectPlayer = null
        super.onStop()
    }

    private companion object {
        const val BASE_HOST = "gelecekbilimde.net"
        val IMAGE_EXTENSIONS = listOf(".png", ".jpg", ".jpeg", ".webp", ".gif", ".avif", ".svg")
        const val IMAGE_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0 Mobile Safari/537.36 GelecekBilimde"
        val imageClient: OkHttpClient by lazy {
            OkHttpClient.Builder().callTimeout(30, java.util.concurrent.TimeUnit.SECONDS).build()
        }
    }
}
