package com.huanchengfly.tieba.post.repository

import com.huanchengfly.tieba.post.api.models.protos.pbFloor.PbFloorResponse
import com.huanchengfly.tieba.post.api.models.protos.pbPage.PbPageResponse
import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaApiException
import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaUnknownException
import kotlinx.coroutines.delay

/** Something that was posted. */
sealed interface PostedItem {
    val threadId: Long

    data class Thread(override val threadId: Long) : PostedItem

    data class Floor(override val threadId: Long, val postId: Long) : PostedItem

    /** A reply inside of the floor [postId]. */
    data class SubPost(
        override val threadId: Long,
        val postId: Long,
        val subPostId: Long
    ) : PostedItem
}

/** Looks for posts the way someone without an account sees them. */
internal class GuestView(
    private val page: suspend (threadId: Long, postId: Long) -> PbPageResponse,
    private val floor: suspend (threadId: Long, postId: Long, subPostId: Long) -> PbFloorResponse,
) {
    /** Throws if the server did not give a clear answer: that says nothing about the post. */
    suspend fun canSee(item: PostedItem): Boolean = when (item) {
        is PostedItem.Thread -> {
            val data = nullIfGone { page(item.threadId, 0).data_ ?: throw TiebaUnknownException }
            if (data != null && data.post_list.isEmpty() && data.first_floor_post == null) {
                throw TiebaUnknownException
            }
            data != null
        }

        is PostedItem.Floor -> {
            val data = nullIfGone {
                page(item.threadId, item.postId).data_ ?: throw TiebaUnknownException
            }
            // The thread may leave out a floor for other reasons, so it is asked for by itself too
            data != null && (data.post_list.any { it.id == item.postId } ||
                    findFloor(item.threadId, item.postId)?.post?.id == item.postId)
        }

        is PostedItem.SubPost ->
            findFloor(item.threadId, item.postId, item.subPostId)
                ?.subpost_list.orEmpty()
                .any { it.id == item.subPostId }
    }

    private suspend fun findFloor(threadId: Long, postId: Long, subPostId: Long = 0) =
        nullIfGone { floor(threadId, postId, subPostId).data_ ?: throw TiebaUnknownException }

    private suspend fun <T : Any> nullIfGone(request: suspend () -> T): T? = try {
        request()
    } catch (e: TiebaApiException) {
        if (e.code in GONE_CODES) null else throw e
    }

    private companion object {
        /** 贴子可能已被删除, floor not exist, 该贴已被删除 */
        val GONE_CODES = setOf(4, 29, 350008)
    }
}

/**
 * Checks a new post after each of the [pauses] and returns whether others cannot see it. The
 * servers may need a moment for a new post, so the first answer alone is never a reason to worry.
 */
internal suspend fun isBlockedAfterPosting(
    pauses: List<Long>,
    canOthersSee: suspend () -> Boolean,
): Boolean {
    var hasAnswer = false
    for (pause in pauses) {
        delay(pause)
        val isVisible = runCatchingExceptions { canOthersSee() }.getOrNull() ?: continue
        if (hasAnswer && !isVisible) return true
        hasAnswer = true
    }
    return false
}

/** One line for each item, with the IDs of the thread, the floor and the reply to it. */
internal fun Collection<PostedItem>.encodeItems(): String = joinToString("\n") {
    when (it) {
        is PostedItem.Thread -> "${it.threadId}"
        is PostedItem.Floor -> "${it.threadId},${it.postId}"
        is PostedItem.SubPost -> "${it.threadId},${it.postId},${it.subPostId}"
    }
}

internal fun decodeItems(text: String): Set<PostedItem> = text.lines().mapNotNull { line ->
    val ids = line.split(',').map { it.toLongOrNull() ?: return@mapNotNull null }
    when (ids.size) {
        1 -> PostedItem.Thread(ids[0])
        2 -> PostedItem.Floor(ids[0], ids[1])
        3 -> PostedItem.SubPost(ids[0], ids[1], ids[2])
        else -> null
    }
}.toSet()
