package com.huanchengfly.tieba.post.ui.page.recycle

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.huanchengfly.tieba.post.api.retrofit.exception.getErrorMessage
import com.huanchengfly.tieba.post.repository.PersonalCheckPhoneResult
import com.huanchengfly.tieba.post.repository.PersonalRecycleCategory
import com.huanchengfly.tieba.post.repository.PersonalRecycleItem
import com.huanchengfly.tieba.post.repository.PersonalRecycleUnread
import com.huanchengfly.tieba.post.repository.RecycleRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class PersonalRecycleTabState(
    val initialized: Boolean = false,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val currentPage: Int = 0,
    val hasMore: Boolean = true,
    val items: List<PersonalRecycleItem> = emptyList(),
    val error: Throwable? = null,
)

@Immutable
data class PersonalRecycleUiState(
    val tabs: Map<PersonalRecycleCategory, PersonalRecycleTabState> =
        PersonalRecycleCategory.entries.associateWith { PersonalRecycleTabState() },
    val unread: PersonalRecycleUnread = PersonalRecycleUnread(),
    val isVip: Boolean = false,
    val deletingKeys: Set<String> = emptySet(),
    val checkingPhoneKey: String? = null,
    val isClearingAll: Boolean = false,
) {
    fun tab(category: PersonalRecycleCategory): PersonalRecycleTabState =
        tabs[category] ?: PersonalRecycleTabState()

    val hasAnyLoadedItem: Boolean
        get() = tabs.values.any { it.items.isNotEmpty() }
}

class PersonalRecycleViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(PersonalRecycleUiState())
    val uiState: StateFlow<PersonalRecycleUiState> = _uiState.asStateFlow()

    private var metaLoaded = false
    private var preloadedAll = false

    fun preloadAllIfNeeded() {
        loadMetaIfNeeded()
        if (preloadedAll) return
        preloadedAll = true
        PersonalRecycleCategory.entries.forEach { category ->
            ensureTabLoaded(category)
        }
    }

    fun loadMetaIfNeeded() {
        if (metaLoaded) return
        metaLoaded = true
        viewModelScope.launch {
            runCatching { RecycleRepository.getPersonalUnreadCounts() }
                .onSuccess { unread ->
                    _uiState.update { it.copy(unread = unread) }
                }
        }
        viewModelScope.launch {
            runCatching { RecycleRepository.isPersonalVipRestoreAvailable() }
                .onSuccess { isVip ->
                    _uiState.update { it.copy(isVip = isVip) }
                }
        }
    }

    fun ensureTabLoaded(category: PersonalRecycleCategory) {
        val tab = _uiState.value.tab(category)
        if (!tab.initialized && !tab.isLoading) {
            refresh(category, showRefreshing = false)
        }
    }

    fun refresh(category: PersonalRecycleCategory, showRefreshing: Boolean = true) {
        updateTab(category) { current ->
            current.copy(
                initialized = true,
                isLoading = current.items.isEmpty() && !showRefreshing,
                isRefreshing = showRefreshing,
                error = null,
            )
        }
        viewModelScope.launch {
            try {
                val pageData = RecycleRepository.getPersonalRecyclePage(
                    category = category,
                    page = 1,
                )
                updateTab(category) { current ->
                    current.copy(
                        initialized = true,
                        isLoading = false,
                        isRefreshing = false,
                        isLoadingMore = false,
                        currentPage = 1,
                        hasMore = pageData.hasMore,
                        items = pageData.items,
                        error = null,
                    )
                }
                clearUnreadForCategory(category)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                updateTab(category) { current ->
                    current.copy(
                        initialized = true,
                        isLoading = false,
                        isRefreshing = false,
                        error = e,
                    )
                }
            }
        }
    }

    fun loadMore(category: PersonalRecycleCategory) {
        val tab = _uiState.value.tab(category)
        if (tab.isLoading || tab.isRefreshing || tab.isLoadingMore || !tab.hasMore) return
        val nextPage = (tab.currentPage + 1).coerceAtLeast(1)
        updateTab(category) { it.copy(isLoadingMore = true) }
        viewModelScope.launch {
            try {
                val pageData = RecycleRepository.getPersonalRecyclePage(
                    category = category,
                    page = nextPage,
                )
                updateTab(category) { current ->
                    val existingKeys = current.items.mapTo(HashSet()) { it.stableKey }
                    val merged = current.items + pageData.items.filter { it.stableKey !in existingKeys }
                    current.copy(
                        isLoadingMore = false,
                        currentPage = nextPage,
                        hasMore = pageData.hasMore && pageData.items.isNotEmpty(),
                        items = merged,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                updateTab(category) { it.copy(isLoadingMore = false) }
            }
        }
    }

    fun deleteItem(
        item: PersonalRecycleItem,
        onResult: (success: Boolean, message: String) -> Unit,
    ) {
        if (item.stableKey in _uiState.value.deletingKeys) return
        _uiState.update { it.copy(deletingKeys = it.deletingKeys + item.stableKey) }
        viewModelScope.launch {
            try {
                RecycleRepository.deletePersonalRecycleItem(item)
                updateTab(item.category) { current ->
                    current.copy(items = current.items.filterNot { it.stableKey == item.stableKey })
                }
                onResult(true, "已删除回收记录")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                onResult(false, e.getErrorMessage())
            } finally {
                _uiState.update { it.copy(deletingKeys = it.deletingKeys - item.stableKey) }
            }
        }
    }

    fun clearAll(
        onResult: (success: Boolean, message: String) -> Unit,
    ) {
        if (_uiState.value.isClearingAll) return
        _uiState.update { it.copy(isClearingAll = true) }
        viewModelScope.launch {
            try {
                RecycleRepository.clearPersonalRecycleBin()
                _uiState.update { state ->
                    state.copy(
                        tabs = state.tabs.mapValues { (_, tab) ->
                            tab.copy(items = emptyList(), hasMore = false, error = null)
                        },
                        unread = PersonalRecycleUnread(),
                    )
                }
                onResult(true, "已清空全部回收记录")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                onResult(false, e.getErrorMessage())
            } finally {
                _uiState.update { it.copy(isClearingAll = false) }
            }
        }
    }

    fun checkSystemQuickRestore(
        item: PersonalRecycleItem,
        onResult: (PersonalCheckPhoneResult) -> Unit,
    ) {
        if (_uiState.value.checkingPhoneKey != null) return
        _uiState.update { it.copy(checkingPhoneKey = item.stableKey) }
        viewModelScope.launch {
            val result = try {
                RecycleRepository.checkSystemQuickRestore(
                    threadId = item.threadId,
                    postId = item.postId,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                PersonalCheckPhoneResult(canQuickRestore = false, mobileLeftCount = 0)
            } finally {
                _uiState.update { it.copy(checkingPhoneKey = null) }
            }
            onResult(result)
        }
    }

    private fun clearUnreadForCategory(category: PersonalRecycleCategory) {
        _uiState.update { state ->
            if (state.unread[category] <= 0) {
                state
            } else {
                state.copy(unread = PersonalRecycleUnread(state.unread.counts + (category to 0)))
            }
        }
    }

    private fun updateTab(
        category: PersonalRecycleCategory,
        transform: (PersonalRecycleTabState) -> PersonalRecycleTabState,
    ) {
        _uiState.update { state ->
            val current = state.tabs[category] ?: PersonalRecycleTabState()
            state.copy(tabs = state.tabs + (category to transform(current)))
        }
    }
}
