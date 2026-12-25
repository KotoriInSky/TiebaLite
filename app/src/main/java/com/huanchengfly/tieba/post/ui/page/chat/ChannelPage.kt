package com.huanchengfly.tieba.post.ui.page.chat

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.MaterialTheme
import androidx.compose.material.ProvideTextStyle
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.api.im.ChannelServerException
import com.huanchengfly.tieba.post.api.retrofit.exception.getErrorMessage
import com.huanchengfly.tieba.post.repository.ChannelAccess
import com.huanchengfly.tieba.post.repository.ChannelRepository
import com.huanchengfly.tieba.post.repository.OutgoingChannelMessage
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.page.LocalNavigator
import com.huanchengfly.tieba.post.ui.page.ProvideNavigator
import com.huanchengfly.tieba.post.ui.page.destinations.ForumPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.UserProfilePageDestination
import com.huanchengfly.tieba.post.ui.page.thread.UserNameText
import com.huanchengfly.tieba.post.ui.widgets.compose.Avatar
import com.huanchengfly.tieba.post.ui.widgets.compose.BackNavigationIcon
import com.huanchengfly.tieba.post.ui.widgets.compose.BlockTip
import com.huanchengfly.tieba.post.ui.widgets.compose.BlockableContent
import com.huanchengfly.tieba.post.ui.widgets.compose.ConfirmDialog
import com.huanchengfly.tieba.post.ui.widgets.compose.EmoticonText
import com.huanchengfly.tieba.post.ui.widgets.compose.MyScaffold
import com.huanchengfly.tieba.post.ui.widgets.compose.Sizes
import com.huanchengfly.tieba.post.ui.widgets.compose.TipScreen
import com.huanchengfly.tieba.post.ui.widgets.compose.Toolbar
import com.huanchengfly.tieba.post.ui.widgets.compose.rememberDialogState
import com.huanchengfly.tieba.post.utils.AccountUtil
import com.huanchengfly.tieba.post.utils.AccountUtil.LocalAccount
import com.huanchengfly.tieba.post.utils.BlockManager
import com.huanchengfly.tieba.post.utils.StringUtil
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel as KotlinChannel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

@Immutable
data class ChannelUiState(
    val messages: ImmutableList<ChannelMessage> = persistentListOf(),
    /** False until the first page has been read */
    val isLoaded: Boolean = false,
    val hasOlder: Boolean = false,
    /** Including entries that are not shown */
    val loadedCount: Int = 0,
    /** Why the last attempt to get new messages failed */
    val error: Throwable? = null,
    val olderError: Throwable? = null,
    /** List keys of the messages that were written here, by [ChannelMessage.key] */
    val localIds: ImmutableMap<String, Long> = persistentMapOf(),
    /** Whether everything is here that was written before the user came to watch */
    val isCaughtUp: Boolean = false,
)

/** What the user sees below the messages */
internal sealed interface ChannelInputState {
    data object Loading : ChannelInputState
    data class Failed(val error: Throwable) : ChannelInputState
    data class Known(val access: ChannelAccess) : ChannelInputState
}

/** A message from the history, or an [outgoing] one that is not there yet. */
@Immutable
internal data class ChannelEntry(
    val id: Long,
    val message: ChannelMessage,
    val outgoing: OutgoingChannelMessage? = null,
)

/**
 * Puts the messages that are still on their way in front of the [ChannelUiState.messages]. A
 * message keeps its ID when it arrives, so that it stays where it is in the list.
 */
internal fun ChannelUiState.withOutgoing(
    outgoing: List<OutgoingChannelMessage>,
): ImmutableList<ChannelEntry> {
    val arrived = messages.mapTo(HashSet()) { it.key }
    return (outgoing.filter { it.key !in arrived }.map { ChannelEntry(it.localId, it.toMessage(), it) } +
            messages.map { ChannelEntry(localIds[it.key] ?: it.id, it) }).toImmutableList()
}

