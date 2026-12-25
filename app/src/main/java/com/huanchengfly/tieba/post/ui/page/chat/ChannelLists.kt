package com.huanchengfly.tieba.post.ui.page.chat

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.Icon
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.api.retrofit.exception.getErrorMessage
import com.huanchengfly.tieba.post.repository.Channel
import com.huanchengfly.tieba.post.repository.ChannelForum
import com.huanchengfly.tieba.post.repository.ChannelPreview
import com.huanchengfly.tieba.post.repository.ChannelRepository
import com.huanchengfly.tieba.post.repository.RecentChannel
import com.huanchengfly.tieba.post.repository.hasNews
import com.huanchengfly.tieba.post.repository.runCatchingExceptions
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.common.theme.compose.pullRefreshIndicator
import com.huanchengfly.tieba.post.ui.page.LocalNavigator
import com.huanchengfly.tieba.post.ui.page.ProvideNavigator
import com.huanchengfly.tieba.post.ui.page.destinations.ChannelPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.ForumPageDestination
import com.huanchengfly.tieba.post.ui.widgets.compose.Avatar
import com.huanchengfly.tieba.post.ui.widgets.compose.BackNavigationIcon
import com.huanchengfly.tieba.post.ui.widgets.compose.EmoticonText
import com.huanchengfly.tieba.post.ui.widgets.compose.MyLazyColumn
import com.huanchengfly.tieba.post.ui.widgets.compose.MyScaffold
import com.huanchengfly.tieba.post.ui.widgets.compose.Sizes
import com.huanchengfly.tieba.post.ui.widgets.compose.TextButton
import com.huanchengfly.tieba.post.ui.widgets.compose.Toolbar
import com.huanchengfly.tieba.post.ui.widgets.compose.placeholder.PlaceholderHighlight
import com.huanchengfly.tieba.post.ui.widgets.compose.placeholder.fade
import com.huanchengfly.tieba.post.ui.widgets.compose.placeholder.placeholder
import com.huanchengfly.tieba.post.utils.BlockManager
import com.huanchengfly.tieba.post.utils.DateTimeUtils
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class ChatChannelsViewModel(private val uid: String?) : ViewModel() {
    var isLoading by mutableStateOf(uid != null)
        private set

    /** Only when the user asked for it */
    var isRefreshing by mutableStateOf(false)
        private set
    var subscribed by mutableStateOf<ImmutableList<Channel>>(persistentListOf())
        private set
    var error by mutableStateOf<Throwable?>(null)
        private set
    var forumsError by mutableStateOf<Throwable?>(null)
        private set
    private var job: Job? = null

    /** Null until they have been read from the device */
    val recent = ChannelRepository.recentChannels
        .map { it.toImmutableList() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val forums = (uid?.let(ChannelRepository::channelForums) ?: flowOf(emptyList()))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** The newest messages in the forums of the channels opened here */
    var forumChannels by mutableStateOf<ImmutableList<Channel>>(persistentListOf())
        private set
    private var forumsJob: Job? = null

    fun load() {
        if (uid == null) return
        if (forumsJob?.isActive != true) {
            forumsJob = viewModelScope.launch {
                forumsError = attempt { ChannelRepository.refreshChannelForums(uid) }
            }
        }
        if (job?.isActive == true) return
        job = viewModelScope.launch {
            isLoading = true
            launch { loadForumsOfRecent() }
            error = attempt {
                subscribed = ChannelRepository.loadSubscribedChannels().toImmutableList()
            }
            isLoading = false
        }
    }

    private suspend fun loadForumsOfRecent() {
        val forums = ChannelRepository.recentChannels.first()
            .filter { it.forumId != 0L }.distinctBy { it.forumId }.take(MAX_RECENT_FORUMS)
        val channels = forums.map { viewModelScope.async { newestOf(it) } }.awaitAll().flatten()
        forumChannels = channels.toImmutableList()
    }

    private suspend fun newestOf(channel: RecentChannel): List<Channel> = runCatchingExceptions {
        ChannelRepository.loadForumChannels(channel.forumId, channel.forumName).channels
    }.getOrDefault(emptyList())

    fun refresh() {
        load()
        val current = job ?: return
        viewModelScope.launch {
            isRefreshing = true
            current.join()
            isRefreshing = false
        }
    }
}

/** Each of their forums costs a request whenever the page is opened. */
private const val MAX_RECENT_FORUMS = 6

private suspend fun attempt(action: suspend () -> Unit): Throwable? =
    runCatchingExceptions { action() }.exceptionOrNull()

/** The channels the user subscribed to with the official app, and those opened here. */
@Composable
internal fun UsedChannels(viewModel: ChatChannelsViewModel) {
    val recent by viewModel.recent.collectAsStateWithLifecycle()
    val subscribed = viewModel.subscribed
    val opened = recent ?: return
    val subscribedIds = subscribed.mapTo(HashSet()) { it.id }
    val newest = remember(viewModel.forumChannels) {
        viewModel.forumChannels.associateBy { it.id }
    }
    val others = opened.filter { it.id !in subscribedIds }
        .map { newest[it.id] ?: it.toChannel() }
    RefreshBox(isRefreshing = viewModel.isRefreshing, onRefresh = viewModel::refresh) {
        MyLazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 4.dp)
        ) {
            (viewModel.error ?: viewModel.forumsError)?.let { error ->
                item(key = "error") {
                    RetryRow(
                        text = stringResource(
                            id = R.string.text_channel_subscriptions_failed,
                            error.getErrorMessage()
                        ),
                        onRetry = viewModel::load,
                        modifier = Modifier.fadingItem(this)
                    )
                }
            }
            if (subscribed.isNotEmpty()) {
                item(key = "subscribed") {
                    SectionTitle(
                        text = stringResource(id = R.string.title_channels_subscribed),
                        modifier = Modifier.fadingItem(this)
                    )
                }
                items(items = subscribed, key = { it.id }) {
                    ChannelItem(
                        channel = it,
                        hasNews = it.hasNews(opened),
                        showForum = true,
                        modifier = Modifier.fadingItem(this)
                    )
                }
            }
            if (others.isNotEmpty()) {
                item(key = "recent") {
                    SectionTitle(
                        text = stringResource(id = R.string.title_channels_recent),
                        modifier = Modifier.fadingItem(this)
                    )
                }
                items(items = others, key = { it.id }) {
                    ChannelItem(
                        channel = it,
                        hasNews = it.hasNews(opened),
                        showForum = true,
                        modifier = Modifier.fadingItem(this)
                    )
                }
            }
            if (subscribed.isEmpty() && others.isEmpty()) {
                if (viewModel.isLoading) {
                    skeletonRows()
                } else {
                    item(key = "empty") {
                        CenteredText(
                            text = stringResource(id = R.string.text_no_channels_opened),
                            modifier = Modifier.fadingItem(this)
                        )
                    }
                }
            }
        }
    }
}

