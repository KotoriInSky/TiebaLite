package com.huanchengfly.tieba.post.ui.page.reply

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.rounded.KeyboardVoice
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.components.voice.RecordedVoice
import com.huanchengfly.tieba.post.components.voice.VoiceRecorder
import com.huanchengfly.tieba.post.toastShort
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.widgets.VoicePlayback
import com.huanchengfly.tieba.post.ui.widgets.compose.VoicePlayer
import kotlinx.coroutines.delay

/** Lives as long as the editor. What is being recorded when that closes is thrown away. */
@Composable
internal fun rememberVoiceRecorder(onRecorded: (RecordedVoice) -> Unit): VoiceRecorder {
    val context = LocalContext.current
    val currentOnRecorded by rememberUpdatedState(onRecorded)
    val recorder = remember {
        VoiceRecorder(context) {
            when (it) {
                is VoiceRecorder.Result.Recorded -> currentOnRecorded(it.voice)
                VoiceRecorder.Result.TooShort -> context.toastShort(R.string.toast_voice_too_short)
                VoiceRecorder.Result.Failed -> context.toastShort(R.string.toast_voice_failed)
            }
        }
    }
    // The microphone is silent in the background
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { recorder.finish() }
    DisposableEffect(recorder) {
        onDispose { recorder.cancel() }
    }
    return recorder
}

@Composable
internal fun VoicePanel(
    recorder: VoiceRecorder,
    voice: RecordedVoice?,
    onRemove: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    fun startRecording() {
        VoicePlayback.shared.release()
        recorder.start()
    }

    val permissionRequest = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) startRecording() else context.toastShort(R.string.toast_no_permission_voice)
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        if (voice != null) {
            // The page behind the editor would let it go on
            DisposableEffect(voice) {
                onDispose {
                    val playback = VoicePlayback.shared
                    if (playback.current.value?.url == voice.url) playback.release()
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VoicePlayer(url = voice.url, duration = voice.durationMillis)
                IconButton(onClick = onRemove, enabled = enabled) {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = stringResource(id = R.string.button_remove_voice)
                    )
                }
            }
        } else {
            RecordButton(
                isRecording = recorder.isRecording,
                enabled = enabled,
                onClick = {
                    val permission = Manifest.permission.RECORD_AUDIO
                    when {
                        recorder.isRecording -> recorder.finish()
                        ContextCompat.checkSelfPermission(context, permission) ==
                                PackageManager.PERMISSION_GRANTED -> startRecording()

                        else -> permissionRequest.launch(permission)
                    }
                }
            )
            Text(
                text = if (recorder.isRecording) {
                    recordingTime(recorder)
                } else {
                    stringResource(id = R.string.tip_record_voice, VoiceRecorder.MAX_MILLIS / 1000)
                },
                style = MaterialTheme.typography.caption,
                color = ExtendedTheme.colors.textSecondary
            )
        }
    }
}

@Composable
private fun recordingTime(recorder: VoiceRecorder): String {
    var elapsed by remember { mutableLongStateOf(recorder.elapsedMillis) }
    LaunchedEffect(recorder) {
        while (true) {
            elapsed = recorder.elapsedMillis
            delay(200)
        }
    }
    return stringResource(
        id = R.string.text_recording_voice,
        (elapsed / 1000).toInt(),
        VoiceRecorder.MAX_MILLIS / 1000
    )
}

@Composable
private fun RecordButton(isRecording: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(72.dp)
            .clip(CircleShape)
            .background(ExtendedTheme.colors.primary)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
    ) {
        Icon(
            imageVector = if (isRecording) Icons.Rounded.Stop else Icons.Rounded.KeyboardVoice,
            contentDescription = stringResource(
                id = if (isRecording) R.string.button_stop_recording
                else R.string.button_start_recording
            ),
            tint = ExtendedTheme.colors.onAccent,
            modifier = Modifier.size(32.dp)
        )
    }
}
