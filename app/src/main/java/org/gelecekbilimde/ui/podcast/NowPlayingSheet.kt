package org.gelecekbilimde.ui.podcast

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import com.bumptech.glide.Glide
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import org.gelecekbilimde.R
import org.gelecekbilimde.databinding.SheetNowPlayingBinding
import org.gelecekbilimde.player.PlayerConnection
import org.gelecekbilimde.player.PlayerFlavor
import org.gelecekbilimde.player.PlayerMedia
import java.util.Locale

/** Çalan podcast bölümü (ya da yalnızca ses kipindeki video) için tam oynatıcı. */
class NowPlayingSheet : BottomSheetDialogFragment() {

    private var _binding: SheetNowPlayingBinding? = null
    private val binding get() = _binding!!
    private var controller: MediaController? = null
    private var disconnect: (() -> Unit)? = null
    private val handler = Handler(Looper.getMainLooper())
    private var dragging = false

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = SheetNowPlayingBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.playPause.setOnClickListener { controller?.let { if (it.isPlaying) it.pause() else it.play() } }
        binding.rewind.setOnClickListener { controller?.seekBack() }
        binding.forward.setOnClickListener { controller?.seekForward() }
        binding.speed.setOnClickListener {
            val c = controller ?: return@setOnClickListener
            val next = SPEEDS[(SPEEDS.indexOfFirst { it >= c.playbackParameters.speed - 0.01f } + 1) % SPEEDS.size]
            c.setPlaybackSpeed(next)
        }
        binding.openVideo.setOnClickListener {
            val id = PlayerMedia.youtubeId(controller?.currentMediaItem) ?: return@setOnClickListener
            PlayerFlavor.nativeVideoIntent(requireContext(), id)?.let { startActivity(it) }
            dismiss()
        }
        binding.seek.addOnSliderTouchListener(object : com.google.android.material.slider.Slider.OnSliderTouchListener {
            override fun onStartTrackingTouch(slider: com.google.android.material.slider.Slider) { dragging = true }
            override fun onStopTrackingTouch(slider: com.google.android.material.slider.Slider) {
                dragging = false
                controller?.seekTo(slider.value.toLong())
            }
        })
        binding.seek.setLabelFormatter { format(it.toLong()) }

        disconnect = PlayerConnection.connect(requireContext()) { c ->
            if (_binding == null) return@connect
            controller = c
            c.addListener(listener)
            bind()
            handler.post(tick)
        }
    }

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (player.mediaItemCount == 0) dismissAllowingStateLoss() else bind()
        }
    }

    private val tick = object : Runnable {
        override fun run() {
            updateProgress()
            handler.postDelayed(this, 500)
        }
    }

    private fun bind() {
        val c = controller ?: return
        val meta = c.mediaMetadata
        binding.title.text = meta.title
        binding.artist.text = meta.artist ?: getString(R.string.app_name)
        Glide.with(this).load(meta.artworkUri).placeholder(R.drawable.icon).into(binding.artwork)
        binding.playPause.setIconResource(if (c.isPlaying) R.drawable.ic_pause_24 else R.drawable.ic_play_24)
        binding.playPause.contentDescription = getString(if (c.isPlaying) R.string.player_pause else R.string.player_play)
        binding.speed.text = String.format(Locale("tr"), "%s×", formatSpeed(c.playbackParameters.speed))
        binding.openVideo.visibility =
            if (PlayerFlavor.NATIVE_YOUTUBE && PlayerMedia.youtubeId(c.currentMediaItem) != null) View.VISIBLE else View.GONE
        updateProgress()
    }

    private fun updateProgress() {
        val c = controller ?: return
        val duration = c.duration.takeIf { it != C.TIME_UNSET && it > 0 }
        binding.seek.isEnabled = duration != null && c.isCurrentMediaItemSeekable
        binding.duration.text = duration?.let(::format) ?: ""
        binding.position.text = format(c.currentPosition)
        if (duration != null && !dragging) {
            binding.seek.valueTo = duration.toFloat()
            binding.seek.value = c.currentPosition.coerceIn(0, duration).toFloat()
        }
    }

    override fun onDestroyView() {
        handler.removeCallbacks(tick)
        controller?.removeListener(listener)
        controller = null
        disconnect?.invoke()
        _binding = null
        super.onDestroyView()
    }

    private fun formatSpeed(speed: Float) =
        if (speed % 1f == 0f) speed.toInt().toString() else String.format(Locale("tr"), "%.2f", speed).trimEnd('0')

    companion object {
        const val TAG = "now_playing"
        private val SPEEDS = floatArrayOf(0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)

        fun format(ms: Long): String {
            val total = ms / 1000
            val h = total / 3600
            val m = (total % 3600) / 60
            val s = total % 60
            return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s) else String.format(Locale.US, "%d:%02d", m, s)
        }
    }
}
