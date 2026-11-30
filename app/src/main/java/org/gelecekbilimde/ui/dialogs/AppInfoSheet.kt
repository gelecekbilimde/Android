package org.gelecekbilimde.ui.dialogs

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import org.gelecekbilimde.BuildConfig
import org.gelecekbilimde.R
import org.gelecekbilimde.databinding.ItemLinkOptionBinding
import org.gelecekbilimde.databinding.SheetAppInfoBinding
import org.gelecekbilimde.util.SOURCE_CODE_URL

/** Uygulama hakkında: sürüm, dağıtım kanalı, kaynak kodu bağlantıları ve geliştiriciler. */
class AppInfoSheet : BottomSheetDialogFragment() {

    private var _binding: SheetAppInfoBinding? = null
    private val binding get() = _binding!!

    private data class Link(val title: String, val subtitle: String?, val url: String, val icon: Int)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = SheetAppInfoBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onStart() {
        super.onStart()
        // Tamamı açık gelsin: yarım açıkken Geliştiriciler ve alt satır ekranın dışında kalıyordu.
        (dialog as? com.google.android.material.bottomsheet.BottomSheetDialog)?.behavior?.apply {
            state = com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
            skipCollapsed = true
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val versionName = BuildConfig.VERSION_NAME.removeSuffix("-fdroid")
        binding.versionChip.text = getString(R.string.app_info_version, versionName)
        binding.flavorChip.text = getString(
            if (BuildConfig.FLAVOR == "fdroid") R.string.app_info_flavor_fdroid else R.string.app_info_flavor_play
        )

        addLinks(
            binding.projectLinks,
            listOf(
                Link(getString(R.string.app_info_source), null, SOURCE_CODE_URL, R.drawable.ic_code_24),
                Link(getString(R.string.app_info_license), getString(R.string.app_info_license_name),
                    "$SOURCE_CODE_URL/blob/main/LICENSE", R.drawable.ic_gavel_24),
                Link(getString(R.string.app_info_issues), null, "$SOURCE_CODE_URL/issues", R.drawable.ic_bug_24),
                Link(getString(R.string.app_info_contributors), null, "$SOURCE_CODE_URL/graphs/contributors", R.drawable.ic_group_24),
            ),
        )
        addLinks(
            binding.developerLinks,
            listOf(
                Link("Teyyihan Aksu", null, TEYYIHAN_PROFILE, R.drawable.ic_person_24),
                Link("Ferhat Özçelik", null, FERHAT_PROFILE, R.drawable.ic_person_24),
            ),
        )
    }

    private fun addLinks(parent: LinearLayout, links: List<Link>) {
        for (link in links) {
            val row = ItemLinkOptionBinding.inflate(layoutInflater, parent, false)
            row.linkIcon.setImageResource(link.icon)
            row.linkTitle.text = link.title
            row.linkHost.text = link.subtitle ?: Uri.parse(link.url).let { uri ->
                (uri.host.orEmpty().removePrefix("www.") + uri.path.orEmpty()).trimEnd('/')
            }
            row.root.contentDescription = getString(R.string.open_link_description, link.title)
            row.root.setOnClickListener { open(link.url) }
            parent.addView(row.root)
        }
    }

    private fun open(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: ActivityNotFoundException) {
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    companion object {
        const val TAG = "app_info"
        private const val TEYYIHAN_PROFILE = "https://www.linkedin.com/in/teyyihan-aksu-14b563173"
        private const val FERHAT_PROFILE = "https://ferhatozcelik.com/"
    }
}
