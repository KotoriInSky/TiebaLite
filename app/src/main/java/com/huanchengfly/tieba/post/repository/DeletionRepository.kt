package com.huanchengfly.tieba.post.repository

import com.huanchengfly.tieba.post.App
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.api.TiebaApi
import com.huanchengfly.tieba.post.api.retrofit.exception.getErrorMessage
import com.huanchengfly.tieba.post.toastShort
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Hides something as soon as its deletion is requested, and shows it again if that fails.
 *
 * @param scope must outlive the page, as leaving it would otherwise cancel the request
 * @param onResult gets the error, or null after a success
 */
class OptimisticDeletion(
    private val scope: CoroutineScope,
    private val onResult: suspend (error: Throwable?) -> Unit
) {
    private val _hiddenIds = MutableStateFlow(emptySet<Long>())
    private val _deletedIds = MutableStateFlow(emptySet<Long>())

    /** What is deleted or is being deleted. */
    val hiddenIds: StateFlow<Set<Long>> = _hiddenIds.asStateFlow()

    /** What the server has deleted. */
    val deletedIds: StateFlow<Set<Long>> = _deletedIds.asStateFlow()

    fun delete(id: Long, request: suspend () -> Unit) {
        val isRequested = id in _hiddenIds.getAndUpdate { it + id }
        if (isRequested) return
        scope.launch {
            val error = try {
                request()
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                e
            }
            if (error == null) _deletedIds.update { it + id } else _hiddenIds.update { it - id }
            onResult(error)
        }
    }
}

/** Deletes threads and posts. The result is told by one message, wherever the user is by then. */
object DeletionRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val threads = OptimisticDeletion(scope, ::showResult)

    /** Posts and the replies to them, which share their IDs. */
    val posts = OptimisticDeletion(scope, ::showResult)

    fun deleteThread(
        forumId: Long,
        forumName: String,
        threadId: Long,
        isMine: Boolean,
        tbs: String?
    ) = threads.delete(threadId) {
        TiebaApi.getInstance()
            .delThreadFlow(forumId, forumName, threadId, tbs, isMine, false)
            .first()
    }

    fun deletePost(
        forumId: Long,
        forumName: String,
        threadId: Long,
        postId: Long,
        isMine: Boolean,
        tbs: String?
    ) = posts.delete(postId) {
        TiebaApi.getInstance()
            .delPostFlow(forumId, forumName, threadId, postId, tbs, false, isMine)
            .first()
    }

    private suspend fun showResult(error: Throwable?) = withContext(Dispatchers.Main) {
        if (error == null) {
            App.INSTANCE.toastShort(R.string.toast_delete_success)
        } else {
            App.INSTANCE.toastShort(R.string.toast_delete_failure, error.getErrorMessage())
        }
    }
}

/** The list without the items whose ID is in [ids]. */
inline fun <T> ImmutableList<T>.without(ids: Set<Long>, id: (T) -> Long?): ImmutableList<T> =
    if (ids.isEmpty() || none { id(it) in ids }) this
    else filterNot { id(it) in ids }.toImmutableList()