class ForumChannelsViewModel(private val forumId: Long, private val forumName: String) :
    ViewModel() {
    var channels by mutableStateOf(ChannelRepository.cachedForumChannels(forumId))
        private set
    var isRefreshing by mutableStateOf(false)
        private set
    var error by mutableStateOf<Throwable?>(null)
        private set
    private var job: Job? = null

    val recent = ChannelRepository.recentChannels
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun load() {
        if (job?.isActive == true) return
        job = viewModelScope.launch {
            error = attempt { channels = ChannelRepository.loadForumChannels(forumId, forumName) }
        }
    }

    fun refresh() {
        load()
        val current = job ?: return
        viewModelScope.launch {
            isRefreshing = true
            current.join()
            isRefreshing = false
        }
    }
}

@Destination
@Composable
fun ForumChannelsPage(
    forumId: Long,
    forumName: String,
    navigator: DestinationsNavigator,
) {
    ProvideNavigator(navigator = navigator) {
        MyScaffold(
            backgroundColor = Color.Transparent,
            topBar = {
                Toolbar(
                    title = stringResource(id = R.string.title_forum_channels, forumName),
                    navigationIcon = { BackNavigationIcon { navigator.navigateUp() } }
                )
            },
            modifier = Modifier.fillMaxSize()
        ) { paddingValues ->
            ForumChannelList(
                forumId = forumId,
                forumName = forumName,
                modifier = Modifier.padding(paddingValues)
            )
        }
    }
}

/** The channels of a forum below its name. */
@Composable
internal fun ForumChannels(forum: ChannelForum) {
    val navigator = LocalNavigator.current
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { navigator.navigate(ForumPageDestination(forum.name)) }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(id = R.string.title_forum, forum.name),
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.subtitle1,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = ExtendedTheme.colors.textSecondary
            )
        }
        ForumChannelList(forumId = forum.id, forumName = forum.name)
    }
}

