package org.gelecekbilimde.ui.activitys

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavOptions
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.setupWithNavController
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import com.bumptech.glide.Glide
import dagger.hilt.android.AndroidEntryPoint
import org.gelecekbilimde.player.PlayerConnection
import org.gelecekbilimde.ui.podcast.NowPlayingSheet
import org.gelecekbilimde.util.announceScreenChange
import org.gelecekbilimde.R
import org.gelecekbilimde.databinding.ActivityMainBinding
import org.gelecekbilimde.notification.NotificationDisplay
import org.gelecekbilimde.notification.NotificationPreferences
import org.gelecekbilimde.notification.PushProvider
import org.gelecekbilimde.theme.EdgeToEdgeInsets
import org.gelecekbilimde.ui.activitys.browser.InAppBrowserActivity
import org.gelecekbilimde.ui.activitys.videoplayer.VideoPlayer

/**
 *
 * @author ferhatozcelik
 * @since 2023-03-29
 */

@AndroidEntryPoint
class MainActivity : AppCompatActivity(), EdgeToEdgeInsets.HandlesOwnInsets {

    private lateinit var activityMainBinding: ActivityMainBinding
    private lateinit var navController: NavController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        activityMainBinding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(activityMainBinding.root)
        PushProvider.initialize(this)
        val navHost = supportFragmentManager.findFragmentById(R.id.navHostFragment) as NavHostFragment
        navController = navHost.navController
        // Ekran değişince erişilebilirlik hizmetlerine haber ver (Android 6'da yoksa eski ekranı görüyorlar).
        navHost.childFragmentManager.registerFragmentLifecycleCallbacks(object : androidx.fragment.app.FragmentManager.FragmentLifecycleCallbacks() {
            override fun onFragmentResumed(fm: androidx.fragment.app.FragmentManager, f: androidx.fragment.app.Fragment) {
                f.view?.announceScreenChange()
            }
        }, false)
        activityMainBinding.bottomNavigationView.setupWithNavController(navController)
        // Hakkında hiçbir sekmeye ait değil: sekme değişince kapanır, o sekmenin geçmişine kaydedilmez.
        // (Yoksa Hakkında'yı açtığın sekmeye geri dönünce yine Hakkında açılıyordu.)
        activityMainBinding.bottomNavigationView.setOnItemSelectedListener { item ->
            openTab(item.itemId, keepState = navController.currentDestination?.id != R.id.contactFragment)
        }
        activityMainBinding.bottomNavigationView.setOnItemReselectedListener { closeAbout() }
        // Hakkında artık sekmelerin sağ üstündeki (i) düğmesinde; yalnızca ana sekmelerde görünür.
        activityMainBinding.aboutButton.setOnClickListener {
            if (navController.currentDestination?.id != R.id.contactFragment) {
                navController.navigate(R.id.contactFragment, null, NavOptions.Builder().setLaunchSingleTop(true)
                    .setEnterAnim(androidx.navigation.ui.R.anim.nav_default_enter_anim)
                    .setExitAnim(androidx.navigation.ui.R.anim.nav_default_exit_anim)
                    .setPopEnterAnim(androidx.navigation.ui.R.anim.nav_default_pop_enter_anim)
                    .setPopExitAnim(androidx.navigation.ui.R.anim.nav_default_pop_exit_anim)
                    .build())
            }
        }
        activityMainBinding.settingsButton.setOnClickListener {
            startActivity(android.content.Intent(this, org.gelecekbilimde.ui.activitys.settings.SettingsActivity::class.java))
        }
        navController.addOnDestinationChangedListener { _, destination, _ ->
            activityMainBinding.topActions.visibility =
                if (destination.id in TOP_LEVEL) android.view.View.VISIBLE else android.view.View.GONE
        }
        // Kenardan kenara: üstte durum çubuğu kadar boşluk; alttaki boşluğu gezinme çubuğu kendisi ekler.
        ViewCompat.setOnApplyWindowInsetsListener(activityMainBinding.flFragment) { view, insets ->
            val bars = insets.getInsets(EdgeToEdgeInsets.types)
            view.setPadding(bars.left, bars.top, bars.right, 0)
            insets
        }

        NotificationDisplay.createChannel(applicationContext)

