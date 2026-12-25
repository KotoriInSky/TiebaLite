package com.huanchengfly.tieba.post.ui.page.main.notifications.list

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.huanchengfly.tieba.post.api.TiebaApi
import com.huanchengfly.tieba.post.api.models.protos.Agree
import com.huanchengfly.tieba.post.api.models.protos.abstractText
import com.huanchengfly.tieba.post.api.models.protos.agreeMe.AgreeMeResponseData
import com.huanchengfly.tieba.post.api.models.protos.agreeMe.AgreeRecord
import com.huanchengfly.tieba.post.api.models.protos.plainText
import com.huanchengfly.tieba.post.api.retrofit.exception.getErrorMessage
import com.huanchengfly.tieba.post.repository.runCatchingExceptions
import com.huanchengfly.tieba.post.utils.BlockManager
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** The likes the user received. They are paged by record ID, unlike the other notifications. */
@Stable
class AgreeMeListViewModel : ViewModel() {
    var state by mutableStateOf(AgreeMeListUiState())
        private set

    private var loadJob: Job? = null
    private val requestedTotals = HashSet<String>()
    private val failedTotals = HashSet<String>()
    private val totalRequests = Semaphore(TOTALS_AT_ONCE)

    // Only a little at first, because the messages page creates this before anyone looks at the likes
    init {
        refresh(pages = PAGES_IN_ADVANCE)
    }

    fun refresh(pages: Int = PAGES_AT_ONCE) {
        loadJob?.cancel()
        requestedTotals -= failedTotals
        failedTotals.clear()
        state = state.copy(
            isRefreshing = true, isLoadingMore = false, errorMessage = null, pagesInARow = 0
        )
        loadJob = viewModelScope.launch { load(firstId = 0, pages) }
    }

    fun loadMore() {
        if (state.isRefreshing || state.isLoadingMore || !state.hasMore) return
        state = state.copy(
            isLoadingMore = true,
            errorMessage = null,
            // The user asked for more after the list had stopped by itself
            pagesInARow = if (state.loadsByItself) state.pagesInARow else 0
        )
        loadJob = viewModelScope.launch { load(firstId = state.lastId, PAGES_AT_ONCE) }
    }

    /** Several pages, because the likes of one page can all belong to the same few cards. */
    private suspend fun load(firstId: Long, pages: Int) {
        runCatchingExceptions {
            var id = firstId
            for (count in 1..pages) {
                if (count > 1) delay(PAUSE_MILLIS)
                val page = TiebaApi.getInstance().agreeMeFlow(id).first().data_ ?: AgreeMeResponseData()
                state = state.withPage(id, page)
                loadTotals(firstCard = 0)
                // After a refresh the older likes can still be there
                val keptOlder = id == 0L && state.items.size > page.agree_list.size
                if (keptOlder || !state.hasMore) break
                state = state.copy(isRefreshing = false, isLoadingMore = true)
                id = state.lastId
            }
        }.onFailure { state = state.copy(errorMessage = it.getErrorMessage()) }
        state = state.copy(isRefreshing = false, isLoadingMore = false)
    }

    /** For the card at this position and the ones after it, so they are there before the user is. */
    fun loadTotals(firstCard: Int) {
        state.groups.drop(firstCard).take(TOTALS_IN_ADVANCE)
            .filterNot { it.blocked }
            .forEach(::loadTotal)
    }

    /** Asks how many likes there really are. A new like in the [group] makes it ask again. */
    private fun loadTotal(group: AgreeMeGroup) {
        val request = "${group.key}/${group.latest.id}"
        if (group.latest.threadId == 0L || !requestedTotals.add(request)) return
        viewModelScope.launch {
            val total = totalRequests.withPermit {
                runCatchingExceptions { group.latest.fetchTotal() }.getOrNull()
            }
            if (total != null) {
                state = state.withTotal(group.key, total)
            } else {
                // Most likely deleted, so the next try is after a refresh
                failedTotals += request
            }
        }
    }

    private companion object {
        const val PAGES_IN_ADVANCE = 3
        const val PAGES_AT_ONCE = 10
        const val TOTALS_IN_ADVANCE = 8
        const val PAUSE_MILLIS = 300L
        const val TOTALS_AT_ONCE = 3
    }
}

/** The number the page of the thread, floor or reply shows, or null without one. */
private suspend fun AgreeMeItem.fetchTotal(): Int? {
    val api = TiebaApi.getInstance()
    val agree = when (target) {
        AgreeTarget.Thread -> api.pbPageFlow(threadId).first().data_?.thread?.agree
        AgreeTarget.Post -> api.pbPageFlow(threadId, postId = postId).first().data_?.let { page ->
            (page.post_list + listOfNotNull(page.first_floor_post)).find { it.id == postId }?.agree
        }

        AgreeTarget.SubPost -> api.pbFloorFlow(threadId, postId = 0, subPostId = postId).first()
            .data_?.subpost_list?.find { it.id == postId }?.agree
    }
    return agree?.total?.takeIf { it > 0 }
}

private val Agree.total: Int
    get() = (if (diffAgreeNum > 0) diffAgreeNum else agreeNum).toInt()

@Immutable
data class AgreeMeListUiState(
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val items: ImmutableList<AgreeMeItem> = persistentListOf(),
    /** The [items] by what was liked */
    val groups: ImmutableList<AgreeMeGroup> = persistentListOf(),
    /** What the server says about the number of likes, by the key of the group */
    val totals: ImmutableMap<String, Int> = persistentMapOf(),
    val lastId: Long = 0,
    val hasMore: Boolean = false,
    val errorMessage: String? = null,
    /** Loaded since the user last asked for it */
    val pagesInARow: Int = 0,
) {
    /** False if the user has to pull for more. */
    val loadsByItself: Boolean get() = errorMessage == null && pagesInARow < MAX_PAGES_IN_A_ROW
}