private fun OutgoingChannelMessage.toMessage() = ChannelMessage(
    id = localId,
    key = key,
    timeSeconds = timeSeconds,
    sender = ChannelSender(author.uid, author.name, author.portrait),
    contents = listOf(ChatContent.Text(text))
)

class ChannelViewModel(private val channelId: Long) : ViewModel() {
    private val history = ChannelHistory { begin, end, count ->
        val entries = ChannelRepository.fetchMessages(channelId, begin, end, count)
        withContext(Dispatchers.Default) {
            val account = AccountUtil.getUid()?.toLongOrNull() ?: 0
            entries.mapNotNull { parseChannelEvent(it, account) }
        }
    }
    private val retries = KotlinChannel<Unit>(KotlinChannel.CONFLATED)
    private var olderJob: Job? = null
    private var accessJob: Job? = null
    private val outbox = ChannelRepository.outbox

    var state by mutableStateOf(ChannelUiState())
        private set

    internal var inputState by mutableStateOf<ChannelInputState>(ChannelInputState.Loading)
        private set

    /** Written here and not in the history yet, the latest first */
    internal val outgoing = outbox.messages.map(::ownOutgoing)
        // Known from the start, or they would look like new ones whenever the page is opened
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), ownOutgoing(outbox.messages.value))

    private fun ownOutgoing(
        messages: List<OutgoingChannelMessage>,
    ): ImmutableList<OutgoingChannelMessage> {
        val account = AccountUtil.getUid()?.toLongOrNull()
        return messages.filter { it.channelId == channelId && it.author.uid == account }
            .toImmutableList()
    }

    /** Keeps asking for new messages until it is cancelled. */
    suspend fun watch() = coroutineScope {
        loadAccess()
        launch { followOutgoing() }
        try {
            var failures = 0
            while (true) {
                val error = attempt { history.refresh() }
                failures = if (error == null) 0 else failures + 1
                state = state.updated(error)
                outbox.confirm(state.localIds.keys)
                withTimeoutOrNull(pollDelayMillis(failures)) { retries.receive() }
                // Not together with the messages above, those were missed
                state = state.copy(isCaughtUp = error == null)
            }
        } finally {
            state = state.copy(isCaughtUp = false)
            if (history.newestId != 0L) ChannelRepository.markRead(channelId, history.newestId)
        }
    }

    private suspend fun followOutgoing() {
        var accepted = emptySet<String>()
        var refused = emptySet<String>()
        outgoing.collect { messages ->
            fun keysOf(status: OutgoingChannelMessage.Status) =
                messages.filter { it.status == status }.mapTo(HashSet()) { it.key }

            val nowAccepted = keysOf(OutgoingChannelMessage.Status.Accepted)
            if (!accepted.containsAll(nowAccepted)) retry()
            accepted = nowAccepted
            // The rules may have changed since the channel was opened
            val nowRefused = keysOf(OutgoingChannelMessage.Status.Refused)
            if (!refused.containsAll(nowRefused)) loadAccess()
            refused = nowRefused
        }
    }

    /** Asks whether the user may talk. What was known before stays until there is an answer. */
    override fun onCleared() = ChannelRepository.leave(channelId)

    fun loadAccess() {
        if (accessJob?.isActive == true) return
        if (inputState is ChannelInputState.Failed) inputState = ChannelInputState.Loading
        accessJob = viewModelScope.launch {
            val error = attempt {
                inputState = ChannelInputState.Known(ChannelRepository.loadAccess(channelId))
            }
            if (error != null && inputState !is ChannelInputState.Known) {
                inputState = ChannelInputState.Failed(error)
            }
        }
    }

    fun send(text: String) {
        val access = (inputState as? ChannelInputState.Known)?.access ?: return
        ChannelRepository.sendText(channelId, access, text)
    }

    fun retry() {
        retries.trySend(Unit)
    }

    fun loadOlder() {
        if (olderJob?.isActive == true) return
        olderJob = viewModelScope.launch {
            state = state.copy(olderError = null)
            val error = attempt { history.loadOlder() }
            state = state.updated(state.error).copy(olderError = error)
        }
    }

    private fun ChannelUiState.updated(error: Throwable?) = copy(
        // The same list again would only cause work
        messages = if (messages == history.messages) messages else history.messages.toImmutableList(),
        isLoaded = history.newestId != 0L || error == null,
        hasOlder = history.hasOlder,
        loadedCount = history.size,
        error = error,
        localIds = localIds.withArrived()
    )

    private fun ImmutableMap<String, Long>.withArrived(): ImmutableMap<String, Long> {
        val waiting = outbox.messages.value.filter { it.channelId == channelId && it.key !in this }
        if (waiting.isEmpty()) return this
        val keys = history.messages.mapTo(HashSet()) { it.key }
        val arrived = waiting.filter { it.key in keys }
        return if (arrived.isEmpty()) {
            this
        } else {
            (this + arrived.associate { it.key to it.localId }).toImmutableMap()
        }
    }

    private inline fun attempt(action: () -> Unit): Throwable? = try {
        action()
        null
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        e
    }
}