@Composable
private fun ForumChannelList(forumId: Long, forumName: String, modifier: Modifier = Modifier) {
    val viewModel = viewModel(key = "forum$forumId") { ForumChannelsViewModel(forumId, forumName) }
    val recent by viewModel.recent.collectAsStateWithLifecycle()
    var collapsed by rememberSaveable { mutableStateOf(emptyList<String>()) }
    LifecycleStartEffect(viewModel) {
        viewModel.load()
        onStopOrDispose {}
    }
    val content = viewModel.channels
    val groups = remember(content) { content?.channels.orEmpty().groupBy { it.groupName } }
    RefreshBox(
        isRefreshing = viewModel.isRefreshing,
        onRefresh = viewModel::refresh,
        modifier = modifier
    ) {
        MyLazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 4.dp)
        ) {
            viewModel.error?.let { error ->
                item(key = "error") {
                    RetryRow(
                        text = error.getErrorMessage(),
                        onRetry = viewModel::load,
                        modifier = Modifier.fadingItem(this)
                    )
                }
            }
            if (content == null) {
                if (viewModel.error == null) skeletonRows()
                return@MyLazyColumn
            }
            if (content.channels.isEmpty()) {
                item(key = "empty") {
                    CenteredText(
                        text = stringResource(id = R.string.text_no_channels),
                        modifier = Modifier.fadingItem(this)
                    )
                }
            }
            if (content.activity.isNotEmpty()) {
                item(key = "activity") {
                    SectionTitle(text = content.activity, modifier = Modifier.fadingItem(this))
                }
            }
            groups.forEach { (name, channels) ->
                val isCollapsed = name in collapsed
                if (name.isNotEmpty()) {
                    item(key = "group$name") {
                        GroupTitle(
                            text = name,
                            isCollapsed = isCollapsed,
                            onClick = {
                                collapsed = if (isCollapsed) collapsed - name else collapsed + name
                            },
                            modifier = Modifier.fadingItem(this)
                        )
                    }
                }
                items(
                    // News stay visible in a collapsed group
                    items = channels.filter { !isCollapsed || it.hasNews(recent) },
                    key = { it.id }
                ) {
                    ChannelItem(
                        channel = it,
                        hasNews = it.hasNews(recent),
                        showForum = false,
                        modifier = Modifier.fadingItem(this)
                    )
                }
            }
        }
    }
}

@Composable
private fun GroupTitle(
    text: String,
    isCollapsed: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rotation by animateFloatAsState(
        targetValue = if (isCollapsed) -90f else 0f,
        animationSpec = tween(MESSAGE_ANIMATION_MILLIS),
        label = "GroupArrow"
    )
    val state = stringResource(
        id = if (isCollapsed) R.string.state_collapsed else R.string.state_expanded
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .semantics { stateDescription = state }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Rounded.KeyboardArrowDown,
            contentDescription = null,
            tint = ExtendedTheme.colors.textSecondary,
            modifier = Modifier
                .size(16.dp)
                .rotate(rotation)
        )
        Text(
            text = text,
            color = ExtendedTheme.colors.textSecondary,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.caption
        )
    }
}

/** Whether the forum has channels. False until that is known. */
@Composable
fun rememberHasChannels(forumId: Long?, forumName: String): Boolean? {
    val known = remember(forumId) {
        forumId?.let { ChannelRepository.cachedForumChannels(it) }?.channels?.isNotEmpty()
    }
    val hasChannels by produceState(initialValue = known, forumId) {
        if (forumId != null) value = ChannelRepository.hasChannels(forumId, forumName)
    }
    return hasChannels
}

