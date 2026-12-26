package com.huanchengfly.tieba.post.ui.page.reply

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.api.TiebaApi
import com.huanchengfly.tieba.post.api.models.SearchUserBean
import com.huanchengfly.tieba.post.repository.RelatedUser
import com.huanchengfly.tieba.post.repository.UserRelation
import com.huanchengfly.tieba.post.repository.runCatchingExceptions
import com.huanchengfly.tieba.post.ui.page.newthread.EditorTextField
import com.huanchengfly.tieba.post.ui.page.user.relation.RelatedUserItem
import com.huanchengfly.tieba.post.ui.page.user.relation.UserRelationsViewModel
import com.huanchengfly.tieba.post.ui.widgets.compose.Dialog
import com.huanchengfly.tieba.post.ui.widgets.compose.DialogNegativeButton
import com.huanchengfly.tieba.post.ui.widgets.compose.DialogState
import com.huanchengfly.tieba.post.ui.widgets.compose.ErrorScreen
import com.huanchengfly.tieba.post.ui.widgets.compose.LoadMoreLayout
import com.huanchengfly.tieba.post.ui.widgets.compose.MyLazyColumn
import com.huanchengfly.tieba.post.ui.widgets.compose.states.StateScreen
import com.huanchengfly.tieba.post.utils.AccountUtil.LocalAccount
import com.huanchengfly.tieba.post.utils.Mentions
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Stable
class MentionSearchViewModel : ViewModel() {
    var keyword by mutableStateOf("")
        private set

    var isSearching by mutableStateOf(false)
        private set

    var error by mutableStateOf<Throwable?>(null)
        private set

    var results by mutableStateOf<ImmutableList<RelatedUser>>(persistentListOf())
        private set

    private var job: Job? = null

    fun search(keyword: String, delayMillis: Long = TYPING_MILLIS) {
        this.keyword = keyword
        job?.cancel()
        error = null
        results = persistentListOf()
        isSearching = keyword.isNotBlank()
        if (!isSearching) return
        job = viewModelScope.launch {
            delay(delayMillis)
            runCatchingExceptions {
                TiebaApi.getInstance().searchUserFlow(keyword.trim()).first()
            }.fold(
                onSuccess = { results = it.users().toImmutableList() },
                onFailure = { error = it }
            )
            isSearching = false
        }
    }

    private companion object {
        const val TYPING_MILLIS = 400L
    }
}

internal fun SearchUserBean.users(): List<RelatedUser> =
    (listOfNotNull(data?.exactMatch) + data?.fuzzyMatch.orEmpty()).mapNotNull {
        RelatedUser(
            uid = it.id?.toLongOrNull() ?: return@mapNotNull null,
            userName = it.name.orEmpty(),
            nickname = it.showNickname ?: it.userNickname.orEmpty(),
            portrait = Mentions.portraitId(it.portrait.orEmpty()),
            intro = it.intro.orEmpty()
        )
    }

/** The followed users that fit come first. */
internal fun mentionMatches(
    keyword: String,
    follows: List<RelatedUser>,
    results: List<RelatedUser>
): List<RelatedUser> {
    val word = keyword.trim()
    if (word.isEmpty()) return follows
    val matches = follows.filter {
        it.nickname.contains(word, ignoreCase = true) ||
                it.userName.contains(word, ignoreCase = true)
    }
    return (matches + results).distinctBy { it.uid }
}

/** Chooses one of the followed users, or anyone else by their name. */
@Composable
internal fun MentionDialog(
    dialogState: DialogState,
    onDismiss: () -> Unit,
    onSelect: (text: String) -> Unit,
) {
    val uid = LocalAccount.current?.uid?.toLongOrNull() ?: return
    Dialog(
        dialogState = dialogState,
        onDismiss = onDismiss,
        title = { Text(text = stringResource(id = R.string.title_mention)) },
        buttons = { DialogNegativeButton(text = stringResource(id = R.string.button_cancel)) }
    ) {
        // Created here, so nothing is loaded before someone is to be mentioned
        val followsViewModel = viewModel(key = "mention$uid") {
            UserRelationsViewModel(uid, UserRelation.FOLLOWS)
        }
        val searchViewModel: MentionSearchViewModel = viewModel()
        LaunchedEffect(Unit) { searchViewModel.search("") }
        val isSearch = searchViewModel.keyword.isNotBlank()
        val follows = followsViewModel.state
        val users = mentionMatches(searchViewModel.keyword, follows.users, searchViewModel.results)
        val error = if (isSearch) searchViewModel.error else follows.error

        Column(modifier = Modifier.height(320.dp)) {
            EditorTextField(
                value = searchViewModel.keyword,
                onValueChange = { searchViewModel.search(it) },
                placeholder = stringResource(id = R.string.hint_mention),
                modifier = Modifier.padding(horizontal = 24.dp)
            )
            StateScreen(
                isEmpty = users.isEmpty(),
                isError = error != null,
                isLoading = if (isSearch) searchViewModel.isSearching else follows.isRefreshing,
                onReload = {
                    if (isSearch) {
                        searchViewModel.search(searchViewModel.keyword, delayMillis = 0)
                    } else {
                        followsViewModel.refresh()
                    }
                },
                errorScreen = { ErrorScreen(error = error) },
                emptyScreen = {
                    Text(
                        text = stringResource(
                            id = if (isSearch) R.string.tip_mention_not_found
                            else R.string.tip_mention_no_follows
                        )
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(top = 8.dp)
            ) {
                val lazyListState = rememberLazyListState()
                LoadMoreLayout(
                    isLoading = follows.isLoadingMore,
                    onLoadMore = followsViewModel::loadMore,
                    enableLoadMore = !isSearch,
                    loadEnd = !follows.hasMore,
                    lazyListState = lazyListState
                ) {
                    MyLazyColumn(state = lazyListState, modifier = Modifier.fillMaxSize()) {
                        items(items = users, key = { it.uid }) { user ->
                            RelatedUserItem(
                                user = user,
                                onClick = {
                                    Mentions.textOf(user.portrait, user.nickname, user.userName)
                                        ?.let(onSelect)
                                    dismiss()
                                },
                                modifier = Modifier.padding(horizontal = 8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
