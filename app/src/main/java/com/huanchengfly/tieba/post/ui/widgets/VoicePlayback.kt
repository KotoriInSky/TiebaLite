package com.huanchengfly.tieba.post.ui.widgets

import android.content.Context
import android.util.Log
import androidx.annotation.MainThread
import androidx.annotation.OptIn
import androidx.compose.runtime.Immutable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import com.huanchengfly.tieba.post.App
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class VoiceState { Loading, Playing, Paused, Ended }

@Immutable
data class CurrentVoice(val url: String, val state: VoiceState)

internal interface VoiceEngine {
    val positionMs: Long
    fun load(url: String)
    fun play()
    fun pause()
    fun release()
}

fun voiceUrlOf(id: String): String =
    "https://tiebac.baidu.com/c/p/voice?voice_md5=$id&play_from=pb_voice_play"

/**
 * Plays one voice message at a time. It belongs to the page the voice is on and not to the entry
 * in the list, so that it goes on when the entry is scrolled away.
 */
@MainThread
class VoicePlayback internal constructor(
    /** Reports a null state when the voice cannot be played */
    private val createEngine: (onState: (VoiceState?) -> Unit) -> VoiceEngine,
) {
    private var engine: VoiceEngine? = null
    private var page: Lifecycle? = null

    private val _current = MutableStateFlow<CurrentVoice?>(null)
    val current: StateFlow<CurrentVoice?> = _current.asStateFlow()

    val positionMs: Long
        get() = engine?.positionMs ?: 0L

    // Also comes when the page is closed or the app goes to the background
    private val stopWithPage = LifecycleEventObserver { _, event ->
        if (event == Lifecycle.Event.ON_STOP) release()
    }

    /** @param page stops the voice when it is not visible anymore */
    fun toggle(url: String, page: Lifecycle) {
        val state = _current.value?.takeIf { it.url == url }?.state
        when (state) {
            VoiceState.Loading -> {}
            VoiceState.Playing -> engine?.pause()
            VoiceState.Paused -> engine?.play()
            VoiceState.Ended, null -> start(url, page)
        }
    }

    private fun start(url: String, page: Lifecycle) {
        if (this.page !== page) {
            this.page?.removeObserver(stopWithPage)
            this.page = page
            page.addObserver(stopWithPage)
        }
        val engine = engine ?: createEngine(::onState).also { engine = it }
        _current.value = CurrentVoice(url, VoiceState.Loading)
        engine.load(url)
    }

    private fun onState(state: VoiceState?) {
        _current.value = state?.let { _current.value?.copy(state = it) }
    }

    fun release() {
        page?.removeObserver(stopWithPage)
        page = null
        // Before the engine, which may still report something
        _current.value = null
        engine?.release()
        engine = null
    }

    companion object {
        val shared by lazy {
            VoicePlayback { onState -> ExoVoiceEngine(App.INSTANCE, onState) }
        }
    }
}

private class ExoVoiceEngine(
    context: Context,
    private val onState: (VoiceState?) -> Unit,
) : VoiceEngine, Player.Listener {
    @OptIn(UnstableApi::class)
    private val player = ExoPlayer.Builder(context)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                .build(), true
        )
        .setHandleAudioBecomingNoisy(true) // 自动暂停播放
        .setRenderersFactory(
            DefaultRenderersFactory(context).setExtensionRendererMode(
                DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER /* We prefer extensions, such as FFmpeg */
            )
        )
        .build()
        .also { it.addListener(this) }

    override val positionMs: Long
        get() = player.currentPosition

    override fun load(url: String) {
        player.setMediaItem(MediaItem.fromUri(url))
        player.prepare()
        player.play()
    }

    override fun play() = player.play()

    override fun pause() = player.pause()

    override fun release() {
        player.removeListener(this)
        player.release()
    }

    override fun onEvents(player: Player, events: Player.Events) {
        if (!events.containsAny(
                Player.EVENT_PLAYBACK_STATE_CHANGED,
                Player.EVENT_IS_PLAYING_CHANGED,
                Player.EVENT_PLAYER_ERROR
            )
        ) return
        val error = player.playerError
        if (error != null) {
            Log.w("VoicePlayback", "Cannot play the voice", error)
            onState(null)
            return
        }
        when (player.playbackState) {
            Player.STATE_BUFFERING -> onState(VoiceState.Loading)
            Player.STATE_ENDED -> onState(VoiceState.Ended)
            Player.STATE_READY ->
                onState(if (player.isPlaying) VoiceState.Playing else VoiceState.Paused)

            else -> {}
        }
    }
}
