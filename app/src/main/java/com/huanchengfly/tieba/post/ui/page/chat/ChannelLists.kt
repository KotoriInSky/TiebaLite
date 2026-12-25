package com.huanchengfly.tieba.post.ui.page.chat

import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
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
import com.huanchengfly.tieba.post.repository.ChannelPreview
import com.huanchengfly.tieba.post.repository.ChannelRepository
import com.huanchengfly.tieba.post.repository.hasNews
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.page.LocalNavigator
import com.huanchengfly.tieba.post.ui.page.ProvideNavigator
import com.huanchengfly.tieba.post.ui.page.destinations.ChannelPageDestination
import com.huanchengfly.tieba.post.ui.widgets.compose.Avatar
import com.huanchengfly.tieba.post.ui.widgets.compose.BackNavigationIcon
import com.huanchengfly.tieba.post.ui.widgets.compose.EmoticonText
import com.huanchengfly.tieba.post.ui.widgets.compose.MyLazyColumn
import com.huanchengfly.tieba.post.ui.widgets.compose.MyScaffold
import com.huanchengfly.tieba.post.ui.widgets.compose.Sizes
import com.huanchengfly.tieba.post.ui.widgets.compose.TextButton
import com.huanchengfly.tieba.post.ui.widgets.compose.Toolbar
import com.huanchengfly.tieba.post.utils.AccountUtil
import com.huanchengfly.tieba.post.utils.BlockManager
import com.huanchengfly.tieba.post.utils.DateTimeUtils
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class ChannelTabViewModel : ViewModel() {
    var isLoading by mutableStateOf(false)
        private set
    var subscribed by mutableStateOf<ImmutableList<Channel>>(persistentListOf())
        private set
    var error by mutableStateOf<Throwable?>(null)
        private set
    private var job: Job? = null

    val recent = ChannelRepository.recentChannels
        .map { it.toImmutableList() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun load() {
        if (job?.isActive == true) return
        if (!AccountUtil.isLoggedIn()) {
            subscribed = persistentListOf()
            error = null
            return
        }
        job = viewModelScope.launch {
            isLoading = true
            error = try {
                subscribed = ChannelRepository.loadSubscribedChannels().toImmutableList()
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                e
            } finally {
                isLoading = false
            }
        }
    }
}

/** The channels the user subscribed to with the official app, and those opened here. */
@Composable
internal fun ChannelTab(viewModel: ChannelTabViewModel = viewModel()) {
    val recent by viewModel.recent.collectAsStateWithLifecycle()
    val subscribed = viewModel.subscribed
    LifecycleStartEffect(Unit) {
        viewModel.load()
        onStopOrDispose {}
    }

    val opened = recent ?: return
    val subscribedIds = subscribed.mapTo(HashSet()) { it.id }
    val others = opened.filter { it.id !in subscribedIds }
    MyLazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 4.dp)
    ) {
        viewModel.error?.let { error ->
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
                    channel = remember(it) { it.toChannel() },
                    hasNews = false,
                    showForum = true,
                    modifier = Modifier.fadingItem(this)
                )
            }
        }
        if (subscribed.isEmpty() && others.isEmpty()) {
            item(key = "empty") {
                CenteredText(
                    text = stringResource(
                        id = if (viewModel.isLoading) {
                            R.string.text_loading
                        } else {
                            R.string.text_no_channels_opened
                        }
                    ),
                    modifier = Modifier.fadingItem(this)
                )
            }
        }
    }
}

class ForumChannelsViewModel(private val forumId: Long, private val forumName: String) :
    ViewModel() {
    var channels by mutableStateOf(ChannelRepository.cachedForumChannels(forumId))
        private set
    var error by mutableStateOf<Throwable?>(null)
        private set
    private var job: Job? = null

    val recent = ChannelRepository.recentChannels
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun load() {
        if (job?.isActive == true) return
        job = viewModelScope.launch {
            error = try {
                channels = ChannelRepository.loadForumChannels(forumId, forumName)
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                e
            }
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
    val viewModel = viewModel { ForumChannelsViewModel(forumId, forumName) }
    val recent by viewModel.recent.collectAsStateWithLifecycle()
    LifecycleStartEffect(Unit) {
        viewModel.load()
        onStopOrDispose {}
    }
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
            MyLazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = paddingValues
            ) {
                val content = viewModel.channels
                viewModel.error?.let { error ->
                    item(key = "error") {
                        RetryRow(
                            text = error.getErrorMessage(),
                            onRetry = viewModel::load,
                            modifier = Modifier.fadingItem(this)
                        )
                    }
                }
                if (content == null || content.channels.isEmpty()) {
                    if (viewModel.error == null) {
                        item(key = "empty") {
                            CenteredText(
                                text = stringResource(
                                    id = if (content == null) {
                                        R.string.text_loading
                                    } else {
                                        R.string.text_no_channels
                                    }
                                ),
                                modifier = Modifier.fadingItem(this)
                            )
                        }
                    }
                    return@MyLazyColumn
                }
                if (content.activity.isNotEmpty()) {
                    item(key = "activity") {
                        SectionTitle(
                            text = content.activity,
                            modifier = Modifier.fadingItem(this)
                        )
                    }
                }
                content.channels.forEachIndexed { index, channel ->
                    val previousGroup = content.channels.getOrNull(index - 1)?.groupName.orEmpty()
                    if (channel.groupName.isNotEmpty() && channel.groupName != previousGroup) {
                        item(key = "group$index") {
                            SectionTitle(
                                text = channel.groupName,
                                modifier = Modifier.fadingItem(this)
                            )
                        }
                    }
                    item(key = channel.id) {
                        ChannelItem(
                            channel = channel,
                            hasNews = channel.hasNews(recent),
                            showForum = false,
                            modifier = Modifier.fadingItem(this)
                        )
                    }
                }
            }
        }
    }
}

/** Whether the forum has channels. False until that is known. */
@Composable
fun rememberHasChannels(forumId: Long?, forumName: String): Boolean {
    val hasChannels by produceState(initialValue = false, forumId) {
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
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Avatar(
            data = channel.avatar,
            size = Sizes.Medium,
            contentDescription = null,
            shape = RoundedCornerShape(8.dp)
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = channel.name,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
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

/** Items fade in once they are loaded, and glide when their order changes. */
internal fun Modifier.fadingItem(scope: LazyItemScope): Modifier = with(scope) {
    this@fadingItem.animateItem(
        fadeInSpec = tween(MESSAGE_ANIMATION_MILLIS),
        placementSpec = tween(MESSAGE_ANIMATION_MILLIS),
        fadeOutSpec = tween(MESSAGE_ANIMATION_MILLIS)
    )
}
