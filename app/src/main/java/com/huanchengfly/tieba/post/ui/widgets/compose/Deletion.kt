package com.huanchengfly.tieba.post.ui.widgets.compose

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.repository.OptimisticDeletion
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import kotlinx.coroutines.flow.first

private const val ANIMATION_MILLIS = 220

/** An entry of a list that collapses while [visible] is false. */
@Composable
fun CollapsibleItem(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = expandVertically(tween(ANIMATION_MILLIS)) + fadeIn(tween(ANIMATION_MILLIS)),
        exit = shrinkVertically(tween(ANIMATION_MILLIS)) + fadeOut(tween(ANIMATION_MILLIS))
    ) {
        content()
    }
}

/**
 * Covers a page while the thread or post that it shows is being deleted.
 *
 * @param onDeleted leaves the page. It is not called for a page that was opened after the deletion.
 */
@Composable
fun DeletionOverlay(
    deletion: OptimisticDeletion,
    id: Long,
    onDeleted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val currentOnDeleted by rememberUpdatedState(onDeleted)
    val hiddenIds by deletion.hiddenIds.collectAsState()
    val wasDeletedBefore = rememberSaveable(id) { id in deletion.deletedIds.value }

    LaunchedEffect(id) {
        if (wasDeletedBefore) return@LaunchedEffect
        deletion.deletedIds.first { id in it }
        // Leaving while another page is on top would close that one
        lifecycle.withResumed { currentOnDeleted() }
    }

    AnimatedVisibility(
        visible = id in hiddenIds && !wasDeletedBefore,
        modifier = modifier,
        enter = fadeIn(tween(ANIMATION_MILLIS)),
        exit = fadeOut(tween(ANIMATION_MILLIS))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ExtendedTheme.colors.background.copy(alpha = 0.85f))
                // Keeps touches away from the content below
                .pointerInput(Unit) { detectTapGestures { } },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)
        ) {
            CircularProgressIndicator(color = ExtendedTheme.colors.primary)
            Text(
                text = stringResource(id = R.string.text_deleting),
                color = ExtendedTheme.colors.text
            )
        }
    }
}
