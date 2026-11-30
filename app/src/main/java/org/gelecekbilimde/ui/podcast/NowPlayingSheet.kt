package org.gelecekbilimde.ui.podcast

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.method.LinkMovementMethod
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.text.HtmlCompat
import androidx.media3.common.C
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import com.bumptech.glide.Glide
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.slider.Slider
import com.google.android.material.snackbar.Snackbar
import org.gelecekbilimde.R
import org.gelecekbilimde.databinding.SheetNowPlayingBinding
import org.gelecekbilimde.player.PlayerConnection
import org.gelecekbilimde.player.PlayerFlavor
import org.gelecekbilimde.player.PlayerMedia
import org.gelecekbilimde.player.SleepTimer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Çalan podcast bölümü (ya da yalnızca ses kipindeki video) için tam oynatıcı.
 * AntennaPod'daki gibi podcast adı, yayın tarihi, bölüm numarası, süre ve bölüm notlarını gösterir.
 */
class NowPlayingSheet : BottomSheetDialogFragment() {

    private var _binding: SheetNowPlayingBinding? = null
    private val binding get() = _binding!!
    private var controller: MediaController? = null
    private var disconnect: (() -> Unit)? = null
    private val handler = Handler(Looper.getMainLooper())
    private var dragging = false
    private var boundNotesFor: String? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = SheetNowPlayingBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onStart() {
        super.onStart()
        (dialog as? BottomSheetDialog)?.behavior?.apply {
            state = BottomSheetBehavior.STATE_EXPANDED
            skipCollapsed = true
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.showNotes.movementMethod = LinkMovementMethod.getInstance()
        binding.playPause.setOnClickListener { controller?.let { if (it.isPlaying) it.pause() else it.play() } }
        binding.rewind.setOnClickListener { controller?.seekBack() }
        binding.forward.setOnClickListener { controller?.seekForward() }
        binding.speed.setOnClickListener {
            val c = controller ?: return@setOnClickListener
            val next = SPEEDS[(SPEEDS.indexOfFirst { it >= c.playbackParameters.speed - 0.01f } + 1) % SPEEDS.size]
            c.setPlaybackSpeed(next)
        }
        binding.sleepTimer.setOnClickListener { chooseSleepTimer() }
        binding.openVideo.setOnClickListener {
            val id = PlayerMedia.youtubeId(controller?.currentMediaItem) ?: return@setOnClickListener
            PlayerFlavor.nativeVideoIntent(requireContext(), id)?.let { startActivity(it) }
            dismiss()
        }
        binding.seek.addOnSliderTouchListener(object : Slider.OnSliderTouchListener {
            override fun onStartTrackingTouch(slider: Slider) { dragging = true }
            override fun onStopTrackingTouch(slider: Slider) {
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
            updateSleepTimer()
            handler.postDelayed(this, 500)
        }
    }

    private fun bind() {
        val c = controller ?: return
        val item = c.currentMediaItem
        // Öğenin kendi bilgileri (bölüm notları vb.) + akıştan gelenler (ID3 başlığı gibi).
        val own: MediaMetadata = item?.mediaMetadata ?: MediaMetadata.EMPTY
        val meta = c.mediaMetadata
        val extras = own.extras

        binding.title.text = own.title ?: meta.title
        binding.podcastName.text = own.albumTitle ?: meta.albumTitle ?: own.artist ?: meta.artist ?: getString(R.string.app_name)
        Glide.with(this).load(own.artworkUri ?: meta.artworkUri).placeholder(R.drawable.icon).into(binding.artwork)

        val published = extras?.getLong(PlayerMedia.EXTRA_PUBLISHED_AT, 0L)?.takeIf { it > 0 }
        val number = extras?.getInt(PlayerMedia.EXTRA_EPISODE_NUMBER, 0)?.takeIf { it > 0 }
        val durationSeconds = extras?.getLong(PlayerMedia.EXTRA_DURATION_SECONDS, 0L)?.takeIf { it > 0 }
            ?: c.duration.takeIf { it != C.TIME_UNSET && it > 0 }?.div(1000)
        val metaLine = listOfNotNull(
            published?.let { SimpleDateFormat("d MMMM yyyy", Locale("tr")).format(Date(it)) },
            number?.let { getString(R.string.podcast_episode_number, it) },
            durationSeconds?.let(PodcastAdapter::formatDuration),
        ).joinToString(" · ")
        binding.episodeMeta.text = metaLine
        binding.episodeMeta.visibility = if (metaLine.isEmpty()) View.GONE else View.VISIBLE

        // Bölüm notları yalnızca öğe değişince yeniden çizilir (kaydırma konumu korunur).
        val isPodcast = item?.mediaId?.startsWith("podcast:") == true
        if (boundNotesFor != item?.mediaId) {
            boundNotesFor = item?.mediaId
            val notes = extras?.getString(PlayerMedia.EXTRA_SHOW_NOTES).orEmpty()
            binding.notesSection.visibility = if (isPodcast) View.VISIBLE else View.GONE
            binding.showNotes.text = if (notes.isBlank()) getString(R.string.player_no_show_notes)
            else HtmlCompat.fromHtml(notes, HtmlCompat.FROM_HTML_MODE_COMPACT).trim()
        }

        binding.playPause.setIconResource(if (c.isPlaying) R.drawable.ic_pause_24 else R.drawable.ic_play_24)
        binding.playPause.contentDescription = getString(if (c.isPlaying) R.string.player_pause else R.string.player_play)
        binding.speed.text = String.format(Locale("tr"), "%s×", formatSpeed(c.playbackParameters.speed))
        binding.openVideo.visibility =
            if (PlayerFlavor.NATIVE_YOUTUBE && PlayerMedia.youtubeId(item) != null) View.VISIBLE else View.GONE
        updateProgress()
        updateSleepTimer()
    }

    private fun updateProgress() {
        val c = controller ?: return
        val b = _binding ?: return
        val duration = c.duration.takeIf { it != C.TIME_UNSET && it > 0 }
        b.seek.isEnabled = duration != null && c.isCurrentMediaItemSeekable
        b.position.text = format(c.currentPosition)
        // AntennaPod gibi sağda kalan süre.
        b.duration.text = duration?.let { "-" + format((it - c.currentPosition).coerceAtLeast(0)) } ?: ""
        if (duration != null && !dragging) {
            b.seek.valueTo = duration.toFloat()
            b.seek.value = c.currentPosition.coerceIn(0, duration).toFloat()
        }
    }

    private fun updateSleepTimer() {
        val b = _binding ?: return
        b.sleepTimer.text = if (SleepTimer.isActive)
            getString(R.string.player_sleep_remaining, format(SleepTimer.remainingMs))
        else getString(R.string.player_sleep_timer)
    }

    private fun chooseSleepTimer() {
        val labels = listOf(getString(R.string.player_sleep_off)) +
            SleepTimer.OPTIONS.map { getString(R.string.player_sleep_minutes, it) }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.player_sleep_timer)
            .setItems(labels.toTypedArray()) { _, which ->
                val b = _binding ?: return@setItems
                if (which == 0) {
                    SleepTimer.cancel()
                    Snackbar.make(b.root, R.string.player_sleep_cancelled, Snackbar.LENGTH_SHORT).show()
                } else {
                    val minutes = SleepTimer.OPTIONS[which - 1]
                    SleepTimer.start(requireContext(), minutes)
                    Snackbar.make(b.root, getString(R.string.player_sleep_set, minutes), Snackbar.LENGTH_SHORT).show()
                }
                updateSleepTimer()
            }
            .setNegativeButton(R.string.dialog_cancel, null)
            .show()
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