/** Short enough for a conversation. After [failures] in a row the server gets more and more rest. */
internal fun pollDelayMillis(failures: Int): Long =
    (POLL_MILLIS shl failures.coerceIn(0, 4)).coerceAtMost(MAX_POLL_MILLIS)

private const val POLL_MILLIS = 4_000L
private const val MAX_POLL_MILLIS = 60_000L

/** The messages of a chat channel. Neither reading nor writing joins the channel. */
@Destination
@Composable
fun ChannelPage(
    channelId: Long,
    navigator: DestinationsNavigator,
    name: String = "",
    forumName: String = "",
) {
    val viewModel = viewModel { ChannelViewModel(channelId) }
    val account = LocalAccount.current
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(account?.uid, lifecycleOwner) {
        if (account == null) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.watch() }
    }

    ProvideNavigator(navigator = navigator) {
        MyScaffold(
            backgroundColor = Color.Transparent,
            topBar = {
                Toolbar(
                    title = {
                        Column(
                            modifier = Modifier.clickable(enabled = forumName.isNotEmpty()) {
                                navigator.navigate(ForumPageDestination(forumName))
                            }
                        ) {
                            ChannelName(name = name)
                            if (forumName.isNotEmpty()) {
                                Text(
                                    text = stringResource(id = R.string.title_forum, forumName),
                                    style = MaterialTheme.typography.caption,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    },
                    navigationIcon = { BackNavigationIcon { navigator.navigateUp() } }
                )
            },
            modifier = Modifier.fillMaxSize()
        ) { paddingValues ->
            if (account == null) {
                TipScreen(
                    title = { Text(text = stringResource(id = R.string.title_not_logged_in)) },
                    message = { Text(text = stringResource(id = R.string.message_channel_login)) },
                    modifier = Modifier
                        .padding(paddingValues)
                        .fillMaxSize()
                )
                return@MyScaffold
            }
            Column(
                modifier = Modifier
                    .padding(paddingValues)
                    .fillMaxSize()
            ) {
                val state = viewModel.state
                val outgoing by viewModel.outgoing.collectAsStateWithLifecycle()
                val entries = remember(state.messages, state.localIds, outgoing) {
                    state.withOutgoing(outgoing)
                }
                AnimatedVisibility(visible = state.error != null) {
                    RetryRow(
                        text = stringResource(
                            id = R.string.text_channel_refresh_failed,
                            rememberLastError(state.error)
                        ),
                        onRetry = viewModel::retry
                    )
                }
                Crossfade(
                    targetState = when {
                        entries.isNotEmpty() -> ChannelContent.Messages
                        state.isLoaded -> ChannelContent.Empty
                        state.error == null -> ChannelContent.Loading
                        else -> ChannelContent.Nothing
                    },
                    animationSpec = tween(MESSAGE_ANIMATION_MILLIS),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    label = "ChannelContent"
                ) { content ->
                    when (content) {
                        ChannelContent.Messages -> ChannelMessages(
                            state = state,
                            entries = entries,
                            ownId = account.uid.toLongOrNull() ?: 0,
                            onLoadOlder = viewModel::loadOlder
                        )

                        ChannelContent.Empty -> CenteredText(
                            text = stringResource(id = R.string.text_channel_no_messages)
                        )

                        ChannelContent.Loading -> Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            CircularProgressIndicator(color = ExtendedTheme.colors.accent)
                        }

                        ChannelContent.Nothing -> Box(modifier = Modifier.fillMaxSize())
                    }
                }
                ChannelInput(
                    state = viewModel.inputState,
                    onRetry = viewModel::loadAccess,
                    onSend = viewModel::send
                )
            }
        }
    }
}

private enum class ChannelContent { Messages, Empty, Loading, Nothing }

/** The input field, or the reason why there is none. */
@Composable
private fun ChannelInput(
    state: ChannelInputState,
    onRetry: () -> Unit,
    onSend: (String) -> Unit,
) {
    val isRiskAccepted by remember { ChannelRepository.isRiskAccepted }
        .collectAsStateWithLifecycle(initialValue = false)
    val riskDialogState = rememberDialogState()
    var sendAnyway by remember { mutableStateOf({}) }

    ConfirmDialog(
        dialogState = riskDialogState,
        onConfirm = {
            ChannelRepository.acceptRisk()
            sendAnyway()
        },
        confirmText = stringResource(id = R.string.button_channel_accept_risk),
        title = { Text(text = stringResource(id = R.string.title_channel_risk)) }
    ) {
        Text(text = stringResource(id = R.string.message_channel_risk))
    }
    AnimatedContent(
        targetState = state,
        transitionSpec = {
            (fadeIn(tween(MESSAGE_ANIMATION_MILLIS)) +
                    slideInVertically(tween(MESSAGE_ANIMATION_MILLIS)) { it / 2 })
                .togetherWith(fadeOut(tween(MESSAGE_ANIMATION_MILLIS)))
        },
        // New details about the user must not disturb the typing
        contentKey = { (it as? ChannelInputState.Known)?.access?.canTalk ?: it },
        modifier = Modifier.fillMaxWidth(),
        label = "ChannelInput"
    ) { current ->
        when {
            current is ChannelInputState.Failed -> RetryRow(
                text = stringResource(
                    id = R.string.text_channel_access_failed,
                    current.error.getErrorMessage()
                ),
                onRetry = onRetry,
                modifier = Modifier.navigationBarsPadding()
            )

            current is ChannelInputState.Known && current.access.canTalk -> Column {
                MessageInput(
                    canSend = true,
                    onSend = { text, clear ->
                        val send = {
                            onSend(text)
                            clear()
                        }
                        if (isRiskAccepted) {
                            send()
                        } else {
                            sendAnyway = send
                            riskDialogState.show()
                        }
                    }
                )
            }

            // In the place of the input field, until it is known whether the user may talk
            current !is ChannelInputState.Known -> SkeletonShape(
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .height(40.dp)
            )

            else -> Text(
                text = current.access.reason
                    .ifEmpty { stringResource(id = R.string.text_channel_cannot_talk) },
                color = ExtendedTheme.colors.textSecondary,
                style = MaterialTheme.typography.caption,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            )
        }
    }
}

/** Stays readable while the row with the error disappears. */
@Composable
private fun rememberLastError(error: Throwable?): String {
    val last = remember { mutableStateOf("") }
    val message = error?.getErrorMessage()
    if (message != null && last.value != message) last.value = message
    return last.value
}

@Composable
private fun ChannelMessages(
    state: ChannelUiState,
    entries: ImmutableList<ChannelEntry>,
    ownId: Long,
    onLoadOlder: () -> Unit,
) {
    val listState = rememberLazyListState()
    val isNearOldest by remember(listState) {
        derivedStateOf {
            val layout = listState.layoutInfo
            // Nothing is visible before the first layout
            val oldest = layout.visibleItemsInfo.lastOrNull()
            oldest != null && oldest.index >= layout.totalItemsCount - LOAD_AHEAD
        }
    }
    // Loading one more page may not be enough to fill the screen
    LaunchedEffect(isNearOldest, state.loadedCount, state.hasOlder) {
        if (isNearOldest && state.hasOlder && state.olderError == null) onLoadOlder()
    }
    MessageList(
        messages = entries,
        key = { it.id },
        timeSeconds = { it.message.timeSeconds },
        isOwn = { it.outgoing != null },
        isCaughtUp = state.isCaughtUp,
        modifier = Modifier.fillMaxSize(),
        state = listState,
        olderContent = {
            if (state.hasOlder) {
                item(key = "older") {
                    if (state.olderError != null) {
                        RetryRow(
                            text = state.olderError.getErrorMessage(),
                            onRetry = onLoadOlder
                        )
                    } else {
                        CenteredText(text = stringResource(id = R.string.text_loading))
                    }
                }
            }
        }
    ) { entry ->
        ChannelMessageItem(message = entry.message, outgoing = entry.outgoing, ownId = ownId)
    }
}

@Composable
private fun ChannelMessageItem(
    message: ChannelMessage,
    outgoing: OutgoingChannelMessage?,
    ownId: Long,
) {
    val isBlocked = remember(message) { message.shouldBlock() }
    BlockableContent(
        blocked = isBlocked,
        blockedTip = {
            BlockTip { Text(text = stringResource(id = R.string.tip_blocked_message)) }
        },
        modifier = Modifier.padding(vertical = 4.dp)
    ) {
        val sender = message.sender
        if (sender == null) {
            Notice(message)
        } else {
            val isOwn = ownId != 0L && sender.uid == ownId
            MessageRow(
                outgoing = isOwn,
                leading = {
                    if (isOwn) SendProgress(outgoing?.status) else SenderAvatar(sender)
                }
            ) {
                Column(
                    horizontalAlignment = if (isOwn) Alignment.End else Alignment.Start,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (!isOwn) SenderName(sender)
                    message.contents.forEach { MessageBubble(content = it, outgoing = isOwn) }
                    message.quote?.let { Quote(it) }
                    if (isOwn) SendProblem(outgoing)
                }
            }
        }
    }
}

@Composable
private fun SendProgress(status: OutgoingChannelMessage.Status?) {
    val isUnderway = status == OutgoingChannelMessage.Status.Sending ||
            status == OutgoingChannelMessage.Status.Accepted
    AnimatedVisibility(
        visible = isUnderway,
        enter = fadeIn(tween(MESSAGE_ANIMATION_MILLIS)),
        exit = fadeOut(tween(MESSAGE_ANIMATION_MILLIS)) + scaleOut(tween(MESSAGE_ANIMATION_MILLIS)),
        label = "SendProgress"
    ) {
        CircularProgressIndicator(
            color = ExtendedTheme.colors.textSecondary,
            strokeWidth = 2.dp,
            modifier = Modifier.size(16.dp)
        )
    }
}

/** Says what went wrong and leaves it to the user whether to try again. */
@Composable
private fun SendProblem(outgoing: OutgoingChannelMessage?) {
    val problem = outgoing?.takeIf {
        it.status != OutgoingChannelMessage.Status.Sending &&
                it.status != OutgoingChannelMessage.Status.Accepted
    }
    // Stays readable while it disappears
    var last by remember { mutableStateOf(problem) }
    if (problem != null && last != problem) last = problem
    AnimatedVisibility(visible = problem != null, label = "SendProblem") {
        val shown = last ?: return@AnimatedVisibility
        val reason = shown.error?.let { it as? ChannelServerException }
            ?.let { it.message.orEmpty().ifEmpty { stringResource(id = R.string.error_unknown) } + " (${it.code})" }
            ?: shown.error?.getErrorMessage().orEmpty()
        Column(
            horizontalAlignment = Alignment.End,
            modifier = Modifier.widthIn(max = MaxQuoteWidth)
        ) {
            Text(
                text = when (shown.status) {
                    OutgoingChannelMessage.Status.Unsent ->
                        stringResource(id = R.string.text_channel_send_failed, reason)

                    OutgoingChannelMessage.Status.Refused ->
                        stringResource(id = R.string.text_channel_send_refused, reason)

                    OutgoingChannelMessage.Status.Unanswered ->
                        stringResource(id = R.string.text_channel_send_unanswered, reason)

                    else -> stringResource(id = R.string.text_channel_send_missing)
                },
                color = MaterialTheme.colors.error,
                style = MaterialTheme.typography.caption,
                textAlign = TextAlign.End
            )
            Row {
                TextButton(onClick = { ChannelRepository.outbox.discard(shown.key) }) {
                    Text(text = stringResource(id = R.string.button_channel_discard))
                }
                TextButton(onClick = { ChannelRepository.outbox.resend(shown.key) }) {
                    Text(text = stringResource(id = R.string.button_chat_resend))
                }
            }
        }
    }
}

@Composable
private fun SenderAvatar(sender: ChannelSender) {
    val navigator = LocalNavigator.current
    Avatar(
        data = StringUtil.getAvatarUrl(sender.portrait),
        size = Sizes.Small,
        contentDescription = sender.name,
        modifier = Modifier.clickable(enabled = sender.uid != 0L) {
            navigator.navigate(UserProfilePageDestination(sender.uid))
        }
    )
}

@Composable
private fun SenderName(sender: ChannelSender) {
    val botLabel = stringResource(id = R.string.text_channel_bot)
    ProvideTextStyle(MaterialTheme.typography.caption.copy(color = ExtendedTheme.colors.textSecondary)) {
        UserNameText(
            userName = AnnotatedString(sender.name),
            userLevel = sender.level,
            bawuType = botLabel.takeIf { sender.isBot }
        )
    }
}

@Composable
private fun Quote(quote: ChannelQuote) {
    val isBlocked = remember(quote) {
        BlockManager.shouldBlock(quote.senderId, quote.senderName) ||
                quote.content.isBlockedText()
    }
    val text = if (isBlocked) {
        stringResource(id = R.string.tip_blocked_message)
    } else {
        stringResource(id = R.string.text_channel_preview, quote.senderName, quote.content.preview())
    }
    EmoticonText(
        text = text,
        color = ExtendedTheme.colors.textSecondary,
        style = MaterialTheme.typography.caption,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .widthIn(max = MaxQuoteWidth)
            .clip(RoundedCornerShape(8.dp))
            .background(ExtendedTheme.colors.chip.copy(alpha = 0.5f))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    )
}

@Composable
private fun Notice(message: ChannelMessage) {
    Text(
        text = message.contents.map { it.preview() }.joinToString("\n"),
        color = ExtendedTheme.colors.textSecondary,
        style = MaterialTheme.typography.caption,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 8.dp)
    )
}

private fun ChannelMessage.shouldBlock(): Boolean =
    sender != null && BlockManager.shouldBlock(sender.uid, sender.name) ||
            contents.any { it.isBlockedText() }

private fun ChatContent.isBlockedText(): Boolean = when (this) {
    is ChatContent.Text -> BlockManager.shouldBlock(text)
    is ChatContent.SharedThread -> BlockManager.shouldBlock(title)
    else -> false
}

private const val LOAD_AHEAD = 8
private val MaxQuoteWidth = 280.dp
