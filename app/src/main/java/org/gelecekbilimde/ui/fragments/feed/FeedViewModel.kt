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
import javax.inject.Inject

@HiltViewModel
class FeedViewModel @Inject constructor(
    private val feedApi: FeedApi
) : ViewModel() {

    sealed class State {
        object Loading : State()
        data class Content(val items: List<FeedItem>, val isLoadingMore: Boolean) : State()
        object Empty : State()
        data class Error(val message: String) : State()
    }

    private val _state = MutableLiveData<State>()
    val state: LiveData<State> = _state

    private val _filters = MutableLiveData<FeedFilters>()
    val filters: LiveData<FeedFilters> = _filters

    var query = FeedQuery()
        private set

    private val items = mutableListOf<FeedItem>()
    private var page = 1
    private var totalPages = 1
    private var loadJob: Job? = null

    val isConfigured: Boolean get() = BuildConfig.FEED_API_BASE_URL.isNotBlank()

    fun start() {
        if (_state.value == null) reload()
        if (_filters.value == null && isConfigured) {
            viewModelScope.launch {
                runCatching { feedApi.getFilters().result }.getOrNull()?.let { _filters.value = it }
            }
        }
    }

    fun updateQuery(newQuery: FeedQuery) {
        if (newQuery == query) return
        query = newQuery
        reload()
    }

    fun reload() {
        if (!isConfigured) {
            _state.value = State.Error("Akış sunucusu adresi yapılandırılmamış (FEED_API_BASE_URL).")
            return
        }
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
                val result = feedApi.getFeed(
                    type = query.type.value,
                    category = query.category,
                    language = query.language,
                    city = query.city,
                    online = if (query.onlineOnly) true else null,
                    search = query.search?.takeIf { it.isNotBlank() },
                    page = requestedPage
                ).result
                page = result?.pageNumber ?: requestedPage
                totalPages = result?.totalPageCount ?: requestedPage
                val newItems = result?.content.orEmpty().filter { new -> items.none { it.id == new.id } }
                items.addAll(newItems)
                _state.value = if (items.isEmpty()) State.Empty else State.Content(items.toList(), isLoadingMore = false)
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
}
