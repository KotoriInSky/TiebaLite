package com.huanchengfly.tieba.post.ui.page.chat

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Badge
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.github.panpf.sketch.compose.AsyncImage
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.goToActivity
import com.huanchengfly.tieba.post.models.PhotoViewData
import com.huanchengfly.tieba.post.models.PicItem
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.page.LocalNavigator
import com.huanchengfly.tieba.post.ui.page.destinations.ForumPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.ThreadPageDestination
import com.huanchengfly.tieba.post.ui.page.photoview.PhotoViewActivity
import com.huanchengfly.tieba.post.ui.widgets.compose.EmoticonText
import com.huanchengfly.tieba.post.utils.DateTimeUtils
import com.huanchengfly.tieba.post.utils.TiebaUtil
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

/**
 * A conversation that grows at the bottom. The [messages] start with the newest.
 *
 * It follows new messages unless the user has scrolled up, in which case it only mentions them.
 */
@Composable
internal fun <T> MessageList(
    messages: ImmutableList<T>,
    key: (T) -> Long,
    timeSeconds: (T) -> Long,
    isOwn: (T) -> Boolean,
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    /** Shown above the oldest message */
    olderContent: LazyListScope.() -> Unit = {},
    messageContent: @Composable (T) -> Unit,
) {
    val coroutineScope = rememberCoroutineScope()
    val arrivals = remember { MessageArrivals() }
    var unseenCount by rememberSaveable { mutableIntStateOf(0) }
    // Before the list is laid out: it keeps its place, so afterwards it is no longer at the bottom
    remember(messages) {
        val isAtBottom = Snapshot.withoutReadObservation { state.isAtBottom }
        val isNewestOwn = messages.firstOrNull()?.let(isOwn) ?: false
        arrivals.update(messages.map(key), isFollowing = isAtBottom || isNewestOwn)
    }

    LaunchedEffect(messages.firstOrNull()?.let(key)) {
        val count = arrivals.takeCount()
        if (count == 0) return@LaunchedEffect
        if (arrivals.isFollowing) state.scrollToItem(0) else unseenCount += count
    }
    LaunchedEffect(state) {
        snapshotFlow { state.isAtBottom }.filter { it }.collect { unseenCount = 0 }
    }

    Box(modifier = modifier) {
        LazyColumn(
            state = state,
            reverseLayout = true,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            itemsIndexed(items = messages, key = { _, it -> key(it) }) { index, message ->
                val previousTime = messages.getOrNull(index + 1)?.let(timeSeconds) ?: 0
                val isArriving = remember { arrivals.takeAnimation(key(message)) }
                AppearingMessage(animated = isArriving) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (timeSeconds(message) - previousTime > TIME_GAP_SECONDS) {
                            MessageTime(timeSeconds(message))
                        }
                        messageContent(message)
                    }
                }
            }
            olderContent()
        }
        NewMessagesHint(
            count = unseenCount,
            onClick = {
                coroutineScope.launch {
                    // Nobody wants to watch hundreds of messages pass by
                    if (state.firstVisibleItemIndex > MAX_ANIMATED_SCROLL) {
                        state.scrollToItem(MAX_ANIMATED_SCROLL)
                    }
                    state.animateScrollToItem(0)
                }
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(12.dp)
        )
    }
}

private val LazyListState.isAtBottom: Boolean
    get() = firstVisibleItemIndex <= 1

/** Finds out which messages are new, as opposed to loaded from the past. */
internal class MessageArrivals {
    private var knownKeys = emptySet<Long>()
    private var count = 0
    private val toAnimate = HashSet<Long>()

    /** Whether the list should move to the messages that arrived last */
    var isFollowing = false
        private set

