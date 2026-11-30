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
import org.gelecekbilimde.ui.dialogs.AppInfoSheet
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
                    ShapeAppearanceModel.builder(requireContext(), R.style.ShapeAppearance_GelecekBilimde_ListBottom, 0).build()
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
                if (childFragmentManager.findFragmentByTag(AppInfoSheet.TAG) == null) AppInfoSheet().show(childFragmentManager, AppInfoSheet.TAG)
            }
        }

    }

    /** Sosyal medya hesaplarımız; her biri kendi uygulamasında (yoksa tarayıcıda) açılır. */
    private fun addSocialChips() {
        // Sıra: ekibin belirlediği öncelik (TikTok listede yoktu, sona alındı).
        val accounts = listOf(
            Triple("YouTube", YOUTUBE_URL, R.drawable.ic_social_youtube),
            Triple("Kick", KICK_URL, R.drawable.ic_social_kick),
            Triple("Odysee", ODYSEE_URL, R.drawable.ic_social_odysee),
            Triple("Instagram", INSTAGRAM_URL, R.drawable.ic_social_instagram),
            Triple("Facebook", FACEBOOK_URL, R.drawable.ic_social_facebook),
            Triple("LinkedIn", LINKEDIN_URL, R.drawable.ic_social_linkedin),
            Triple("X", TWITTER_URL, R.drawable.ic_social_x),
            Triple("Bluesky", BLUESKY_URL, R.drawable.ic_social_bluesky),
            Triple("Mastodon", MASTODON_URL, R.drawable.ic_social_mastodon),
            Triple("Reddit", REDDIT_URL, R.drawable.ic_social_reddit),
            Triple("Discord", DISCORD_URL, R.drawable.ic_social_discord),
            Triple("WhatsApp Kanalı", WHATSAPP_CHANNEL_URL, R.drawable.ic_social_whatsapp),
            Triple("Telegram", TELEGRAM_URL, R.drawable.ic_social_telegram),
            Triple("Spotify", SPOTIFY_URL, R.drawable.ic_social_spotify),
            Triple("Goodreads", GOODREADS_URL, R.drawable.ic_social_goodreads),
            Triple("TikTok", TIKTOK_URL, R.drawable.ic_social_tiktok),
            Triple(getString(R.string.website), WEBSITE_URL, R.drawable.ic_language_24),
        )
        val group = binding.socialChips
        group.removeAllViews()
        val iconTint = androidx.core.content.ContextCompat.getColorStateList(requireContext(), R.color.color_primary)
        for ((name, url, icon) in accounts) {
            val chip = com.google.android.material.chip.Chip(
                requireContext(), null, com.google.android.material.R.attr.chipStyle
            ).apply {
                text = name
                contentDescription = getString(R.string.open_link_description, name)
                setChipIconResource(icon)
                chipIconTint = iconTint
                isChipIconVisible = true
                chipIconSize = resources.getDimension(R.dimen.social_chip_icon)
                setOnClickListener { UrlOpen(url) }
            }
            group.addView(chip)
        }
    }

    /** Bağlantı seçenekleri: her satır simge, başlık, alan adı ve "aç" simgesiyle bağlantı olduğunu belli eder. */
    private data class LinkOption(val title: String, val url: String, val icon: Int)

    private fun showLinkOptions(titleRes: Int, options: List<LinkOption>, open: (String) -> Unit) {
        val context = requireContext()
        val pad = (16 * resources.displayMetrics.density).toInt()
        val list = android.widget.LinearLayout(context).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, 0)
        }
        val dialog = MaterialAlertDialogBuilder(context)
            .setTitle(titleRes)
            .setView(list)
            .setNegativeButton(R.string.dialog_cancel, null)
            .create()
        for (option in options) {
            val row = org.gelecekbilimde.databinding.ItemLinkOptionBinding.inflate(layoutInflater, list, false)
            row.linkIcon.setImageResource(option.icon)
            row.linkTitle.text = option.title
            row.linkHost.text = Uri.parse(option.url).host?.removePrefix("www.")
            row.root.contentDescription = getString(R.string.open_link_description, option.title)
            row.root.setOnClickListener {
                dialog.dismiss()
                open(option.url)
            }
            list.addView(row.root)
        }
        dialog.show()
    }

    private fun updateThemeLabels() {
        binding.themeValue.text = ThemePreferences.nightModeLabel(requireContext())
        binding.colorsValue.text = ThemePreferences.colorLabel(requireContext())
    }

    /** Gönüllülük: birlikte.gelecekbilimde.net ya da sitedeki başvuru formu. */
    private fun showVolunteerOptions() = showLinkOptions(
        R.string.volunteer,
        listOf(
            LinkOption(getString(R.string.volunteer_platform), VOLUNTEER_PLATFORM_URL, R.drawable.ic_group_24),
            LinkOption(getString(R.string.volunteer_apply), VOLUNTEER_URL, R.drawable.ic_edit_24),
        ),
    ) { InAppBrowserActivity.open(requireContext(), it) }

    /** Destek seçenekleri: Patreon, Kreosus ve sitedeki destek sayfası. */
    private fun showDonationOptions() = showLinkOptions(
        R.string.bizi_destekle,
        listOf(
            LinkOption(getString(R.string.donate_patreon), PATREON_URL, R.drawable.ic_social_patreon),
            LinkOption(getString(R.string.donate_kreosus), KREOSUS_URL, R.drawable.ic_favorite_24),
            LinkOption(getString(R.string.donate_website), DONATION_URL, R.drawable.ic_language_24),
        ),
    ) { UrlOpen(it) }

    private fun UrlOpen(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: android.content.ActivityNotFoundException) {
        }
    }

}