package org.gelecekbilimde.util

import android.content.Context
import androidx.core.content.ContextCompat
import org.gelecekbilimde.R

/**
 *
 * @author ferhatozcelik
 * @since 2023-04-02
 */

object HtmlHelper {

    fun String.htmlInject(context: Context): String {
        val start = context.assets.open("template_start.html").bufferedReader().use { it.readText() }
        val end = context.assets.open("template_end.html").bufferedReader().use { it.readText() }

        // Makale metni uygulamanın temasına (açık / koyu / Material You) uyar.
        val background = cssColor(ContextCompat.getColor(context, R.color.background))
        val text = cssColor(ContextCompat.getColor(context, R.color.color_primary_dark))
        val accent = cssColor(ContextCompat.getColor(context, R.color.color_primary))
        val themeCss = "<style>html,body{background-color:$background !important;color:$text !important}" +
            "h1,h2,h3,h4,h5,h6,p,li,span,figcaption,blockquote,td,th{color:$text !important}" +
            "a{color:$accent !important}</style>"

        // Görselleri yükleyen, içindekileri çıkaran ve kaynakçayı ekleyen betik (assets/article_reader.js).
        // Bağlantılar artık silinmiyor: kaynakça ve içindekiler bağlantıları çalışmalı; dış bağlantılar
        // ArticleDetailFragment'te uygulama içi tarayıcıda açılır.
        val script = context.assets.open("article_reader.js").bufferedReader().use { it.readText() }
        val body = end.replace("</body>", "<script>$script</script></body>")
        return start.replace("</head>", "$themeCss</head>") + this + body
    }

    private fun cssColor(color: Int): String = String.format("#%06X", 0xFFFFFF and color)
}
