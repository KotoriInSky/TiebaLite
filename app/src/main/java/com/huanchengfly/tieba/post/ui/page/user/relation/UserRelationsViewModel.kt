package com.huanchengfly.tieba.post.ui.page.user.relation

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.huanchengfly.tieba.post.App
import com.huanchengfly.tieba.post.api.retrofit.exception.getErrorMessage
import com.huanchengfly.tieba.post.repository.RelatedUser
import com.huanchengfly.tieba.post.repository.RelatedUsers
import com.huanchengfly.tieba.post.repository.UserRelation
import com.huanchengfly.tieba.post.repository.UserRelationRepository
import com.huanchengfly.tieba.post.repository.runCatchingExceptions
import com.huanchengfly.tieba.post.toastShort
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Stable
class UserRelationsViewModel(private val uid: Long, private val relation: UserRelation) :
    ViewModel() {
    var state by mutableStateOf(UserRelationsUiState())
        private set

    private var job: Job? = null

    init {
        refresh()
    }

    fun refresh() {
        job?.cancel()
        state = state.copy(isRefreshing = true, isLoadingMore = false, error = null)
        job = viewModelScope.launch {
            state = runCatchingExceptions { UserRelationRepository.load(uid, relation, 1) }.fold(
                onSuccess = { UserRelationsUiState().withPage(1, it) },
                onFailure = {
                    // With users on the screen there is no place for the error
                    if (state.users.isNotEmpty()) App.INSTANCE.toastShort(it.getErrorMessage())
                    state.copy(isRefreshing = false, error = it)
                }
            )
        }
    }

    fun loadMore() {
        if (state.isRefreshing || state.isLoadingMore || !state.hasMore) return
        val page = state.page + 1
        state = state.copy(isLoadingMore = true)
        job = viewModelScope.launch {
            state = runCatchingExceptions { UserRelationRepository.load(uid, relation, page) }.fold(
                onSuccess = { state.withPage(page, it) },
                onFailure = {
                    App.INSTANCE.toastShort(it.getErrorMessage())
                    state.copy(isLoadingMore = false)
                }
            )
        }
    }
}

@Immutable
data class UserRelationsUiState(
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val error: Throwable? = null,
    val page: Int = 0,
    val hasMore: Boolean = false,
    val users: ImmutableList<RelatedUser> = persistentListOf(),
)

/** Users move to the next page when someone new comes in front of them, so they can come twice. */
internal fun UserRelationsUiState.withPage(page: Int, loaded: RelatedUsers) = UserRelationsUiState(
    page = page,
    hasMore = loaded.hasMore,
    users = (users + loaded.users).distinctBy { it.uid }.toImmutableList()
)
