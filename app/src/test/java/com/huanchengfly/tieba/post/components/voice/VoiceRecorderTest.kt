package com.huanchengfly.tieba.post.components.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class VoiceRecorderTest {
    @get:Rule
    val folder = TemporaryFolder()

    private var hasSound = true
    private var reachMaximum = {}
    private var now = 0L
    private val results = mutableListOf<VoiceRecorder.Result>()
    private val file by lazy { File(folder.root, "voice.amr") }

    private val recorder by lazy {
        VoiceRecorder(
            source = object : VoiceSource {
                override fun start(file: File, maxMillis: Int, onMaxReached: () -> Unit) {
                    file.writeText("sound")
                    reachMaximum = onMaxReached
                }

                override fun stop() = hasSound
            },
            newFile = { file },
            clock = { now },
            onResult = { results += it }
        )
    }

    @Test
    fun `keeps what was recorded`() {
        recorder.start()
        assertTrue(recorder.isRecording)
        now = 2500
        recorder.finish()
        assertFalse(recorder.isRecording)
        val expected = VoiceRecorder.Result.Recorded(RecordedVoice(file, 2500))
        assertEquals(listOf<VoiceRecorder.Result>(expected), results)
        assertTrue(file.exists())
        // As when the panel closes afterwards
        recorder.finish()
        recorder.cancel()
        assertEquals(1, results.size)
        assertTrue(file.exists())
    }

    @Test
    fun `stops at the maximum`() {
        recorder.start()
        now = VoiceRecorder.MAX_MILLIS + 40L
        reachMaximum()
        assertFalse(recorder.isRecording)
        val voice = (results.single() as VoiceRecorder.Result.Recorded).voice
        assertEquals(VoiceRecorder.MAX_MILLIS, voice.durationMillis)
    }

    @Test
    fun `deletes what is too short, silent or cancelled`() {
        recorder.start()
        now += 500
        recorder.finish()
        assertFalse(file.exists())

        hasSound = false
        recorder.start()
        now += 5000
        recorder.finish()
        assertFalse(file.exists())
        assertEquals(List(2) { VoiceRecorder.Result.TooShort }, results)

        recorder.start()
        now += 5000
        recorder.cancel()
        assertFalse(file.exists())
        assertEquals(2, results.size)
    }
}