    /** The [keys] start with the newest message. Returns whether there are new ones. */
    fun update(keys: List<Long>, isFollowing: Boolean): Boolean {
        val arrived = keys.takeWhile { it !in knownKeys }
        knownKeys = keys.toHashSet()
        // Without any known message this is another list, not an addition
        if (arrived.isEmpty() || arrived.size == keys.size) return false
        this.isFollowing = isFollowing
        count += arrived.size
        toAnimate.clear()
        if (isFollowing && arrived.size <= MAX_ANIMATED_MESSAGES) toAnimate += arrived
        return true
    }

    /** How many messages arrived since the last call */
    fun takeCount(): Int = count.also { count = 0 }

    /** True once for every message that should appear with an animation */
    fun takeAnimation(key: Long): Boolean = toAnimate.remove(key)
}

/** Pushes the messages above out of the way while it appears. */
@Composable
private fun AppearingMessage(animated: Boolean, content: @Composable () -> Unit) {
    if (!animated) {
        content()
        return
    }
    val visibility = remember { MutableTransitionState(false).apply { targetState = true } }
    AnimatedVisibility(
        visibleState = visibility,
        enter = expandVertically(tween(MESSAGE_ANIMATION_MILLIS), expandFrom = Alignment.Top) +
                fadeIn(tween(MESSAGE_ANIMATION_MILLIS)),
        label = "Message"
    ) {
        content()
    }
}

@Composable
private fun NewMessagesHint(count: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shownCount = rememberLastPositive(count)
    AnimatedVisibility(
        visible = count > 0,
        enter = fadeIn(tween(MESSAGE_ANIMATION_MILLIS)) +
                slideInVertically(tween(MESSAGE_ANIMATION_MILLIS)) { it / 2 },
        exit = fadeOut(tween(MESSAGE_ANIMATION_MILLIS)) +
                slideOutVertically(tween(MESSAGE_ANIMATION_MILLIS)) { it / 2 },
        modifier = modifier,
        label = "NewMessagesHint"
    ) {
        Text(
            text = stringResource(id = R.string.text_chat_new_messages, shownCount),
            color = ExtendedTheme.colors.onAccent,
            style = MaterialTheme.typography.body2,
            modifier = Modifier
                .clip(CircleShape)
                .background(ExtendedTheme.colors.accent)
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        )
    }
}

/** Keeps a number readable while it disappears. */
@Composable
private fun rememberLastPositive(count: Int): Int {
    val last = remember { mutableIntStateOf(count) }
    if (count > 0 && last.intValue != count) last.intValue = count
    return last.intValue
}

@Composable
internal fun UnreadBadge(count: Int, modifier: Modifier = Modifier) {
    val shownCount = rememberLastPositive(count)
    AnimatedVisibility(
        visible = count > 0,
        enter = fadeIn(tween(MESSAGE_ANIMATION_MILLIS)) + scaleIn(tween(MESSAGE_ANIMATION_MILLIS)),
        exit = fadeOut(tween(MESSAGE_ANIMATION_MILLIS)) + scaleOut(tween(MESSAGE_ANIMATION_MILLIS)),
        modifier = modifier,
        label = "UnreadBadge"
    ) {
        Badge(
            backgroundColor = ExtendedTheme.colors.accent,
            contentColor = ExtendedTheme.colors.onAccent
        ) {
            AnimatedContent(
                targetState = shownCount,
                transitionSpec = {
                    (slideInVertically(tween(MESSAGE_ANIMATION_MILLIS)) { it } +
                            fadeIn(tween(MESSAGE_ANIMATION_MILLIS)))
                        .togetherWith(
                            slideOutVertically(tween(MESSAGE_ANIMATION_MILLIS)) { -it } +
                                    fadeOut(tween(MESSAGE_ANIMATION_MILLIS))
                        )
                },
                label = "UnreadCount"
            ) {
                Text(text = if (it > 99) "99+" else "$it")
            }
        }
    }
}

