package com.huanchengfly.tieba.post.ui.page.main.notifications.list

import com.huanchengfly.tieba.post.api.models.protos.PbContent
import com.huanchengfly.tieba.post.api.models.protos.Post
import com.huanchengfly.tieba.post.api.models.protos.ThreadInfo
import com.huanchengfly.tieba.post.api.models.protos.User
import com.huanchengfly.tieba.post.api.models.protos.agreeMe.AgreeMeResponseData
import com.huanchengfly.tieba.post.api.models.protos.agreeMe.AgreeRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgreeMeListTest {
    private fun record(id: Long, type: Int = 3, post: Post? = null) = AgreeRecord(
        thread_info = ThreadInfo(id = 10, title = "title"),
        time = 1_700_000_000,
        type = type,
        id = id,
        agreeer = User(id = 5, name = "name", nameShow = "shown", portrait = "tb.1"),
        post_info = post
    )

    private val post = Post(id = 20, content = listOf(PbContent(type = 0, text = "reply")))

    private fun AgreeMeListUiState.next(requestedId: Long, page: AgreeMeResponseData) =
        withPage(requestedId, page) { false }

    @Test
    fun readsLikedThread() {
        assertEquals(
            AgreeMeItem(1, AgreeTarget.Thread, 10, 0, 5, "shown", "tb.1", 1_700_000_000, "title"),
            record(1).toItem()
        )
    }

    @Test
    fun readsLikedReplies() {
        val floor = record(1, type = 1, post = post).toItem()
        assertEquals(AgreeTarget.Post, floor.target)
        assertEquals(20L, floor.postId)
        assertEquals("reply", floor.quote)
        assertEquals(AgreeTarget.SubPost, record(1, type = 2, post = post).toItem().target)
    }

    @Test
    fun missingPartsDoNotFail() {
        val empty = AgreeRecord(id = 1, type = 1).toItem()
        assertEquals(AgreeTarget.Thread, empty.target)
        assertEquals("", empty.userName)
        assertEquals("title", record(1, type = 1, post = Post(id = 20)).toItem().quote)
    }

    @Test
    fun pagesByLastRecordId() {
        val first = AgreeMeListUiState()
            .next(0, AgreeMeResponseData(1, listOf(record(9), record(8))))
        assertEquals(8L, first.lastId)
        assertTrue(first.hasMore)

        val second = first.next(8, AgreeMeResponseData(0, listOf(record(8), record(7))))
        assertEquals(listOf(9L, 8L, 7L), second.items.map { it.id })
        assertFalse(second.hasMore)

        val refreshed = second.next(0, AgreeMeResponseData(0, listOf(record(11))))
        assertEquals(listOf(11L), refreshed.items.map { it.id })
    }

    @Test
    fun stopsWhenServerRepeatsThePage() {
        val state = AgreeMeListUiState(lastId = 8)
        assertFalse(state.next(8, AgreeMeResponseData(1, emptyList())).hasMore)
        assertFalse(state.next(8, AgreeMeResponseData(1, listOf(record(8)))).hasMore)
    }
}
