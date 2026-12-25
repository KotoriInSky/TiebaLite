package com.huanchengfly.tieba.post.ui.page.main.notifications.list

import com.huanchengfly.tieba.post.api.models.MessageListBean.MessageInfoBean
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuotedPostTest {
    private val reply = MessageInfoBean(isFloor = "1", threadId = "1", postId = "30", quotePid = "20")

    @Test
    fun opensTheQuotedPost() {
        assertEquals(20L, reply.quotedPostId(NotificationsType.ReplyMe))
    }

    @Test
    fun opensTheFloorOfTheReplyWithoutQuote() {
        listOf(null, "", "0").forEach {
            assertEquals(30L, reply.copy(quotePid = it).quotedPostId(NotificationsType.ReplyMe))
        }
    }

    @Test
    fun opensTheThreadIfItsTitleIsShown() {
        assertNull(reply.copy(isFloor = "0").quotedPostId(NotificationsType.ReplyMe))
        assertNull(reply.quotedPostId(NotificationsType.AtMe))
    }
}
