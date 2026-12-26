package com.huanchengfly.tieba.post.ui.page.user.relation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Tab
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.repository.RelatedUser
import com.huanchengfly.tieba.post.repository.UserRelation
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.page.chat.RefreshBox
import com.huanchengfly.tieba.post.ui.page.destinations.UserProfilePageDestination
import com.huanchengfly.tieba.post.ui.widgets.compose.Avatar
import com.huanchengfly.tieba.post.ui.widgets.compose.BackNavigationIcon
import com.huanchengfly.tieba.post.ui.widgets.compose.ErrorScreen
import com.huanchengfly.tieba.post.ui.widgets.compose.LazyLoadHorizontalPager
import com.huanchengfly.tieba.post.ui.widgets.compose.LoadMoreLayout
import com.huanchengfly.tieba.post.ui.widgets.compose.MyLazyColumn
import com.huanchengfly.tieba.post.ui.widgets.compose.MyScaffold
import com.huanchengfly.tieba.post.ui.widgets.compose.PagerTabIndicator
import com.huanchengfly.tieba.post.ui.widgets.compose.Sizes
import com.huanchengfly.tieba.post.ui.widgets.compose.TabRow
import com.huanchengfly.tieba.post.ui.widgets.compose.TitleCentredToolbar
import com.huanchengfly.tieba.post.ui.widgets.compose.UserHeader
import com.huanchengfly.tieba.post.ui.widgets.compose.slideToPage
import com.huanchengfly.tieba.post.ui.widgets.compose.states.StateScreen
import com.huanchengfly.tieba.post.ui.widgets.compose.userNameString
import com.huanchengfly.tieba.post.utils.StringUtil
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.coroutines.launch

/** Who the user follows and who follows them. */
@Destination
@Composable
fun UserRelationsPage(
    uid: Long,
    navigator: DestinationsNavigator,
    name: String = "",
    initialRelation: UserRelation = UserRelation.FOLLOWS,
) {
    val pagerState = rememberPagerState(initialPage = initialRelation.ordinal) {
        UserRelation.entries.size
    }
    val coroutineScope = rememberCoroutineScope()
    // Both at once, or the second list would only begin to load, and change, while it slides in
    val viewModels = UserRelation.entries.map { relation ->
        viewModel(key = "$relation$uid") { UserRelationsViewModel(uid, relation) }
    }
    MyScaffold(
        backgroundColor = Color.Transparent,
        topBar = {
            TitleCentredToolbar(
                title = {
                    Text(
                        text = name.ifEmpty { stringResource(id = R.string.title_user_relations) },
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.h6,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = { BackNavigationIcon { navigator.navigateUp() } }
            ) {
                TabRow(
                    selectedTabIndex = pagerState.currentPage,
                    indicator = { tabPositions ->
                        PagerTabIndicator(pagerState = pagerState, tabPositions = tabPositions)
                    },
                    divider = {},
                    backgroundColor = Color.Transparent,
                    contentColor = ExtendedTheme.colors.onTopBar,
                ) {
                    UserRelation.entries.forEach { relation ->
                        Tab(
                            text = { Text(text = stringResource(id = relation.titleId)) },
                            selected = pagerState.currentPage == relation.ordinal,
                            onClick = {
                                coroutineScope.launch {
                                    pagerState.slideToPage(relation.ordinal)
                                }
                            },
                        )
                    }
                }
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) { paddingValues ->
        LazyLoadHorizontalPager(
            state = pagerState,
            contentPadding = paddingValues,
            key = { UserRelation.entries[it] },
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.Top,
            userScrollEnabled = true,
        ) {
            RelatedUserList(
                viewModel = viewModels[it],
                onClick = { user -> navigator.navigate(UserProfilePageDestination(user.uid)) }
            )
        }
    }
}

private val UserRelation.titleId: Int
    get() = when (this) {
        UserRelation.FOLLOWS -> R.string.text_stat_follow
        UserRelation.FANS -> R.string.text_stat_fans
    }

@Composable
private fun RelatedUserList(
    viewModel: UserRelationsViewModel,
    onClick: (RelatedUser) -> Unit,
) {
    val state = viewModel.state
    val lazyListState = rememberLazyListState()
    StateScreen(
        isEmpty = state.users.isEmpty(),
        isError = state.error != null,
        isLoading = state.isRefreshing,
        onReload = viewModel::refresh,
        errorScreen = { ErrorScreen(error = state.error) },
        modifier = Modifier.fillMaxSize()
    ) {
        RefreshBox(isRefreshing = state.isRefreshing, onRefresh = viewModel::refresh) {
            LoadMoreLayout(
                isLoading = state.isLoadingMore,
                onLoadMore = viewModel::loadMore,
                loadEnd = !state.hasMore,
                lazyListState = lazyListState
            ) {
                MyLazyColumn(state = lazyListState, modifier = Modifier.fillMaxSize()) {
                    items(items = state.users, key = { it.uid }) { user ->
                        RelatedUserItem(user = user, onClick = { onClick(user) })
                    }
                }
            }
        }
    }
}

@Composable
internal fun RelatedUserItem(
    user: RelatedUser,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    UserHeader(
        avatar = {
            Avatar(
                data = StringUtil.getAvatarUrl(user.portrait),
                size = Sizes.Small,
                contentDescription = null
            )
        },
        name = { Text(text = userNameString(user.userName, user.nickname), maxLines = 1) },
        desc = if (user.intro.isEmpty()) null else {
            { Text(text = user.intro, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        },
        modifier = modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    )
}
