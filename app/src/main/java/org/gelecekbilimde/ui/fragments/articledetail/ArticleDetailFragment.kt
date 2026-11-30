package org.gelecekbilimde.ui.fragments.articledetail

import android.annotation.SuppressLint
import android.os.Bundle
import android.util.Base64
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebView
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
                            initData(it.articleTitle.toString(), it.authorName.toString(), it.articleImageUrl, it.articleContent.toString(), it.articleCreateAtDate)
                        }
                    }
                }

            } else if (sectionType == SectionType.MARKED.toString()) {
                viewModel.getMarkedArticleById(articleId).observe(viewLifecycleOwner) {
                    if (it != null){
                        if (it.articleId != null){
                            initData(it.articleTitle.toString(), it.authorName.toString(), it.articleImageUrl, it.articleContent.toString(), it.articleCreateAtDate)
                        }
                    }
                }
            }
        }

        return binding.root
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun initData(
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
            val encodedHtml = Base64.encodeToString(unencodedHtml.toByteArray(), Base64.NO_PADDING)

            articleWebview.setBackgroundColor(android.graphics.Color.TRANSPARENT)
            articleWebview.isVerticalScrollBarEnabled = false
            articleWebview.settings.javaScriptEnabled = true
            // Yakınlaştırma düğmeleri metnin üstünde duruyordu; parmakla yakınlaştırma açık kalır.
            articleWebview.settings.builtInZoomControls = true
            articleWebview.settings.displayZoomControls = false
            articleWebview.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String) {
                    articleWebview.visibility = View.VISIBLE
                    loading.visibility = View.GONE
                }

                // Yazıdaki bağlantılar uygulama içinde (Custom Tabs) açılır.
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val link = request.url.toString()
                    if (link.startsWith("http")) {
                        InAppBrowserActivity.open(requireContext(), link)
                        return true
                    }
                    return false
                }
            }
            articleWebview.loadData(encodedHtml, "text/html", "base64")
        }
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
                .setNegativeButton(android.R.string.cancel, null)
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
}
