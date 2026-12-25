package com.huanchengfly.tieba.post.ui.page.main.notifications.list

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.Icon
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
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
import com.huanchengfly.tieba.post.ui.widgets.compose.userNameString
import com.huanchengfly.tieba.post.utils.DateTimeUtils
import com.huanchengfly.tieba.post.utils.StringUtil
import com.ramcosta.composedestinations.spec.Direction

@OptIn(ExperimentalMaterialApi::class)
@Composable
fun AgreeMeListPage(viewModel: AgreeMeListViewModel) {
    val state = viewModel.state
    val navigator = LocalNavigator.current
    val pullRefreshState = rememberPullRefreshState(
        refreshing = state.isRefreshing,
        onRefresh = { viewModel.refresh() }
    )
    val lazyListState = rememberLazyListState()
    Box(modifier = Modifier.pullRefresh(pullRefreshState)) {
        LoadMoreLayout(
            isLoading = state.isLoadingMore,
            onLoadMore = viewModel::loadMore,
            loadEnd = !state.hasMore,
            lazyListState = lazyListState,
            preloadCount = if (state.loadsByItself) PRELOAD_CARDS else 0,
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
                itemsIndexed(items = state.groups, key = { _, group -> group.key }) { index, group ->
                    LaunchedEffect(group.key, group.latest.id) { viewModel.loadTotals(index) }
                    Container(modifier = Modifier.animateItem()) {
                        BlockableContent(
                            blocked = group.blocked,
                            blockedTip = {
                                BlockTip {
                                    Text(text = stringResource(id = R.string.tip_blocked_message))
                                }
                            },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            AgreeMeCard(
                                group = group,
                                onClick = { navigator.navigate(group.latest.destination()) },
                                onUserClick = {
                                    if (it.userId != 0L) {
                                        navigator.navigate(UserProfilePageDestination(it.userId))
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

private fun AgreeMeItem.destination(): Direction = when (target) {
    AgreeTarget.Thread -> ThreadPageDestination(threadId = threadId)
    AgreeTarget.Post -> ThreadPageDestination(threadId = threadId, postId = postId)
    AgreeTarget.SubPost -> SubPostsPageDestination(
        threadId = threadId,
        subPostId = postId,
        loadFromSubPost = true
    )
}

/** Who liked something, how many they are, and what it is. */
@Composable
private fun AgreeMeCard(
    group: AgreeMeGroup,
    onClick: () -> Unit,
    onUserClick: (AgreeMeItem) -> Unit,
) {
    var isExpanded by rememberSaveable(group.key) { mutableStateOf(false) }
    val latest = group.latest
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = latest.threadId != 0L, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AgreeMeAvatars(
            group = group,
            isExpanded = isExpanded,
            onClick = {
                if (group.likes.size == 1) onUserClick(latest) else isExpanded = !isExpanded
            }
        )
        AnimatedVisibility(visible = isExpanded, label = "AgreeMePeople") {
            AgreeMePeople(group, onUserClick)
        }
        // The number changes once the server has told it
        Crossfade(targetState = group.summary(), label = "AgreeMeSummary") { Text(text = it) }
        if (latest.quote.isNotEmpty()) {
            EmoticonText(
                text = latest.quote,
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
        Text(
            text = DateTimeUtils.getRelativeTimeString(
                LocalContext.current,
                latest.timeSeconds.toString()
            ),
            color = ExtendedTheme.colors.textSecondary,
            style = MaterialTheme.typography.caption
        )
    }
}

@Composable
private fun AgreeMePeople(group: AgreeMeGroup, onUserClick: (AgreeMeItem) -> Unit) {
    var limit by rememberSaveable(group.key) { mutableIntStateOf(PEOPLE_AT_ONCE) }
    Column(modifier = Modifier.animateContentSize()) {
        group.likes.take(limit).forEach { like -> AgreeMePerson(like) { onUserClick(like) } }
        if (group.likes.size > limit) {
            Text(
                text = stringResource(id = R.string.button_agree_more_people),
                color = ExtendedTheme.colors.primary,
                style = MaterialTheme.typography.body2,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { limit += PEOPLE_AT_ONCE }
                    .padding(vertical = 8.dp)
            )
        } else if (group.total > group.likes.size) {
            Text(
                text = stringResource(
                    id = R.string.text_agree_not_loaded,
                    group.total,
                    group.likes.size
                ),
                color = ExtendedTheme.colors.textSecondary,
                style = MaterialTheme.typography.caption,
                modifier = Modifier.padding(vertical = 8.dp)
            )
        }
    }
}

/** The faces overlap, the latest one lies on top. */
@Composable
private fun AgreeMeAvatars(group: AgreeMeGroup, isExpanded: Boolean, onClick: () -> Unit) {
    val rotation by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        label = "AgreeMeArrow"
    )
    val shown = group.likes.take(MAX_AVATARS)
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) {
            shown.forEachIndexed { index, like ->
                Avatar(
                    data = StringUtil.getAvatarUrl(like.portrait),
                    size = Sizes.Tiny,
                    contentDescription = like.userName,
                    modifier = Modifier
                        .zIndex((shown.size - index).toFloat())
                        .border(2.dp, ExtendedTheme.colors.card, CircleShape)
                        .padding(2.dp)
                )
            }
        }
        if (group.total > shown.size) {
            Text(
                text = "+${group.total - shown.size}",
                color = ExtendedTheme.colors.textSecondary,
                style = MaterialTheme.typography.body2,
                modifier = Modifier.padding(start = 8.dp)
            )
        }
        if (group.likes.size > 1) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = stringResource(
                    id = if (isExpanded) R.string.state_expanded else R.string.state_collapsed
                ),
                tint = ExtendedTheme.colors.textSecondary,
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .size(20.dp)
                    .rotate(rotation)
            )
        }
    }
}

@Composable
private fun AgreeMePerson(like: AgreeMeItem, onClick: () -> Unit) {
    UserHeader(
        avatar = {
            Avatar(
                data = StringUtil.getAvatarUrl(like.portrait),
                size = 28.dp,
                contentDescription = null
            )
        },
        name = { Text(text = userNameString(like.accountName, like.userName)) },
        onClick = onClick,
        desc = {
            Text(
                text = DateTimeUtils.getRelativeTimeString(
                    LocalContext.current,
                    like.timeSeconds.toString()
                )
            )
        },
        modifier = Modifier.padding(vertical = 6.dp)
    ) {}
}

@Composable
private fun AgreeMeGroup.summary(): AnnotatedString {
    val names = likes.take(MAX_NAMES)
        .map { userNameString(it.accountName, it.userName).text }
        .filter { it.isNotEmpty() }
    val target = stringResource(
        id = if (latest.target == AgreeTarget.Thread) {
            R.string.text_agree_my_thread
        } else {
            R.string.text_agree_my_post
        }
    )
    val others = stringResource(id = R.string.text_agree_total, total)
    return buildAnnotatedString {
        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(names.joinToString("、")) }
        append(if (total > names.size) others else " ")
        append(target)
    }
}

private const val MAX_AVATARS = 6
private const val MAX_NAMES = 2
private const val PEOPLE_AT_ONCE = 30
private const val PRELOAD_CARDS = 5
