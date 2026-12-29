package com.huanchengfly.tieba.post.ui.widgets.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.common.theme.compose.menuBackground
import com.huanchengfly.tieba.post.ui.widgets.VoicePlayback
import com.huanchengfly.tieba.post.ui.widgets.VoicePlayerView
import com.huanchengfly.tieba.post.ui.widgets.VoiceState
import kotlinx.coroutines.delay

/** @param duration in milliseconds */
@Composable
fun VoicePlayer(
    url: String,
    duration: Int,
    modifier: Modifier = Modifier
) {
    // Of the page or sheet, not of the entry in the list
    val page = LocalLifecycleOwner.current.lifecycle
    val playback = VoicePlayback.shared
    val current by playback.current.collectAsState()
    val state = current?.takeIf { it.url == url }?.state

    var position by remember(url) { mutableIntStateOf(playback.positionMs.toInt()) }
    var menuExpanded by remember { mutableStateOf(false) }
    var playerView by remember { mutableStateOf<VoicePlayerView?>(null) }

    LaunchedEffect(url, state) {
        position = playback.positionMs.toInt()
        while (state == VoiceState.Playing) {
            delay(100)
            position = playback.positionMs.toInt()
        }
    }

    Box(modifier = modifier) {
        AndroidView(
            factory = {
                VoicePlayerView(it)
            },
            update = {
                playerView = it
                it.url = url
                it.state = state
                it.setTime(
                    if (state == VoiceState.Playing || state == VoiceState.Paused) position
                    else duration
                )
                it.setOnClickListener { playback.toggle(url, page) }
                it.onLongClickDownload = { menuExpanded = true }
            },
            onRelease = {
                it.onLongClickDownload = null
            }
        )
        MaterialTheme(
            shapes = MaterialTheme.shapes.copy(medium = RoundedCornerShape(14.dp))
        ) {
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                modifier = Modifier.background(color = ExtendedTheme.colors.menuBackground)
            ) {
                ProvideContentColor(color = ExtendedTheme.colors.text) {
                    DropdownMenuItem(
                        onClick = {
                            menuExpanded = false
                            playerView?.downloadAudio()
                        }
                    ) {
                        Text(text = stringResource(id = R.string.menu_save_audio))
                    }
                }
            }
        }
    }
}
