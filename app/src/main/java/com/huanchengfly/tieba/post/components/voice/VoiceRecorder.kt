package com.huanchengfly.tieba.post.components.voice

import android.content.Context
import android.media.AudioManager
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.annotation.MainThread
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.getSystemService
import java.io.File

internal interface VoiceSource {
    /** Throws if the microphone cannot be used. */
    fun start(file: File, maxMillis: Int, onMaxReached: () -> Unit)

    /** Returns whether there is something in the file. */
    fun stop(): Boolean
}

/** Records one voice at a time. The permission has to be there before. */
@MainThread
@Stable
class VoiceRecorder internal constructor(
    private val source: VoiceSource,
    private val newFile: () -> File,
    private val clock: () -> Long,
    private val onResult: (Result) -> Unit,
) {
    constructor(context: Context, onResult: (Result) -> Unit) : this(
        source = MicrophoneSource(context.applicationContext),
        newFile = { newVoiceFile(context.applicationContext) },
        clock = SystemClock::elapsedRealtime,
        onResult = onResult
    )

    sealed interface Result {
        data class Recorded(val voice: RecordedVoice) : Result
        data object TooShort : Result
        data object Failed : Result
    }

    private class Recording(val file: File, val startedAt: Long)

    private var recording by mutableStateOf<Recording?>(null)

    val isRecording: Boolean get() = recording != null

    val elapsedMillis: Long
        get() = recording?.let { (clock() - it.startedAt).coerceIn(0L, MAX_MILLIS.toLong()) } ?: 0L

    fun start() {
        if (isRecording) return
        val file = newFile()
        try {
            source.start(file, MAX_MILLIS) { finish() }
        } catch (e: Exception) {
            Log.w("VoiceRecorder", "Cannot record", e)
            file.delete()
            onResult(Result.Failed)
            return
        }
        recording = Recording(file, clock())
    }

    /** Ends the recording and keeps it. */
    fun finish() {
        val duration = elapsedMillis.toInt()
        val file = recording?.file ?: return
        val hasSound = stop()
        if (hasSound && duration >= MIN_MILLIS) {
            onResult(Result.Recorded(RecordedVoice(file, duration)))
        } else {
            file.delete()
            onResult(Result.TooShort)
        }
    }

    /** Ends the recording and throws it away. */
    fun cancel() {
        val file = recording?.file ?: return
        stop()
        file.delete()
    }

    private fun stop(): Boolean {
        recording = null
        return source.stop()
    }

    companion object {
        const val MIN_MILLIS = 1000

        /** There are voices of 92 seconds, so this is known to be accepted */
        const val MAX_MILLIS = 90 * 1000
    }
}

/** Records in the format the voices on the server have. */
private class MicrophoneSource(private val context: Context) : VoiceSource {
    private var recorder: MediaRecorder? = null
    private val audioManager = context.getSystemService<AudioManager>()
    private val focusListener = AudioManager.OnAudioFocusChangeListener {}

    @Suppress("DEPRECATION")
    override fun start(file: File, maxMillis: Int, onMaxReached: () -> Unit) {
        val recorder =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context)
            else MediaRecorder()
        try {
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.AMR_NB)
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AMR_NB)
            recorder.setAudioEncodingBitRate(BIT_RATE)
            recorder.setMaxDuration(maxMillis)
            recorder.setOutputFile(file.path)
            recorder.setOnInfoListener { _, what, _ ->
                if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) onMaxReached()
            }
            recorder.prepare()
            // Music would be recorded as well
            audioManager?.requestAudioFocus(
                focusListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE
            )
            recorder.start()
        } catch (e: Exception) {
            recorder.release()
            audioManager?.abandonAudioFocus(focusListener)
            throw e
        }
        this.recorder = recorder
    }

    @Suppress("DEPRECATION")
    override fun stop(): Boolean {
        val recorder = recorder ?: return false
        this.recorder = null
        return try {
            recorder.stop()
            true
        } catch (e: RuntimeException) {
            // Stopped before there was any sound
            false
        } finally {
            recorder.release()
            audioManager?.abandonAudioFocus(focusListener)
        }
    }

    private companion object {
        const val BIT_RATE = 12200
    }
}
