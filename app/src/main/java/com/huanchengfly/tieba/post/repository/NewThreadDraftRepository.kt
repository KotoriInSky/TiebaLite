package com.huanchengfly.tieba.post.repository

import com.huanchengfly.tieba.post.components.video.SelectedVideo
import com.huanchengfly.tieba.post.models.database.Draft
import com.huanchengfly.tieba.post.toMD5
import com.huanchengfly.tieba.post.ui.page.newthread.NewPoll
import com.huanchengfly.tieba.post.ui.page.newthread.NewScore
import com.huanchengfly.tieba.post.ui.page.newthread.SelectedQuestionTag
import com.huanchengfly.tieba.post.ui.page.newthread.SelectedTopic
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
import java.util.UUID

private val draftJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = false
}

@Serializable
data class NewThreadDraft(
    val title: String = "",
    val text: String = "",
    val poll: NewPoll? = null,
    val score: NewScore? = null,
    val topic: SelectedTopic? = null,
    val isHide: Int = 0,
    val isRepostToDynamic: Boolean = false,
    val contentStatement: String = "",
    val isQuestion: Boolean = false,
    val questionTag: SelectedQuestionTag? = null,
    val video: SelectedVideo? = null,
) {
    val isEmpty: Boolean
        get() = title.isBlank() &&
            text.isBlank() &&
            poll == null &&
            score == null &&
            topic == null &&
            isHide == 0 &&
            !isRepostToDynamic &&
            contentStatement.isBlank() &&
            !isQuestion &&
            questionTag == null &&
            video == null

    fun encode(): String = draftJson.encodeToString(this)

    companion object {
        fun decode(content: String): NewThreadDraft? =
            runCatching { draftJson.decodeFromString<NewThreadDraft>(content) }.getOrNull()
    }
}

@Serializable
data class SavedThreadDraft(
    val id: String,
    val forumId: Long,
    val forumName: String,
    val updatedAt: Long,
    val draft: NewThreadDraft,
)

internal fun encodeDraftBox(items: List<SavedThreadDraft>): String =
    draftJson.encodeToString(items)

internal fun decodeDraftBox(content: String): List<SavedThreadDraft> =
    runCatching { draftJson.decodeFromString<List<SavedThreadDraft>>(content) }
        .getOrDefault(emptyList())
        .filterNot { it.draft.isEmpty }
        .sortedByDescending { it.updatedAt }

object NewThreadDraftRepository {
    private const val MAX_SAVED_DRAFTS = 30
    private val DRAFT_BOX_HASH = "new_thread_draft_box_v1".toMD5()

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

    suspend fun listSavedDrafts(forumId: Long? = null): List<SavedThreadDraft> =
        withContext(dispatcher) {
            val all = readDraftBoxInternal()
            if (forumId == null) {
                all
            } else {
                // Current forum drafts first, then drafts from other forums
                val (sameForum, others) = all.partition { it.forumId == forumId }
                sameForum + others
            }
        }

    suspend fun saveToDraftBox(
        forumId: Long,
        forumName: String,
        draft: NewThreadDraft,
        existingId: String? = null,
    ): SavedThreadDraft? = withContext(dispatcher) {
        if (draft.isEmpty) return@withContext null
        val id = existingId?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
        val entry = SavedThreadDraft(
            id = id,
            forumId = forumId,
            forumName = forumName,
            updatedAt = System.currentTimeMillis(),
            draft = draft
        )
        val updated = (listOf(entry) + readDraftBoxInternal().filterNot { it.id == id })
            .take(MAX_SAVED_DRAFTS)
        writeDraftBoxInternal(updated)
        entry
    }

    suspend fun deleteFromDraftBox(id: String): List<SavedThreadDraft> = withContext(dispatcher) {
        val updated = readDraftBoxInternal().filterNot { it.id == id }
        writeDraftBoxInternal(updated)
        updated
    }

    private fun readDraftBoxInternal(): List<SavedThreadDraft> =
        LitePal.where("hash = ?", DRAFT_BOX_HASH)
            .find(Draft::class.java)
            .firstOrNull()
            ?.content
            ?.let(::decodeDraftBox)
            .orEmpty()

    private fun writeDraftBoxInternal(items: List<SavedThreadDraft>) {
        if (items.isEmpty()) {
            LitePal.deleteAll(Draft::class.java, "hash = ?", DRAFT_BOX_HASH)
        } else {
            Draft(DRAFT_BOX_HASH, encodeDraftBox(items))
                .saveOrUpdate("hash = ?", DRAFT_BOX_HASH)
        }
    }
}
