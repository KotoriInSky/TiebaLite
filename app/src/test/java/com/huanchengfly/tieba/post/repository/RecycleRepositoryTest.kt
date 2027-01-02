package com.huanchengfly.tieba.post.repository

import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaApiException
import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaNotLoggedInException
import com.huanchengfly.tieba.post.api.retrofit.interceptors.AddWebCookieInterceptor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class RecycleRepositoryTest {

    @Test
    fun `buildWebCookie fills missing BDUSS and STOKEN without duplicating existing entries`() {
        assertEquals(
            "BDUSS=abc; STOKEN=def",
            AddWebCookieInterceptor.buildWebCookie(rawCookie = "", bduss = "abc", sToken = "def")
        )
        assertEquals(
            "BAIDUID=123; BDUSS=orig; STOKEN=def",
            AddWebCookieInterceptor.buildWebCookie(
                rawCookie = "BAIDUID=123; BDUSS=orig",
                bduss = "abc",
                sToken = "def",
            )
        )
        assertEquals(
            "BDUSS=orig; STOKEN=orig_s",
            AddWebCookieInterceptor.buildWebCookie(
                rawCookie = "BDUSS=orig; STOKEN=orig_s;",
                bduss = "abc",
                sToken = "def",
            )
        )
    }

    @Test
    fun `parsePersonalRecyclePage decodes HTML entities and flags disabled statuses`() {
        val sample = """
            {
              "mobile_left_cnt": 2,
              "systemPosts": {
                "userthreadinfo": {
                  "data": [
                    {
                      "thread_id": "9001",
                      "post_id": "0",
                      "post_type": 1,
                      "title": "测试 &quot;标题&quot; &#65;",
                      "content": "",
                      "forum_id": "101",
                      "forum_name": "测试",
                      "delete_time": "2026-12-30 12:00:00",
                      "new_sys_del_reason": "疑似包含敏感词",
                      "appeal_times": "1",
                      "apply_status_name": "申请恢复",
                      "post_tag": "1"
                    },
                    {
                      "thread_id": "9002",
                      "post_id": "555",
                      "post_type": 2,
                      "title": "原贴标题",
                      "content": "回复 &lt;正文&gt;",
                      "forum_id": "102",
                      "forum_name": "安卓",
                      "delete_time": "2026-12-29 08:30:00",
                      "new_sys_del_reason": "",
                      "appeal_times": 0,
                      "apply_status_name": "审核中",
                      "post_tag": "1"
                    }
                  ]
                }
              }
            }
        """.trimIndent()

        val page = RecycleRepository.parsePersonalRecyclePage(
            raw = sample,
            category = PersonalRecycleCategory.SYSTEM,
            pageSize = 2,
        )
        assertEquals(2, page.mobileLeftCount)
        assertTrue(page.hasMore)
        assertEquals(2, page.items.size)

        val first = page.items[0]
        assertTrue(first.isThread)
        assertEquals("测试 \"标题\" A", first.title)
        assertEquals("疑似包含敏感词", first.deleteReason)
        assertEquals(1, first.appealTimes)
        assertFalse(first.isActionDisabled)
        assertTrue(first.canAppealOrRestore)

        val second = page.items[1]
        assertFalse(second.isThread)
        assertEquals("回复 <正文>", second.content)
        assertTrue(second.isActionDisabled)
    }

    @Test
    fun `parsePersonalUnreadCounts and parsePersonalMemberVip and parseCheckPhoneResult work`() {
        val unread = RecycleRepository.parsePersonalUnreadCounts(
            """{"data":{"ret":{"system":3,"bawu":1,"louzhu":0,"self":0}}}"""
        )
        assertEquals(3, unread[PersonalRecycleCategory.SYSTEM])
        assertEquals(1, unread[PersonalRecycleCategory.BAWU])
        assertEquals(0, unread[PersonalRecycleCategory.SELF])

        assertTrue(RecycleRepository.parsePersonalMemberVip("""{"memType":2,"left":5}"""))
        assertFalse(RecycleRepository.parsePersonalMemberVip("""{"memType":2,"left":0}"""))
        assertFalse(RecycleRepository.parsePersonalMemberVip("""{"memType":1,"left":5}"""))

        val quick = RecycleRepository.parseCheckPhoneResult(
            """{"data":"{\"errno\":0,\"mobile_left_cnt\":3}"}"""
        )
        assertTrue(quick.canQuickRestore)
        assertEquals(3, quick.mobileLeftCount)

        val unavailable = RecycleRepository.parseCheckPhoneResult(
            """{"data":"{\"errno\":22001,\"mobile_left_cnt\":0}"}"""
        )
        assertFalse(unavailable.canQuickRestore)
    }

    @Test
    fun `parseForumRecoverList handles thread, post, comment and PHP empty arrays`() {
        val sample = """
            {
              "no": 0,
              "error": "",
              "data": {
                "thread_list": [
                  {
                    "thread_info": {
                      "tid": "1001",
                      "title": "被删主题贴",
                      "abstract": "主题内容摘要",
                      "portrait": "tb.1.aaa?t=1700000000",
                      "user_name": "alice",
                      "user_nickname": "爱丽丝"
                    },
                    "post_info": [],
                    "sub_post_info": null,
                    "op_info": { "name": "吧务甲", "time": 1700000100 },
                    "is_frs_mask": 1
                  },
                  {
                    "thread_info": {
                      "tid": "1002",
                      "title": "原贴2",
                      "abstract": "原贴摘要",
                      "portrait": "tb.1.bbb",
                      "user_name": "bob",
                      "user_nickname": ""
                    },
                    "post_info": {
                      "pid": "2001",
                      "abstract": "二楼回复",
                      "portrait": "tb.1.ccc",
                      "user_name": "carol",
                      "user_nickname": "卡罗尔"
                    },
                    "sub_post_info": {
                      "pid": "3001",
                      "abstract": "楼中楼回复内容",
                      "portrait": "tb.1.ddd",
                      "user_name": "dave",
                      "user_nickname": "戴夫"
                    },
                    "op_info": { "name": "吧务乙", "time": "1700000200" },
                    "is_frs_mask": "0"
                  }
                ],
                "page": { "rn": 20, "pn": 1, "has_more": 1 }
              }
            }
        """.trimIndent()

        val result = RecycleRepository.parseForumRecoverList(sample)
        assertEquals(1, result.currentPage)
        assertEquals(20, result.pageSize)
        assertTrue(result.hasMore)
        assertEquals(2, result.items.size)

        val threadItem = result.items[0]
        assertEquals(ForumRecoverContentType.THREAD, threadItem.contentType)
        assertEquals(1001L, threadItem.threadId)
        assertEquals(0L, threadItem.postId)
        assertTrue(threadItem.isHide)
        assertEquals(0, threadItem.typeParam)
        assertEquals(1, threadItem.isFrsMaskParam)
        assertEquals("tb.1.aaa", threadItem.user.portrait)
        assertEquals("爱丽丝", threadItem.user.displayName)
        assertNull(threadItem.parentPost)

        val commentItem = result.items[1]
        assertEquals(ForumRecoverContentType.COMMENT, commentItem.contentType)
        assertEquals(3001L, commentItem.postId)
        assertFalse(commentItem.isHide)
        assertEquals(1, commentItem.typeParam)
        assertEquals(0, commentItem.isFrsMaskParam)
        assertEquals("楼中楼回复内容", commentItem.abstractText)
        assertNotNull(commentItem.parentPost)
        assertEquals("二楼回复", commentItem.parentPost?.abstractText)
    }

    @Test
    fun `parseForumRecoverDetail extracts text fragments, images and throws on error`() {
        val sample = """
            {
              "no": 0,
              "error": "",
              "data": {
                "thread_info": {
                  "title": "完整标题",
                  "thread_id": 888,
                  "post_id": 999,
                  "content_detail": [
                    {"type": 1, "value": "第一段"},
                    {"type": 3, "value": "ignored"},
                    {"type": 1, "value": "\n第二段"}
                  ],
                  "all_pics": [
                    {"url": "https://imgsa.baidu.com/pic1.jpg", "width": 720, "height": 960}
                  ]
                },
                "user_info": {
                  "portrait": "tb.1.xyz?t=123",
                  "user_name": "u1",
                  "show_nickname": "昵称1"
                }
              }
            }
        """.trimIndent()

        val detail = RecycleRepository.parseForumRecoverDetail(sample)
        assertEquals(888L, detail.threadId)
        assertEquals(999L, detail.postId)
        assertEquals("完整标题", detail.title)
        assertEquals("第一段\n第二段", detail.contentText)
        assertEquals(1, detail.images.size)
        assertEquals("tb.1.xyz", detail.user.portrait)

        assertThrows(TiebaNotLoggedInException::class.java) {
            RecycleRepository.parseForumRecoverList("""{"no":110000,"error":"user not login"}""")
        }
        assertThrows(TiebaApiException::class.java) {
            RecycleRepository.verifyNoError("""{"no":220034,"error":"无吧务权限"}""", "失败")
        }
    }
}
