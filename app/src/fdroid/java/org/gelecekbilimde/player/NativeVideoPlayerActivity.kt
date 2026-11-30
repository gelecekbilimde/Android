package org.gelecekbilimde.player

import android.app.PictureInPictureParams
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.View
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import org.gelecekbilimde.R
import org.gelecekbilimde.databinding.ActivityNativeVideoPlayerBinding
import org.gelecekbilimde.ui.activitys.videoplayer.VideoDetails
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import org.gelecekbilimde.theme.EdgeToEdgeInsets
import org.gelecekbilimde.ui.activitys.videoplayer.VideoPlayer

/**
 * F-Droid video oynatıcısı (LibreTube/NewPipe gibi): YouTube akışları NewPipeExtractor ile çözülür,
 * Media3 ile oynatılır. Resim içinde resim, yalnızca ses (ekran kapalıyken / arka planda) destekler.
 * Oynatma [PlaybackService]'te olduğu için bildirim ve kilit ekranı kontrolleri de çalışır.
 */
@OptIn(UnstableApi::class)
class NativeVideoPlayerActivity : AppCompatActivity(), EdgeToEdgeInsets.HandlesOwnInsets {

    private lateinit var binding: ActivityNativeVideoPlayerBinding
    private var controller: MediaController? = null
    private var disconnect: (() -> Unit)? = null
    private var videoId: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityNativeVideoPlayerBinding.inflate(layoutInflater)
        setContentView(binding.root)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_FULL_USER
        videoId = intent.getStringExtra(EXTRA_VIDEO_ID)
        if (videoId == null) { finish(); return }

        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val bars = insets.getInsets(EdgeToEdgeInsets.types)
            statusBarTop = insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.statusBars()).top
            // Dikeyde video durum çubuğunun altında başlar; yatayda (tam ekran) düğmeler çentiğe girmesin.
            val portrait = !VideoDetails.isFullscreen(resources.configuration, isInPip())
            binding.topBar.setPadding(bars.left + PAD, (if (portrait) 0 else bars.top) + PAD, bars.right + PAD, PAD)
            val lp = binding.playerContainer.layoutParams as android.view.ViewGroup.MarginLayoutParams
            val wanted = if (portrait) statusBarTop else 0
            if (lp.topMargin != wanted) {
                lp.topMargin = wanted
                binding.playerContainer.layoutParams = lp
            }
            insets
        }
        // Denetimler görünürken üst çubuk da görünür.
        binding.playerView.setControllerVisibilityListener(
            androidx.media3.ui.PlayerView.ControllerVisibilityListener { visibility ->
                if (!isInPip()) binding.topBar.visibility = visibility
            }
        )

        // Dikeyde videonun altında başlık ve açıklama. Videolar listesinden gelince bilgiler intent'te;
        // bildirimden gelince NewPipe ile alınır.
        val hasExtras = VideoDetails.bindFromIntent(binding.details, intent)
        // Listedeki açıklama kısaltılmış olabilir; tamamı NewPipe ile alınır.
        loadDetails(videoId!!, onlyDescription = hasExtras)
        applyLayout(resources.configuration)

        binding.backButton.setOnClickListener { finish() }
        binding.openExternalButton.setOnClickListener { videoId?.let(::openInOtherApp) }
        binding.pipButton.setOnClickListener { enterPip() }
        binding.pipButton.visibility = if (supportsPip()) View.VISIBLE else View.GONE
        binding.audioButton.setOnClickListener { switchToAudioOnly() }

        disconnect = PlayerConnection.connect(this) { c ->
            controller = c
            binding.playerView.player = c
            c.addListener(listener)
            val current = PlayerMedia.youtubeId(c.currentMediaItem)
            if (current == videoId) {
                // Aynı video zaten çalıyor (ör. yalnızca ses kipinden geri dönüldü): görüntüye geç.
                if (PlayerMedia.isAudioOnly(c.currentMediaItem)) switchMode(audioOnly = false)
                updateLoading()
            } else {
                c.setMediaItem(PlayerMedia.youtube(videoId!!, audioOnly = false))
                c.prepare()
                c.play()
            }
        }
    }

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) = updateLoading()
        override fun onIsPlayingChanged(isPlaying: Boolean) = updatePipParams()

        override fun onPlayerError(error: PlaybackException) {
            // Akış çözülemezse (YouTube değişikliği vb.) resmi oynatıcıya düş.
            Toast.makeText(this@NativeVideoPlayerActivity, R.string.player_fallback, Toast.LENGTH_LONG).show()
            controller?.run { stop(); clearMediaItems() }
            startActivity(Intent(this@NativeVideoPlayerActivity, VideoPlayer::class.java)
                .putExtra(VideoPlayer.EXTRA_YOUTUBE_ID, videoId)
                .putExtra(VideoPlayer.EXTRA_NO_NATIVE, true))
            finish()
        }
    }

    private fun updateLoading() {
        val state = controller?.playbackState
        binding.loading.visibility =
            if (state == Player.STATE_IDLE || state == Player.STATE_BUFFERING && controller?.currentPosition == 0L) View.VISIBLE else View.GONE
    }

    /** Ses kipine geçer ve ekranı kapatır; oynatma bildirimden/mini oynatıcıdan sürer. */
    private fun switchToAudioOnly() {
        switchMode(audioOnly = true)
        Toast.makeText(this, R.string.player_audio_only_started, Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun switchMode(audioOnly: Boolean) {
        val c = controller ?: return
        val position = c.currentPosition
        c.setMediaItem(PlayerMedia.youtube(videoId!!, audioOnly), position)
        c.prepare()
        c.play()
    }

    // ------------------------------------------------------------------ resim içinde resim

    private fun supportsPip() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
        packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)

    private fun isInPip() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode

    private fun pipParams(): PictureInPictureParams? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        val size = controller?.videoSize
        val ratio = if (size != null && size.width > 0 && size.height > 0)
            Rational(size.width, size.height).coerceRatio() else Rational(16, 9)
        return PictureInPictureParams.Builder().setAspectRatio(ratio).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setAutoEnterEnabled(controller?.isPlaying == true)
                setSeamlessResizeEnabled(true)
            }
        }.build()
    }

    private fun updatePipParams() {
        if (supportsPip()) pipParams()?.let { runCatching { setPictureInPictureParams(it) } }
    }

    private fun enterPip() {
        if (supportsPip()) pipParams()?.let { runCatching { enterPictureInPictureMode(it) } }
    }

    /** Ana ekran tuşuna basılınca video oynuyorsa küçük pencerede sürsün (Android 8–11). */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && controller?.isPlaying == true) enterPip()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applyLayout(newConfig)
    }

    private var statusBarTop = 0

    private fun applyLayout(config: Configuration) {
        val fullscreen = VideoDetails.isFullscreen(config, isInPip())
        binding.details.root.visibility = if (fullscreen) View.GONE else View.VISIBLE
        // Dikeyde durum çubuğu görünür ve video onun altında, YouTube/LibreTube'daki gibi geniş bir alanda;
        // yatayda ve küçük pencerede tam ekran.
        WindowInsetsControllerCompat(window, window.decorView).apply {
            if (fullscreen) hide(WindowInsetsCompat.Type.systemBars()) else {
                show(WindowInsetsCompat.Type.statusBars())
                hide(WindowInsetsCompat.Type.navigationBars())
            }
        }
        val width = resources.displayMetrics.widthPixels.coerceAtMost(resources.displayMetrics.heightPixels)
        (binding.playerContainer.layoutParams as android.view.ViewGroup.MarginLayoutParams).apply {
            height = if (fullscreen) android.view.ViewGroup.LayoutParams.MATCH_PARENT else (width * VideoDetails.PORTRAIT_RATIO).toInt()
            topMargin = if (fullscreen) 0 else statusBarTop
        }
        binding.playerContainer.requestLayout()
        ViewCompat.requestApplyInsets(binding.root)
    }

    private fun loadDetails(id: String, onlyDescription: Boolean) {
        lifecycleScope.launch {
            val details = runCatching { YoutubeStreams.details(id) }.getOrNull() ?: return@launch
            if (onlyDescription) VideoDetails.setDescription(binding.details, details.description)
            else VideoDetails.bind(binding.details, details.title, details.description, details.uploader, details.uploadDate)
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        applyLayout(newConfig)
        binding.playerView.useController = !isInPictureInPictureMode
        binding.topBar.visibility = if (isInPictureInPictureMode) View.GONE else View.VISIBLE
        // Küçük pencere kapatıldı (X): etkinlik görünmüyor; videoyu durdur ve kapat.
        if (!isInPictureInPictureMode && !lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
            stopIfVideo()
            finish()
        }
    }

    override fun onDestroy() {
        if (isFinishing) stopIfVideo()
        controller?.removeListener(listener)
        binding.playerView.player = null
        disconnect?.invoke()
        super.onDestroy()
    }

    private fun stopIfVideo() {
        val c = controller ?: return
        if (PlayerMedia.youtubeId(c.currentMediaItem) == videoId && !PlayerMedia.isAudioOnly(c.currentMediaItem)) {
            c.stop()
            c.clearMediaItems()
        }
    }

    private fun openInOtherApp(id: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=$id"))
        try {
            startActivity(Intent.createChooser(intent, getString(R.string.video_open_in_other_app)))
        } catch (_: ActivityNotFoundException) {
        }
    }

    private fun Rational.coerceRatio(): Rational {
        val v = toFloat()
        return when {
            v > 2.39f -> Rational(239, 100)
            v < 1 / 2.39f -> Rational(100, 239)
            else -> this
        }
    }

    companion object {
        const val EXTRA_VIDEO_ID = "videoId"
        private const val PAD = 24
    }
}
