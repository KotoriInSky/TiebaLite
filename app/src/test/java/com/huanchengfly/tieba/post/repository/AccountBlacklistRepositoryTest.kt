package com.huanchengfly.tieba.post.repository

import com.huanchengfly.tieba.post.api.models.AccountBlacklistBean
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class AccountBlacklistRepositoryTest {
    private fun parse(json: String) =
        AccountBlacklistBean(Json.parseToJsonElement(json)).accounts

    private val someone = BlockedAccount(1, "name", "nickname", "tb.1", AccountBlock(chat = true))

    @Test
    fun `reads what each user must not do`() {
        val expected = listOf(someone, BlockedAccount(2, "", "", "", AccountBlock(follow = true)))
        // The server mixes numbers and strings
        assertEquals(
            expected,
            parse(
                """[
                    {"uid":"1","portrait":"tb.1?t=1700000000","user_name":"name","name_show":"nickname",
                     "perm_list":{"follow":"0","interact":"2","chat":"1"}},
                    {"uid":2,"perm_list":{"follow":1,"interact":0,"chat":0}},
                    {"user_name":"without an ID"}
                ]"""
            )
        )
    }

    @Test
    fun `no list is an empty one`() {
        assertEquals(emptyList<BlockedAccount>(), AccountBlacklistBean().accounts)
        assertEquals(emptyList<BlockedAccount>(), parse("""{}"""))
        assertEquals(emptyList<BlockedAccount>(), parse("""[]"""))
    }

    @Test
    fun `saving changes, adds or removes the user`() {
        val other = someone.copy(uid = 2)
        val changed = someone.copy(block = AccountBlock(follow = true))
        assertEquals(listOf(other, changed), listOf(other, someone).with(changed))
        assertEquals(listOf(other, someone), listOf(someone).with(other))
        assertEquals(listOf(other), listOf(other, someone).with(someone.copy(block = AccountBlock())))
    }
}
