package com.huanchengfly.tieba.post.ui.widgets.compose

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.repository.BlockedPosts
import com.huanchengfly.tieba.post.repository.PostedItem

/** Whether only the user can see their post. */
@Composable
fun isPostBlocked(item: PostedItem?): Boolean {
    val blockedItems by BlockedPosts.items.collectAsState()
    val isBlocked = item != null && item in blockedItems
    LaunchedEffect(item, isBlocked) {
        if (item != null && isBlocked) BlockedPosts.recheck(item)
    }
    return isBlocked
}

/** The line below the name of the author, which also tells if only the author sees the post. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PostDescription(text: String, item: PostedItem?) {
    val isBlocked = isPostBlocked(item)
    FlowRow {
        Text(text = text)
        AnimatedVisibility(
            visible = isBlocked,
            enter = fadeIn() + expandHorizontally(),
            exit = fadeOut() + shrinkHorizontally()
        ) {
            Text(
                text = " · " + stringResource(id = R.string.tip_only_visible_to_me),
                color = MaterialTheme.colors.error,
                maxLines = 1
            )
        }
    }
}
