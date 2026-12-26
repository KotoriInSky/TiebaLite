package com.huanchengfly.tieba.post.utils

import com.huanchengfly.tieba.post.api.models.SearchThreadBean
import com.huanchengfly.tieba.post.api.models.protos.RecommendTopicList
import com.huanchengfly.tieba.post.api.models.protos.topicList.NewTopicList
import com.huanchengfly.tieba.post.models.database.Block
import com.huanchengfly.tieba.post.ui.widgets.compose.ranked
import com.huanchengfly.tieba.post.utils.BlockManager.shouldBlock
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class BlockManagerTest {
    @Before
    fun setUp() {
        BlockManager.mutableRules.value = listOf(
            keywords("""["bad","word"]"""),
            Block(
                category = Block.CATEGORY_BLACK_LIST,
                type = Block.TYPE_USER,
                username = "troll",
                uid = "7"
            )
        )
    }

    private fun keywords(json: String) = Block(
        category = Block.CATEGORY_BLACK_LIST,
        type = Block.TYPE_KEYWORD,
        keywords = json
    )

    private fun allow(uid: Long, name: String) {
        BlockManager.mutableRules.value += Block(
            category = Block.CATEGORY_WHITE_LIST,
            type = Block.TYPE_USER,
            username = name,
            uid = uid.toString()
        )
    }

    @After
    fun tearDown() {
        BlockManager.mutableRules.value = emptyList()
    }

    private fun user(id: String = "1", name: String? = "someone") =
        SearchThreadBean.UserInfoBean(userName = name, showNickname = null, userId = id, portrait = null)

    private fun result(
        title: String = "title",
        content: String = "content",
        user: SearchThreadBean.UserInfoBean = user(),
        mainPost: SearchThreadBean.MainPost? = null,
        postInfo: SearchThreadBean.PostInfo? = null,
    ) = SearchThreadBean.ThreadInfoBean(
        tid = "1", pid = "1", title = title, content = content, time = "0", modifiedTime = 0,
        postNum = "0", likeNum = "0", shareNum = "0", forumId = "1", forumName = "forum",
        user = user, type = 0, forumInfo = SearchThreadBean.ForumInfo("forum", ""),
        mainPost = mainPost, postInfo = postInfo
    )

    private fun mainPost(title: String = "title", user: SearchThreadBean.UserInfoBean = user()) =
        SearchThreadBean.MainPost(title, "content", 1, user, "0", "0", "0")

    @Test
    fun `search results are blocked by their own text and author`() {
        assertFalse(result().shouldBlock())
        assertTrue(result(title = "a bad word").shouldBlock())
        assertTrue(result(content = "word, bad").shouldBlock())
        assertFalse(result(title = "bad", content = "word").shouldBlock())
        assertTrue(result(user = user(id = "7")).shouldBlock())
        // Sorted oldest first, the id is missing
        assertTrue(result(user = user(id = "0", name = "troll")).shouldBlock())
        assertFalse(result(user = user(id = "0", name = null)).shouldBlock())
    }

    @Test
    fun `search results are blocked by what they quote`() {
        assertFalse(result(mainPost = mainPost()).shouldBlock())
        assertTrue(result(mainPost = mainPost(title = "bad word")).shouldBlock())
        assertTrue(result(mainPost = mainPost(user = user(id = "7"))).shouldBlock())
        val floor = SearchThreadBean.PostInfo(1, 1, "", "content", user())
        assertFalse(result(postInfo = floor).shouldBlock())
        assertTrue(result(postInfo = floor.copy(content = "bad word")).shouldBlock())
        assertTrue(result(postInfo = floor.copy(user = user(id = "7"))).shouldBlock())
    }

    @Test
    fun `a rule without keywords blocks nothing`() {
        BlockManager.mutableRules.value = listOf(keywords("""[""]"""), keywords("[]"))
        assertFalse(BlockManager.shouldBlock("anything"))
        assertFalse(BlockManager.shouldBlock(""))
        // Saved by earlier versions for a space at the end
        BlockManager.mutableRules.value = listOf(keywords("""["bad",""]"""))
        assertTrue(BlockManager.shouldBlock("a bad word"))
        assertFalse(BlockManager.shouldBlock("a word"))
    }

    @Test
    fun `keywords are what is between spaces`() {
        assertEquals(emptyList<String>(), BlockManager.parseKeywords(""))
        assertEquals(emptyList<String>(), BlockManager.parseKeywords("  \u3000"))
        assertEquals(listOf("a", "b"), BlockManager.parseKeywords(" a  b\u3000a "))
    }

    @Test
    fun `nothing by a user on the white list is blocked`() {
        assertTrue(BlockManager.shouldBlock(1, "friend", "a bad word"))
        allow(1, "friend")
        assertFalse(BlockManager.shouldBlock(1, "friend", "a bad word"))
        assertFalse(BlockManager.shouldBlock(0, "friend", "a bad word"))
        assertTrue(BlockManager.shouldBlock(2, "someone", "a bad word"))
        // Without a name or ID it is nobody
        assertTrue(BlockManager.shouldBlock(0, null, "a bad word"))
    }

    @Test
    fun `what a user on the white list quotes is still judged by its own author`() {
        allow(1, "friend")
        val friend = user(id = "1", name = "friend")
        assertFalse(result(title = "bad word", user = friend).shouldBlock())
        val quote = mainPost(user = user(id = "7"))
        assertTrue(result(user = friend, mainPost = quote).shouldBlock())
    }

    @Test
    fun `the white list has priority for a user on both lists`() {
        assertEquals(Block.CATEGORY_BLACK_LIST, categoryOf(7, "troll"))
        assertTrue(BlockManager.shouldBlock(7, "troll"))
        allow(7, "troll")
        assertEquals(Block.CATEGORY_WHITE_LIST, categoryOf(7, "troll"))
        assertFalse(BlockManager.shouldBlock(7, "troll"))
        assertEquals(null, categoryOf(8, "someone"))
    }

    private fun categoryOf(uid: Long, name: String) =
        BlockManager.run { rules.value.categoryOf(uid, name) }

    @Test
    fun `topics are blocked by their text`() {
        assertTrue(RecommendTopicList(topicName = "bad word").shouldBlock())
        assertFalse(RecommendTopicList(topicName = "bad").shouldBlock())
        assertTrue(NewTopicList(topic_name = "topic", topic_desc = "bad word").shouldBlock())
        assertFalse(NewTopicList(topic_name = "topic").shouldBlock())
    }

    @Test
    fun `hidden entries leave the ranks of the others alone`() {
        val items = listOf("a", "x", "b")
        assertEquals(
            listOf(0 to "a", 2 to "b"),
            items.ranked(hideBlocked = true) { it == "x" }.map { it.index to it.item }
        )
        assertEquals(
            listOf(false, true, false),
            items.ranked(hideBlocked = false) { it == "x" }.map { it.blocked }
        )
    }
}
