package com.huanchengfly.tieba.post.repository

import com.huanchengfly.tieba.post.api.guestFloorRequest
import com.huanchengfly.tieba.post.api.guestPageRequest
import com.huanchengfly.tieba.post.api.models.CommonResponse
import com.huanchengfly.tieba.post.api.models.protos.CommonRequest
import com.huanchengfly.tieba.post.api.models.protos.Post
import com.huanchengfly.tieba.post.api.models.protos.SubPostList
import com.huanchengfly.tieba.post.api.models.protos.pbFloor.PbFloorResponse
import com.huanchengfly.tieba.post.api.models.protos.pbFloor.PbFloorResponseData
import com.huanchengfly.tieba.post.api.models.protos.pbPage.PbPageResponse
import com.huanchengfly.tieba.post.api.models.protos.pbPage.PbPageResponseData
import com.huanchengfly.tieba.post.api.retrofit.exception.NoConnectivityException
import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaApiException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PostVisibilityTest {
    private val thread = PostedItem.Thread(1)
    private val floor = PostedItem.Floor(1, 20)
    private val subPost = PostedItem.SubPost(1, 20, 300)

    private fun error(code: Int): Nothing = throw TiebaApiException(CommonResponse(code, "error"))

    private fun page(vararg ids: Long) =
        PbPageResponse(data_ = PbPageResponseData(post_list = ids.map { Post(id = it) }))

    private fun floorPage(postId: Long, vararg subPostIds: Long) = PbFloorResponse(
        data_ = PbFloorResponseData(
            post = Post(id = postId),
            subpost_list = subPostIds.map { SubPostList(id = it) }
        )
    )

    private fun canSee(
        item: PostedItem,
        page: () -> PbPageResponse = { error(4) },
        floor: () -> PbFloorResponse = { error(29) },
    ) = runBlocking {
        GuestView(page = { _, _ -> page() }, floor = { _, _, _ -> floor() }).canSee(item)
    }

    @Test
    fun findsWhatGuestsSee() {
        assertTrue(canSee(thread, page = { page(10) }))
        assertTrue(canSee(floor, page = { page(10, 20) }))
        assertTrue(canSee(subPost, floor = { floorPage(20, 299, 300) }))
    }

    @Test
    fun missingPostsAreNotSeen() {
        for (code in listOf(4, 350008)) assertFalse(canSee(thread, page = { error(code) }))
        assertFalse(canSee(floor))
        assertFalse(canSee(subPost))
    }

    @Test
    fun theServerAnswersWithNeighboursOfMissingPosts() {
        assertFalse(canSee(floor, page = { page(19, 21) }))
        assertFalse(canSee(subPost, floor = { floorPage(20, 299, 301) }))
    }

    @Test
    fun aFloorThatOnlyTheListLeavesOutIsNotBlocked() {
        assertTrue(canSee(floor, page = { page(19, 21) }, floor = { floorPage(20) }))
    }

    @Test
    fun otherErrorsSayNothingAboutThePost() {
        val failures = listOf<() -> PbPageResponse>(
            { error(1989002) },
            { throw NoConnectivityException() },
            { PbPageResponse() },
        )
        for (failure in failures) {
            assertThrows(Exception::class.java) { canSee(thread, page = failure) }
            assertThrows(Exception::class.java) { canSee(floor, page = failure) }
        }
        assertThrows(Exception::class.java) { canSee(thread, page = { page() }) }
        assertThrows(Exception::class.java) { canSee(subPost, floor = { error(1989002) }) }
    }

    /** Null stands for a failed check. */
    private fun isBlocked(vararg answers: Boolean?) = runBlocking {
        val rest = answers.toMutableList()
        isBlockedAfterPosting(answers.map { 0L }) {
            rest.removeAt(0) ?: throw NoConnectivityException()
        }
    }

    @Test
    fun theFirstAnswerAloneIsNotEnough() {
        assertFalse(isBlocked(true, true, true))
        assertFalse(isBlocked(false, true, true))
        assertFalse(isBlocked(null, null, false))
        assertFalse(isBlocked(null, null, null))
        assertTrue(isBlocked(false, false))
        assertTrue(isBlocked(true, true, false))
        assertTrue(isBlocked(false, null, false))
    }

    @Test
    fun savedItemsComeBackInOrder() {
        val items = listOf(subPost, thread, floor)
        assertEquals(items, decodeItems(items.encodeItems()).toList())
        assertEquals(emptySet<PostedItem>(), decodeItems(""))
        assertEquals(setOf(floor), decodeItems("x\n1,20\n1,2,3,4\n1,"))
    }

    @Test
    fun guestRequestsHaveNothingAboutTheUser() {
        val page = checkNotNull(guestPageRequest(1, 20).data_)
        val floor = checkNotNull(guestFloorRequest(1, 20, 300).data_)
        assertEquals(CommonRequest(_client_type = 2, _client_version = "12.52.1.0"), page.common)
        assertEquals(CommonRequest(_client_type = 2, _client_version = "22.10.1.0"), floor.common)
        // With a page number the server leaves out the post itself
        assertEquals(0, page.pn)
        assertNull(guestPageRequest(1, 0).data_?.pid)
    }
}