/** Nobody looks through that many, so don't bother the server forever */
private const val MAX_PAGES_IN_A_ROW = 50

internal fun AgreeMeListUiState.withTotal(key: String, total: Int): AgreeMeListUiState {
    val newTotals = (totals + (key to total)).toImmutableMap()
    return copy(totals = newTotals, groups = items.grouped(newTotals).toImmutableList())
}

internal fun AgreeMeListUiState.withPage(
    requestedId: Long,
    page: AgreeMeResponseData,
    isBlocked: (AgreeMeItem) -> Boolean = AgreeMeItem::matchesBlockList,
): AgreeMeListUiState {
    val newItems = page.agree_list.map { it.toItem() }.map { it.copy(blocked = isBlocked(it)) }
    val pageLastId = page.agree_list.lastOrNull()?.id ?: requestedId
    // A refresh only has to replace the latest likes if there is no gap to the ones after them
    val newIds = newItems.mapTo(HashSet()) { it.id }
    val keepsOlder = requestedId == 0L && page.has_more == 1 && items.any { it.id in newIds }
    val allItems = when {
        requestedId != 0L -> items + newItems
        keepsOlder -> newItems + items.filter { it.id < pageLastId }
        else -> newItems
    }.distinctBy { it.id }.toImmutableList()
    val hasOlder = keepsOlder && lastId < pageLastId
    return copy(
        items = allItems,
        groups = allItems.grouped(totals).toImmutableList(),
        lastId = if (hasOlder) lastId else pageLastId,
        // The same ID again would load the same page forever
        hasMore = if (hasOlder) hasMore else page.has_more == 1 && pageLastId != requestedId,
        pagesInARow = pagesInARow + 1
    )
}

enum class AgreeTarget { Thread, Post, SubPost }

@Immutable
data class AgreeMeItem(
    val id: Long,
    val target: AgreeTarget,
    val threadId: Long,
    /** The liked floor or reply, or 0 for a thread. */
    val postId: Long,
    val userId: Long,
    val userName: String,
    val portrait: String,
    val timeSeconds: Long,
    val quote: String,
    /** All likes of the target as far as the server says so, or 0 */
    val totalAgrees: Int = 0,
    val blocked: Boolean = false,
    /** The user name of the Baidu account, [userName] is the nickname if there is one. */
    val accountName: String = "",
)

/** Everyone who liked the same thing, the latest first. Contains at least one like. */
@Immutable
data class AgreeMeGroup(
    val key: String,
    val likes: ImmutableList<AgreeMeItem>,
    /** Includes likes that are not loaded yet */
    val total: Int,
    /** True if there is nobody in it the user wants to see. */
    val blocked: Boolean,
) {
    val latest: AgreeMeItem get() = likes.first()
}

/** The groups come in the order of their latest like. */
internal fun List<AgreeMeItem>.grouped(
    totals: Map<String, Int> = emptyMap(),
): List<AgreeMeGroup> = groupBy { it.groupKey }
    .map { (key, records) ->
        // Someone can take a like back and give it again
        val people = records.distinctBy { if (it.userId == 0L) "record${it.id}" else "${it.userId}" }
        val visible = people.filterNot { it.blocked }
        val likes = visible.ifEmpty { people }
        AgreeMeGroup(
            key = key,
            likes = likes.toImmutableList(),
            total = totals[key] ?: maxOf(likes.size, records.maxOf { it.totalAgrees }),
            blocked = visible.isEmpty()
        )
    }

private val AgreeMeItem.groupKey: String
    get() = when {
        postId != 0L -> "post$postId"
        threadId != 0L -> "thread$threadId"
        // Without its target there is nothing it could belong to
        else -> "record$id"
    }

internal fun AgreeRecord.toItem(): AgreeMeItem {
    val postId = post_info?.id ?: 0
    val target = when {
        postId == 0L -> AgreeTarget.Thread
        type == 1 -> AgreeTarget.Post
        type == 2 -> AgreeTarget.SubPost
        else -> AgreeTarget.Thread
    }
    val threadText = thread_info?.let { thread -> thread.title.ifBlank { thread.abstractText } }.orEmpty()
    return AgreeMeItem(
        id = id,
        target = target,
        threadId = thread_info?.let { thread -> thread.threadId.takeIf { it != 0L } ?: thread.id } ?: 0,
        postId = if (target == AgreeTarget.Thread) 0 else postId,
        userId = agreeer?.id ?: 0,
        userName = agreeer?.let { user -> user.nameShow.ifBlank { user.name } }.orEmpty(),
        portrait = agreeer?.portrait.orEmpty(),
        timeSeconds = time.toLong(),
        quote = if (target == AgreeTarget.Thread) {
            threadText
        } else {
            post_info?.content?.plainText.orEmpty().ifBlank { threadText }
        }.trim(),
        totalAgrees = if (target == AgreeTarget.Thread) {
            thread_info?.let { thread -> thread.agree?.total ?: thread.agreeNum }
        } else {
            post_info?.agree?.total
        } ?: 0,
        accountName = agreeer?.name.orEmpty()
    )
}

private fun AgreeMeItem.matchesBlockList(): Boolean =
    BlockManager.shouldBlock(userId, accountName) || BlockManager.shouldBlock(quote)
