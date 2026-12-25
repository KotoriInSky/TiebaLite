package com.huanchengfly.tieba.post.repository

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException

class ChannelForumsTest {
    private val now = 1_700_000_000_000
    private val day = 24 * 60 * 60 * 1000L
    private fun forum(id: Long) = ChannelForum(id, "$id")

    @Test
    fun `reads the forums the server lists`() {
        val data = Json.parseToJsonElement(
            """{"is_recom": 0, "channel_list": [
                {"forum_id": "7", "forum_name": "测试", "avatar": "https://a", "is_at": 1,
                 "hot_num_value": "5.9W", "has_activity": 0},
                {"forum_id": 0, "forum_name": "x"}]}"""
        )
        assertEquals(
            listOf(ChannelForum(7, "测试", "https://a", "5.9W", isMentioned = true)),
            parseChannelForums(data)
        )
        assertNull(parseChannelForums(null))
    }

    @Test
    fun `asks every followed forum that is not listed`() = runBlocking {
        val asked = mutableListOf<Long>()
        val saved = mutableListOf<ChannelForumIndex>()
        val index = ChannelForumIndex(listOf(forum(1)), (1L..20L).map(::forum))
        index.checkForums(now, { synchronized(asked) { asked += it.id }; it.id % 2 == 0L }) { saved += it }
        assertEquals((2L..20L).toList(), asked.sorted())
        // The listed ones first, the others in the order the user follows them
        assertEquals(listOf(1L) + (2L..20L step 2), saved.last().forums.map { it.id })
        assertEquals(saved.last(), decodeChannelForumIndex(encodeChannelForumIndex(saved.last())))
        assertEquals(emptyList<ChannelForum>(), saved.last().unchecked(now + day))
        assertEquals(19, saved.last().unchecked(now + 8 * day).size)
        // A clock that was wrong must not stop the checks
        assertEquals(19, saved.last().unchecked(now - day).size)
    }

    @Test
    fun `a forum without an answer is asked again`() = runBlocking {
        var index = ChannelForumIndex(followed = listOf(forum(1), forum(2)))
        index.checkForums(now, { if (it.id == 1L) throw IOException() else true }) { index = it }
        assertEquals(listOf(forum(2)), index.forums)
        assertEquals(listOf(forum(1)), index.unchecked(now))
        assertThrows(IOException::class.java) {
            runBlocking { index.checkForums(now, { throw IOException() }) { index = it } }
        }
        assertEquals(listOf(forum(2)), index.forums)
    }

    @Test
    fun `forums nobody follows come from the channels used here`() {
        val channels = listOf(Channel(1, "", forumId = 5, forumName = "五"),
            Channel(2, "", forumId = 5, forumName = "五"), Channel(3, ""), Channel(4, "", forumId = 1, forumName = "1"))
        assertEquals(
            listOf(forum(1), ChannelForum(5, "五")), listOf(forum(1)).withForumsOf(channels)
        )
    }

    @Test
    fun `broken storage is an empty index`() {
        assertEquals(ChannelForumIndex(), decodeChannelForumIndex("{"))
        assertEquals(ChannelForumIndex(), decodeChannelForumIndex(null))
    }
}
