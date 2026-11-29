package org.gelecekbilimde.ui.activitys

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup
import android.widget.PopupMenu
import androidx.appcompat.app.AppCompatActivity
import androidx.navigation.NavController
import androidx.navigation.findNavController
import com.google.firebase.FirebaseApp
import dagger.hilt.android.AndroidEntryPoint
import org.gelecekbilimde.R
import org.gelecekbilimde.data.model.Channel
import org.gelecekbilimde.databinding.ActivityMainBinding
import org.gelecekbilimde.firebase.fcm.FirebaseFCM
import org.gelecekbilimde.firebase.fcm.NotificationPreferences
import org.gelecekbilimde.util.GeneralUtil

/**
 *
 * @author ferhatozcelik
 * @since 2023-03-29
 */

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    private lateinit var activityMainBinding: ActivityMainBinding
    private lateinit var navController: NavController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        activityMainBinding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(activityMainBinding.root)
        if (GeneralUtil().isGooglePlayServicesAvailable(this)){
            FirebaseApp.initializeApp(applicationContext)
        }
        navController = findNavController(R.id.navHostFragment)
        setupSmoothBottomMenu()

        FirebaseFCM.instance.initializePushNotification(this, R.drawable.icon, listOf(Channel("1", "General")))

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
     * Uygulama arka plandayken gelen FCM bildirimine tıklanınca data alanları
     * intent extra'sı olarak gelir; YouTube/Kick bildirimiyse videoyu ya da yayını aç.
     */
    private fun openNotificationUrl(intent: Intent?) {
        if (intent == null) return
        val url = intent.getStringExtra("url") ?: return
        if (NotificationPreferences.isOpenableUrl(url)) {
            intent.removeExtra("url")
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

    private fun setupSmoothBottomMenu() {
        val popupMenu = PopupMenu(this, null)
        popupMenu.inflate(R.menu.bottom_navigation_menu)
        val menu = popupMenu.menu
        activityMainBinding.bottomNavigationView.setupWithNavController(menu, navController)

    }

    override fun onSupportNavigateUp(): Boolean {
        return navController.navigateUp() || super.onSupportNavigateUp()
    }
}
