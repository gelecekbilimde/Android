package org.gelecekbilimde.ui.fragments.feed

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.gelecekbilimde.BuildConfig
import org.gelecekbilimde.data.feed.FeedApi
import org.gelecekbilimde.data.feed.FeedFilters
import org.gelecekbilimde.data.feed.FeedItem
import org.gelecekbilimde.data.feed.FeedQuery
import org.gelecekbilimde.data.paper.PaperStore
import org.gelecekbilimde.data.interest.InterestModel
import org.gelecekbilimde.data.rss.RssFeedRepository
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class FeedViewModel @Inject constructor(
    private val feedApi: FeedApi,
    private val rssFeedRepository: RssFeedRepository,
    private val paperStore: PaperStore,
    private val interestModel: InterestModel,
    @ApplicationContext context: Context
) : ViewModel() {

    private val prefs = context.getSharedPreferences("feed", Context.MODE_PRIVATE)

    sealed class State {
        object Loading : State()
        data class Content(val items: List<FeedItem>, val isLoadingMore: Boolean) : State()
        data class Empty(val message: String? = null) : State()
        data class Error(val message: String) : State()
    }

    private val _state = MutableLiveData<State>()
    val state: LiveData<State> = _state

    private val _filters = MutableLiveData<FeedFilters>()
    val filters: LiveData<FeedFilters> = _filters

    var query = FeedQuery(excludedSources = prefs.getStringSet(KEY_EXCLUDED_SOURCES, emptySet()).orEmpty().toSet())
        private set

    private val items = mutableListOf<FeedItem>()
    private var page = 1
    private var totalPages = 1
    private var loadJob: Job? = null

    /** Backend adresi tanımlıysa akış backend'den, değilse kaynakların RSS akışlarından cihazda oluşturulur. */
    val isConfigured: Boolean get() = BuildConfig.FEED_API_BASE_URL.isNotBlank()

    fun start() {
        if (_state.value == null) reload()
        if (_filters.value == null) {
            if (isConfigured) {
                viewModelScope.launch {
                    runCatching { feedApi.getFilters().result }.getOrNull()?.let { _filters.value = it }
                }
            } else {
                _filters.value = rssFeedRepository.filters()
            }
        }
    }

    fun updateQuery(newQuery: FeedQuery) {
        if (newQuery == query) return
        if (newQuery.excludedSources != query.excludedSources) {
            prefs.edit().putStringSet(KEY_EXCLUDED_SOURCES, newQuery.excludedSources).apply()
        }
        query = newQuery
        reload()
    }

    /** Ayarlar sayfasında akış ayarları değişince: kaynak seçimini ve kaynak listesini yeniden okur. */
    fun applySettings() {
        query = query.copy(excludedSources = prefs.getStringSet(KEY_EXCLUDED_SOURCES, emptySet()).orEmpty().toSet())
        if (!isConfigured) _filters.value = rssFeedRepository.filters()
        reload()
    }

    fun reload() {
        loadJob?.cancel()
        items.clear()
        page = 1
        totalPages = 1
        _state.value = State.Loading
        load(1)
    }

    fun loadMoreIfNeeded(lastVisiblePosition: Int) {
        val loading = loadJob?.isActive == true
        if (!loading && page < totalPages && lastVisiblePosition >= items.size - 5) {
            _state.value = State.Content(items.toList(), isLoadingMore = true)
            load(page + 1)
        }
    }

    private fun load(requestedPage: Int) {
        loadJob = viewModelScope.launch {
            try {
                if (query.downloadedOnly) {
                    loadDownloaded()
                    return@launch
                }
                if (query.forYou) {
                    loadForYou(requestedPage)
                    return@launch
                }
                if (!isConfigured) {
                    loadFromRss(requestedPage)
                    return@launch
                }
                val result = feedApi.getFeed(
                    type = query.type.value,
                    category = query.category,
                    language = query.language,
                    sourceIds = includedSourceIds(),
                    city = query.city,
                    online = if (query.onlineOnly) true else null,
                    search = query.search?.takeIf { it.isNotBlank() },
                    page = requestedPage
                ).result
                page = result?.pageNumber ?: requestedPage
                totalPages = result?.totalPageCount ?: requestedPage
                val newItems = result?.content.orEmpty().filter { new -> items.none { it.id == new.id } }
                items.addAll(newItems)
                _state.value = if (items.isEmpty()) State.Empty() else State.Content(items.toList(), isLoadingMore = false)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = if (items.isEmpty()) {
                    State.Error("Akış yüklenemedi. İnternet bağlantınızı kontrol edip tekrar deneyin.")
                } else {
                    State.Content(items.toList(), isLoadingMore = false)
                }
            }
        }
    }

    /** Cihaza indirilen yayınlar; internet gerektirmez. */
    private suspend fun loadDownloaded() {
        val search = query.search?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        val downloaded = withContext(Dispatchers.IO) { paperStore.list() }
            .filter { search == null || it.title.lowercase().contains(search) }
        items.clear()
        items.addAll(downloaded)
        page = 1
        totalPages = 1
        _state.value = if (items.isEmpty()) State.Empty() else State.Content(items.toList(), isLoadingMore = false)
    }

    /** Sana göre: tüm kaynaklardaki içerikler ilgi modeline göre sıralanır (cihazda). */
    private var forYouRanked: List<FeedItem> = emptyList()

    private suspend fun loadForYou(requestedPage: Int) {
        if (interestModel.isEmpty) {
            items.clear()
            _state.value = State.Empty(
                "“Sana göre” henüz seni tanımıyor. Yazıları açtıkça, indirdikçe ve “Daha fazla böyle” dedikçe öğrenir. " +
                    "Filtreler > Kişisel akış'tan Zotero kitaplığını da içe aktarabilirsin."
            )
            return
        }
        if (requestedPage == 1) {
            val all = rssFeedRepository.search(query.copy(type = org.gelecekbilimde.data.feed.FeedType.ALL), forceRefresh = userRefreshed)
            userRefreshed = false
            forYouRanked = withContext(Dispatchers.Default) {
                interestModel.rank(all) { item -> parseIso(item.publishedAt) }
            }
        }
        totalPages = maxOf(1, (forYouRanked.size + PAGE_SIZE - 1) / PAGE_SIZE)
        page = requestedPage
        items.addAll(forYouRanked.drop((requestedPage - 1) * PAGE_SIZE).take(PAGE_SIZE).filter { new -> items.none { it.id == new.id } })
        _state.value = if (items.isEmpty()) {
            State.Empty("Şu an ilgine uyan yeni içerik yok. Daha fazla içeriğe tepki verdikçe burası dolar.")
        } else State.Content(items.toList(), isLoadingMore = false)
    }

    private fun parseIso(value: String?): Long? = value?.let {
        runCatching {
            java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US)
                .apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.parse(it)?.time
        }.getOrNull()
    }

    /** Backend kipinde: hariç tutulan kaynak varsa geri kalanların kimlikleri. */
    private fun includedSourceIds(): List<String>? {
        if (query.excludedSources.isEmpty()) return null
        return _filters.value?.sources.orEmpty()
            .filter { it.name !in query.excludedSources }
            .mapNotNull { it.id }
            .takeIf { it.isNotEmpty() }
    }

    /** RSS kipi: tüm sonuçlar cihazda filtrelenir, 20'şerli sayfalar halinde gösterilir. */
    private suspend fun loadFromRss(requestedPage: Int) {
        val all = rssFeedRepository.search(query, forceRefresh = requestedPage == 1 && items.isEmpty() && userRefreshed)
        userRefreshed = false
        totalPages = maxOf(1, (all.size + PAGE_SIZE - 1) / PAGE_SIZE)
        page = requestedPage
        val newItems = all.drop((requestedPage - 1) * PAGE_SIZE).take(PAGE_SIZE)
            .filter { new -> items.none { it.id == new.id } }
        items.addAll(newItems)
        _state.value = if (items.isEmpty()) State.Empty() else State.Content(items.toList(), isLoadingMore = false)
    }

    /** Hata mesajına dokunarak yeniden denemede önbellek atlanır. */
    private var userRefreshed = false

    fun refresh() {
        userRefreshed = true
        reload()
    }

    private companion object {
        const val PAGE_SIZE = 20
        const val KEY_EXCLUDED_SOURCES = "excluded_sources"
    }
}
