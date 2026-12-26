package com.huanchengfly.tieba.post.repository

import com.huanchengfly.tieba.post.api.models.UserRelationBean
import com.huanchengfly.tieba.post.ui.page.user.relation.UserRelationsUiState
import com.huanchengfly.tieba.post.ui.page.user.relation.withPage
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UserRelationRepositoryTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun parse(text: String): UserRelationBean = json.decodeFromString(text)

    @Test
    fun `reads followed users`() {
        val result = parse(
            """{"error_code":0,"pn":1,"has_more":1,"total_follow_num":2,"follow_list":[
                {"id":11,"name":"first","name_show":"One","intro":" hello ","portrait":"tb.1.a.b?t=123"},
                {"id":12,"name":"","name_show":"Two","intro":"","portrait":"tb.1.c.d"}]}"""
        ).toFollows()
        assertTrue(result.hasMore)
        assertEquals(
            listOf(
                RelatedUser(11, "first", "One", "tb.1.a.b", "hello"),
                RelatedUser(12, "", "Two", "tb.1.c.d")
            ),
            result.users
        )
    }

    @Test
    fun `reads fans, whose answer looks different`() {
        val result = parse(
            """{"error_code":"0","page":{"current_page":"3","has_more":"0"},
                "user_list":[{"id":"21","name":"fan","name_show":"Fan","portrait":"tb.1.e.f?t=1"}]}"""
        ).toFans()
        assertFalse(result.hasMore)
        assertEquals(listOf(RelatedUser(21, "fan", "Fan", "tb.1.e.f")), result.users)
    }

    @Test
    fun `missing lists are empty`() {
        assertEquals(RelatedUsers(emptyList(), false), parse("{}").toFollows())
        assertEquals(
            RelatedUsers(emptyList(), false), parse("""{"user_list":"","page":""}""").toFans()
        )
    }

    @Test
    fun `a user on two pages is shown once`() {
        fun user(uid: Long) = RelatedUser(uid, "user$uid", "", "")
        val state = UserRelationsUiState()
            .withPage(1, RelatedUsers(listOf(user(1), user(2)), true))
            .withPage(2, RelatedUsers(listOf(user(2), user(3)), false))
        assertEquals(listOf(1L, 2L, 3L), state.users.map { it.uid })
        assertEquals(2, state.page)
        assertFalse(state.hasMore)
    }
}