/** Something is new, but not how much. */
@Composable
internal fun NewsDot(visible: Boolean, modifier: Modifier = Modifier) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(MESSAGE_ANIMATION_MILLIS)) + scaleIn(tween(MESSAGE_ANIMATION_MILLIS)),
        exit = fadeOut(tween(MESSAGE_ANIMATION_MILLIS)) + scaleOut(tween(MESSAGE_ANIMATION_MILLIS)),
        modifier = modifier,
        label = "NewsDot"
    ) {
        Badge(backgroundColor = ExtendedTheme.colors.accent)
    }
}

@Composable
private fun MessageTime(timeSeconds: Long) {
    Text(
        text = DateTimeUtils.getRelativeTimeString(LocalContext.current, timeSeconds.toString()),
        color = ExtendedTheme.colors.textSecondary,
        style = MaterialTheme.typography.caption,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    )
}

/** The [leading] part is the avatar of the sender, or the state of an [outgoing] message. */
@Composable
internal fun MessageRow(
    outgoing: Boolean,
    leading: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(
            8.dp,
            if (outgoing) Alignment.End else Alignment.Start
        ),
        verticalAlignment = if (outgoing) Alignment.CenterVertically else Alignment.Top
    ) {
        leading()
        content()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MessageBubble(content: ChatContent, outgoing: Boolean) {
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    val shape = RoundedCornerShape(12.dp)
    if (content is ChatContent.Picture) {
        val hasSize = content.width > 0 && content.height > 0
        AsyncImage(
            imageUri = content.url,
            contentDescription = stringResource(id = R.string.desc_photo),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .width(PictureWidth)
                .aspectRatio(
                    if (hasSize) {
                        (content.width.toFloat() / content.height).coerceIn(0.5f, 2f)
                    } else {
                        1f
                    }
                )
                .clip(shape)
                .background(ExtendedTheme.colors.placeholder)
                .clickable {
                    context.goToActivity<PhotoViewActivity> {
                        putExtra(PhotoViewActivity.EXTRA_PHOTO_VIEW_DATA, content.toPhotoViewData())
                    }
                }
        )
        return
    }
    val background =
        if (outgoing) ExtendedTheme.colors.accent else ExtendedTheme.colors.chip
    val textColor =
        if (outgoing) ExtendedTheme.colors.onAccent else ExtendedTheme.colors.text
    val text = when (content) {
        is ChatContent.Text -> content.text
        is ChatContent.SharedThread -> listOf(
            stringResource(id = R.string.text_chat_shared_thread) + content.forumName,
            content.title
        ).filter { it.isNotEmpty() }.joinToString("\n")

        is ChatContent.SharedForum ->
            stringResource(id = R.string.text_chat_shared_forum, content.forumName)

        ChatContent.Voice -> stringResource(id = R.string.text_chat_voice)
        else -> stringResource(id = R.string.text_chat_unsupported)
    }
    EmoticonText(
        text = text,
        color = textColor,
        modifier = Modifier
            .widthIn(max = MaxBubbleWidth)
            .clip(shape)
            .background(background)
            .combinedClickable(
                onClick = {
                    when (content) {
                        is ChatContent.SharedThread ->
                            navigator.navigate(ThreadPageDestination(threadId = content.threadId))

                        is ChatContent.SharedForum ->
                            navigator.navigate(ForumPageDestination(content.forumName))

                        else -> {}
                    }
                },
                onLongClick = { TiebaUtil.copyText(context, text) }
            )
            .padding(horizontal = 12.dp, vertical = 8.dp)
    )
}

private fun ChatContent.Picture.toPhotoViewData() = PhotoViewData(
    picItems = persistentListOf(
        PicItem(
            picId = "",
            picIndex = 1,
            url = url,
            originUrl = originUrl,
            showOriginBtn = false,
            originSize = 0
        )
    )
)

internal const val MESSAGE_ANIMATION_MILLIS = 200
private const val MAX_ANIMATED_MESSAGES = 5
private const val MAX_ANIMATED_SCROLL = 15
private const val TIME_GAP_SECONDS = 5 * 60
private val PictureWidth = 180.dp
private val MaxBubbleWidth = 280.dp
