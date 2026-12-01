package org.gelecekbilimde.ui.adapters

import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import org.gelecekbilimde.data.feed.FeedItem
import org.gelecekbilimde.data.feed.FeedType
import org.gelecekbilimde.databinding.ItemFeedBinding
import org.gelecekbilimde.databinding.ItemFeedImageBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class FeedAdapter(
    private val onClick: (FeedItem) -> Unit
) : ListAdapter<FeedItem, RecyclerView.ViewHolder>(DIFF) {

    override fun getItemViewType(position: Int): Int =
        if (getItem(position).imageUrl.isNullOrBlank()) TYPE_TEXT else TYPE_IMAGE

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == TYPE_IMAGE) {
            ImageViewHolder(ItemFeedImageBinding.inflate(inflater, parent, false))
        } else {
            TextViewHolder(ItemFeedBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val item = getItem(position)
        when (holder) {
            is ImageViewHolder -> holder.bind(item)
            is TextViewHolder -> holder.bind(item)
        }
    }

    /** Görselsiz kart (Aftergleam benzeri): konu satırı, serif başlık, özet, kaynak. */
    inner class TextViewHolder(private val binding: ItemFeedBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: FeedItem) {
            binding.meta.text = metaLine(item)
            binding.title.text = item.title
            binding.summary.text = item.summary.orEmpty()
            binding.summary.visibility = if (item.summary.isNullOrBlank()) View.GONE else View.VISIBLE
            binding.source.text = secondaryLine(item, withAuthor = true)
            binding.share.setOnClickListener { share(it, item) }
            binding.root.setOnClickListener { onClick(item) }
        }
    }

    /** Görselli kart (Feeder benzeri): büyük görsel, başlık, kaynak baş harfleri ve zaman. */
    inner class ImageViewHolder(private val binding: ItemFeedImageBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: FeedItem) {
            binding.meta.text = metaLine(item)
            binding.title.text = item.title
            binding.source.text = secondaryLine(item, withAuthor = false)
            val name = item.sourceName.orEmpty()
            binding.avatar.text = initials(name)
            binding.avatar.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(avatarColor(name))
            }
            Glide.with(binding.image).load(item.imageUrl).centerCrop().into(binding.image)
            binding.share.setOnClickListener { share(it, item) }
            binding.root.setOnClickListener { onClick(item) }
        }
    }

    private fun metaLine(item: FeedItem): String =
        "● " + listOfNotNull(
            item.reason?.let { "eşleşen: $it" }, item.notice, item.categoryLabel, FeedType.labelOf(item.type)
        ).joinToString(" · ")

    private fun secondaryLine(item: FeedItem, withAuthor: Boolean): String {
        if (item.type == FeedType.EVENT.value) {
            val start = parseDate(item.eventStartAt)
            val date = start?.let { SimpleDateFormat("d MMMM, HH:mm", trLocale).format(it) }
            val place = if (item.online == true) "Çevrim içi" else item.eventCity
            return listOfNotNull(date, place).joinToString(" · ")
        }
        val published = parseDate(item.publishedAt)?.let { relativeTime(it) }
        val author = item.author?.takeIf { withAuthor && it != item.sourceName }
        // Yayınlarda alan etiketi (ör. astro-ph.GA) da gösterilir.
        val tag = item.tags?.firstOrNull()?.takeIf { withAuthor && item.type == FeedType.PAPER.value }
        return listOfNotNull(author, tag, item.sourceName, published).joinToString(" · ")
    }

    private fun share(view: View, item: FeedItem) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, item.title)
            putExtra(Intent.EXTRA_TEXT, "${item.title}\n${item.url}")
        }
        view.context.startActivity(Intent.createChooser(intent, "Paylaş"))
    }

    companion object {
        private const val TYPE_TEXT = 0
        private const val TYPE_IMAGE = 1

        /** Kaynağın baş harfleri: "Ars Technica" → "AT", "arXiv" → "AR". */
        internal fun initials(name: String): String {
            val words = name.split(' ', '-', '&').filter { it.isNotBlank() && it[0].isLetterOrDigit() }
            return when {
                words.size >= 2 -> "${words[0][0]}${words[1][0]}"
                words.size == 1 -> words[0].take(2)
                else -> "?"
            }.uppercase(trLocale)
        }

        /** Her kaynağa sabit, okunaklı (beyaz yazı) bir renk. */
        private val AVATAR_COLORS = intArrayOf(
            0xFF096882.toInt(), 0xFF00873A.toInt(), 0xFFB3261E.toInt(), 0xFF6750A4.toInt(),
            0xFF8C5000.toInt(), 0xFF006A6A.toInt(), 0xFF984061.toInt(), 0xFF3A5BA0.toInt()
        )

        private fun avatarColor(name: String): Int =
            AVATAR_COLORS[(name.hashCode() and Int.MAX_VALUE) % AVATAR_COLORS.size]

        private val DIFF = object : DiffUtil.ItemCallback<FeedItem>() {
            override fun areItemsTheSame(oldItem: FeedItem, newItem: FeedItem) = oldItem.id == newItem.id
            override fun areContentsTheSame(oldItem: FeedItem, newItem: FeedItem) = oldItem == newItem
        }

        private val trLocale = Locale("tr")

        /**
         * "53 dakika önce" gibi Türkçe göreli zaman. DateUtils sistem dilini kullandığı için
         * telefon İngilizceyken "53 minutes ago" yazıyordu.
         */
        private fun relativeTime(date: Date, now: Long = System.currentTimeMillis()): String {
            val minutes = ((now - date.time) / 60_000L).coerceAtLeast(0)
            val hours = minutes / 60
            val days = hours / 24
            return when {
                minutes < 1 -> "az önce"
                minutes < 60 -> "$minutes dakika önce"
                hours < 24 -> "$hours saat önce"
                days == 1L -> "dün"
                days < 7 -> "$days gün önce"
                else -> SimpleDateFormat("d MMMM yyyy", trLocale).format(date)
            }
        }

        /** Backend tarihleri UTC ISO-8601 gönderir: 2026-11-29T10:00:00Z */
        private fun parseDate(value: String?): Date? {
            if (value.isNullOrBlank()) return null
            return listOf("yyyy-MM-dd'T'HH:mm:ss'Z'", "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").firstNotNullOfOrNull { pattern ->
                runCatching {
                    SimpleDateFormat(pattern, Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.parse(value)
                }.getOrNull()
            }
        }
    }
}
