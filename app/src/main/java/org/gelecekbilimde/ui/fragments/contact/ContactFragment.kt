package org.gelecekbilimde.ui.fragments.contact

import android.annotation.SuppressLint
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.shape.ShapeAppearanceModel
import org.gelecekbilimde.ui.activitys.browser.InAppBrowserActivity
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import dagger.hilt.android.AndroidEntryPoint
import org.gelecekbilimde.BuildConfig
import org.gelecekbilimde.R
import org.gelecekbilimde.databinding.FragmentContactBinding
import org.gelecekbilimde.notification.NotificationPreferences
import org.gelecekbilimde.theme.ThemePreferences
import org.gelecekbilimde.ui.dialogs.AppInfoDialog
import org.gelecekbilimde.util.*

/**
 *
 * @author ferhatozcelik
 * @since 2023-04-01
 */

@AndroidEntryPoint
class ContactFragment : Fragment(R.layout.fragment_contact) {

    private val viewModel: ContactViewModel by viewModels()
    private lateinit var binding: FragmentContactBinding

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        binding = FragmentContactBinding.inflate(inflater, container, false)
        initView()
        return binding.root
    }

    @SuppressLint("SetTextI18n")
    private fun initView() {

        binding.apply {

            verisonTextview.text = getString(R.string.version) + " " + BuildConfig.VERSION_NAME
            donationCard.setOnClickListener {
                showDonationOptions()
            }
            volunteerButton.setOnClickListener { showVolunteerOptions() }
            addSocialChips()
            sourceValue.text = getString(R.string.source_code_desc)
            sourceCard.setOnClickListener { InAppBrowserActivity.open(requireContext(), SOURCE_CODE_URL) }
            notificationCard.setOnClickListener {
                NotificationPreferences.showDialog(requireActivity() as AppCompatActivity, isOnboarding = false)
            }
            updateThemeLabels()
            themeCard.setOnClickListener {
                ThemePreferences.showNightModeDialog(requireActivity()) { updateThemeLabels() }
            }
            if (!ThemePreferences.isMaterialYouAvailable()) {
                // Material You yok (Android 12 öncesi): "Tema" grubun son öğesi olur.
                colorsCard.visibility = View.GONE
                themeCard.shapeAppearanceModel =
                    ShapeAppearanceModel.builder(requireContext(), 0, R.style.ShapeAppearance_GelecekBilimde_ListBottom).build()
            }
            colorsCard.setOnClickListener {
                ThemePreferences.showColorDialog(requireActivity())
            }
            starCard.setOnClickListener {
                val detailsUri = Uri.parse("market://details?id=" + (context?.packageName))
                val intent = Intent(Intent.ACTION_VIEW, detailsUri)
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                startActivity(intent)
            }
            developerCard.setOnClickListener {
                AppInfoDialog(requireContext(), requireActivity()).createAppInfoDialog()
            }
        }

    }

    /** Sosyal medya hesaplarımız; her biri kendi uygulamasında (yoksa tarayıcıda) açılır. */
    private fun addSocialChips() {
        val accounts = listOf(
            "YouTube" to YOUTUBE_URL,
            "TikTok" to TIKTOK_URL,
            "Kick" to KICK_URL,
            "Instagram" to INSTAGRAM_URL,
            "Reddit" to REDDIT_URL,
            "X" to TWITTER_URL,
            "Bluesky" to BLUESKY_URL,
            "Mastodon" to MASTODON_URL,
            "WhatsApp Kanalı" to WHATSAPP_CHANNEL_URL,
            "Telegram" to TELEGRAM_URL,
            "Discord" to DISCORD_URL,
            "Facebook" to FACEBOOK_URL,
            "LinkedIn" to LINKEDIN_URL,
            "Odysee" to ODYSEE_URL,
            "Spotify" to SPOTIFY_URL,
            "Goodreads" to GOODREADS_URL,
            getString(R.string.website) to WEBSITE_URL,
        )
        val group = binding.socialChips
        group.removeAllViews()
        for ((name, url) in accounts) {
            val chip = com.google.android.material.chip.Chip(
                requireContext(), null, com.google.android.material.R.attr.chipStyle
            ).apply {
                text = name
                contentDescription = name
                setOnClickListener { UrlOpen(url) }
            }
            group.addView(chip)
        }
    }

    private fun updateThemeLabels() {
        binding.themeValue.text = ThemePreferences.nightModeLabel(requireContext())
        binding.colorsValue.text = ThemePreferences.colorLabel(requireContext())
    }

    /** Gönüllülük: birlikte.gelecekbilimde.net ya da sitedeki başvuru formu. */
    private fun showVolunteerOptions() {
        val options = listOf(
            getString(R.string.volunteer_platform) to VOLUNTEER_PLATFORM_URL,
            getString(R.string.volunteer_apply) to VOLUNTEER_URL,
        )
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.volunteer)
            .setItems(options.map { it.first }.toTypedArray()) { _, which ->
                InAppBrowserActivity.open(requireContext(), options[which].second)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    /** Destek seçenekleri: Patreon, Kreosus ve sitedeki destek sayfası. */
    private fun showDonationOptions() {
        val options = listOf(
            getString(R.string.donate_patreon) to PATREON_URL,
            getString(R.string.donate_kreosus) to KREOSUS_URL,
            getString(R.string.donate_website) to DONATION_URL
        )
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.bizi_destekle)
            .setItems(options.map { it.first }.toTypedArray()) { _, which -> UrlOpen(options[which].second) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun UrlOpen(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: android.content.ActivityNotFoundException) {
        }
    }

}