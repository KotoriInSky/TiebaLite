package com.huanchengfly.tieba.post.ui.page.subposts

import com.huanchengfly.tieba.post.api.models.protos.SubPostList
import com.huanchengfly.tieba.post.arch.wrapImmutable
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MyReplyTest {
    private fun subPosts(ids: Iterable<Long>) = ids.map {
        SubPostItemData(SubPostList(id = it).wrapImmutable(), persistentListOf(), blocked = false)
    }.toImmutableList()

    private fun state(ids: LongRange, page: Int, totalPage: Int) = SubPostsUiState(
        hasMore = page < totalPage,
        currentPage = page,
        totalPage = totalPage,
        totalCount = 5,
        subPosts = subPosts(ids)
    )

    private fun myReply(id: Long, ids: LongRange, page: Int) = SubPostsPartialChange.LoadMyReply.Success(
        replyId = id,
        subPosts = subPosts(ids),
        hasMore = false,
        currentPage = page,
        totalPage = page,
        totalCount = 6
    )

    private val SubPostsUiState.ids get() = subPosts.map { it.id }

    @Test
    fun `the reply is added at the end of the last page`() {
        val state = myReply(6, 4L..6L, page = 2).reduce(state(1L..5L, page = 2, totalPage = 2))
        assertEquals((1L..6L).toList(), state.ids)
        assertEquals(6, state.totalCount)
        assertFalse(state.hasMore)
    }

    @Test
    fun `the reply can be the first one of a new page`() {
        val state = myReply(4, 4L..4L, page = 2).reduce(state(1L..3L, page = 1, totalPage = 1))
        assertEquals((1L..4L).toList(), state.ids)
        assertEquals(2, state.currentPage)
    }

    @Test
    fun `with pages missing the reply waits at the top`() {
        val state = myReply(9, 7L..9L, page = 3).reduce(state(1L..3L, page = 1, totalPage = 3))
        assertEquals(listOf(9L, 1L, 2L, 3L), state.ids)
        assertEquals(1, state.currentPage)
        assertTrue(state.hasMore)

        fun loadMore(ids: LongRange, page: Int) = SubPostsPartialChange.LoadMore.Success(
            subPosts = subPosts(ids),
            hasMore = page < 3,
            currentPage = page,
            totalPage = 3,
            totalCount = 9
        )

        val complete = loadMore(7L..9L, 3).reduce(loadMore(4L..6L, 2).reduce(state))
        assertEquals((1L..9L).toList(), complete.ids)
    }
}
