package org.gelecekbilimde.ui.fragments.feed

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.widget.SearchView
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.chip.Chip
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import dagger.hilt.android.AndroidEntryPoint
import org.gelecekbilimde.R
import org.gelecekbilimde.ui.activitys.browser.InAppBrowserActivity
import org.gelecekbilimde.ui.activitys.feed.FeedItemActivity
import org.gelecekbilimde.ui.activitys.settings.SettingsActivity
import org.gelecekbilimde.data.rss.FeedSettings
import org.gelecekbilimde.data.feed.FeedItem
import org.gelecekbilimde.data.feed.FeedOption
import org.gelecekbilimde.data.feed.FeedType
import org.gelecekbilimde.databinding.FragmentFeedBinding
import org.gelecekbilimde.ui.adapters.FeedAdapter

/**
 * Tüm bilim içeriklerinin (makale, haber, yayın, video, etkinlik) filtreli akışı.
 */
@AndroidEntryPoint
class FeedFragment : Fragment(R.layout.fragment_feed) {

    private val viewModel: FeedViewModel by viewModels()
    private var _binding: FragmentFeedBinding? = null
    private val binding get() = _binding!!
    private val adapter = FeedAdapter(::openItem)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentFeedBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupList()
        setupTypeChips()
        setupSearch()
        binding.filterButton.setOnClickListener { showFilterDialog() }

