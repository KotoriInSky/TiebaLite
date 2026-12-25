package com.huanchengfly.tieba.post.ui.page.chat

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class ChannelHistoryTest {
    private val server = ArrayList<ChannelEvent>()
    private var requests = 0
    private var isOffline = false

    private val history = ChannelHistory { begin, end, count ->
        requests++
        if (isOffline) throw IOException()
        // Includes both ends, the less convenient of the possibilities
        server.filter { it.id in begin..end }.sortedBy { it.id }.takeLast(count)
    }

    private fun message(id: Long) =
        ChannelMessage(id, "key$id", id, null, listOf(ChatContent.Text("$id")))

    private fun write(ids: LongRange) = ids.forEach { server += ChannelEvent(it, message(it)) }

    private fun refresh() = runBlocking { history.refresh() }
    private fun loadOlder() = runBlocking { history.loadOlder() }
    private val ids get() = history.messages.map { it.id }

    @Test
    fun `starts with the latest messages`() {
        write(1L..100L)
        refresh()
        assertEquals((100L downTo 41L).toList(), ids)
        assertTrue(history.hasOlder)
        assertEquals(100L, history.newestId)
    }

    @Test
    fun `an empty channel has nothing older`() {
        refresh()
        assertFalse(history.hasOlder)
        write(1L..2L)
        refresh()
        assertEquals(listOf(2L, 1L), ids)
    }

    @Test
    fun `adds older messages until there are none`() {
        write(1L..100L)
        refresh()
        loadOlder()
        assertEquals((100L downTo 12L).toList(), ids)
        loadOlder()
        assertEquals((100L downTo 1L).toList(), ids)
        loadOlder()
        assertFalse(history.hasOlder)
        assertEquals(100, ids.size)
        val before = requests
        loadOlder()
        assertEquals(before, requests)
    }

    @Test
    fun `adds new messages without a gap or repetition`() {
        write(1L..10L)
        refresh()
        write(11L..80L)
        refresh()
        assertEquals((80L downTo 1L).toList(), ids)
        val before = history.messages
        refresh()
        assertEquals(before, history.messages)
    }

    @Test
    fun `starts again after missing too much`() {
        write(1L..10L)
        refresh()
        write(11L..1000L)
        refresh()
        assertEquals((1000L downTo 941L).toList(), ids)
        assertTrue(history.hasOlder)
    }

    @Test
    fun `goes on past entries that are not shown`() {
        write(1L..5L)
        (6L..80L).forEach { server += ChannelEvent(it) }
        write(81L..140L)
        refresh()
        loadOlder()
        assertEquals((140L downTo 81L).toList() + (5L downTo 1L), ids)
    }

    @Test
    fun `withdrawn messages disappear even if they are loaded later`() {
        write(1L..99L)
        server += ChannelEvent(100, message(100), listOf(ChannelEvent.Withdrawn(98, "")))
        server += ChannelEvent(101, null, listOf(ChannelEvent.Withdrawn(0, "key20")))
        refresh()
        assertFalse(98L in ids)
        assertTrue(100L in ids && 99L in ids)
        loadOlder()
        assertTrue(21L in ids && 19L in ids)
        assertFalse(20L in ids)
    }

    @Test
    fun `keeps everything after an error`() {
        write(1L..100L)
        refresh()
        val before = history.messages
        isOffline = true
        assertThrows(IOException::class.java) { refresh() }
        assertThrows(IOException::class.java) { loadOlder() }
        assertEquals(before, history.messages)
        assertTrue(history.hasOlder)
        isOffline = false
        loadOlder()
        assertTrue(ids.size > before.size)
    }

    @Test
    fun `gives the server more rest after every failure`() {
        assertEquals(listOf(4L, 8L, 16L, 32L, 60L, 60L), (0..5).map { pollDelayMillis(it) / 1000 })
    }
}
