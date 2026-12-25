package com.huanchengfly.tieba.post.repository

import com.huanchengfly.tieba.post.models.database.Draft
import com.huanchengfly.tieba.post.toMD5
import com.huanchengfly.tieba.post.ui.page.newthread.NewPoll
import com.huanchengfly.tieba.post.ui.page.newthread.NewScore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.litepal.LitePal

@Serializable
data class NewThreadDraft(
    val title: String = "",
    val text: String = "",
    val poll: NewPoll? = null,
    val score: NewScore? = null,
) {
    val isEmpty: Boolean
        get() = title.isBlank() && text.isBlank() && poll == null && score == null

    fun encode(): String = Json.encodeToString(this)

    companion object {
        fun decode(content: String): NewThreadDraft? =
            runCatching { Json.decodeFromString<NewThreadDraft>(content) }.getOrNull()
    }
}

object NewThreadDraftRepository {
    // One write at a time, so that a late save can not bring back a deleted draft
    @OptIn(ExperimentalCoroutinesApi::class)
    private val dispatcher = Dispatchers.IO.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)

    private fun hash(forumId: Long) = "new_thread_$forumId".toMD5()

    suspend fun load(forumId: Long): NewThreadDraft? = withContext(dispatcher) {
        LitePal.where("hash = ?", hash(forumId))
            .find(Draft::class.java)
            .firstOrNull()
            ?.content
            ?.let { NewThreadDraft.decode(it) }
            ?.takeUnless { it.isEmpty }
    }

    fun save(forumId: Long, draft: NewThreadDraft) {
        if (draft.isEmpty) {
            delete(forumId)
            return
        }
        scope.launch {
            val hash = hash(forumId)
            Draft(hash, draft.encode()).saveOrUpdate("hash = ?", hash)
        }
    }

    fun delete(forumId: Long) {
        scope.launch {
            LitePal.deleteAll(Draft::class.java, "hash = ?", hash(forumId))
        }
    }
}
