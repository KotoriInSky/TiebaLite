package com.huanchengfly.tieba.post.ui.page.newthread

import com.huanchengfly.tieba.post.api.models.PicInfo
import com.huanchengfly.tieba.post.api.models.PicInfoItem
import com.huanchengfly.tieba.post.api.models.UploadPictureResultBean
import com.huanchengfly.tieba.post.repository.NewThreadDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NewScoreTest {
    private val score = NewScore(
        items = listOf("米饭", "面条", "饺子").map { NewScoreItem(it, imageUri = "content://$it") }
    )

    private fun picture(id: String): UploadPictureResultBean {
        val pic = PicInfoItem("900", "900", "0", "")
        return UploadPictureResultBean("0", "", chunkNo = "1", picId = id, picInfo = PicInfo(pic, pic, pic))
    }

    @Test
    fun createsOfficialData() {
        val one = NewScore(listOf(NewScoreItem(" 米饭 ", "很\"香\"", "content://1")), levelLimit = 3)
        assertEquals(
            """{"score_info":{"score_items":[{"title":"米饭","content":"很\"香\"",""" +
                    """"pic":"#(pic,a1,900,900)","pic_src":"a1"}],"score_level_limit":3},""" +
                    """"is_hide":0,"need_follow_forum":0}""",
            one.toExt(listOf(picture("a1")))
        )
    }

    @Test
    fun findsProblemsInItems() {
        fun withFirst(item: NewScoreItem) = score.copy(items = listOf(item) + score.items.drop(1))
        assertNull(score.findProblem())
        assertEquals(
            NewScore.Problem.TOO_FEW_ITEMS,
            score.copy(items = score.items.take(2)).findProblem()
        )
        assertEquals(NewScore.Problem.NO_NAME, withFirst(NewScoreItem(" ", "", "a")).findProblem())
        assertEquals(
            NewScore.Problem.DUPLICATE_NAME,
            withFirst(NewScoreItem("面 条", "", "a")).findProblem()
        )
        assertEquals(NewScore.Problem.NO_IMAGE, withFirst(NewScoreItem("粥")).findProblem())
    }

    @Test
    fun checksTheLengthOfTitleAndText() {
        assertNull(score.findProblem("五个字标题", ""))
        assertEquals(NewScore.Problem.TITLE_LENGTH, score.findProblem(" 四字标题 ", ""))
        assertEquals(NewScore.Problem.TITLE_LENGTH, score.findProblem("字".repeat(16), ""))
        assertNull(score.findProblem("五个字标题", "字".repeat(99) + "#(滑稽)"))
        assertEquals(
            NewScore.Problem.TEXT_TOO_LONG,
            score.findProblem("五个字标题", "字".repeat(101))
        )
    }

    @Test
    fun cleansNames() {
        assertEquals("米饭 A1，好", NewScore.cleanName("米饭😀 A1❤️，好"))
        assertEquals("字".repeat(18), NewScore.cleanName("字".repeat(20)))
        // A rare character that takes two chars must stay whole
        assertEquals("字".repeat(17) + "𠮷", NewScore.cleanName("字".repeat(17) + "𠮷𠮷"))
    }

    @Test
    fun draftKeepsTheTextOfItems() {
        val draft = NewThreadDraft(score = score.copy(levelLimit = 5))
        assertFalse(draft.isEmpty)
        val restored = checkNotNull(NewThreadDraft.decode(draft.encode())?.score)
        assertEquals(5, restored.levelLimit)
        assertEquals(score.items.map { it.name }, restored.items.map { it.name })
        assertTrue(restored.items.all { it.imageUri == null })
    }
}
