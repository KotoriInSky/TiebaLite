package com.huanchengfly.tieba.post.ui.widgets.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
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
    LaunchedEffect(url, state) {
        position = playback.positionMs.toInt()
        while (state == VoiceState.Playing) {
            delay(100)
            position = playback.positionMs.toInt()
        }
    }

    AndroidView(
        modifier = modifier,
        factory = {
            VoicePlayerView(it)
        },
        update = {
            it.url = url
            it.state = state
            it.setTime(
                if (state == VoiceState.Playing || state == VoiceState.Paused) position
                else duration
            )
            it.setOnClickListener { playback.toggle(url, page) }
        }
    )
}
