package com.huanchengfly.tieba.post.arch

import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedDispatcher
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.NavigationEventHandler
import androidx.navigationevent.NavigationEventInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PageBackDispatcherTest {
    private val events = mutableListOf<String>()
    private var isPredictive = true
    private var nanos = 0L
    private val window = OnBackPressedDispatcher { events += "left" }
    private val dispatcher = PageBackDispatcher(window, { isPredictive }, { nanos })

    private val page = object : NavigationEventHandler<NavigationEventInfo>(
        initialInfo = NavigationEventInfo.None,
        isBackEnabled = true
    ) {
        override fun onBackStarted(event: NavigationEvent) {
            events += "started"
        }

        override fun onBackProgressed(event: NavigationEvent) {
            events += "progress ${event.progress}"
        }

        override fun onBackCancelled() {
            events += "cancelled"
        }

        override fun onBackCompleted() {
            events += "completed"
        }
    }

    private fun event(progress: Float) = BackEventCompat(0f, 0f, progress, BackEventCompat.EDGE_LEFT)

    private fun swipe() {
        window.dispatchOnBackStarted(event(0f))
        window.dispatchOnBackProgressed(event(0.5f))
    }

    @Test
    fun `pages follow the gesture`() {
        dispatcher.navigationEventDispatcher.addHandler(page)
        swipe()
        window.onBackPressed()
        assertEquals(listOf("started", "progress 0.5", "completed"), events)
    }

    @Test
    fun `the page goes on like the gesture until it is gone`() {
        dispatcher.navigationEventDispatcher.addHandler(page)
        assertFalse(dispatcher.isGestureShown)
        swipe()
        assertTrue(dispatcher.isGestureShown)
        window.onBackPressed()
        assertTrue(dispatcher.isGestureShown)
        nanos += 1_000_000_000
        assertFalse(dispatcher.isGestureShown)
        window.onBackPressed()
        assertFalse(dispatcher.isGestureShown)
    }

    @Test
    fun `pages can stay when the gesture is cancelled`() {
        dispatcher.navigationEventDispatcher.addHandler(page)
        swipe()
        window.dispatchOnBackCancelled()
        assertEquals(listOf("started", "progress 0.5", "cancelled"), events)
    }

    @Test
    fun `without previews pages only hear of the end`() {
        isPredictive = false
        dispatcher.update()
        dispatcher.navigationEventDispatcher.addHandler(page)
        swipe()
        window.dispatchOnBackCancelled()
        assertEquals(emptyList<String>(), events)
        swipe()
        window.onBackPressed()
        assertEquals(listOf("completed"), events)
    }

    @Test
    fun `a change of the setting waits for the end of the gesture`() {
        dispatcher.navigationEventDispatcher.addHandler(page)
        swipe()
        isPredictive = false
        dispatcher.update()
        window.dispatchOnBackCancelled()
        assertEquals(listOf("started", "progress 0.5", "cancelled"), events)
    }

    @Test
    fun `the first page is left to the system`() {
        // The system only shows its own preview if nobody else wants the gesture
        assertFalse(window.hasEnabledCallbacks())
        window.onBackPressed()
        assertEquals(listOf("left"), events)
    }

    @Test
    fun `leaving also works without previews, more than once`() {
        isPredictive = false
        dispatcher.update()
        assertTrue(window.hasEnabledCallbacks())
        window.onBackPressed()
        window.onBackPressed()
        assertEquals(listOf("left", "left"), events)
    }
}
