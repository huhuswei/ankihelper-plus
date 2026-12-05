package com.bilibili.pure.ui.history

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bilibili.pure.BilibiliApp
import com.bilibili.pure.R
import com.bilibili.pure.data.model.HistoryItem
import com.bilibili.pure.data.model.toHistoryItem
import com.bilibili.pure.data.repository.BilibiliRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class HistoryUiState(
    val items: List<HistoryItem> = emptyList(),
    val searchResults: List<HistoryItem> = emptyList(),
    val searchQuery: String = "",
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isSearchLoading: Boolean = false,
    val error: String? = null,
    val currentPage: Int = 1,
    /** cursor 分页游标：下一页原样带回接口。 */
    val cursorMax: Long = 0,
    val cursorViewAt: Long = 0,
    val hasMore: Boolean = false
)

private const val HISTORY_PAGE_SIZE = 20

private fun HistoryItem.stableKey(): String =
    "${business.orEmpty()}|$bvid|$aid|$viewAt"

class HistoryViewModel(
    private val repository: BilibiliRepository = BilibiliRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(HistoryUiState())
    val uiState: StateFlow<HistoryUiState> = _uiState.asStateFlow()

    fun loadHistory() {
        Log.d(BilibiliApp.TAG, "loadHistory")
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            repository.clearHistoryCache()
            repository.getMixedHistory(pageSize = HISTORY_PAGE_SIZE)
                .onSuccess { page ->
                    Log.d(BilibiliApp.TAG, "loadHistory success: ${page.items.size} items")
                    _uiState.value = _uiState.value.copy(
                        items = page.items,
                        isLoading = false,
                        currentPage = 1,
                        cursorMax = page.cursorMax,
                        cursorViewAt = page.cursorViewAt,
                        hasMore = page.items.size >= HISTORY_PAGE_SIZE
                    )
                }
                .onFailure { e ->
                    Log.e(BilibiliApp.TAG, "loadHistory error: ${e.message}")
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        error = e.message ?: BilibiliApp.instance.getString(R.string.str_histvm_unknown_error)
                    )
                }
        }
    }

    fun loadMore() {
        val state = _uiState.value
        if (state.isLoadingMore || !state.hasMore) return

        val nextPage = state.currentPage + 1
        Log.d(BilibiliApp.TAG, "loadMore: page=$nextPage max=${state.cursorMax} viewAt=${state.cursorViewAt}")
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoadingMore = true)
            repository.getMixedHistory(
                cursorMax = state.cursorMax,
                cursorViewAt = state.cursorViewAt,
                pageSize = HISTORY_PAGE_SIZE
            )
                .onSuccess { page ->
                    // 游标分页边界可能重复，按业务键去重，避免 LazyColumn 重复 key
                    val seen = state.items.mapTo(HashSet()) { it.stableKey() }
                    val merged = state.items + page.items.filter { seen.add(it.stableKey()) }
                    _uiState.value = _uiState.value.copy(
                        items = merged,
                        isLoadingMore = false,
                        currentPage = nextPage,
                        cursorMax = page.cursorMax,
                        cursorViewAt = page.cursorViewAt,
                        hasMore = page.items.size >= HISTORY_PAGE_SIZE
                    )
                }
                .onFailure { e ->
                    Log.e(BilibiliApp.TAG, "loadMore error: ${e.message}")
                    _uiState.value = _uiState.value.copy(isLoadingMore = false)
                }
        }
    }

    fun setSearchQuery(query: String) {
        if (query.isBlank()) {
            _uiState.value = _uiState.value.copy(
                searchQuery = "", searchResults = emptyList(), isSearchLoading = false
            )
            return
        }
        _uiState.value = _uiState.value.copy(searchQuery = query)
        searchInHistory(query)
    }

    private fun searchInHistory(query: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSearchLoading = true)
            repository.searchHistory(keyword = query)
                .onSuccess { list ->
                    _uiState.value = _uiState.value.copy(
                        searchResults = list.map { it.toHistoryItem() },
                        isSearchLoading = false
                    )
                }
                .onFailure { e ->
                    Log.e(BilibiliApp.TAG, "searchInHistory error: ${e.message}")
                    _uiState.value = _uiState.value.copy(
                        isSearchLoading = false,
                        error = e.message ?: BilibiliApp.instance.getString(R.string.str_histvm_search_failed)
                    )
                }
        }
    }
}
