package org.gelecekbilimde.ui.podcast

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import org.gelecekbilimde.R
import org.gelecekbilimde.data.podcast.PodcastEpisode
import org.gelecekbilimde.databinding.ItemPodcastBinding
import java.text.SimpleDateFormat
import java.util.Locale

class PodcastAdapter(
    private val onPlay: (PodcastEpisode) -> Unit,
) : ListAdapter<PodcastEpisode, PodcastAdapter.Holder>(Diff) {

    var playingId: String? = null
        set(value) {
            if (field == value) return
            field = value
            notifyDataSetChanged()
        }

    class Holder(val binding: ItemPodcastBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemPodcastBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val episode = getItem(position)
        holder.binding.apply {
            episodeTitle.text = episode.title
            episodeMeta.text = meta(episode)
            Glide.with(artwork).load(episode.imageUrl).placeholder(R.drawable.icon).into(artwork)
            val isPlaying = playingId == "podcast:${episode.id}"
            playButton.setIconResource(if (isPlaying) R.drawable.ic_pause_24 else R.drawable.ic_play_24)
            playButton.setOnClickListener { onPlay(episode) }
            root.setOnClickListener { onPlay(episode) }
        }
    }

    private fun meta(e: PodcastEpisode): String {
        val date = e.publishedAt?.let { SimpleDateFormat("d MMMM yyyy", Locale("tr")).format(it) }
        return listOfNotNull(date, e.durationSeconds?.let(::formatDuration)).joinToString(" · ")
    }

    object Diff : DiffUtil.ItemCallback<PodcastEpisode>() {
        override fun areItemsTheSame(a: PodcastEpisode, b: PodcastEpisode) = a.id == b.id
        override fun areContentsTheSame(a: PodcastEpisode, b: PodcastEpisode) = a == b
    }

    companion object {
        fun formatDuration(seconds: Long): String {
            val h = seconds / 3600
            val m = (seconds % 3600) / 60
            return if (h > 0) "$h sa $m dk" else "${maxOf(m, 1)} dk"
        }
    }
}
