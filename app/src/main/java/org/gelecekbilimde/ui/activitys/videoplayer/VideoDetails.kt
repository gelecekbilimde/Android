package org.gelecekbilimde.ui.activitys.videoplayer

import android.content.Intent
import android.content.res.Configuration
import android.text.Spanned
import android.text.util.Linkify
import android.view.View
import androidx.core.text.HtmlCompat
import org.gelecekbilimde.databinding.ViewVideoDetailsBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Videonun altındaki başlık / kanal / açıklama alanı; iki oynatıcıda da (Play ve F-Droid) ortak. */
object VideoDetails {

    /** Dikey ekranda video alanının yüksekliği / genişliği (16:9'dan biraz yüksek: denetimlere yer kalsın). */
    const val PORTRAIT_RATIO = 0.66f

    const val EXTRA_TITLE = "videoTitle"
    const val EXTRA_DESCRIPTION = "videoDescription"
    const val EXTRA_CHANNEL = "videoChannel"
    const val EXTRA_DATE = "videoDate"

    fun putInto(intent: Intent, title: String?, description: String?, channel: String?, date: Date?): Intent =
        intent.putExtra(EXTRA_TITLE, title)
            .putExtra(EXTRA_DESCRIPTION, description)
            .putExtra(EXTRA_CHANNEL, channel)
            .putExtra(EXTRA_DATE, date?.time ?: 0L)

    fun bind(details: ViewVideoDetailsBinding, title: String?, description: CharSequence?, channel: String?, date: Long) {
        details.videoTitle.text = title.orEmpty()
        details.videoTitle.visibility = if (title.isNullOrBlank()) View.GONE else View.VISIBLE
        val meta = listOfNotNull(
            channel?.takeIf { it.isNotBlank() },
            date.takeIf { it > 0 }?.let { SimpleDateFormat("d MMMM yyyy", Locale("tr")).format(Date(it)) },
        ).joinToString(" · ")
        details.videoMeta.text = meta
        details.videoMeta.visibility = if (meta.isEmpty()) View.GONE else View.VISIBLE
        setDescription(details, description)
    }

    /** Açıklamayı (tam hâli geldiğinde de) yerleştirir; uzunsa katlı başlar, "Devamı" ile açılır. */
    fun setDescription(details: ViewVideoDetailsBinding, description: CharSequence?) {
        val text = description?.takeIf { it.isNotBlank() }
        details.descriptionCard.visibility = if (text == null && details.videoMeta.text.isNullOrEmpty()) View.GONE else View.VISIBLE
        details.videoDescription.visibility = if (text == null) View.GONE else View.VISIBLE
        details.videoDescription.text = text ?: ""
        if (text != null && text !is Spanned) Linkify.addLinks(details.videoDescription, Linkify.WEB_URLS)
        details.videoDescription.movementMethod = android.text.method.LinkMovementMethod.getInstance()
        setExpanded(details, false)
        details.videoDescription.post {
            val layout = details.videoDescription.layout
            val truncated = layout != null && layout.lineCount > 0 && layout.getEllipsisCount(layout.lineCount - 1) > 0
            details.descriptionToggle.visibility = if (truncated || details.videoDescription.lineCount > COLLAPSED_LINES) View.VISIBLE else View.GONE
        }
        val toggle = View.OnClickListener {
            if (details.descriptionToggle.visibility == View.VISIBLE) setExpanded(details, details.videoDescription.maxLines == COLLAPSED_LINES)
        }
        details.descriptionToggle.setOnClickListener(toggle)
        details.descriptionCard.setOnClickListener(toggle)
    }

    private fun setExpanded(details: ViewVideoDetailsBinding, expanded: Boolean) {
        details.videoDescription.maxLines = if (expanded) Int.MAX_VALUE else COLLAPSED_LINES
        details.descriptionToggle.setText(if (expanded) org.gelecekbilimde.R.string.podcast_less else org.gelecekbilimde.R.string.podcast_more)
        details.descriptionToggle.setIconResource(if (expanded) org.gelecekbilimde.R.drawable.ic_expand_less_24 else org.gelecekbilimde.R.drawable.ic_expand_more_24)
    }

    private const val COLLAPSED_LINES = 4

    fun bindFromIntent(details: ViewVideoDetailsBinding, intent: Intent): Boolean {
        val title = intent.getStringExtra(EXTRA_TITLE)
        val description = intent.getStringExtra(EXTRA_DESCRIPTION)
        if (title == null && description == null) return false
        bind(details, title, description, intent.getStringExtra(EXTRA_CHANNEL), intent.getLongExtra(EXTRA_DATE, 0L))
        return true
    }

    fun html(text: String): CharSequence = HtmlCompat.fromHtml(text, HtmlCompat.FROM_HTML_MODE_COMPACT).trim()

    /** Dikey ekranda video üstte 16:9, açıklama altında; yatay ekranda ve küçük pencerede video tam ekran. */
    fun isFullscreen(configuration: Configuration, inPip: Boolean) =
        inPip || configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
}