        if (savedInstanceState == null) {
            openNotificationUrl(intent)
            if (!NotificationPreferences.hasChosen(this)) {
                NotificationPreferences.showDialog(this, isOnboarding = true)
            } else {
                NotificationPreferences.syncTopics(this)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openNotificationUrl(intent)
    }

    /**
     * Bildirime tıklanınca adres intent extra'sı olarak gelir (FCM arka plan bildirimi ya da
     * NotificationDisplay); YouTube videosunu, yazıyı ya da Kick yayınını açar.
     */
    private fun openNotificationUrl(intent: Intent?) {
        if (intent == null) return
        val url = intent.getStringExtra("url") ?: return
        if (NotificationPreferences.isOpenableUrl(url)) {
            intent.removeExtra("url")
            val youtubeId = VideoPlayer.youtubeIdOf(url)
            when {
                youtubeId != null ->
                    startActivity(Intent(this, VideoPlayer::class.java).putExtra(VideoPlayer.EXTRA_YOUTUBE_ID, youtubeId))
                NotificationPreferences.isArticleUrl(url) ->
                    // Yeni yazı bildirimi: yazı uygulamanın içinde (Custom Tabs / tarayıcı) açılır.
                    InAppBrowserActivity.open(this, url, intent.getStringExtra("title"))
                else -> startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            }
        }
    }

    // ------------------------------------------------------------------ mini oynatıcı

    private var controller: MediaController? = null
    private var disconnect: (() -> Unit)? = null

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = updateMiniPlayer()
    }

    override fun onStart() {
        super.onStart()
        activityMainBinding.miniPlay.setOnClickListener {
            controller?.let { if (it.isPlaying) it.pause() else it.play() }
        }
        activityMainBinding.miniClose.setOnClickListener {
            controller?.run { stop(); clearMediaItems() }
        }
        activityMainBinding.miniPlayer.setOnClickListener {
            if (supportFragmentManager.findFragmentByTag(NowPlayingSheet.TAG) == null) {
                NowPlayingSheet().show(supportFragmentManager, NowPlayingSheet.TAG)
            }
        }
        disconnect = PlayerConnection.connect(this) { c ->
            controller = c
            c.addListener(playerListener)
            updateMiniPlayer()
        }
    }

    override fun onStop() {
        controller?.removeListener(playerListener)
        controller = null
        disconnect?.invoke()
        disconnect = null
        super.onStop()
    }

    private fun updateMiniPlayer() {
        val c = controller
        val item: MediaItem? = c?.currentMediaItem
        // Görüntülü video kendi ekranında oynar; mini oynatıcı yalnızca ses için.
        val visible = c != null && item != null &&
            (org.gelecekbilimde.player.PlayerMedia.youtubeId(item) == null || org.gelecekbilimde.player.PlayerMedia.isAudioOnly(item))
        activityMainBinding.miniPlayer.visibility = if (visible) android.view.View.VISIBLE else android.view.View.GONE
        if (!visible) return
        val meta: MediaMetadata = c!!.mediaMetadata
        activityMainBinding.miniTitle.text = meta.title ?: item!!.mediaMetadata.title
        Glide.with(this).load(meta.artworkUri ?: item!!.mediaMetadata.artworkUri)
            .placeholder(R.drawable.icon).into(activityMainBinding.miniArtwork)
        activityMainBinding.miniPlay.setIconResource(if (c.isPlaying) R.drawable.ic_pause_24 else R.drawable.ic_play_24)
        activityMainBinding.miniPlay.contentDescription =
            getString(if (c.isPlaying) R.string.player_pause else R.string.player_play)
    }

    override fun onSupportNavigateUp(): Boolean {
        return navController.navigateUp() || super.onSupportNavigateUp()
    }

    /**
     * Sekme geçişi (NavigationUI.onNavDestinationSelected ile aynı seçenekler).
     *
     * [keepState] false ise (Hakkında açıkken başka sekmeye geçiş) Hakkında ve altındaki sekme durum
     * kaydedilmeden kapatılır; o sekmeye dönüldüğünde Hakkında geri gelmez, sekme baştan açılır.
     */
    private fun openTab(destinationId: Int, keepState: Boolean): Boolean {
        val options = NavOptions.Builder()
            .setLaunchSingleTop(true)
            .setRestoreState(true)
            .setEnterAnim(androidx.navigation.ui.R.anim.nav_default_enter_anim)
            .setExitAnim(androidx.navigation.ui.R.anim.nav_default_exit_anim)
            .setPopEnterAnim(androidx.navigation.ui.R.anim.nav_default_pop_enter_anim)
            .setPopExitAnim(androidx.navigation.ui.R.anim.nav_default_pop_exit_anim)
            .setPopUpTo(navController.graph.findStartDestination().id, inclusive = false, saveState = keepState)
            .build()
        return try {
            navController.navigate(destinationId, null, options)
            navController.currentDestination?.id == destinationId
        } catch (e: IllegalArgumentException) {
            false
        }
    }

    private fun closeAbout() {
        if (navController.currentDestination?.id == R.id.contactFragment) {
            navController.popBackStack(R.id.contactFragment, true)
        }
    }

    companion object {
        private val TOP_LEVEL = setOf(
            R.id.articleFragment, R.id.feedFragment, R.id.videosFregment, R.id.podcastFragment, R.id.markedFragment,
        )
    }
}
