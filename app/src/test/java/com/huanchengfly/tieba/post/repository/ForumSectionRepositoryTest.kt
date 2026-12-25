package com.huanchengfly.tieba.post.repository

import com.huanchengfly.tieba.post.api.models.protos.FrsTabInfo
import com.huanchengfly.tieba.post.api.models.protos.FrsTabSort
import com.huanchengfly.tieba.post.api.models.protos.ThreadInfo
import com.huanchengfly.tieba.post.api.models.protos.User
import com.huanchengfly.tieba.post.api.models.protos.VideoInfo
import com.huanchengfly.tieba.post.api.models.protos.frsPage.ForumInfo
import com.huanchengfly.tieba.post.api.models.protos.frsPage.FrsPageResponseData
import com.huanchengfly.tieba.post.api.models.protos.frsPage.NavTabInfo
import com.huanchengfly.tieba.post.api.models.protos.generalTabList.GeneralTabListResponseData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ForumSectionRepositoryTest {
    private val sorts = listOf(FrsTabSort(text = "回复", sourceId = 0), FrsTabSort(text = "发布", sourceId = 1))

    private fun tab(id: Int, type: Int, name: String, general: Int = 1, net: Int = 3, url: String = "") =
        FrsTabInfo(
            tabId = id,
            tabType = type,
            tabName = name,
            tabUrl = url,
            isGeneralTab = general,
            netTabType = net,
            sortMenu = sorts
        )

    private fun sectionsOf(vararg tabs: FrsTabInfo) =
        FrsPageResponseData(
            forum = ForumInfo(id = 7L),
            nav_tab_info = NavTabInfo(tab = tabs.toList())
        ).toForumSections()

    // The tabs the server returns for most forums
    private val fixedTabs = arrayOf(
        tab(1, 13, "热门", general = 0, net = 2),
        tab(503, 14, "最新", general = 0, net = 1),
        tab(446685, 100, "视频"),
        tab(301, 12, "吧主推荐", general = 0, net = 1),
        tab(507, 102, "合辑", net = 4, url = "https://tieba.baidu.com/mo/q/hybrid-main-user/frsCollections"),
    )

    @Test
    fun keepsOnlySectionsWithThreadLists() {
        val sections = sectionsOf(*fixedTabs, tab(45687, 15, "装机交流"), tab(92998, 3, "吧友好物"))

        assertEquals(listOf("装机交流", "吧友好物"), sections.map { it.name })
        val section = sections.first()
        assertEquals(7L, section.forumId)
        assertEquals(45687, section.id)
        assertEquals(15, section.type)
        assertEquals(listOf(0, 1), section.sorts.map { it.id })
        assertTrue(section.canPost)
    }

    @Test
    fun forumWithoutSectionsHasNone() {
        assertTrue(sectionsOf(*fixedTabs).isEmpty())
        assertTrue(FrsPageResponseData(forum = ForumInfo(id = 7L)).toForumSections().isEmpty())
        assertTrue(FrsPageResponseData().toForumSections().isEmpty())
    }

    @Test
    fun editorOffersOnlySectionsThatAcceptThreads() {
        val sections = sectionsOf(
            tab(1, 15, "a"),
            tab(2, 15, "b").copy(noCanPost = 1),
            tab(3, 15, "c").copy(isNoShowInPublisher = 1)
        )
        ForumSectionRepository.onSectionOpened(7L, sections, sections[0])

        assertEquals(listOf("a"), ForumSectionRepository.getPostSections(7L).map { it.name })
        assertEquals("a", ForumSectionRepository.getOpenSection(7L)?.name)
        assertTrue(ForumSectionRepository.getPostSections(8L).isEmpty())
        assertNull(ForumSectionRepository.getOpenSection(8L))
    }

    @Test
    fun addsAuthorsAndHidesVideosIfWanted() {
        val data = GeneralTabListResponseData(
            general_list = listOf(
                ThreadInfo(id = 1, authorId = 10),
                ThreadInfo(id = 2, authorId = 11, author = User(id = 11, name = "own")),
                ThreadInfo(id = 3, authorId = 10, videoInfo = VideoInfo())
            ),
            user_list = listOf(User(id = 10, name = "listed")),
            has_more = 1
        )

        val all = data.toSectionThreads(blockVideo = false)
        assertEquals(listOf(1L, 2L, 3L), all.threads.map { it.id })
        assertEquals(listOf("listed", "own", "listed"), all.threads.map { it.author?.name })
        assertTrue(all.hasMore)
        assertEquals(listOf(1L, 2L), data.toSectionThreads(blockVideo = true).threads.map { it.id })
    }

    @Test
    fun pagingEnds() {
        val thread = ThreadInfo(id = 1, videoInfo = VideoInfo())
        // Only filtered threads: there can be more on the next page
        val filtered = GeneralTabListResponseData(general_list = listOf(thread), has_more = 1)
        assertTrue(filtered.toSectionThreads(blockVideo = true).hasMore)
        assertFalse(filtered.copy(has_more = 0).toSectionThreads(blockVideo = true).hasMore)
        assertFalse(GeneralTabListResponseData(has_more = 1).toSectionThreads(blockVideo = false).hasMore)
    }
}
