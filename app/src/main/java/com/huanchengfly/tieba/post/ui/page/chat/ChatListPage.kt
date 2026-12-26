package com.huanchengfly.tieba.post.ui.page.chat

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.huanchengfly.tieba.post.models.database.PrivateChatPeer
import com.huanchengfly.tieba.post.models.database.PrivateMessage
import com.huanchengfly.tieba.post.repository.ChatConnection
import com.huanchengfly.tieba.post.repository.Conversation
import com.huanchengfly.tieba.post.repository.PrivateMessageRepository
import com.huanchengfly.tieba.post.repository.hasNews
import com.huanchengfly.tieba.post.repository.withForumsOf
import com.huanchengfly.tieba.post.services.UnreadKind
import com.huanchengfly.tieba.post.services.UnreadNotifier
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.page.LocalNavigator
import com.huanchengfly.tieba.post.ui.page.ProvideNavigator
import com.huanchengfly.tieba.post.ui.page.destinations.ChatPageDestination
import com.huanchengfly.tieba.post.ui.widgets.compose.Avatar
import com.huanchengfly.tieba.post.ui.widgets.compose.BackNavigationIcon
import com.huanchengfly.tieba.post.ui.widgets.compose.BlockTip
import com.huanchengfly.tieba.post.ui.widgets.compose.BlockableContent
import com.huanchengfly.tieba.post.ui.widgets.compose.Button
import com.huanchengfly.tieba.post.ui.widgets.compose.EmoticonText
import com.huanchengfly.tieba.post.ui.widgets.compose.MyLazyColumn
import com.huanchengfly.tieba.post.ui.widgets.compose.MyScaffold
import com.huanchengfly.tieba.post.ui.widgets.compose.Sizes
import com.huanchengfly.tieba.post.ui.widgets.compose.TextButton
import com.huanchengfly.tieba.post.ui.widgets.compose.TipScreen
import com.huanchengfly.tieba.post.ui.widgets.compose.Toolbar
import com.huanchengfly.tieba.post.ui.widgets.compose.userNameString
import com.huanchengfly.tieba.post.utils.AccountUtil.LocalAccount
import com.huanchengfly.tieba.post.utils.BlockManager
import com.huanchengfly.tieba.post.utils.DateTimeUtils
import com.huanchengfly.tieba.post.utils.StringUtil
import com.huanchengfly.tieba.post.utils.appPreferences
import com.ramcosta.composedestinations.annotation.DeepLink
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Remembered while the app runs. The list opens where it was left. */
private var lastSelected = SELECTED_PRIVATE

