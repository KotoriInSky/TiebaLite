package com.huanchengfly.tieba.post.repository

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The forums with channels. The server only [listed] a few of them, so the other [followed] ones
 * have to be asked one by one. What they answered is kept for a while.
 */
@Serializable
internal data class ChannelForumIndex(
    val listed: List<ChannelForum> = emptyList(),
    val followed: List<ChannelForum> = emptyList(),
    val checks: Map<Long, Check> = emptyMap(),
) {
    @Serializable
    data class Check(val hasChannels: Boolean, val atMillis: Long)

    val forums: List<ChannelForum>
        get() {
            val listedIds = listed.mapTo(HashSet()) { it.id }
            return listed + followed.filter {
                it.id !in listedIds && checks[it.id]?.hasChannels == true
            }
        }

    /** The forums nobody asked for a while */
    fun unchecked(nowMillis: Long): List<ChannelForum> {
        val listedIds = listed.mapTo(HashSet()) { it.id }
        return followed.filter {
            val age = nowMillis - (checks[it.id]?.atMillis ?: 0)
            it.id !in listedIds && age !in 0..MAX_CHECK_AGE_MILLIS
        }
    }
}

/**
 * Asks the forums that were not checked lately, a few at a time, and calls [save] after each step.
 * A forum that does not answer is asked again next time.
 */
internal suspend fun ChannelForumIndex.checkForums(
    nowMillis: Long,
    hasChannels: suspend (ChannelForum) -> Boolean,
    save: suspend (ChannelForumIndex) -> Unit,
) {
    var index = this
    unchecked(nowMillis).chunked(CHECKS_AT_ONCE).forEach { step ->
        val answers = coroutineScope {
            step.map { forum ->
                async { forum.id to runCatchingExceptions { hasChannels(forum) } }
            }.awaitAll()
        }
        // Without any answer there is most likely no connection
        if (answers.all { it.second.isFailure }) answers.first().second.getOrThrow()
        index = index.copy(
            checks = index.checks + answers.mapNotNull { (id, answer) ->
                answer.getOrNull()?.let { id to ChannelForumIndex.Check(it, nowMillis) }
            }
        )
        save(index)
    }
}

/** Like [runCatching], but a cancelled coroutine ends. */
internal inline fun <T> runCatchingExceptions(action: () -> T): Result<T> = try {
    Result.success(action())
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Result.failure(e)
}

private const val CHECKS_AT_ONCE = 6
private const val MAX_CHECK_AGE_MILLIS = 7 * 24 * 60 * 60 * 1000L

private val json = Json { ignoreUnknownKeys = true }

internal fun decodeChannelForumIndex(encoded: String?): ChannelForumIndex =
    encoded?.let { runCatching { json.decodeFromString<ChannelForumIndex>(it) }.getOrNull() }
        ?: ChannelForumIndex()

internal fun encodeChannelForumIndex(index: ChannelForumIndex): String = json.encodeToString(index)
