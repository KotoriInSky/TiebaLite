package com.huanchengfly.tieba.post.ui.page.recycle

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.huanchengfly.tieba.post.api.retrofit.exception.getErrorMessage
import com.huanchengfly.tieba.post.repository.ForumRecoverContentType
import com.huanchengfly.tieba.post.repository.ForumRecoverDetail
import com.huanchengfly.tieba.post.repository.ForumRecoverItem
import com.huanchengfly.tieba.post.repository.RecycleRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ForumRecycleFilter {
    ALL,
    THREAD,
    POST,
    COMMENT,
}

@Immutable
data class ForumRecycleUiState(
    val initialized: Boolean = false,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val currentPage: Int = 0,
    val hasMore: Boolean = true,
    val items: List<ForumRecoverItem> = emptyList(),
    val error: Throwable? = null,
    val filter: ForumRecycleFilter = ForumRecycleFilter.ALL,
    val isMultiSelect: Boolean = false,
    val selectedKeys: Set<String> = emptySet(),
    val recoveringKeys: Set<String> = emptySet(),
    val isBatchRecovering: Boolean = false,
    val detailItem: ForumRecoverItem? = null,
    val detail: ForumRecoverDetail? = null,
    val isDetailLoading: Boolean = false,
    val detailError: String? = null,
) {
    val visibleItems: List<ForumRecoverItem>
        get() = when (filter) {
            ForumRecycleFilter.ALL -> items
            ForumRecycleFilter.THREAD -> items.filter { it.contentType == ForumRecoverContentType.THREAD }
            ForumRecycleFilter.POST -> items.filter { it.contentType == ForumRecoverContentType.POST }
            ForumRecycleFilter.COMMENT -> items.filter { it.contentType == ForumRecoverContentType.COMMENT }
        }
}

class ForumRecycleViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(ForumRecycleUiState())
    val uiState: StateFlow<ForumRecycleUiState> = _uiState.asStateFlow()

    fun loadIfNeeded(forumId: Long) {
        val current = _uiState.value
        if (!current.initialized && !current.isLoading) {
            refresh(forumId, showRefreshing = false)
        }
    }

    fun refresh(forumId: Long, showRefreshing: Boolean = true) {
        _uiState.update { current ->
            current.copy(
                initialized = true,
                isLoading = current.items.isEmpty() && !showRefreshing,
                isRefreshing = showRefreshing,
                error = null,
            )
        }
        viewModelScope.launch {
            try {
                val pageData = RecycleRepository.getForumRecoverList(
                    forumId = forumId,
                    page = 1,
                )
                _uiState.update { current ->
                    current.copy(
                        initialized = true,
                        isLoading = false,
                        isRefreshing = false,
                        isLoadingMore = false,
                        currentPage = pageData.currentPage,
                        hasMore = pageData.hasMore,
                        items = pageData.items,
                        selectedKeys = current.selectedKeys.intersect(
                            pageData.items.mapTo(HashSet()) { it.stableKey }
                        ),
                        error = null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _uiState.update { current ->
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

    fun loadMore(forumId: Long) {
        val current = _uiState.value
        if (current.isLoading || current.isRefreshing || current.isLoadingMore || !current.hasMore) return
        val nextPage = (current.currentPage + 1).coerceAtLeast(1)
        _uiState.update { it.copy(isLoadingMore = true) }
        viewModelScope.launch {
            try {
                val pageData = RecycleRepository.getForumRecoverList(
                    forumId = forumId,
                    page = nextPage,
                )
                _uiState.update { state ->
                    val existingKeys = state.items.mapTo(HashSet()) { it.stableKey }
                    val merged = state.items + pageData.items.filter { it.stableKey !in existingKeys }
                    state.copy(
                        isLoadingMore = false,
                        currentPage = pageData.currentPage,
                        hasMore = pageData.hasMore && pageData.items.isNotEmpty(),
                        items = merged,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                _uiState.update { it.copy(isLoadingMore = false) }
            }
        }
    }

    fun setFilter(filter: ForumRecycleFilter) {
        _uiState.update { it.copy(filter = filter) }
    }

    fun toggleMultiSelect() {
        _uiState.update { state ->
            if (state.isMultiSelect) {
                state.copy(isMultiSelect = false, selectedKeys = emptySet())
            } else {
                state.copy(isMultiSelect = true)
            }
        }
    }

    fun toggleSelect(item: ForumRecoverItem): Boolean {
        var hitLimit = false
        _uiState.update { state ->
            if (item.stableKey in state.selectedKeys) {
                state.copy(selectedKeys = state.selectedKeys - item.stableKey)
            } else if (state.selectedKeys.size >= RecycleRepository.MAX_BATCH_RECOVER_COUNT) {
                hitLimit = true
                state
            } else {
                state.copy(selectedKeys = state.selectedKeys + item.stableKey)
            }
        }
        return !hitLimit
    }

    fun selectVisibleUpToLimit() {
        _uiState.update { state ->
            val keys = state.visibleItems
                .take(RecycleRepository.MAX_BATCH_RECOVER_COUNT)
                .mapTo(LinkedHashSet()) { it.stableKey }
            state.copy(selectedKeys = keys)
        }
    }

    fun openDetail(forumId: Long, item: ForumRecoverItem) {
        _uiState.update {
            it.copy(
                detailItem = item,
                detail = null,
                isDetailLoading = true,
                detailError = null,
            )
        }
        viewModelScope.launch {
            try {
                val detail = RecycleRepository.getForumRecoverDetail(
                    forumId = forumId,
                    threadId = item.threadId,
                    postId = item.postId,
                )
                _uiState.update { state ->
                    if (state.detailItem?.stableKey != item.stableKey) {
                        state
                    } else {
                        state.copy(
                            detail = detail,
                            isDetailLoading = false,
                            detailError = null,
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _uiState.update { state ->
                    if (state.detailItem?.stableKey != item.stableKey) {
                        state
                    } else {
                        state.copy(
                            isDetailLoading = false,
                            detailError = e.getErrorMessage(),
                        )
                    }
                }
            }
        }
    }

    fun closeDetail() {
        _uiState.update {
            it.copy(
                detailItem = null,
                detail = null,
                isDetailLoading = false,
                detailError = null,
            )
        }
    }

    fun recoverSingle(
        forumId: Long,
        forumName: String,
        tbs: String,
        item: ForumRecoverItem,
        onResult: (success: Boolean, message: String) -> Unit,
    ) {
        if (item.stableKey in _uiState.value.recoveringKeys) return
        _uiState.update { it.copy(recoveringKeys = it.recoveringKeys + item.stableKey) }
        viewModelScope.launch {
            try {
                RecycleRepository.recoverForumItems(
                    forumId = forumId,
                    forumName = forumName,
                    tbs = tbs,
                    items = listOf(item),
                )
                _uiState.update { state ->
                    state.copy(
                        items = state.items.filterNot { it.stableKey == item.stableKey },
                        selectedKeys = state.selectedKeys - item.stableKey,
                        detailItem = if (state.detailItem?.stableKey == item.stableKey) null else state.detailItem,
                        detail = if (state.detailItem?.stableKey == item.stableKey) null else state.detail,
                    )
                }
                val okMsg = if (item.isHide) "已解除屏蔽" else "已恢复贴子"
                onResult(true, okMsg)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                onResult(false, e.getErrorMessage())
            } finally {
                _uiState.update { it.copy(recoveringKeys = it.recoveringKeys - item.stableKey) }
            }
        }
    }

    fun recoverSelected(
        forumId: Long,
        forumName: String,
        tbs: String,
        onResult: (success: Boolean, message: String) -> Unit,
    ) {
        val current = _uiState.value
        if (current.isBatchRecovering) return
        val targets = current.items.filter { it.stableKey in current.selectedKeys }
            .take(RecycleRepository.MAX_BATCH_RECOVER_COUNT)
        if (targets.isEmpty()) return

        _uiState.update { it.copy(isBatchRecovering = true) }
        viewModelScope.launch {
            try {
                RecycleRepository.recoverForumItems(
                    forumId = forumId,
                    forumName = forumName,
                    tbs = tbs,
                    items = targets,
                )
                val targetKeys = targets.mapTo(HashSet()) { it.stableKey }
                _uiState.update { state ->
                    state.copy(
                        items = state.items.filterNot { it.stableKey in targetKeys },
                        selectedKeys = emptySet(),
                        isMultiSelect = false,
                    )
                }
                onResult(true, "已恢复 ${targets.size} 条内容")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                onResult(false, e.getErrorMessage())
            } finally {
                _uiState.update { it.copy(isBatchRecovering = false) }
            }
        }
    }
}