class ChatListViewModel : ViewModel() {
    /** Null until the conversations have been read from the database. */
    val conversations = PrivateMessageRepository.conversations
        .map { it.toImmutableList() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    var isRefreshing by mutableStateOf(false)
        private set

    fun refresh() {
        if (isRefreshing) return
        viewModelScope.launch {
            isRefreshing = true
            try {
                PrivateMessageRepository.refresh()
            } finally {
                isRefreshing = false
            }
        }
    }
}

/** Everything to chat in, chosen on the left and shown on the right. */
@Destination(
    deepLinks = [
        DeepLink(uriPattern = "tblite://chats/{showPrivate}")
    ]
)
@Composable
fun ChatListPage(
    navigator: DestinationsNavigator,
    showPrivate: Boolean = false,
) {
    val context = LocalContext.current
    val account = LocalAccount.current
    val viewModel = viewModel<ChatListViewModel>()
    val channelsViewModel = viewModel(key = "channels${account?.uid}") {
        ChatChannelsViewModel(account?.uid)
    }
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val recent by channelsViewModel.recent.collectAsStateWithLifecycle()
    val listedForums by channelsViewModel.forums.collectAsStateWithLifecycle()
    val subscribed = channelsViewModel.subscribed
    val forums = remember(listedForums, subscribed, recent) {
        listedForums
            .withForumsOf(subscribed + recent.orEmpty().map { it.toChannel() })
            .toImmutableList()
    }
    val forumsWithNews = remember(channelsViewModel.forumChannels, recent) {
        channelsViewModel.forumChannels.filter { it.hasNews(recent.orEmpty()) }
            .map { it.forumId }.toImmutableSet()
    }
    var selected by rememberSaveable {
        mutableLongStateOf(if (showPrivate) SELECTED_PRIVATE else lastSelected)
    }
    fun select(id: Long) {
        selected = id
        lastSelected = id
    }

    LaunchedEffect(selected) {
        if (selected == SELECTED_PRIVATE) {
            UnreadNotifier(context).dismiss(UnreadKind.PRIVATE)
        } else {
            PrivateMessageRepository.disconnect()
        }
    }
    LifecycleStartEffect(channelsViewModel) {
        channelsViewModel.load()
        onStopOrDispose {}
    }
    ProvideNavigator(navigator = navigator) {
        MyScaffold(
            backgroundColor = Color.Transparent,
            topBar = {
                Toolbar(
                    title = stringResource(id = R.string.title_chat),
                    navigationIcon = { BackNavigationIcon { navigator.navigateUp() } }
                )
            },
            modifier = Modifier.fillMaxSize()
        ) { paddingValues ->
            Row(
                modifier = Modifier
                    .padding(paddingValues)
                    .fillMaxSize()
            ) {
                ChatRail(
                    selected = selected,
                    forums = forums,
                    forumsWithNews = forumsWithNews,
                    unreadPrivateMessages = conversations.orEmpty().sumOf { it.unreadCount },
                    onSelect = ::select
                )
                val order = { id: Long ->
                    when (id) {
                        SELECTED_PRIVATE -> -2
                        SELECTED_RECENT -> -1
                        else -> forums.indexOfFirst { it.id == id }
                    }
                }
                AnimatedContent(
                    targetState = selected,
                    transitionSpec = {
                        val direction = if (order(targetState) > order(initialState)) 1 else -1
                        (slideInVertically(tween(MESSAGE_ANIMATION_MILLIS)) { it / 12 * direction } +
                                fadeIn(tween(MESSAGE_ANIMATION_MILLIS)))
                            .togetherWith(fadeOut(tween(MESSAGE_ANIMATION_MILLIS)))
                    },
                    label = "ChatContent",
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(topStart = 16.dp))
                        .background(ExtendedTheme.colors.floorCard)
                ) { id ->
                    when (id) {
                        SELECTED_PRIVATE -> PrivateChats(
                            conversations = conversations,
                            // Not while it fades out
                            canConnect = selected == SELECTED_PRIVATE,
                            isRefreshing = viewModel.isRefreshing,
                            onRefresh = viewModel::refresh,
                            onDecline = { select(SELECTED_RECENT) }
                        )

                        SELECTED_RECENT -> UsedChannels(viewModel = channelsViewModel)

                        else -> forums.find { it.id == id }?.let { ForumChannels(forum = it) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PrivateChats(
    conversations: ImmutableList<Conversation>?,
    canConnect: Boolean,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onDecline: () -> Unit,
) {
    val navigator = LocalNavigator.current
    val context = LocalContext.current
    LaunchedEffect(conversations) {
        if (context.appPreferences.showBothUsernameAndNickname) {
            PrivateMessageRepository.loadUserNames(conversations.orEmpty().map { it.peer })
        }
    }
    ChatConnectionContent(onDecline = onDecline, canConnect = canConnect) { connection ->
        RefreshBox(isRefreshing = isRefreshing, onRefresh = onRefresh) {
            MyLazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                val items = conversations ?: return@MyLazyColumn
                if (items.isEmpty()) {
                    if (connection == ChatConnection.Connecting) {
                        skeletonRows()
                    } else if (connection == ChatConnection.Online) {
                        item(key = "empty") {
                            CenteredText(
                                text = stringResource(id = R.string.text_no_chats),
                                modifier = Modifier.fadingItem(this)
                            )
                        }
                    }
                }
                items(items = items, key = { it.peer.uid }) { conversation ->
                    val peer = conversation.peer
                    Box(modifier = Modifier.fadingItem(this)) {
                        BlockableContent(
                            blocked = BlockManager.shouldBlock(peer.uid, peer.name),
                            blockedTip = {
                                BlockTip {
                                    Text(text = stringResource(id = R.string.tip_blocked_message))
                                }
                            },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            ConversationItem(
                                conversation = conversation,
                                onClick = {
                                    navigator.navigate(
                                        ChatPageDestination(
                                            peerId = peer.uid,
                                            name = peer.name,
                                            portrait = peer.portrait,
                                            official = peer.official,
                                            userName = peer.userName
                                        )
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConversationItem(conversation: Conversation, onClick: () -> Unit) {
    val message = conversation.lastMessage
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Avatar(
            data = StringUtil.getAvatarUrl(conversation.peer.portrait),
            size = Sizes.Medium,
            contentDescription = null
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = conversation.peer.displayName(),
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            EmoticonText(
                text = message.preview(),
                color = ExtendedTheme.colors.textSecondary,
                style = MaterialTheme.typography.body2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = DateTimeUtils.getRelativeTimeString(
                    LocalContext.current,
                    message.timeSeconds.toString()
                ),
                color = ExtendedTheme.colors.textSecondary,
                style = MaterialTheme.typography.caption
            )
            UnreadBadge(count = conversation.unreadCount)
        }
    }
}

@Composable
internal fun PrivateChatPeer.displayName(): String =
    userNameString(userName, name).text
        .ifEmpty { stringResource(id = R.string.text_chat_unknown_user, uid.toString()) }

@Composable
private fun PrivateMessage.preview(): String {
    val text = remember(type, content) { ChatContent.parse(type, content) }.preview()
    return if (status == PrivateMessage.STATUS_FAILED) {
        stringResource(id = R.string.text_chat_failed) + text
    } else {
        text
    }
}

/** The content in one line. */
@Composable
internal fun ChatContent.preview(): String = when (this) {
    is ChatContent.Text -> text.replace('\n', ' ')
    is ChatContent.Picture -> stringResource(id = R.string.text_chat_picture)
    is ChatContent.SharedThread -> stringResource(id = R.string.text_chat_shared_thread) + title
    is ChatContent.SharedForum -> stringResource(id = R.string.text_chat_shared_forum, forumName)
    is ChatContent.Voice -> stringResource(id = R.string.text_chat_voice)
    ChatContent.Unsupported -> stringResource(id = R.string.text_chat_unsupported)
}

/**
 * Keeps the connection to the message server open while it is visible, once the user has agreed
 * to the unencrypted login. The [content] is also shown while there is no connection, which is
 * always the case unless this [canConnect].
 */
@Composable
internal fun ChatConnectionContent(
    onDecline: () -> Unit,
    modifier: Modifier = Modifier,
    canConnect: Boolean = true,
    content: @Composable (ChatConnection) -> Unit,
) {
    val obstacle by remember { PrivateMessageRepository.obstacle }
        .collectAsStateWithLifecycle(initialValue = null)
    val connection = obstacle ?: if (canConnect) {
        PrivateMessageRepository.connection.collectAsStateWithLifecycle().value
    } else {
        ChatConnection.Connecting
    }
    Column(modifier = modifier.fillMaxSize()) {
        when (val current = connection) {
            ChatConnection.NeedsConsent -> TipScreen(
                title = { Text(text = stringResource(id = R.string.title_chat_risk)) },
                message = {
                    Text(
                        text = stringResource(id = R.string.message_chat_risk),
                        textAlign = TextAlign.Start
                    )
                },
                actions = {
                    Button(
                        onClick = PrivateMessageRepository::acceptRisk,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(text = stringResource(id = R.string.button_chat_accept_risk))
                    }
                    TextButton(onClick = onDecline, modifier = Modifier.fillMaxWidth()) {
                        Text(text = stringResource(id = R.string.button_chat_decline_risk))
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
            )

            ChatConnection.LoggedOut -> TipScreen(
                title = { Text(text = stringResource(id = R.string.title_not_logged_in)) },
                message = { Text(text = stringResource(id = R.string.message_not_logged_in)) },
                modifier = Modifier.fillMaxSize()
            )

            else -> {
                ConnectionStatus(current)
                content(current)
            }
        }
    }
}

/**
 * A moving line while connecting. Words only appear once a connection has failed, and stay until
 * the next one works.
 */
@Composable
private fun ConnectionStatus(connection: ChatConnection) {
    var failure by remember { mutableStateOf<ChatConnection.Offline?>(null) }
    LaunchedEffect(connection) {
        when (connection) {
            is ChatConnection.Offline -> failure = connection
            ChatConnection.Online -> failure = null
            else -> Unit
        }
    }
    AnimatedVisibility(
        visible = connection == ChatConnection.Connecting,
        enter = fadeIn(tween(MESSAGE_ANIMATION_MILLIS, delayMillis = CONNECTING_DELAY_MILLIS)),
        exit = fadeOut(tween(MESSAGE_ANIMATION_MILLIS)),
        modifier = Modifier.height(2.dp),
        label = "Connecting"
    ) {
        LinearProgressIndicator(
            color = ExtendedTheme.colors.accent,
            backgroundColor = Color.Transparent,
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
        )
    }
    val shown = rememberLastNonNull(failure)
    AnimatedVisibility(
        visible = failure != null,
        enter = fadeIn(tween(MESSAGE_ANIMATION_MILLIS)) +
                expandVertically(tween(MESSAGE_ANIMATION_MILLIS)),
        exit = fadeOut(tween(MESSAGE_ANIMATION_MILLIS)) +
                shrinkVertically(tween(MESSAGE_ANIMATION_MILLIS)),
        label = "ConnectionFailure"
    ) {
        if (shown != null) {
            RetryRow(
                text = stringResource(
                    id = if (shown.willRetry) {
                        R.string.text_chat_reconnecting
                    } else {
                        R.string.text_chat_offline
                    },
                    shown.message
                ),
                onRetry = PrivateMessageRepository::reconnect
            )
        }
    }
}

/** Keeps the content of something that is disappearing. */
@Composable
private fun <T : Any> rememberLastNonNull(value: T?): T? {
    val last = remember { mutableStateOf(value) }
    if (value != null) SideEffect { last.value = value }
    return value ?: last.value
}

/** A quick connection should not flash anything. */
private const val CONNECTING_DELAY_MILLIS = 300
