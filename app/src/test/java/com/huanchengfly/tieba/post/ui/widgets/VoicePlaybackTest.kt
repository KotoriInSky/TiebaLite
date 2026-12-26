package com.huanchengfly.tieba.post.ui.widgets

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoicePlaybackTest {
    private class FakeEngine(val onState: (VoiceState?) -> Unit) : VoiceEngine {
        val calls = mutableListOf<String>()
        override val positionMs = 0L
        override fun load(url: String) { calls += "load $url" }
        override fun play() { calls += "play" }
        override fun pause() { calls += "pause" }
        override fun release() {
            calls += "release"
            onState(VoiceState.Paused)
        }
    }

    private class Page : LifecycleOwner {
        override val lifecycle =
            LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
    }

    private val engines = mutableListOf<FakeEngine>()
    private val playback = VoicePlayback { onState -> FakeEngine(onState).also { engines += it } }
    private val page = Page()

    private fun play(url: String, page: Page = this.page) {
        playback.toggle(url, page.lifecycle)
        engines.last().onState(VoiceState.Playing)
    }

    @Test
    fun `a tap pauses and goes on`() {
        play("a")
        playback.toggle("a", page.lifecycle)
        engines.single().onState(VoiceState.Paused)
        playback.toggle("a", page.lifecycle)
        assertEquals(listOf("load a", "pause", "play"), engines.single().calls)
    }

    @Test
    fun `another voice takes over`() {
        play("a")
        playback.toggle("b", page.lifecycle)
        assertEquals(CurrentVoice("b", VoiceState.Loading), playback.current.value)
        assertEquals(listOf("load a", "load b"), engines.single().calls)
    }

    @Test
    fun `starts again after the end and after a failure`() {
        play("a")
        engines.single().onState(VoiceState.Ended)
        play("a")
        engines.single().onState(null)
        assertNull(playback.current.value)
        play("a")
        assertEquals(listOf("load a", "load a", "load a"), engines.single().calls)
    }

    @Test
    fun `stops with its page and can be played afterwards`() {
        play("a")
        page.lifecycle.currentState = Lifecycle.State.CREATED
        assertNull(playback.current.value)
        assertTrue("release" in engines.single().calls)

        page.lifecycle.currentState = Lifecycle.State.RESUMED
        play("b")
        assertEquals(CurrentVoice("b", VoiceState.Playing), playback.current.value)
        assertEquals(2, engines.size)
    }

    @Test
    fun `closing a sheet only stops its own voice`() {
        val sheet = Page()
        play("a")
        sheet.lifecycle.currentState = Lifecycle.State.DESTROYED
        assertEquals(CurrentVoice("a", VoiceState.Playing), playback.current.value)

        val otherSheet = Page()
        play("b", otherSheet)
        page.lifecycle.currentState = Lifecycle.State.CREATED
        assertEquals(CurrentVoice("b", VoiceState.Playing), playback.current.value)
        otherSheet.lifecycle.currentState = Lifecycle.State.DESTROYED
        assertNull(playback.current.value)
    }
}
