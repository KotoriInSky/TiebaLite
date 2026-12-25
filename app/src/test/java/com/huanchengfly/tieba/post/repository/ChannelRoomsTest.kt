package com.huanchengfly.tieba.post.repository

import com.huanchengfly.tieba.post.api.im.ChannelServerException
import com.huanchengfly.tieba.post.repository.ChannelRooms.Room
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException

class ChannelRoomsTest {
    private class Connection(private val log: MutableList<String>) : AutoCloseable {
        var isOpen = true

        override fun close() {
            isOpen = false
            log += "close"
        }
    }

    private val log = ArrayList<String>()
    private var enterError: Exception? = null
    private val room = Room(1, 7)
    private val rooms = ChannelRooms(
        enter = { room ->
            enterError?.let { throw it }
            log += "enter ${room.channelId}"
            Connection(log)
        },
        isUsable = { it.isOpen },
        exit = { room, _ -> log += "exit ${room.channelId}" }
    )

    @Test
    fun `enters once and leaves only what was entered`() = runBlocking {
        rooms.leave(7)
        repeat(2) { rooms.inside(room) { log += "send" } }
        rooms.leave(8)
        repeat(2) { rooms.leave(7) }
        rooms.inside(room) { log += "send" }
        assertEquals(
            listOf("enter 7", "send", "send", "exit 7", "close", "enter 7", "send"), log
        )
    }

    @Test
    fun `sends nothing without having entered`() {
        enterError = IOException()
        assertThrows(IOException::class.java) {
            runBlocking { rooms.inside(room) { log += "send" } }
        }
        assertEquals(emptyList<String>(), log)
    }

    @Test
    fun `enters again after a refusal or a lost connection`() {
        assertThrows(ChannelServerException::class.java) {
            runBlocking { rooms.inside(room) { throw ChannelServerException(1507, "") } }
        }
        runBlocking {
            rooms.inside(room) {
                log += "send"
                it.isOpen = false
            }
            rooms.inside(room) { log += "send" }
        }
        assertEquals(listOf("enter 7", "close", "enter 7", "send", "enter 7", "send"), log)
    }

    @Test
    fun `waits for a message before leaving`() = runBlocking {
        val answer = CompletableDeferred<Unit>()
        launch(Dispatchers.Unconfined) {
            rooms.inside(room) {
                answer.await()
                log += "send"
            }
        }
        launch(Dispatchers.Unconfined) { rooms.leave(7) }
        assertEquals(listOf("enter 7"), log)
        answer.complete(Unit)
        while (log.size < 4) yield()
        assertEquals(listOf("enter 7", "send", "exit 7", "close"), log)
    }
}
