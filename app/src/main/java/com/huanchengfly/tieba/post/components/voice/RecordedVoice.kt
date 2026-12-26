package com.huanchengfly.tieba.post.components.voice

import android.content.Context
import androidx.compose.runtime.Immutable
import java.io.File
import java.util.UUID

@Immutable
data class RecordedVoice(val file: File, val durationMillis: Int) {
    val url: String get() = file.toURI().toString()

    fun delete() {
        file.delete()
    }
}

/** Also deletes what was left behind if the app was closed while someone was recording. */
internal fun newVoiceFile(context: Context): File {
    val directory = File(context.cacheDir, "voices").apply { mkdirs() }
    val oldest = System.currentTimeMillis() - MAX_AGE_MILLIS
    directory.listFiles()?.filter { it.lastModified() < oldest }?.forEach { it.delete() }
    return File(directory, "${UUID.randomUUID()}.amr")
}

private const val MAX_AGE_MILLIS = 24 * 60 * 60 * 1000L
