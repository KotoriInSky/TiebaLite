package com.huanchengfly.tieba.post.repository

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChannelsTest {
    private fun json(text: String) = Json.parseToJsonElement(text)

    private val room = """{
        "room_id": "10000000001",
        "room_info": {"forum_id": "21841105", "forum_name": "", "group_id": "296", "name": "聊天群",
            "avatar": "https://a/b.jpg", "unread_num": "0"},
        "msg_info": {"from_uid": "1234567890", "from_name": "某人", "content": "[表情]",
            "msg_id": "1700000000000001", "msg_time": "1700000001", "special_msg": ""},
        "jump_url": "tiebaapp://router/portal", "room_weight": "1", "at_info": []
    }"""

    @Test
    fun `reads the channels of a forum`() {
        // Shortened from what the server really returned
        val data = json(
            """{"mid_group_id": "1000000003",
                "list": [{"group_name": "聊天广场", "group_id": "296", "room_list": [$room]}],
                "banner": {"hot_nums_text": "频道热度5.9W"}, "footer": {"src": "", "link": ""}}"""
        )
        val result = parseForumChannels(data, "测试")
        assertEquals("频道热度5.9W", result.activity)
        assertEquals(
            listOf(
                Channel(
                    id = 10000000001,
                    name = "聊天群",
                    avatar = "https://a/b.jpg",
                    forumId = 21841105,
                    forumName = "测试",
                    groupName = "聊天广场",
                    lastMessage = ChannelPreview(
                        1700000000000001, 1234567890, "某人", "[表情]", 1700000001
                    )
                )
            ),
            result.channels
        )
    }

    @Test
    fun `a forum without channels has no data`() {
        assertEquals(ForumChannels(emptyList()), parseForumChannels(null, "测试"))
        assertEquals(ForumChannels(emptyList()), parseForumChannels(json("[]"), "测试"))
        assertEquals(
            ForumChannels(emptyList()), parseForumChannels(json("""{"list": null}"""), "测试")
        )
    }

    @Test
    fun `reads subscriptions and leaves out hidden ones`() {
        val hidden = """{"room_id": 5, "is_show": 0, "room_info": {"name": "隐藏"}}"""
        val shown = """{"room_id": 6, "is_show": 1, "room_info": {"name": "显示", "forum_name": "甲"}}"""
        val channels =
            parseSubscribedChannels(json("""{"group_name": "", "room_list": [$hidden, $shown]}"""))
        assertEquals(listOf(Channel(id = 6, name = "显示", forumName = "甲")), channels)
        assertEquals(
            channels,
            parseSubscribedChannels(json("""{"list": [{"room_list": [$shown, $shown]}]}"""))
        )
        assertTrue(parseSubscribedChannels(null).isEmpty())
    }

    @Test
    fun `the channel opened last comes first and keeps its position`() {
        val list = emptyList<RecentChannel>()
            .withOpened(Channel(1, "一", avatar = "a", forumName = "甲"))
            .withRead(1, 100)
            .withOpened(Channel(2, "二"))
            .withOpened(Channel(1, "新名"))
        assertEquals(
            listOf(
                RecentChannel(1, "新名", avatar = "a", forumName = "甲", lastReadId = 100),
                RecentChannel(2, "二")
            ),
            list
        )
        assertEquals(list, decodeRecentChannels(encodeRecentChannels(list)))
        // Never backwards
        assertEquals(100, list.withRead(1, 50).first().lastReadId)
        assertEquals(20, (1L..30L).fold(list) { l, id -> l.withOpened(Channel(id, "")) }.size)
    }

    @Test
    fun `broken storage is an empty list`() {
        assertTrue(decodeRecentChannels(null).isEmpty())
        assertTrue(decodeRecentChannels("{").isEmpty())
    }

    @Test
    fun `only channels that were open before can have news`() {
        val channel = Channel(1, "", lastMessage = ChannelPreview(10, 0, "", "", 0))
        assertFalse(channel.hasNews(emptyList()))
        assertFalse(channel.hasNews(listOf(RecentChannel(1, ""))))
        assertFalse(channel.hasNews(listOf(RecentChannel(1, "", lastReadId = 10))))
        assertTrue(channel.hasNews(listOf(RecentChannel(1, "", lastReadId = 9))))
    }
}