        viewModel.state.observe(viewLifecycleOwner, ::render)
        viewModel.start()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun setupList() {
        val layoutManager = LinearLayoutManager(requireContext())
        binding.feedList.layoutManager = layoutManager
        binding.feedList.adapter = adapter
        binding.feedList.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                if (dy > 0) viewModel.loadMoreIfNeeded(layoutManager.findLastVisibleItemPosition())
            }
        })
    }

    private fun setupTypeChips() {
        FeedType.values().forEach { type ->
            val chip = Chip(requireContext()).apply {
                id = View.generateViewId()
                text = type.label
                isCheckable = true
                isChecked = type == viewModel.query.type && !viewModel.query.downloadedOnly && !viewModel.query.forYou
                setOnClickListener {
                    viewModel.updateQuery(
                        viewModel.query.copy(
                            type = type,
                            downloadedOnly = false,
                            forYou = false,
                            // Şehir/online filtreleri yalnızca etkinliklerde anlamlı.
                            city = if (type == FeedType.EVENT) viewModel.query.city else null,
                            onlineOnly = type == FeedType.EVENT && viewModel.query.onlineOnly
                        )
                    )
                }
            }
            binding.typeChips.addView(chip)
        }
        // İlgi modeline göre sıralı kişisel akış.
        binding.typeChips.addView(Chip(requireContext()).apply {
            id = R.id.for_you_chip
            text = "Sana göre"
            isCheckable = true
            isChecked = viewModel.query.forYou
            setOnClickListener {
                viewModel.updateQuery(viewModel.query.copy(type = FeedType.ALL, downloadedOnly = false, forYou = true))
            }
        }, 1)
        // Cihaza indirilen yayınlar (çevrim dışı da açılır).
        binding.typeChips.addView(Chip(requireContext()).apply {
            id = R.id.downloads_chip
            text = "İndirilenler"
            isCheckable = true
            isChecked = viewModel.query.downloadedOnly
            setOnClickListener { viewModel.updateQuery(viewModel.query.copy(type = FeedType.ALL, downloadedOnly = true, forYou = false)) }
        })
    }

    /** Okuma sayfası ya da Kişisel akış ayarları açıldıysa dönüşte "Sana göre" yenilenir. */
    private var personalFeedChanged = false

    private var seenSettingsVersion = FeedSettings.version

    override fun onResume() {
        super.onResume()
        // Ayarlar'da kaynaklar, DergiPark dergileri ya da arXiv alanları değiştiyse akışı yenile.
        if (seenSettingsVersion != FeedSettings.version) {
            seenSettingsVersion = FeedSettings.version
            personalFeedChanged = false
            viewModel.applySettings()
            return
        }
        // Okuma sayfasında indirilen/silinen yayınlar listeye yansısın.
        // Tepkiler ve içe aktarılan kitaplık "Sana göre" sıralamasını değiştirir.
        if (viewModel.query.downloadedOnly || (viewModel.query.forYou && personalFeedChanged)) viewModel.reload()
        personalFeedChanged = false
    }

    private fun setupSearch() {
        binding.searchView.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
            override fun onQueryTextSubmit(query: String?): Boolean {
                viewModel.updateQuery(viewModel.query.copy(search = query?.trim()))
                binding.searchView.clearFocus()
                return true
            }

            override fun onQueryTextChange(newText: String?): Boolean {
                // Arama temizlenince tam listeye dön.
                if (newText.isNullOrEmpty() && !viewModel.query.search.isNullOrEmpty()) {
                    viewModel.updateQuery(viewModel.query.copy(search = null))
                }
                return true
            }
        })
    }

    private fun render(state: FeedViewModel.State) {
        binding.progress.visibility = if (state is FeedViewModel.State.Loading) View.VISIBLE else View.GONE
        when (state) {
            is FeedViewModel.State.Loading -> {
                binding.message.visibility = View.GONE
                adapter.submitList(emptyList())
            }
            is FeedViewModel.State.Content -> {
                binding.message.visibility = View.GONE
                adapter.submitList(state.items)
            }
            is FeedViewModel.State.Empty -> {
                adapter.submitList(emptyList())
                binding.message.text = state.message ?: getString(R.string.feed_empty)
                binding.message.setOnClickListener(null)
                binding.message.visibility = View.VISIBLE
            }
            is FeedViewModel.State.Error -> {
                adapter.submitList(emptyList())
                binding.message.text = state.message
                binding.message.visibility = View.VISIBLE
                binding.message.setOnClickListener { viewModel.refresh() }
            }
        }
    }

    /** Filtre menüsü: Konu, Dil, Kaynaklar (ve etkinliklerde Yer). Her satır kendi seçim penceresini açar. */
    private fun showFilterDialog() {
        val filters = viewModel.filters.value
        val query = viewModel.query
        val categories = listOf(FeedOption("", getString(R.string.feed_all_categories))) + filters?.categories.orEmpty()
        val languages = listOf(FeedOption("", getString(R.string.feed_all_languages))) + filters?.languages.orEmpty()
        val sources = filters?.sources.orEmpty().map { it.name }
        val shownSources = sources.count { it !in query.excludedSources }

        val rows = mutableListOf<Pair<String, () -> Unit>>()
        rows += "${getString(R.string.feed_category)}: ${categories.firstOrNull { it.value == (query.category ?: "") }?.label}" to {
            pickOne(R.string.feed_category, categories, query.category) { viewModel.updateQuery(viewModel.query.copy(category = it)) }
        }
        rows += "${getString(R.string.feed_language)}: ${languages.firstOrNull { it.value == (query.language ?: "") }?.label}" to {
            pickOne(R.string.feed_language, languages, query.language) { viewModel.updateQuery(viewModel.query.copy(language = it)) }
        }
        if (sources.isNotEmpty()) {
            val label = if (shownSources == sources.size) "Tümü" else "$shownSources / ${sources.size}"
            rows += "Kaynaklar: $label" to { showSourcesDialog(sources) }
        }
        rows += "Ayarlar (DergiPark, arXiv, kişisel akış ve Zotero)…" to {
            personalFeedChanged = true
            startActivity(android.content.Intent(requireContext(), SettingsActivity::class.java))
        }
        if (query.type == FeedType.EVENT) {
            rows += getString(R.string.feed_place) to { showEventPlaceDialog(viewModel.query) }
        }
        if (query.category != null || query.language != null || query.excludedSources.isNotEmpty()) {
            rows += "Filtreleri temizle" to {
                viewModel.updateQuery(viewModel.query.copy(category = null, language = null, excludedSources = emptySet()))
            }
        }

        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.feed_filters)
            .setItems(rows.map { it.first }.toTypedArray()) { _, which -> rows[which].second() }
            .setNegativeButton("Kapat", null)
            .show()
    }

    private fun pickOne(title: Int, options: List<FeedOption>, current: String?, onPicked: (String?) -> Unit) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(title)
            .setSingleChoiceItems(
                options.map { it.label }.toTypedArray(),
                options.indexOfFirst { it.value == (current ?: "") }.coerceAtLeast(0)
            ) { dialog, which ->
                dialog.dismiss()
                onPicked(options[which].value.ifEmpty { null })
            }
            .show()
    }

    /** Akışta görmek istenen kaynaklar; seçim cihazda saklanır. */
    private fun showSourcesDialog(sources: List<String>) {
        val checked = BooleanArray(sources.size) { sources[it] !in viewModel.query.excludedSources }
        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle("Kaynaklar")
            .setMultiChoiceItems(sources.toTypedArray(), checked) { _, which, isChecked -> checked[which] = isChecked }
            .setPositiveButton("Uygula") { _, _ ->
                val excluded = sources.filterIndexed { index, _ -> !checked[index] }.toSet()
                // Hepsi kapatılırsa akış boş kalmasın: tümü gösterilir.
                viewModel.updateQuery(
                    viewModel.query.copy(excludedSources = if (excluded.size == sources.size) emptySet() else excluded)
                )
            }
            .setNegativeButton("Vazgeç", null)
            .setNeutralButton("Tümünü seç", null)
            .create()
        dialog.setOnShowListener {
            // Pencereyi kapatmadan hepsini seç / hepsini kaldır.
            dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                val selectAll = checked.any { !it }
                for (index in checked.indices) {
                    checked[index] = selectAll
                    dialog.listView.setItemChecked(index, selectAll)
                }
            }
        }
        dialog.show()
    }

    private fun showEventPlaceDialog(base: org.gelecekbilimde.data.feed.FeedQuery) {
        val cities = viewModel.filters.value?.eventCities.orEmpty()
        val options = listOf(getString(R.string.feed_all_places), getString(R.string.feed_online_only)) + cities
        val selected = when {
            base.onlineOnly -> 1
            base.city != null -> (cities.indexOf(base.city) + 2).coerceAtLeast(0)
            else -> 0
        }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.feed_place)
            .setSingleChoiceItems(options.toTypedArray(), selected) { dialog, which ->
                dialog.dismiss()
                viewModel.updateQuery(
                    when (which) {
                        0 -> base.copy(city = null, onlineOnly = false)
                        1 -> base.copy(city = null, onlineOnly = true)
                        else -> base.copy(city = cities[which - 2], onlineOnly = false)
                    }
                )
            }
            .show()
    }

    /** Haberler uygulama içi tarayıcıda, YouTube videoları uygulamanın oynatıcısında açılır. */
    /** Videolar ve etkinlikler doğrudan açılır; diğerleri önce uygulamanın okuma sayfasında. */
    private fun openItem(item: FeedItem) {
        if (item.type == FeedType.VIDEO.value || item.type == FeedType.EVENT.value) {
            InAppBrowserActivity.open(requireContext(), item.url, item.title)
        } else {
            personalFeedChanged = true
            FeedItemActivity.open(requireContext(), item)
        }
    }
}
