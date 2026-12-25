package com.huanchengfly.tieba.post.ui.page.chat

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Tab
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.models.database.PrivateChatPeer
import com.huanchengfly.tieba.post.models.database.PrivateMessage
import com.huanchengfly.tieba.post.repository.ChatConnection
import com.huanchengfly.tieba.post.repository.Conversation
import com.huanchengfly.tieba.post.repository.PrivateMessageRepository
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
import com.huanchengfly.tieba.post.ui.widgets.compose.PagerTabIndicator
import com.huanchengfly.tieba.post.ui.widgets.compose.Sizes
import com.huanchengfly.tieba.post.ui.widgets.compose.TabRow
import com.huanchengfly.tieba.post.ui.widgets.compose.TextButton
import com.huanchengfly.tieba.post.ui.widgets.compose.TipScreen
import com.huanchengfly.tieba.post.ui.widgets.compose.Toolbar
import com.huanchengfly.tieba.post.utils.BlockManager
import com.huanchengfly.tieba.post.utils.DateTimeUtils
import com.huanchengfly.tieba.post.utils.StringUtil
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ChatListViewModel : ViewModel() {
    /** Null until the conversations have been read from the database. */
    val conversations = PrivateMessageRepository.conversations
        .map { it.toImmutableList() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

private const val PAGE_PRIVATE = 0
private const val PAGE_CHANNELS = 1

@Destination
@Composable
fun ChatListPage(
    navigator: DestinationsNavigator,
) {
    val pagerState = rememberPagerState { 2 }
    val coroutineScope = rememberCoroutineScope()
    LaunchedEffect(pagerState.settledPage) {
        if (pagerState.settledPage != PAGE_PRIVATE) PrivateMessageRepository.disconnect()
    }
    ProvideNavigator(navigator = navigator) {
        MyScaffold(
            backgroundColor = Color.Transparent,
            topBar = {
                Toolbar(
                    title = stringResource(id = R.string.title_chat),
                    navigationIcon = { BackNavigationIcon { navigator.navigateUp() } }
                ) {
                    TabRow(
                        selectedTabIndex = pagerState.currentPage,
                        indicator = { tabPositions ->
                            PagerTabIndicator(
                                pagerState = pagerState,
                                tabPositions = tabPositions
                            )
                        },
                        divider = {},
                        backgroundColor = Color.Transparent,
                        contentColor = ExtendedTheme.colors.onTopBar,
                    ) {
                        listOf(
                            R.string.title_private_chats,
                            R.string.title_channels
                        ).forEachIndexed { page, title ->
                            Tab(
                                text = { Text(text = stringResource(id = title)) },
                                selected = pagerState.currentPage == page,
                                onClick = {
                                    coroutineScope.launch { pagerState.animateScrollToPage(page) }
                                },
                            )
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxSize()
        ) { paddingValues ->
            HorizontalPager(
                state = pagerState,
                contentPadding = paddingValues,
                key = { it },
                verticalAlignment = Alignment.Top,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                if (page == PAGE_CHANNELS) {
                    ChannelTab()
                } else {
                    PrivateChatTab(
                        // Not while it only slides into view
                        canConnect = pagerState.settledPage == PAGE_PRIVATE,
                        onDecline = {
                            coroutineScope.launch {
                                pagerState.animateScrollToPage(PAGE_CHANNELS)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun PrivateChatTab(
    canConnect: Boolean,
    onDecline: () -> Unit,
    viewModel: ChatListViewModel = viewModel(),
) {
    val navigator = LocalNavigator.current
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    ChatConnectionContent(onDecline = onDecline, canConnect = canConnect) { connection ->
        MyLazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 4.dp)
        ) {
            val items = conversations.orEmpty()
            if (items.isEmpty() && conversations != null && connection == ChatConnection.Online) {
                item(key = "empty") {
                    CenteredText(
                        text = stringResource(id = R.string.text_no_chats),
                        modifier = Modifier.fadingItem(this)
                    )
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
                                    ChatPageDestination(peer.uid, peer.name, peer.portrait)
                                )
                            }
                        )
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
    name.ifEmpty { stringResource(id = R.string.text_chat_unknown_user, uid.toString()) }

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
    ChatContent.Voice -> stringResource(id = R.string.text_chat_voice)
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

@Composable
private fun ConnectionStatus(connection: ChatConnection) {
    if (connection == ChatConnection.Online) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = when (connection) {
                is ChatConnection.Offline -> stringResource(
                    id = if (connection.willRetry) {
                        R.string.text_chat_reconnecting
                    } else {
                        R.string.text_chat_offline
                    },
                    connection.message
                )

                else -> stringResource(id = R.string.text_chat_connecting)
            },
            color = ExtendedTheme.colors.textSecondary,
            style = MaterialTheme.typography.body2,
            modifier = Modifier.weight(1f)
        )
        if (connection is ChatConnection.Offline) {
            TextButton(onClick = PrivateMessageRepository::reconnect) {
                Text(text = stringResource(id = R.string.button_retry))
            }
        }
    }
}
