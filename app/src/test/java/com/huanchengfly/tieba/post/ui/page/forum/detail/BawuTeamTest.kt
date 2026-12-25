package com.huanchengfly.tieba.post.ui.page.forum.detail

import com.huanchengfly.tieba.post.api.models.protos.BawuRoleDes
import com.huanchengfly.tieba.post.api.models.protos.BawuRoleInfoPub
import com.huanchengfly.tieba.post.api.models.protos.BawuTeam
import com.huanchengfly.tieba.post.api.models.protos.Error
import com.huanchengfly.tieba.post.api.models.protos.getBawuInfo.GetBawuInfoResponse
import com.huanchengfly.tieba.post.api.models.protos.getBawuInfo.GetBawuInfoResponseData
import com.huanchengfly.tieba.post.api.retrofit.interceptors.ProtoFailureResponseInterceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Test
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer

class BawuTeamTest {
    private val team = BawuTeam(
        total_num = 3,
        bawu_team_list = listOf(
            BawuRoleDes("吧主", listOf(BawuRoleInfoPub(user_id = 1, user_name = "a", name_show = "甲"))),
            BawuRoleDes("空缺"),
            BawuRoleDes("小吧主", listOf(BawuRoleInfoPub(user_id = 2), BawuRoleInfoPub(user_id = 3))),
            BawuRoleDes("吧主助手", listOf(BawuRoleInfoPub(user_id = 4, name_show = "助手")))
        )
    )

    @Test
    fun `keeps the order and leaves out empty roles and the assistant`() {
        val groups = team.toGroups()
        assertEquals(listOf("吧主", "小吧主"), groups.map { it.role })
        assertEquals("甲", groups[0].members.single().nickname)
        assertEquals(listOf(2L, 3L), groups[1].members.map { it.uid })
    }

    @Test
    fun `shows the nickname and only without one the user name`() {
        val member = team.toGroups()[0].members.single()
        assertEquals("甲", member.displayName)
        assertEquals("a", member.copy(nickname = "").displayName)
    }

    @Test
    fun `its answer is not taken for an error`() {
        val response = GetBawuInfoResponse(GetBawuInfoResponseData(team), Error(error_code = 0))
        MockWebServer().use { server ->
            server.start()
            server.enqueue(MockResponse.Builder().body(Buffer().write(response.encode())).build())
            val client = OkHttpClient.Builder().addInterceptor(ProtoFailureResponseInterceptor).build()
            val request = Request.Builder().url(server.url("/c/f/forum/getBawuInfo?cmd=301007")).build()
            client.newCall(request).execute().use {
                assertEquals(response, GetBawuInfoResponse.ADAPTER.decode(it.body.bytes()))
            }
        }
    }
}
