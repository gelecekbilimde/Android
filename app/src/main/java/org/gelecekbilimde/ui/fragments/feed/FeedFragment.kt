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
                isChecked = type == viewModel.query.type
                setOnClickListener {
                    viewModel.updateQuery(
                        viewModel.query.copy(
                            type = type,
                            // Şehir/online filtreleri yalnızca etkinliklerde anlamlı.
                            city = if (type == FeedType.EVENT) viewModel.query.city else null,
                            onlineOnly = type == FeedType.EVENT && viewModel.query.onlineOnly
                        )
                    )
                }
            }
            binding.typeChips.addView(chip)
        }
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
                binding.message.text = getString(R.string.feed_empty)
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

    private fun showFilterDialog() {
        val filters = viewModel.filters.value
        val query = viewModel.query
        val categories = listOf(FeedOption("", getString(R.string.feed_all_categories))) + filters?.categories.orEmpty()
        val languages = listOf(FeedOption("", getString(R.string.feed_all_languages))) + filters?.languages.orEmpty()

        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.feed_category)
            .setSingleChoiceItems(
                categories.map { it.label }.toTypedArray(),
                categories.indexOfFirst { it.value == (query.category ?: "") }.coerceAtLeast(0)
            ) { dialog, which ->
                dialog.dismiss()
                val category = categories[which].value.ifEmpty { null }
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.feed_language)
                    .setSingleChoiceItems(
                        languages.map { it.label }.toTypedArray(),
                        languages.indexOfFirst { it.value == (query.language ?: "") }.coerceAtLeast(0)
                    ) { languageDialog, languageIndex ->
                        languageDialog.dismiss()
                        val language = languages[languageIndex].value.ifEmpty { null }
                        val updated = query.copy(category = category, language = language)
                        if (query.type == FeedType.EVENT) showEventPlaceDialog(updated) else viewModel.updateQuery(updated)
                    }
                    .show()
            }
            .show()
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
            FeedItemActivity.open(requireContext(), item)
        }
    }
}
