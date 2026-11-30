package org.gelecekbilimde.ui.fragments.videos

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch
import org.gelecekbilimde.data.podcast.PodcastEpisode
import org.gelecekbilimde.data.podcast.PodcastRepository
import org.gelecekbilimde.player.PlayerConnection
import org.gelecekbilimde.player.PlayerMedia
import org.gelecekbilimde.ui.podcast.PodcastAdapter
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import dagger.hilt.android.AndroidEntryPoint
import org.gelecekbilimde.R
import org.gelecekbilimde.data.entity.Video
import org.gelecekbilimde.data.model.SectionType
import org.gelecekbilimde.databinding.FragmentVideosBinding
import org.gelecekbilimde.interfaces.ItemClickListener
import org.gelecekbilimde.ui.activitys.videoplayer.VideoPlayer
import org.gelecekbilimde.ui.adapters.VideosAdapter
import org.gelecekbilimde.util.EndlessScrollRecyclListener
import org.gelecekbilimde.util.ProgressDialog

/**
 *
 * @author ferhatozcelik
 * @since 2023-04-02
 */

@AndroidEntryPoint
class VideosFragment : Fragment(R.layout.fragment_videos) {

    private val viewModel: VideosViewModel by viewModels()
    private lateinit var binding: FragmentVideosBinding
    private var progressDialog: ProgressDialog? = null

    override fun onResume() {
        super.onResume()
        onScrollRecyclListener.reset()
        viewModel.getVideoData(null, true)
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        binding = FragmentVideosBinding.inflate(inflater, container, false)
        initVideos()
        initView()
        initPodcast()
        return binding.root
    }

    // ------------------------------------------------------------------ podcast

    private val podcastAdapter = PodcastAdapter { playEpisode(it) }
    private var controller: MediaController? = null
    private var disconnect: (() -> Unit)? = null
    private var podcastLoaded = false

    private fun initPodcast() {
        binding.podcastList.adapter = podcastAdapter
        binding.mediaToggle.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            val podcast = checkedId == R.id.toggle_podcast
            binding.articleList.visibility = if (podcast) View.GONE else View.VISIBLE
            binding.podcastList.visibility = if (podcast) View.VISIBLE else View.GONE
            if (podcast) loadPodcast()
        }
    }

    private fun loadPodcast(force: Boolean = false) {
        if (podcastLoaded && !force) return
        binding.podcastLoading.visibility = View.VISIBLE
        viewLifecycleOwner.lifecycleScope.launch {
            runCatching { PodcastRepository.episodes(force) }
                .onSuccess {
                    podcastLoaded = true
                    podcastAdapter.submitList(it)
                }
                .onFailure {
                    Snackbar.make(binding.root, R.string.podcast_load_error, Snackbar.LENGTH_LONG)
                        .setAction(R.string.browser_error_retry) { loadPodcast(true) }
                        .show()
                }
            binding.podcastLoading.visibility = View.GONE
        }
    }

    private fun playEpisode(episode: PodcastEpisode) {
        val c = controller ?: return
        val mediaId = "podcast:${episode.id}"
        if (c.currentMediaItem?.mediaId == mediaId) {
            if (c.isPlaying) c.pause() else c.play()
            return
        }
        c.setMediaItem(PlayerMedia.podcast(episode.id, episode.audioUrl, episode.title, getString(R.string.app_name), episode.imageUrl))
        c.prepare()
        c.play()
    }

    private val playerListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = updatePlaying()
        override fun onIsPlayingChanged(isPlaying: Boolean) = updatePlaying()
    }

    private fun updatePlaying() {
        val c = controller
        podcastAdapter.playingId = if (c != null && c.isPlaying) c.currentMediaItem?.mediaId else null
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

    private fun initView() {
        progressDialog = activity?.let { ProgressDialog(it) }
        progressDialog?.createProgressDialog()
        viewModel.isProgressBarStatus.observe(viewLifecycleOwner) {
            if (it){
                progressDialog?.showDialog()
            }else{
                progressDialog?.cancelDelayDialog()
            }
        }

    }

    private fun initVideos() {
        val adapter = VideosAdapter(requireContext(), videoItemClickListener, vidoeBookmarksItemClickListener)
        binding.articleList.adapter = adapter
        val linearLayoutManager = LinearLayoutManager(context, RecyclerView.VERTICAL, false)
        binding.articleList.layoutManager = linearLayoutManager
        viewModel.getVideo().observe(viewLifecycleOwner) {
            adapter.submitList(it)
        }
        binding.articleList.addOnScrollListener(onScrollRecyclListener)
    }

    private val videoItemClickListener = object : ItemClickListener {
        override fun onItemClick(objects: Any) {
            val item = objects as Video
            if (item.videoId != null) {
                val intent = Intent(context, VideoPlayer::class.java)
                intent.putExtra("sectionType", SectionType.LIVE.toString())
                intent.putExtra("videoId",  item.videoId!!)
                context?.startActivity(intent)
            }
        }
    }

    private val vidoeBookmarksItemClickListener = object : ItemClickListener {
        override fun onItemClick(objects: Any) {
            val item = objects as Video
            viewModel.saveBookmarks(item)


        }
    }

    private val onScrollRecyclListener = object : EndlessScrollRecyclListener() {
        override fun onLoadMore(page: Int, totalItemsCount: Int) {
            viewModel.getVideoData(viewModel.nextPageToken, false)
        }
    }

}