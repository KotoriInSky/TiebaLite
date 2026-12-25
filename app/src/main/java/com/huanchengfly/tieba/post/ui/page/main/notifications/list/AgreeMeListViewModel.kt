package com.huanchengfly.tieba.post.ui.page.main.notifications.list

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.huanchengfly.tieba.post.api.TiebaApi
import com.huanchengfly.tieba.post.api.models.protos.abstractText
import com.huanchengfly.tieba.post.api.models.protos.agreeMe.AgreeMeResponseData
import com.huanchengfly.tieba.post.api.models.protos.agreeMe.AgreeRecord
import com.huanchengfly.tieba.post.api.models.protos.plainText
import com.huanchengfly.tieba.post.api.retrofit.exception.getErrorMessage
import com.huanchengfly.tieba.post.utils.BlockManager
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

/** The likes the user received. They are paged by record ID, unlike the other notifications. */
@Stable
class AgreeMeListViewModel : ViewModel() {
    var state by mutableStateOf(AgreeMeListUiState())
        private set

    private var loadJob: Job? = null

    init {
        refresh()
    }

    fun refresh() {
        loadJob?.cancel()
        state = state.copy(isRefreshing = true, isLoadingMore = false, errorMessage = null)
        load(lastId = 0)
    }

    fun loadMore() {
        if (state.isRefreshing || state.isLoadingMore || !state.hasMore) return
        state = state.copy(isLoadingMore = true, errorMessage = null)
        load(lastId = state.lastId)
    }

    private fun load(lastId: Long) {
        loadJob = viewModelScope.launch {
            TiebaApi.getInstance().agreeMeFlow(lastId)
                .onEach { state = state.withPage(lastId, it.data_ ?: AgreeMeResponseData()) }
                .catch { state = state.copy(errorMessage = it.getErrorMessage()) }
                .collect()
            state = state.copy(isRefreshing = false, isLoadingMore = false)
        }
    }
}

@Immutable
data class AgreeMeListUiState(
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val items: ImmutableList<AgreeMeItem> = persistentListOf(),
    val lastId: Long = 0,
    val hasMore: Boolean = false,
    val errorMessage: String? = null,
)

internal fun AgreeMeListUiState.withPage(
    requestedId: Long,
    page: AgreeMeResponseData,
    isBlocked: (AgreeMeItem) -> Boolean = AgreeMeItem::matchesBlockList,
): AgreeMeListUiState {
    val newItems = page.agree_list.map { it.toItem() }.map { it.copy(blocked = isBlocked(it)) }
    val lastId = page.agree_list.lastOrNull()?.id ?: requestedId
    return copy(
        items = ((if (requestedId == 0L) emptyList() else items) + newItems)
            .distinctBy { it.id }
            .toImmutableList(),
        lastId = lastId,
        // The same ID again would load the same page forever
        hasMore = page.has_more == 1 && lastId != requestedId
    )
}

enum class AgreeTarget { Thread, Post, SubPost }

@Immutable
data class AgreeMeItem(
    val id: Long,
    val target: AgreeTarget,
    val threadId: Long,
    /** The liked floor or reply, or 0 for a thread. */
    val postId: Long,
    val userId: Long,
    val userName: String,
    val portrait: String,
    val timeSeconds: Long,
    val quote: String,
    val blocked: Boolean = false,
)

internal fun AgreeRecord.toItem(): AgreeMeItem {
    val postId = post_info?.id ?: 0
    val target = when {
        postId == 0L -> AgreeTarget.Thread
        type == 1 -> AgreeTarget.Post
        type == 2 -> AgreeTarget.SubPost
        else -> AgreeTarget.Thread
    }
    val threadText = thread_info?.let { thread -> thread.title.ifBlank { thread.abstractText } }.orEmpty()
    return AgreeMeItem(
        id = id,
        target = target,
        threadId = thread_info?.let { thread -> thread.threadId.takeIf { it != 0L } ?: thread.id } ?: 0,
        postId = if (target == AgreeTarget.Thread) 0 else postId,
        userId = agreeer?.id ?: 0,
        userName = agreeer?.let { user -> user.nameShow.ifBlank { user.name } }.orEmpty(),
        portrait = agreeer?.portrait.orEmpty(),
        timeSeconds = time.toLong(),
        quote = if (target == AgreeTarget.Thread) {
            threadText
        } else {
            post_info?.content?.plainText.orEmpty().ifBlank { threadText }
        }.trim()
    )
}

private fun AgreeMeItem.matchesBlockList(): Boolean =
    BlockManager.shouldBlock(userId, userName) || BlockManager.shouldBlock(quote)
