package com.huanchengfly.tieba.post.ui.page.reply

import com.huanchengfly.tieba.post.api.models.SearchUserBean
import com.huanchengfly.tieba.post.repository.RelatedUser
import org.junit.Assert.assertEquals
import org.junit.Test

class MentionSearchTest {
    private fun user(uid: Long, nickname: String, userName: String = "") =
        RelatedUser(uid, userName, nickname, "tb.1.a.$uid")

    private val follows = listOf(user(1, "Alice"), user(2, "Bob", "alicefan"), user(3, "Carol"))

    @Test
    fun `shows the followed users before there is a word`() {
        assertEquals(follows, mentionMatches(" ", follows, emptyList()))
    }

    @Test
    fun `followed users come first and nobody comes twice`() {
        val results = listOf(user(9, "Alice 9"), user(1, "Alice"))
        assertEquals(
            listOf(1L, 2L, 9L), mentionMatches("ALICE", follows, results).map { it.uid }
        )
    }

    @Test
    fun `reads search results`() {
        val address = "https://example.com/sys/portrait/item/tb.1.a.b?t=1.jpg"
        val bean = SearchUserBean(
            data = SearchUserBean.SearchUserDataBean(
                exactMatch = SearchUserBean.UserBean(
                    id = "7", name = "user", showNickname = "Nick", portrait = address
                ),
                fuzzyMatch = listOf(SearchUserBean.UserBean(id = null, name = "broken"))
            )
        )
        assertEquals(listOf(RelatedUser(7, "user", "Nick", "tb.1.a.b")), bean.users())
        assertEquals(emptyList<RelatedUser>(), SearchUserBean().users())
    }
}
