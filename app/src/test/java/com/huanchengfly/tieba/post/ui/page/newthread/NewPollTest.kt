package com.huanchengfly.tieba.post.ui.page.newthread

import com.huanchengfly.tieba.post.repository.NewThreadDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.net.URLDecoder

class NewPollTest {
    private val poll = NewPoll("吃什么", listOf("米饭", "面条"))

    @Test
    fun createsOfficialMarkup() {
        val tag = poll.toContentTag()
        assertEquals("#(poll,", tag.take(7))
        val encoded = tag.drop(7).dropLast(1)
        assertFalse(encoded.any { it in "(),\"{}" })
        assertEquals(
            """{"title":"吃什么","expire_type":7,"is_multi":0,"options":[{"id":1,"text":"米饭"},{"id":2,"text":"面条"}]}""",
            URLDecoder.decode(encoded, "UTF-8")
        )
    }

    @Test
    fun findsProblems() {
        assertNull(poll.findProblem())
        assertEquals(NewPoll.Problem.NO_TITLE, poll.copy(title = " ").findProblem())
        assertEquals(NewPoll.Problem.TOO_FEW_OPTIONS, poll.copy(options = listOf("a")).findProblem())
        assertEquals(NewPoll.Problem.EMPTY_OPTION, poll.copy(options = listOf("a", "")).findProblem())
        assertEquals(NewPoll.Problem.DUPLICATE_OPTION, poll.copy(options = listOf("a", "a ")).findProblem())
    }

    @Test
    fun countsChineseCharactersTwiceAndKeepsEmojiWhole() {
        assertEquals("ab", NewPoll.limitWidth("abc", 2))
        assertEquals("中a", NewPoll.limitWidth("中a文", 4))
        assertEquals("a", NewPoll.limitWidth("a😀", 2))
        assertEquals("a😀", NewPoll.limitWidth("a😀", 3))
    }

    @Test
    fun draftKeepsPoll() {
        val draft = NewThreadDraft(poll = poll)
        assertFalse(draft.isEmpty)
        assertEquals(draft, NewThreadDraft.decode(draft.encode()))
        assertEquals(NewThreadDraft("a", "b"), NewThreadDraft.decode("""{"title":"a","text":"b"}"""))
    }
}
