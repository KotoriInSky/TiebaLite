package com.huanchengfly.tieba.post.ui.page.main.notifications.list

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.Text
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.common.theme.compose.pullRefreshIndicator
import com.huanchengfly.tieba.post.ui.page.LocalNavigator
import com.huanchengfly.tieba.post.ui.page.destinations.SubPostsPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.ThreadPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.UserProfilePageDestination
import com.huanchengfly.tieba.post.ui.widgets.compose.Avatar
import com.huanchengfly.tieba.post.ui.widgets.compose.BlockTip
import com.huanchengfly.tieba.post.ui.widgets.compose.BlockableContent
import com.huanchengfly.tieba.post.ui.widgets.compose.Container
import com.huanchengfly.tieba.post.ui.widgets.compose.EmoticonText
import com.huanchengfly.tieba.post.ui.widgets.compose.LoadMoreLayout
import com.huanchengfly.tieba.post.ui.widgets.compose.MyLazyColumn
import com.huanchengfly.tieba.post.ui.widgets.compose.Sizes
import com.huanchengfly.tieba.post.ui.widgets.compose.UserHeader
import com.huanchengfly.tieba.post.utils.DateTimeUtils
import com.huanchengfly.tieba.post.utils.StringUtil

@OptIn(ExperimentalMaterialApi::class)
@Composable
fun AgreeMeListPage(viewModel: AgreeMeListViewModel = viewModel()) {
    val state = viewModel.state
    val navigator = LocalNavigator.current
    val pullRefreshState = rememberPullRefreshState(
        refreshing = state.isRefreshing,
        onRefresh = viewModel::refresh
    )
    val lazyListState = rememberLazyListState()
    Box(modifier = Modifier.pullRefresh(pullRefreshState)) {
        LoadMoreLayout(
            isLoading = state.isLoadingMore,
            onLoadMore = viewModel::loadMore,
            loadEnd = !state.hasMore,
            lazyListState = lazyListState,
        ) {
            MyLazyColumn(
                contentPadding = PaddingValues(vertical = 4.dp),
                state = lazyListState,
            ) {
                val message = state.errorMessage
                if (message != null || (state.items.isEmpty() && !state.isRefreshing)) {
                    item(key = "message") {
                        Text(
                            text = message ?: stringResource(id = R.string.text_no_agree_me),
                            color = ExtendedTheme.colors.textSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp)
                        )
                    }
                }
                items(items = state.items, key = { it.id }) { item ->
                    Container {
                        BlockableContent(
                            blocked = item.blocked,
                            blockedTip = {
                                BlockTip {
                                    Text(text = stringResource(id = R.string.tip_blocked_message))
                                }
                            },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            AgreeMeCard(
                                item = item,
                                onClick = {
                                    navigator.navigate(
                                        when (item.target) {
                                            AgreeTarget.Thread -> ThreadPageDestination(threadId = item.threadId)
                                            AgreeTarget.Post -> ThreadPageDestination(
                                                threadId = item.threadId,
                                                postId = item.postId
                                            )

                                            AgreeTarget.SubPost -> SubPostsPageDestination(
                                                threadId = item.threadId,
                                                subPostId = item.postId,
                                                loadFromSubPost = true
                                            )
                                        }
                                    )
                                },
                                onUserClick = {
                                    if (item.userId != 0L) {
                                        navigator.navigate(UserProfilePageDestination(item.userId))
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        PullRefreshIndicator(
            refreshing = state.isRefreshing,
            state = pullRefreshState,
            modifier = Modifier.align(Alignment.TopCenter),
            backgroundColor = ExtendedTheme.colors.pullRefreshIndicator,
            contentColor = ExtendedTheme.colors.primary,
        )
    }
}

@Composable
private fun AgreeMeCard(
    item: AgreeMeItem,
    onClick: () -> Unit,
    onUserClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = item.threadId != 0L, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        UserHeader(
            avatar = {
                Avatar(
                    data = StringUtil.getAvatarUrl(item.portrait),
                    size = Sizes.Small,
                    contentDescription = null
                )
            },
            name = { Text(text = item.userName) },
            onClick = onUserClick,
            desc = {
                Text(
                    text = DateTimeUtils.getRelativeTimeString(
                        LocalContext.current,
                        item.timeSeconds.toString()
                    )
                )
            },
        ) {}
        Text(
            text = stringResource(
                id = if (item.target == AgreeTarget.Thread) {
                    R.string.text_agree_my_thread
                } else {
                    R.string.text_agree_my_post
                }
            )
        )
        if (item.quote.isNotEmpty()) {
            EmoticonText(
                text = item.quote,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(ExtendedTheme.colors.chip)
                    .padding(8.dp),
                color = ExtendedTheme.colors.onChip,
                fontSize = 12.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
