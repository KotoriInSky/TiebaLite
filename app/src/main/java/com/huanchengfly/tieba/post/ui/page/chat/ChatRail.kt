package com.huanchengfly.tieba.post.ui.page.chat

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.History
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.repository.ChannelForum
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.widgets.compose.Avatar
import com.huanchengfly.tieba.post.ui.widgets.compose.MyLazyColumn
import com.huanchengfly.tieba.post.ui.widgets.compose.Sizes
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet

/** What is selected in the rail: one of these, or the ID of a forum */
internal const val SELECTED_PRIVATE = -1L
internal const val SELECTED_RECENT = -2L

/** The places to chat in: private messages, the channels used here, and the forums. */
@Composable
internal fun ChatRail(
    selected: Long,
    forums: ImmutableList<ChannelForum>,
    forumsWithNews: ImmutableSet<Long>,
    unreadPrivateMessages: Int,
    onSelect: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    MyLazyColumn(
        contentPadding = PaddingValues(vertical = 8.dp),
        modifier = modifier
            .width(72.dp)
            .fillMaxHeight()
    ) {
        item(key = SELECTED_PRIVATE) {
            RailItem(
                label = stringResource(id = R.string.title_private_chats),
                selected = selected == SELECTED_PRIVATE,
                onClick = { onSelect(SELECTED_PRIVATE) },
                badge = { UnreadBadge(count = unreadPrivateMessages, modifier = it) }
            ) {
                RailIcon(Icons.AutoMirrored.Rounded.Chat, selected == SELECTED_PRIVATE)
            }
        }
        item(key = SELECTED_RECENT) {
            RailItem(
                label = stringResource(id = R.string.title_channels_used),
                selected = selected == SELECTED_RECENT,
                onClick = { onSelect(SELECTED_RECENT) }
            ) {
                RailIcon(Icons.Rounded.History, selected == SELECTED_RECENT)
            }
        }
        if (forums.isNotEmpty()) {
            item(key = "divider") {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fadingItem(this)
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 32.dp, height = 2.dp)
                            .background(ExtendedTheme.colors.divider, RoundedCornerShape(1.dp))
                    )
                }
            }
        }
        items(items = forums, key = { it.id }) { forum ->
            RailItem(
                label = stringResource(id = R.string.title_forum, forum.name),
                selected = selected == forum.id,
                onClick = { onSelect(forum.id) },
                modifier = Modifier.fadingItem(this),
                hasNews = forum.id in forumsWithNews,
                badge = { NewsDot(visible = forum.isMentioned, modifier = it) }
            ) {
                if (forum.avatar.isEmpty()) {
                    Text(text = forum.name.take(1), fontWeight = FontWeight.Bold)
                } else {
                    Avatar(
                        data = forum.avatar,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        shape = RoundedCornerShape(0.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun RailIcon(icon: ImageVector, selected: Boolean) {
    val color by animateColorAsState(
        targetValue = if (selected) ExtendedTheme.colors.onAccent else ExtendedTheme.colors.text,
        animationSpec = tween(MESSAGE_ANIMATION_MILLIS),
        label = "RailIconColor"
    )
    val background by animateColorAsState(
        targetValue = if (selected) ExtendedTheme.colors.accent else Color.Transparent,
        animationSpec = tween(MESSAGE_ANIMATION_MILLIS),
        label = "RailIconBackground"
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(background)
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = color)
    }
}

/** A circle that turns into a rounded square when it is selected, with a mark at the edge. */
@Composable
private fun RailItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    hasNews: Boolean = false,
    badge: @Composable (Modifier) -> Unit = {},
    content: @Composable () -> Unit,
) {
    val corner by animateDpAsState(
        targetValue = if (selected) 16.dp else Sizes.Medium / 2,
        animationSpec = tween(MESSAGE_ANIMATION_MILLIS),
        label = "RailCorner"
    )
    val markHeight by animateDpAsState(
        targetValue = when {
            selected -> 36.dp
            hasNews -> 8.dp
            else -> 0.dp
        },
        animationSpec = tween(MESSAGE_ANIMATION_MILLIS),
        label = "RailMark"
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .width(4.dp)
                .height(markHeight)
                .background(
                    ExtendedTheme.colors.accent,
                    RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp)
                )
        )
        Box {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(Sizes.Medium)
                    .clip(RoundedCornerShape(corner))
                    .background(ExtendedTheme.colors.chip)
                    .selectable(selected = selected, role = Role.Tab, onClick = onClick)
                    .semantics { contentDescription = label }
            ) {
                content()
            }
            badge(Modifier.align(Alignment.TopEnd))
        }
    }
}
