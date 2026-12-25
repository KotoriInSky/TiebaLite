package com.huanchengfly.tieba.post.ui.page.chat

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.TreeMap

/**
 * The loaded part of a channel, without gaps up to its newest message.
 *
 * [fetch] returns the newest entries with an ID from `begin` to `end`, up to `count` of them.
 */
internal class ChannelHistory(
    private val fetch: suspend (begin: Long, end: Long, count: Int) -> List<ChannelEvent>,
) {
    private val mutex = Mutex()
    private val events = TreeMap<Long, ChannelEvent>()

    /** Newest first */
    var messages: List<ChannelMessage> = emptyList()
        private set

    var hasOlder = false
        private set

    val size: Int
        get() = events.size

    /** ID of the newest entry, or 0 */
    val newestId: Long
        get() = if (events.isEmpty()) 0 else events.lastKey()

    /** Loads what is new, or the latest messages if there are none yet. */
    suspend fun refresh() = mutex.withLock {
        val newest = newestId
        if (newest == 0L) return@withLock loadLatest()
        // Backwards from the end, and kept only once it reaches the known messages
        val fetched = ArrayList<ChannelEvent>()
        var end = Long.MAX_VALUE
        repeat(MAX_NEWER_PAGES) {
            val page = fetch(newest, end, PAGE_SIZE)
            val added = page.filter { it.id in (newest + 1)..<end }
            fetched += added
            if (page.size < PAGE_SIZE || added.size < page.size - 1 || added.isEmpty()) {
                if (fetched.isNotEmpty()) add(fetched)
                return@withLock
            }
            end = added.minOf { it.id }
        }
        // Too much happened while the channel was not visible
        loadLatest()
    }

    /** Loads until at least one more message can be shown. */
    suspend fun loadOlder() = mutex.withLock {
        val shown = messages.size
        repeat(MAX_OLDER_PAGES) {
            if (events.isEmpty() || !hasOlder) return@withLock
            val oldest = events.firstKey()
            val older = fetch(0, oldest, PAGE_SIZE).filter { it.id < oldest }
            hasOlder = older.isNotEmpty()
            add(older)
            if (messages.size > shown) return@withLock
        }
    }

    private suspend fun loadLatest() {
        val latest = fetch(0, Long.MAX_VALUE, FIRST_PAGE_SIZE)
        events.clear()
        hasOlder = latest.isNotEmpty()
        add(latest)
    }

    private fun add(added: List<ChannelEvent>) {
        added.associateByTo(events) { it.id }
        val withdrawn = events.values.flatMap { it.withdrawn }
        val ids = withdrawn.mapTo(HashSet()) { it.id }
        val keys = withdrawn.mapTo(HashSet()) { it.key }
        messages = events.descendingMap().values
            .mapNotNull { it.message }
            .filterNot { it.id in ids || (it.key.isNotEmpty() && it.key in keys) }
    }

    private companion object {
        const val FIRST_PAGE_SIZE = 60
        const val PAGE_SIZE = 30
        const val MAX_NEWER_PAGES = 4
        const val MAX_OLDER_PAGES = 5
    }
}
