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
class ArticleDetailFragment : Fragment(R.layout.fragment_detail_article) {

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

            val unencodedHtml = itemArticleContent.htmlInject(requireContext())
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

}