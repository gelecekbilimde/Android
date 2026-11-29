package org.gelecekbilimde.ui.adapters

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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class FeedAdapter(
    private val onClick: (FeedItem) -> Unit
) : ListAdapter<FeedItem, FeedAdapter.ViewHolder>(DIFF) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemFeedBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ViewHolder(private val binding: ItemFeedBinding) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: FeedItem) {
            binding.meta.text = listOfNotNull(FeedType.labelOf(item.type), item.categoryLabel).joinToString(" · ")
            binding.title.text = item.title
            binding.summary.text = item.summary.orEmpty()
            binding.summary.visibility = if (item.summary.isNullOrBlank()) View.GONE else View.VISIBLE
            binding.source.text = secondaryLine(item)

            if (item.imageUrl.isNullOrBlank()) {
                binding.image.visibility = View.GONE
                Glide.with(binding.image).clear(binding.image)
            } else {
                binding.image.visibility = View.VISIBLE
                Glide.with(binding.image).load(item.imageUrl).centerCrop().into(binding.image)
            }
            binding.root.setOnClickListener { onClick(item) }
        }

        private fun secondaryLine(item: FeedItem): String {
            if (item.type == FeedType.EVENT.value) {
                val start = parseDate(item.eventStartAt)
                val date = start?.let { SimpleDateFormat("d MMMM, HH:mm", Locale("tr")).format(it) }
                val place = if (item.online == true) "Çevrim içi" else item.eventCity
                return listOfNotNull(date, place).joinToString(" · ")
            }
            val published = parseDate(item.publishedAt)?.let { relativeTime(it) }
            return listOfNotNull(item.sourceName, published).joinToString(" · ")
        }
    }

    companion object {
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
