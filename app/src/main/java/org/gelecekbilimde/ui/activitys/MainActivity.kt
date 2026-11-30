package org.gelecekbilimde.ui.activitys

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.navigation.NavController
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.setupWithNavController
import dagger.hilt.android.AndroidEntryPoint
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
        navController = (supportFragmentManager.findFragmentById(R.id.navHostFragment) as NavHostFragment).navController
        activityMainBinding.bottomNavigationView.setupWithNavController(navController)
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

    override fun onSupportNavigateUp(): Boolean {
        return navController.navigateUp() || super.onSupportNavigateUp()
    }
}
