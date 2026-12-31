package com.huanchengfly.tieba.post.ui.page.subposts

import com.huanchengfly.tieba.post.api.models.protos.PbContent
import com.huanchengfly.tieba.post.api.models.protos.SubPostList
import com.huanchengfly.tieba.post.api.models.protos.User
import com.huanchengfly.tieba.post.arch.wrapImmutable
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubPostTreeTest {
    private fun subPost(
        id: Long,
        authorId: Long,
        authorName: String,
        time: Int = id.toInt(),
        content: List<PbContent> = listOf(PbContent(type = 0, text = "text-$id")),
    ): SubPostItemData = SubPostItemData(
        subPost = SubPostList(
            id = id,
            author_id = authorId,
            time = time,
            author = User(id = authorId, name = authorName, nameShow = authorName),
            content = content,
        ).wrapImmutable(),
        subPostContentRenders = persistentListOf(),
        blocked = false,
    )

    private fun replyContent(targetUid: Long, targetName: String, body: String = "hello"): List<PbContent> = listOf(
        PbContent(type = 0, text = "回复 "),
        PbContent(type = 4, uid = targetUid, text = targetName),
        PbContent(type = 0, text = " :$body"),
    )

    @Test
    fun `extractReplyTarget parses standard protobuf mention prefix`() {
        val target = extractReplyTarget(replyContent(200L, "Alice", "agree"))
        assertEquals(SubPostReplyTarget(uid = 200L, name = "Alice"), target)
    }

    @Test
    fun `extractReplyTarget parses legacy plain text prefix`() {
        val target = extractReplyTarget(listOf(PbContent(type = 0, text = "回复 Bob：同意")))
        assertEquals(SubPostReplyTarget(uid = null, name = "Bob"), target)
    }

    @Test
    fun `extractReplyTarget ignores normal sentence starting with reply word`() {
        val target = extractReplyTarget(listOf(PbContent(type = 0, text = "回复一下楼主的问题")))
        assertNull(target)
    }

    @Test
    fun `stripLeadingReplyPrefix strips standard protobuf mention prefix`() {
        val stripped = stripLeadingReplyPrefix(replyContent(200L, "Alice", " 确实如此"))
        assertEquals(1, stripped.size)
        assertEquals(0, stripped[0].type)
        assertEquals("确实如此", stripped[0].text)
    }

    @Test
    fun `stripLeadingReplyPrefix preserves emoticon after empty colon fragment`() {
        val raw = listOf(
            PbContent(type = 0, text = "回复 "),
            PbContent(type = 4, uid = 200L, text = "Alice"),
            PbContent(type = 0, text = " : "),
            PbContent(type = 2, text = "image_emoticon25", c = "滑稽"),
        )
        val stripped = stripLeadingReplyPrefix(raw)
        assertEquals(1, stripped.size)
        assertEquals(2, stripped[0].type)
        assertEquals("滑稽", stripped[0].c)
    }

    @Test
    fun `stripLeadingReplyPrefix strips legacy plain text prefix`() {
        val stripped = stripLeadingReplyPrefix(listOf(PbContent(type = 0, text = "回复 Bob： 同意")))
        assertEquals(1, stripped.size)
        assertEquals("同意", stripped[0].text)
    }

    @Test
    fun `stripLeadingReplyPrefix falls back when stripping leaves no visible content`() {
        val raw = listOf(
            PbContent(type = 0, text = "回复 "),
            PbContent(type = 4, uid = 200L, text = "Alice"),
            PbContent(type = 0, text = " :   "),
        )
        assertEquals(raw, stripLeadingReplyPrefix(raw))
    }

    @Test
    fun `stripLeadingReplyPrefix leaves normal sentence untouched`() {
        val raw = listOf(PbContent(type = 0, text = "回复一下楼主的问题"))
        assertEquals(raw, stripLeadingReplyPrefix(raw))
    }

    @Test
    fun `buildSubPostTree nests linear and branching replies in DFS order with parent names`() {
        val items = listOf(
            subPost(id = 1, authorId = 10, authorName = "Alice"),
            subPost(id = 2, authorId = 20, authorName = "Bob", content = replyContent(10, "Alice")),
            subPost(id = 3, authorId = 30, authorName = "Carol"),
            subPost(id = 4, authorId = 40, authorName = "Dave", content = replyContent(20, "Bob")),
            subPost(id = 5, authorId = 50, authorName = "Eve", content = replyContent(10, "Alice")),
        )

        val tree = buildSubPostTree(items)

        assertEquals(listOf(1L, 2L, 4L, 5L, 3L), tree.map { it.item.id })
        assertEquals(listOf(0, 1, 2, 1, 0), tree.map { it.depth })
        assertEquals(listOf(null, "Alice", "Bob", "Alice", null), tree.map { it.parentAuthorName })
        assertEquals(3, tree[0].descendantCount)
        assertTrue(tree[0].hasChildren)
        assertEquals(1, tree[1].descendantCount)
        assertFalse(tree[4].hasChildren)
    }

    @Test
    fun `groupSubPostClusters groups root comments with their nested DFS replies`() {
        val items = listOf(
            subPost(id = 1, authorId = 10, authorName = "Alice"),
            subPost(id = 2, authorId = 20, authorName = "Bob", content = replyContent(10, "Alice")),
            subPost(id = 3, authorId = 30, authorName = "Carol"),
            subPost(id = 4, authorId = 40, authorName = "Dave", content = replyContent(20, "Bob")),
            subPost(id = 5, authorId = 50, authorName = "Eve", content = replyContent(10, "Alice")),
        )

        val clusters = groupSubPostClusters(buildSubPostTree(items))

        assertEquals(2, clusters.size)
        assertEquals(1L, clusters[0].root.item.id)
        assertEquals(listOf(2L, 4L, 5L), clusters[0].replies.map { it.item.id })
        assertEquals(3L, clusters[1].root.item.id)
        assertTrue(clusters[1].replies.isEmpty())
    }

    @Test
    fun `buildSubPostTree prefers active ping-pong branch when target posted multiple times`() {
        val items = listOf(
            subPost(id = 1, authorId = 10, authorName = "Alice"),
            subPost(id = 2, authorId = 20, authorName = "Bob", content = replyContent(10, "Alice")),
            subPost(id = 3, authorId = 10, authorName = "Alice", content = replyContent(20, "Bob")),
            // Alice starts an unrelated top-level comment afterwards
            subPost(id = 4, authorId = 10, authorName = "Alice"),
            // Bob replies to Alice: should stay in the active Bob<->Alice branch (#3), not #4
            subPost(id = 5, authorId = 20, authorName = "Bob", content = replyContent(10, "Alice")),
        )

        val tree = buildSubPostTree(items)
        val node5 = tree.first { it.item.id == 5L }
        assertEquals(3L, node5.parentId)
        assertEquals("Alice", node5.parentAuthorName)
        assertEquals(3, node5.depth)
    }

    @Test
    fun `buildSubPostTree handles out-of-order pending reply and orphan cross-page replies`() {
        val items = listOf(
            // Pending reply from LoadMyReply placed at index 0 with larger timestamp/id
            subPost(id = 9, authorId = 30, authorName = "Carol", time = 90, content = replyContent(10, "Alice")),
            subPost(id = 1, authorId = 10, authorName = "Alice", time = 10),
            // Orphan reply targeting user 999 not loaded on this page
            subPost(id = 2, authorId = 20, authorName = "Bob", time = 20, content = replyContent(999, "Ghost")),
        )

        val tree = buildSubPostTree(items)

        assertEquals(listOf(1L, 9L, 2L), tree.map { it.item.id })
        assertEquals(listOf(0, 1, 0), tree.map { it.depth })
        assertNull(tree.first { it.item.id == 2L }.parentId)
    }

    @Test
    fun `flattenVisibleTree and expandAncestorsFor hide and reveal collapsed subtrees`() {
        val items = listOf(
            subPost(id = 1, authorId = 10, authorName = "Alice"),
            subPost(id = 2, authorId = 20, authorName = "Bob", content = replyContent(10, "Alice")),
            subPost(id = 3, authorId = 30, authorName = "Carol", content = replyContent(20, "Bob")),
            subPost(id = 4, authorId = 40, authorName = "Dave"),
        )
        val tree = buildSubPostTree(items)

        val collapsed = setOf(1L)
        assertEquals(listOf(1L, 4L), flattenVisibleTree(tree, collapsed).map { it.item.id })

        val expanded = expandAncestorsFor(tree, targetId = 3L, collapsedIds = collapsed)
        assertTrue(expanded.isEmpty())
        assertEquals(listOf(1L, 2L, 3L, 4L), flattenVisibleTree(tree, expanded).map { it.item.id })
    }
}
