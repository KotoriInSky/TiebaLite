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
            AgreeMeItem(1, AgreeTarget.Thread, 10, 0, 5, "shown", "tb.1", 1_700_000_000, "title", accountName = "name"),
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

    private fun like(id: Long, user: Long, thread: Long = 10, post: Long = 0, total: Int = 0) =
        AgreeMeItem(id, AgreeTarget.Thread, thread, post, user, "$user", "", id, "", total)

    @Test
    fun collectsLikesOfTheSameTarget() {
        val groups = listOf(
            like(9, 1), like(8, 2, post = 20), like(7, 3), like(6, 1), like(5, 4, post = 20), like(4, 5, thread = 11)
        ).grouped()
        // In the order of the latest like, and everyone only once
        assertEquals(listOf(listOf(9L, 7L), listOf(8L, 5L), listOf(4L)), groups.map { g -> g.likes.map { it.id } })
        assertEquals(listOf(2, 2, 1), groups.map { it.total })
    }

    @Test
    fun countsLikesThatAreNotLoaded() {
        assertEquals(30, listOf(like(2, 1, total = 30), like(1, 2, total = 29)).grouped().single().total)
        // The number of the server can be behind
        assertEquals(2, listOf(like(2, 1, total = 1), like(1, 2)).grouped().single().total)
    }

    @Test
    fun likesWithoutTargetStayAlone() {
        assertEquals(2, listOf(like(2, 1, thread = 0), like(1, 2, thread = 0)).grouped().size)
    }

    @Test
    fun hidesBlockedPeopleInAGroup() {
        val mixed = listOf(like(2, 1).copy(blocked = true), like(1, 2)).grouped().single()
        assertEquals(listOf(2L), mixed.likes.map { it.userId })
        assertFalse(mixed.blocked)
        assertTrue(listOf(like(2, 1).copy(blocked = true)).grouped().single().blocked)
    }

    @Test
    fun laterPagesJoinTheirGroup() {
        val first = AgreeMeListUiState().next(0, AgreeMeResponseData(1, listOf(record(9), record(8, 1, post))))
        val other = record(7).copy(agreeer = User(id = 6, name = "b"))
        val second = first.next(8, AgreeMeResponseData(0, listOf(other)))
        assertEquals(first.groups.map { it.key }, second.groups.map { it.key })
        assertEquals(listOf("shown", "b"), second.groups.first().likes.map { it.userName })
    }

    @Test
    fun prefersTheNumberOfTheServer() {
        val state = AgreeMeListUiState()
            .next(0, AgreeMeResponseData(1, listOf(record(9), record(8, 1, post))))
            .withTotal("post20", 42)
        assertEquals(listOf(1, 42), state.groups.map { it.total })
        // It stays while more pages come in
        assertEquals(42, state.next(8, AgreeMeResponseData(0, listOf(record(7)))).groups[1].total)
    }

    @Test
    fun refreshKeepsOlderLikes() {
        val old = AgreeMeListUiState()
            .next(0, AgreeMeResponseData(1, listOf(record(9), record(8))))
            .next(8, AgreeMeResponseData(1, listOf(record(7), record(6))))
        // The like with the ID 9 was taken back
        val new = old.next(0, AgreeMeResponseData(1, listOf(record(10), record(8))))
        assertEquals(listOf(10L, 8L, 7L, 6L), new.items.map { it.id })
        assertEquals(6L, new.lastId)
        assertTrue(new.hasMore)
        // A gap: nobody knows what is between them
        val gap = old.next(0, AgreeMeResponseData(1, listOf(record(20), record(19))))
        assertEquals(listOf(20L, 19L), gap.items.map { it.id })
        assertEquals(19L, gap.lastId)
    }

    @Test
    fun stopsLoadingByItself() {
        assertTrue(AgreeMeListUiState(pagesInARow = 49).loadsByItself)
        assertFalse(AgreeMeListUiState(pagesInARow = 50).loadsByItself)
        assertFalse(AgreeMeListUiState(errorMessage = "offline").loadsByItself)
    }
}
