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

        var html = start.replace("</head>", "$themeCss</head>") + this + end

        if (html.contains("<a href=")) {
            html = html.replace("<a.*?>".toRegex(), "").replace("</a>", "")
        }

        return html
    }

    private fun cssColor(color: Int): String = String.format("#%06X", 0xFFFFFF and color)
}
