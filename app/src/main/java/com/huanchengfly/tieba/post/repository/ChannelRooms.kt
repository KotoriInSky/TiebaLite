package com.huanchengfly.tieba.post.repository

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Remembers which channels the user has entered, and the connection [C] to each of them. Reading
 * works from outside, so a channel is only entered to write into it.
 */
internal class ChannelRooms<C : AutoCloseable>(
    private val enter: suspend (Room) -> C,
    private val isUsable: (C) -> Boolean,
    private val exit: suspend (Room, C) -> Unit,
) {
    data class Room(val uid: Long, val channelId: Long)

    private val mutex = Mutex()
    private val entered = HashMap<Room, C>()

    /** Runs [block], which sends something, in the [room]. One at a time, to keep the order. */
    suspend fun inside(room: Room, block: suspend (C) -> Unit) = mutex.withLock {
        val connection = entered[room]?.takeIf(isUsable)
            ?: enter(room).also { entered[room] = it }
        try {
            block(connection)
        } catch (e: Throwable) {
            // Start from the beginning with the next message
            entered -= room
            connection.close()
            throw e
        }
    }

    /** Leaves after everything that is still being sent. */
    suspend fun leave(channelId: Long) = mutex.withLock {
        entered.keys.filter { it.channelId == channelId }.forEach { room ->
            entered.remove(room)?.use { exit(room, it) }
        }
    }
}
