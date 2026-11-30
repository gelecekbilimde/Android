package org.gelecekbilimde.ui.fragments.podcast

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.text.HtmlCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch
import org.gelecekbilimde.R
import org.gelecekbilimde.data.podcast.PodcastEpisode
import org.gelecekbilimde.data.podcast.PodcastFeed
import org.gelecekbilimde.data.podcast.PodcastRepository
import org.gelecekbilimde.databinding.FragmentPodcastBinding
import org.gelecekbilimde.databinding.ItemPodcastHeaderBinding
import org.gelecekbilimde.player.PlayerConnection
import org.gelecekbilimde.player.PlayerMedia
import org.gelecekbilimde.ui.podcast.NowPlayingSheet
import org.gelecekbilimde.ui.podcast.PodcastAdapter

/** Podcast sekmesi: podcast bilgisi (kapak, ad, yapımcı, açıklama) ve bölümler. */
class PodcastFragment : Fragment() {

    private var _binding: FragmentPodcastBinding? = null
    private val binding get() = _binding!!

    private val episodeAdapter = PodcastAdapter(
        onPlay = { togglePlay(it) },
        onOpen = { playAndOpen(it) },
    )
    private val headerAdapter = HeaderAdapter()
    private var feed: PodcastFeed? = null
    private var errorSnackbar: Snackbar? = null
    private var controller: MediaController? = null
    private var disconnect: (() -> Unit)? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentPodcastBinding.inflate(inflater, container, false)
        binding.episodeList.adapter = ConcatAdapter(headerAdapter, episodeAdapter)
        load()
        return binding.root
    }

    private fun load(force: Boolean = false) {
        errorSnackbar?.dismiss()
        binding.loading.visibility = if (feed == null) View.VISIBLE else View.GONE
        viewLifecycleOwner.lifecycleScope.launch {
            runCatching { PodcastRepository.feed(force) }
                .onSuccess {
                    feed = it
                    headerAdapter.feed = it
                    episodeAdapter.submitList(it.episodes)
                }
                .onFailure {
                    _binding?.let { b ->
                        // Gezinme çubuğunun üstünde dursun ve sekmeden çıkınca kapansın; yoksa
                        // ekranın en altına yerleşip gezinme çubuğunu kapatıyor, dokunuşları yutuyordu.
                        errorSnackbar = Snackbar.make(b.root, R.string.podcast_load_error, Snackbar.LENGTH_INDEFINITE)
                            .setAction(R.string.browser_error_retry) { load(true) }
                            .setAnchorView(requireActivity().findViewById<View>(R.id.bottomNavigationView))
                            .also { it.show() }
                    }
                }
            _binding?.loading?.visibility = View.GONE
        }
    }

    private fun item(episode: PodcastEpisode): MediaItem {
        val f = feed
        val title = f?.title?.takeIf { it.isNotBlank() } ?: getString(R.string.podcast_title)
        val author = f?.author?.takeIf { it.isNotBlank() } ?: getString(R.string.app_name)
        return PlayerMedia.podcast(episode, title, author)
    }

    /** Oynat düğmesi: aynı bölümse duraklat/sürdür, değilse başlat. */
    private fun togglePlay(episode: PodcastEpisode) {
        val c = controller ?: return
        if (c.currentMediaItem?.mediaId == "podcast:${episode.id}") {
            if (c.isPlaying) c.pause() else c.play()
            return
        }
        c.setMediaItem(item(episode))
        c.prepare()
        c.play()
    }

    /** Satıra dokunma: bölümü çal ve tam oynatıcıyı (bölüm notlarıyla) aç. */
    private fun playAndOpen(episode: PodcastEpisode) {
        val c = controller ?: return
        if (c.currentMediaItem?.mediaId != "podcast:${episode.id}") {
            c.setMediaItem(item(episode))
            c.prepare()
            c.play()
        }
        val fm = parentFragmentManager
        if (fm.findFragmentByTag(NowPlayingSheet.TAG) == null) NowPlayingSheet().show(fm, NowPlayingSheet.TAG)
    }

    private val playerListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = updatePlaying()
        override fun onIsPlayingChanged(isPlaying: Boolean) = updatePlaying()
    }

    private fun updatePlaying() {
        val c = controller
        episodeAdapter.playingId = if (c != null && c.isPlaying) c.currentMediaItem?.mediaId else null
    }

    override fun onStart() {
        super.onStart()
        disconnect = PlayerConnection.connect(requireContext()) { c ->
            controller = c
            c.addListener(playerListener)
            updatePlaying()
        }
    }

    override fun onStop() {
        controller?.removeListener(playerListener)
        controller = null
        disconnect?.invoke()
        disconnect = null
        super.onStop()
    }

    override fun onDestroyView() {
        errorSnackbar?.dismiss()
        errorSnackbar = null
        _binding = null
        super.onDestroyView()
    }

    /** Listenin başındaki podcast bilgisi. */
    private class HeaderAdapter : RecyclerView.Adapter<HeaderAdapter.Holder>() {
        var feed: PodcastFeed? = null
            set(value) {
                field = value
                notifyItemChanged(0)
            }
        private var expanded = false

        class Holder(val binding: ItemPodcastHeaderBinding) : RecyclerView.ViewHolder(binding.root)

        override fun getItemCount() = 1

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            Holder(ItemPodcastHeaderBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val b = holder.binding
            val context = b.root.context
            val f = feed
            f?.title?.takeIf { it.isNotBlank() }?.let { b.feedTitle.text = it }
            f?.author?.takeIf { it.isNotBlank() }?.let { b.feedAuthor.text = it }
            b.feedCount.text = f?.let { context.getString(R.string.podcast_episode_count, it.episodes.size) } ?: ""
            Glide.with(b.feedArtwork).load(f?.imageUrl).placeholder(R.drawable.icon).into(b.feedArtwork)
            val description = f?.description?.takeIf { it.isNotBlank() }
                ?.let { HtmlCompat.fromHtml(it, HtmlCompat.FROM_HTML_MODE_COMPACT).toString().trim() }
            b.feedDescription.visibility = if (description == null) View.GONE else View.VISIBLE
            b.feedDescription.text = description
            b.feedDescription.maxLines = if (expanded) Int.MAX_VALUE else 3
            b.feedMore.visibility = if (description != null && description.length > 140) View.VISIBLE else View.GONE
            b.feedMore.setText(if (expanded) R.string.podcast_less else R.string.podcast_more)
            b.feedMore.setOnClickListener {
                expanded = !expanded
                notifyItemChanged(0)
            }
        }
    }
}
