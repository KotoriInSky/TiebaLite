package com.huanchengfly.tieba.post.utils

import androidx.annotation.VisibleForTesting
import com.huanchengfly.tieba.post.api.models.MessageListBean
import com.huanchengfly.tieba.post.api.models.SearchThreadBean
import com.huanchengfly.tieba.post.api.models.protos.Post
import com.huanchengfly.tieba.post.api.models.protos.RecommendTopicList
import com.huanchengfly.tieba.post.api.models.protos.SubPostList
import com.huanchengfly.tieba.post.api.models.protos.ThreadInfo
import com.huanchengfly.tieba.post.api.models.protos.abstractText
import com.huanchengfly.tieba.post.api.models.protos.plainText
import com.huanchengfly.tieba.post.api.models.protos.resolvedAuthorId
import com.huanchengfly.tieba.post.api.models.protos.topicList.NewTopicList
import com.huanchengfly.tieba.post.models.database.Block
import com.huanchengfly.tieba.post.models.database.Block.Companion.getKeywords
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.litepal.LitePal
import org.litepal.extension.delete
import org.litepal.extension.findAllAsync

object BlockManager {
    @VisibleForTesting
    internal val mutableRules = MutableStateFlow(emptyList<Block>())

    /** Everything on both lists. */
    val rules: StateFlow<List<Block>> = mutableRules.asStateFlow()

    val blackList: List<Block>
        get() = rules.value.filter { it.category == Block.CATEGORY_BLACK_LIST }

    val whiteList: List<Block>
        get() = rules.value.filter { it.category == Block.CATEGORY_WHITE_LIST }

    fun addBlock(block: Block) {
        check(block.save()) { "Could not save the rule" }
        mutableRules.update { it + block }
    }

    fun removeBlock(id: Long) {
        LitePal.delete<Block>(id)
        mutableRules.update { rules -> rules.filterNot { it.id == id } }
    }

    /**
     * Moves the user to the list called [category], or off both lists if it is null.
     * Writes to the database.
     */
    fun setUserCategory(userId: Long, userName: String?, category: Int?) {
        val (kept, outdated) = rules.value
            .filter { it.matchesUser(userId, userName) }
            .partition { it.category == category }
        if (category != null && kept.isEmpty()) {
            addBlock(
                Block(
                    category = category,
                    type = Block.TYPE_USER,
                    username = userName,
                    uid = userId.toString()
                )
            )
        }
        // One entry is enough, but earlier versions could add the same user again and again
        (outdated + kept.drop(1)).forEach { removeBlock(it.id) }
    }

    fun init() {
        LitePal.findAllAsync<Block>().listen { blocks ->
            mutableRules.update { blocks + it }
        }
    }

    /** The keywords in what the user typed. */
    fun parseKeywords(text: String): List<String> =
        text.split(Regex("""[\s\u3000]+""")).filter { it.isNotEmpty() }.distinct()

    /** The list the user is on, or null. The white list has priority, as it does for blocking. */
    fun List<Block>.categoryOf(userId: Long, userName: String?): Int? =
        filter { it.matchesUser(userId, userName) }.maxOfOrNull { it.category }

    fun shouldBlock(content: String): Boolean =
        blackList.any { it.matchesText(content) } && whiteList.none { it.matchesText(content) }

    fun shouldBlock(userId: Long = 0L, userName: String? = null): Boolean =
        rules.value.categoryOf(userId, userName) == Block.CATEGORY_BLACK_LIST

    /** Whether to block these [texts] by the user. Nothing by a user on the white list is. */
    fun shouldBlock(userId: Long, userName: String?, vararg texts: String): Boolean =
        when (rules.value.categoryOf(userId, userName)) {
            Block.CATEGORY_BLACK_LIST -> true
            Block.CATEGORY_WHITE_LIST -> false
            else -> texts.any { shouldBlock(it) }
        }

    // A rule without keywords must not match, otherwise it would hide everything.
    private fun Block.matchesText(content: String): Boolean {
        if (type != Block.TYPE_KEYWORD) return false
        val keywords = getKeywords().filter { it.isNotBlank() }
        return keywords.isNotEmpty() && keywords.all { it in content }
    }

    // A missing id (0) or blank name must never match, otherwise one rule saved without a name
    // would hide every user whose name the server left empty.
    private fun Block.matchesUser(userId: Long, userName: String?): Boolean =
        type == Block.TYPE_USER && (
                (userId != 0L && uid == userId.toString()) ||
                        (!userName.isNullOrBlank() && username == userName)
                )

    fun ThreadInfo.shouldBlock(): Boolean =
        shouldBlock(authorId, author?.name, title, abstractText)

    fun Post.shouldBlock(): Boolean =
        shouldBlock(resolvedAuthorId, author?.name, content.plainText)

    fun SubPostList.shouldBlock(): Boolean =
        shouldBlock(resolvedAuthorId, author?.name, content.plainText)

    /** Everything a search result shows, so also the thread or the floor it answers. */
    fun SearchThreadBean.ThreadInfoBean.shouldBlock(): Boolean =
        user.shouldBlock(title, content) ||
                mainPost?.run { user.shouldBlock(title, content) } == true ||
                postInfo?.run { user.shouldBlock(content) } == true

    private fun SearchThreadBean.UserInfoBean.shouldBlock(vararg texts: String): Boolean =
        shouldBlock(userId.toLongOrNull() ?: 0L, userName, *texts)

    fun RecommendTopicList.shouldBlock(): Boolean = shouldBlock(topicName)

    fun NewTopicList.shouldBlock(): Boolean = shouldBlock(topic_name) || shouldBlock(topic_desc)

    fun MessageListBean.MessageInfoBean.shouldBlock(): Boolean =
        shouldBlock(replyer?.id?.toLongOrNull() ?: 0L, replyer?.name, content.orEmpty())
}