@Composable
private fun ChannelItem(
    channel: Channel,
    hasNews: Boolean,
    showForum: Boolean,
    modifier: Modifier = Modifier,
) {
    val navigator = LocalNavigator.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable {
                ChannelRepository.rememberOpened(channel)
                navigator.navigate(
                    ChannelPageDestination(
                        channelId = channel.id,
                        name = channel.name,
                        forumName = channel.forumName
                    )
                )
            }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showForum) {
            Avatar(
                data = channel.avatar,
                size = Sizes.Small,
                contentDescription = null,
                shape = RoundedCornerShape(8.dp)
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Tag,
                contentDescription = null,
                tint = ExtendedTheme.colors.textSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ChannelName(
                name = channel.name,
                // Otherwise the sign is in the place of the picture
                showSign = showForum,
                fontWeight = if (hasNews) FontWeight.Bold else FontWeight.Medium
            )
            val description = channel.lastMessage?.takeIf { it.text.isNotEmpty() }?.preview()
                ?: channel.forumName.takeIf { showForum && it.isNotEmpty() }
                    ?.let { stringResource(id = R.string.title_forum, it) }
            if (description != null) {
                EmoticonText(
                    text = description,
                    color = ExtendedTheme.colors.textSecondary,
                    style = MaterialTheme.typography.body2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val time = channel.lastMessage?.timeSeconds ?: 0
            if (time != 0L) {
                Text(
                    text = DateTimeUtils.getRelativeTimeString(
                        LocalContext.current,
                        time.toString()
                    ),
                    color = ExtendedTheme.colors.textSecondary,
                    style = MaterialTheme.typography.caption
                )
            }
            NewsDot(visible = hasNews)
        }
    }
}

/** The sign tells a channel from a forum. */
@Composable
internal fun ChannelName(name: String, showSign: Boolean = true, fontWeight: FontWeight? = null) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showSign) {
            Icon(
                imageVector = Icons.Rounded.Tag,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
        }
        Text(
            text = name,
            fontWeight = fontWeight,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ChannelPreview.preview(): String {
    val isBlocked = remember(this) {
        BlockManager.shouldBlock(senderId, senderName) || BlockManager.shouldBlock(text)
    }
    if (isBlocked) return stringResource(id = R.string.tip_blocked_message)
    val content = text.replace('\n', ' ')
    return if (senderName.isEmpty()) {
        content
    } else {
        stringResource(id = R.string.text_channel_preview, senderName, content)
    }
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = ExtendedTheme.colors.textSecondary,
        style = MaterialTheme.typography.caption,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)
    )
}

@Composable
internal fun CenteredText(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = ExtendedTheme.colors.textSecondary,
        textAlign = TextAlign.Center,
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp)
    )
}

@Composable
internal fun RetryRow(text: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = text,
            color = ExtendedTheme.colors.textSecondary,
            style = MaterialTheme.typography.body2,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onRetry) {
            Text(text = stringResource(id = R.string.button_retry))
        }
    }
}

/** Pull down to refresh. */
@OptIn(ExperimentalMaterialApi::class)
@Composable
internal fun RefreshBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val state = rememberPullRefreshState(refreshing = isRefreshing, onRefresh = onRefresh)
    Box(
        modifier = modifier
            .clipToBounds()
            .pullRefresh(state)
    ) {
        content()
        PullRefreshIndicator(
            refreshing = isRefreshing,
            state = state,
            modifier = Modifier.align(Alignment.TopCenter),
            backgroundColor = ExtendedTheme.colors.pullRefreshIndicator,
            contentColor = ExtendedTheme.colors.primary,
        )
    }
}

/** Pulsing outlines in the place of what is still on its way. */
internal fun LazyListScope.skeletonRows() {
    items(count = SKELETON_ROWS, key = { "skeleton$it" }) { index ->
        Row(
            modifier = Modifier
                .fadingItem(this)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SkeletonShape(
                shape = CircleShape,
                modifier = Modifier.size(Sizes.Small)
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SkeletonShape(
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier
                        .fillMaxWidth(if (index % 2 == 0) 0.4f else 0.55f)
                        .height(14.dp)
                )
                SkeletonShape(
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier
                        .fillMaxWidth(if (index % 3 == 0) 0.9f else 0.7f)
                        .height(12.dp)
                )
            }
        }
    }
}

@Composable
internal fun SkeletonShape(shape: Shape, modifier: Modifier) {
    Box(
        modifier = modifier.placeholder(
            visible = true,
            shape = shape,
            highlight = PlaceholderHighlight.fade()
        )
    )
}

private const val SKELETON_ROWS = 6

/** Items fade in once they are loaded, and glide when their order changes. */
internal fun Modifier.fadingItem(scope: LazyItemScope): Modifier = with(scope) {
    this@fadingItem.animateItem(
        fadeInSpec = tween(MESSAGE_ANIMATION_MILLIS),
        placementSpec = tween(MESSAGE_ANIMATION_MILLIS),
        fadeOutSpec = tween(MESSAGE_ANIMATION_MILLIS)
    )
}
