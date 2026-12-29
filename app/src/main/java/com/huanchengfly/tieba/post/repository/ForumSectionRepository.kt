package com.huanchengfly.tieba.post.repository

import androidx.compose.runtime.Immutable
import com.huanchengfly.tieba.post.App
import com.huanchengfly.tieba.post.api.TiebaApi
import com.huanchengfly.tieba.post.api.models.protos.ThreadInfo
import com.huanchengfly.tieba.post.api.models.protos.frsPage.FrsPageResponseData
import com.huanchengfly.tieba.post.api.models.protos.generalTabList.GeneralTabListResponseData
import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaUnknownException
import com.huanchengfly.tieba.post.utils.appPreferences
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** A section of a forum (分区) whose content is a plain list of threads. */
@Immutable
data class ForumSection(
    val forumId: Long,
    val id: Int,
    val type: Int,
    val name: String,
    val sorts: ImmutableList<ForumSectionSort> = persistentListOf(),
    val canPost: Boolean = true,
)

@Immutable
data class ForumSectionSort(val id: Int, val name: String)

data class ForumSectionThreads(val threads: List<ThreadInfo>, val hasMore: Boolean)

object ForumSectionRepository {
    private class ForumState(val sections: List<ForumSection>, val openSection: ForumSection?)

    private const val MAX_CACHED_FORUMS = 64

    private val forums = object : LinkedHashMap<Long, ForumState>(MAX_CACHED_FORUMS, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, ForumState>): Boolean =
            size > MAX_CACHED_FORUMS
    }

    /** Tells the editor for new threads what the forum page of [forumId] shows now. */
    fun onSectionOpened(
        forumId: Long,
        sections: List<ForumSection>,
        openSection: ForumSection?,
    ) {
        synchronized(forums) {
            forums[forumId] = ForumState(sections, openSection)
        }
    }

    /** The sections of a forum that accept new threads, if its page was opened. */
    fun getPostSections(forumId: Long): List<ForumSection> =
        synchronized(forums) { forums[forumId]?.sections.orEmpty() }.filter { it.canPost }

    fun getOpenSection(forumId: Long): ForumSection? =
        synchronized(forums) { forums[forumId]?.openSection }

    fun threadList(section: ForumSection, page: Int, sortType: Int): Flow<ForumSectionThreads> =
        TiebaApi.getInstance()
            .generalTabListFlow(
                forumId = section.forumId,
                tabId = section.id,
                tabType = section.type,
                tabName = section.name,
                page = page,
                sortType = sortType
            )
            .map { response ->
                val data = response.data_ ?: throw TiebaUnknownException
                data.toSectionThreads(App.INSTANCE.appPreferences.blockVideo)
            }
}

// The "视频" tab exists in nearly every forum and is not a section made by its moderators
private const val TAB_TYPE_VIDEO = 100

// Tabs whose content comes from the generalTabList request; others are web pages, for example
private const val NET_TAB_TYPE_GENERAL_LIST = 3

internal fun FrsPageResponseData.toForumSections(): ImmutableList<ForumSection> {
    val forumId = forum?.id ?: return persistentListOf()
    return nav_tab_info?.tab.orEmpty()
        .filter {
            it.isGeneralTab == 1 &&
                    it.netTabType == NET_TAB_TYPE_GENERAL_LIST &&
                    it.tabType != TAB_TYPE_VIDEO &&
                    it.tabId > 0 &&
                    it.tabName.isNotBlank() &&
                    it.tabUrl.isEmpty()
        }
        .distinctBy { it.tabId }
        .map { tab ->
            ForumSection(
                forumId = forumId,
                id = tab.tabId,
                type = tab.tabType,
                name = tab.tabName,
                sorts = tab.sortMenu
                    .filter { it.text.isNotBlank() }
                    .map { ForumSectionSort(it.sourceId, it.text) }
                    .toImmutableList(),
                canPost = tab.noCanPost != 1 && tab.isNoShowInPublisher != 1
            )
        }
        .toImmutableList()
}

internal fun GeneralTabListResponseData.toSectionThreads(blockVideo: Boolean): ForumSectionThreads {
    val authors = user_list.associateBy { it.id }
    return ForumSectionThreads(
        threads = general_list
            .filter { !blockVideo || it.videoInfo == null }
            .filter { it.ala_info == null }
            .map { it.copy(author = authors[it.authorId] ?: it.author) },
        // Judged before the filters: a page of videos only is not the end of the list
        hasMore = has_more == 1 && general_list.isNotEmpty()
    )
}
