package org.gelecekbilimde.ui.activitys.videoplayer

import android.content.ActivityNotFoundException
import android.content.Intent
import android.app.PictureInPictureParams
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import android.os.Build
import android.util.Rational
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.snackbar.Snackbar
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.AbstractYouTubePlayerListener
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.options.IFramePlayerOptions
import dagger.hilt.android.AndroidEntryPoint
import org.gelecekbilimde.R
import org.gelecekbilimde.data.model.SectionType
import org.gelecekbilimde.databinding.ActivityVideoPlayerBinding
import org.gelecekbilimde.notification.PushProvider
import org.gelecekbilimde.player.PlayerFlavor

/**
 *
 * @author ferhatozcelik
 * @since 2023-04-01
 */

@AndroidEntryPoint
class VideoPlayer : AppCompatActivity() {

    private val viewModel: VideoPlayerViewModel by viewModels()
    private lateinit var binding: ActivityVideoPlayerBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityVideoPlayerBinding.inflate(layoutInflater)
        setContentView(binding.root)
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_HIDE_NAVIGATION;
        window.setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,WindowManager.LayoutParams.FLAG_FULLSCREEN);
        PushProvider.initialize(this)
        // Oynatıcı ekranı kaplar; telefon çevrilince yatay izlenebilir.
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_FULL_USER

        binding.backButton.setOnClickListener {
           finish()
        }
        // LibreTube, NewPipe, YouTube veya tarayıcı: kullanıcı hangisini seçerse.
        binding.openExternalButton.setOnClickListener {
            currentVideoId?.let { openInOtherApp(it) }
        }
        binding.pipButton.visibility = if (supportsPip()) View.VISIBLE else View.GONE
        binding.pipButton.setOnClickListener { enterPip() }

        val sectionType = intent.extras?.getString("sectionType")
        val videoId = intent.extras?.getString("videoId")
        // Bilim Akışı / bildirim gibi yerlerden doğrudan YouTube video kimliğiyle açılış
        val youtubeId = intent.extras?.getString(EXTRA_YOUTUBE_ID)

        if (youtubeId != null) {
            initVideo(youtubeId)
        } else if (sectionType != null && videoId != null) {
            if (sectionType == SectionType.LIVE.toString()) {
                viewModel.getVideoById(videoId).observe(this) {
                    if(it != null){
                        if (it.videoId != null){
                            setDetails(it.videoId!!, it.videoTitle, it.videoDescription, it.channelTitle, it.videoCreateAtDate)
                            initVideo(it.videoId!!)
                        }
                    }
                }

            } else if (sectionType == SectionType.MARKED.toString()) {
                viewModel.getMarkedVideoById(videoId).observe(this) {
                    if(it != null){
                        if (it.videoId != null){
                            setDetails(it.videoId!!, it.videoTitle, it.videoDescription, it.channelTitle, it.videoCreateAtDate)
                            initVideo(it.videoId!!)
                        }
                    }
                }
            }
        }
    }

    private data class Info(val title: String?, val description: String?, val channel: String?, val date: java.util.Date?)

    private var details: Info? = null

    /** Videonun altında başlık ve YouTube açıklaması (dikey ekranda). */
    private fun setDetails(youtubeId: String, title: String?, description: String?, channel: String?, date: java.util.Date?) {
        val first = details == null
        details = Info(title, description, channel, date)
        VideoDetails.bind(binding.details, title, description, channel, date?.time ?: 0L)
        applyLayout(resources.configuration)
        // Listedeki açıklama kısaltılmış olabilir; tamamını (satır sonlarıyla) YouTube'dan al.
        if (first && !PlayerFlavor.NATIVE_YOUTUBE) lifecycleScope.launch {
            viewModel.fullDescription(youtubeId)?.let { VideoDetails.setDescription(binding.details, it) }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applyLayout(newConfig)
    }

    private fun applyLayout(config: Configuration) {
        val inPip = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N && isInPictureInPictureMode
        val fullscreen = details == null || VideoDetails.isFullscreen(config, inPip)
        binding.details.root.visibility = if (fullscreen) View.GONE else View.VISIBLE
        binding.youtubePlayerView.layoutParams = binding.youtubePlayerView.layoutParams.apply {
            height = if (fullscreen) android.view.ViewGroup.LayoutParams.MATCH_PARENT
            else (resources.displayMetrics.widthPixels.coerceAtMost(resources.displayMetrics.heightPixels) * VideoDetails.PORTRAIT_RATIO).toInt()
        }
        binding.youtubePlayerView.requestLayout()
    }

    private var isInitialized = false
    private var currentVideoId: String? = null

    private fun initVideo(videoId: String) {
        currentVideoId = videoId
        // F-Droid: uygulamanın kendi oynatıcısı (PiP + yalnızca ses). Akış çözülemezse buraya geri dönülür.
        if (PlayerFlavor.NATIVE_YOUTUBE && !intent.getBooleanExtra(EXTRA_NO_NATIVE, false)) {
            PlayerFlavor.nativeVideoIntent(this, videoId)?.let {
                details?.let { d -> VideoDetails.putInto(it, d.title, d.description, d.channel, d.date) }
                startActivity(it)
                finish()
                return
            }
        }
        // Veritabanı güncellendikçe LiveData tekrar tetiklenebilir; oynatıcı yalnızca bir kez başlatılır.
        if (isInitialized) return
        isInitialized = true

        binding.apply {

            try {
                // YouTube gömülü oynatıcıda uygulamanın kimliğini (origin/referer) istiyor; kütüphane 13.x
                // bunu uygulamanın paket adıyla kendisi ayarlıyor.
                val iFramePlayerOptions = IFramePlayerOptions.Builder(applicationContext)
                    .controls(1).ccLoadPolicy(0).rel(0).fullscreen(0)
                    .build()

                // Oynatıcı belirli sürede hazır olmazsa (ağ, WebView sorunu) siyah ekranda bırakma.
                watchdog.postDelayed(showStuckMessage, PLAYER_TIMEOUT_MS)

                youtubePlayerView.initialize(object : AbstractYouTubePlayerListener() {
                    override fun onReady(youTubePlayer: YouTubePlayer) {
                        watchdog.removeCallbacks(showStuckMessage)
                        youTubePlayer.loadVideo(videoId, 0f)
                    }

                    override fun onStateChange(youTubePlayer: YouTubePlayer, state: PlayerConstants.PlayerState) {
                        isPlaying = state == PlayerConstants.PlayerState.PLAYING
                        updatePipParams()
                    }

                    override fun onError(youTubePlayer: YouTubePlayer, error: PlayerConstants.PlayerError) {
                        watchdog.removeCallbacks(showStuckMessage)
                        // Gömülü oynatma engellenirse (ör. video sahibi izin vermiyorsa) siyah ekranda bırakma.
                        Toast.makeText(applicationContext, getString(R.string.video_open_externally), Toast.LENGTH_LONG).show()
                        openInOtherApp(videoId)
                        finish()
                    }
                }, iFramePlayerOptions)
                lifecycle.addObserver(youtubePlayerView)
            } catch (e: Exception) {
                Toast.makeText(applicationContext, getString(R.string.alert_error), Toast.LENGTH_SHORT).show()
                finish()
            }
        }
    }

    private val watchdog = Handler(Looper.getMainLooper())

    private val showStuckMessage = Runnable {
        val id = currentVideoId ?: return@Runnable
        Snackbar.make(binding.root, R.string.video_open_externally, Snackbar.LENGTH_INDEFINITE)
            .setAction(R.string.video_open_short) { openInOtherApp(id) }
            .show()
    }

    /**
     * Videoyu cihazdaki başka bir uygulamada açar. YouTube yüklü olmayan (ör. LibreTube, NewPipe
     * kullanan) cihazlarda da çalışsın diye her seferinde seçim penceresi gösterilir.
     */
    private fun openInOtherApp(videoId: String) {
        val view = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=$videoId"))
        try {
            startActivity(Intent.createChooser(view, getString(R.string.video_open_in_other_app)))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(applicationContext, getString(R.string.alert_error), Toast.LENGTH_SHORT).show()
        }
    }

    override fun onDestroy() {
        watchdog.removeCallbacks(showStuckMessage)
        super.onDestroy()
        binding.youtubePlayerView.release()
    }


    // ------------------------------------------------------------------ resim içinde resim (PiP)

    private var isPlaying = false

    private fun supportsPip() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
        packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    private fun pipParams(): PictureInPictureParams? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        return PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setAutoEnterEnabled(isPlaying)
        }.build()
    }

    private fun enterPip() {
        if (supportsPip()) pipParams()?.let { runCatching { enterPictureInPictureMode(it) } }
    }

    private fun updatePipParams() {
        if (supportsPip()) pipParams()?.let { runCatching { setPictureInPictureParams(it) } }
    }

    /** Video oynarken ana ekrana dönülürse küçük pencerede sürsün (Android 8–11; 12+ otomatik). */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && isPlaying) enterPip()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        applyLayout(newConfig)
        val buttons = if (isInPictureInPictureMode) View.GONE else View.VISIBLE
        binding.backButton.visibility = buttons
        binding.openExternalButton.visibility = buttons
        binding.pipButton.visibility = if (isInPictureInPictureMode || !supportsPip()) View.GONE else View.VISIBLE
        if (!isInPictureInPictureMode && !lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) finish()
    }

    companion object {
        /** Kendi oynatıcıda açılamadı; resmi YouTube oynatıcısında aç. */
        const val EXTRA_NO_NATIVE = "noNative"
        const val EXTRA_YOUTUBE_ID = "youtubeId"
        private const val PLAYER_TIMEOUT_MS = 12_000L

        private val YOUTUBE_ID = Regex("""(?:youtube\.com/(?:watch\?(?:.*&)?v=|shorts/|live/|embed/)|youtu\.be/)([A-Za-z0-9_-]{11})""")

        /** YouTube bağlantısından video kimliği (değilse null). */
        fun youtubeIdOf(url: String?): String? = url?.let { YOUTUBE_ID.find(it)?.groupValues?.get(1) }
    }
}
