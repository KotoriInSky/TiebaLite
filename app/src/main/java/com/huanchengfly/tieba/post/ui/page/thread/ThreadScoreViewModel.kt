package com.huanchengfly.tieba.post.ui.page.thread

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.huanchengfly.tieba.post.App
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.api.models.ThreadScoreItem
import com.huanchengfly.tieba.post.api.retrofit.exception.getErrorMessage
import com.huanchengfly.tieba.post.repository.ThreadScoreRepository
import com.huanchengfly.tieba.post.repository.withRating
import com.huanchengfly.tieba.post.toastShort
import com.huanchengfly.tieba.post.utils.AccountUtil
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

/** The rating part of a thread. It is loaded apart from the thread itself. */
@Stable
class ThreadScoreViewModel : ViewModel() {
    var state by mutableStateOf(ThreadScoreUiState())
        private set

    private var threadId = 0L
    private var forumId = 0L
    private var nextPage = 1

    fun init(threadId: Long, forumId: Long) {
        if (this.threadId == threadId) return
        this.threadId = threadId
        this.forumId = forumId
        loadMore()
    }

    fun loadMore() {
        if (state.isLoading || !state.hasMore) return
        state = state.copy(isLoading = true, errorMessage = null)
        viewModelScope.launch {
            ThreadScoreRepository.load(threadId, forumId, nextPage)
                .onEach { page ->
                    nextPage++
                    state = state.copy(
                        items = (state.items + page.items).distinctBy { it.id }.toImmutableList(),
                        totalUserNum = page.totalUserNum,
                        hasMore = page.hasMore == 1 && page.items.isNotEmpty(),
                        missingLevel = page.levelLimit.takeIf { page.userLevel < it } ?: 0
                    )
                }
                .catch { state = state.copy(errorMessage = it.getErrorMessage()) }
                .collect()
            state = state.copy(isLoading = false)
        }
    }

    fun rate(itemId: Long, stars: Int) {
        if (state.ratingItemId != null) return
        val app = App.INSTANCE
        if (!AccountUtil.isLoggedIn()) {
            app.toastShort(R.string.tip_login)
            return
        }
        if (state.missingLevel > 0) {
            app.toastShort(app.getString(R.string.toast_score_level_limit, state.missingLevel))
            return
        }
        state = state.copy(ratingItemId = itemId)
        viewModelScope.launch {
            ThreadScoreRepository.rate(threadId, forumId, itemId, stars)
                .onEach { summary ->
                    state = state.copy(
                        items = state.items
                            .map { if (it.id == itemId) it.withRating(stars, summary) else it }
                            .toImmutableList()
                    )
                }
                .catch {
                    app.toastShort(app.getString(R.string.toast_score_failure, it.getErrorMessage()))
                }
                .collect()
            state = state.copy(ratingItemId = null)
        }
    }
}

data class ThreadScoreUiState(
    val items: ImmutableList<ThreadScoreItem> = persistentListOf(),
    val totalUserNum: Long = 0,
    val hasMore: Boolean = true,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    /** The forum level the user needs but does not have, or 0. */
    val missingLevel: Int = 0,
    val ratingItemId: Long? = null,
)
