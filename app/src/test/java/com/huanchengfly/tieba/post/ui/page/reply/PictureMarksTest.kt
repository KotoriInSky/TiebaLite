package com.huanchengfly.tieba.post.ui.page.reply

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class PictureMarksTest {
    private val marks = PictureMarks()
    private val a = marks.markFor("a", "")
    private val b = marks.markFor("b", "")
    private val tags = mapOf("a" to "#(pic,a,1,2)", "b" to "#(pic,b,3,4)")

    private fun fill(text: String) = fillPictureMarks(text, marks.toMap(), tags)

    /** The text after the change and the cursor would be at the end of the inserted lines. */
    private fun insert(text: String, position: Int): String = StringBuilder(text).insert(
        position,
        pictureLines(listOf(a, b), text.getOrNull(position - 1), text.getOrNull(position))
    ).toString()

    private fun remove(text: String): String {
        val range = pictureRange(text, text.indexOf(a))
        return text.removeRange(range)
    }

    @Test
    fun `a picture keeps its mark, and others get another one`() {
        assertNotEquals(a, b)
        assertEquals(a, marks.markFor("a", ""))
        assertEquals("a", marks.imageOf(a))
        assertEquals(null, marks.imageOf('x'))
    }

    @Test
    fun `the text decides about the order of the pictures`() {
        assertEquals(listOf("b", "a"), marks.imagesIn("1${b}2${a}3$b"))
        assertEquals(emptyList<String>(), marks.imagesIn("text"))
    }

    @Test
    fun `an edited picture stays where it was`() {
        marks.replace("a", "edited")
        assertEquals(listOf("edited", "b"), marks.imagesIn("$a\n$b"))
    }

    @Test
    fun `there is a mark for every picture of a long session`() {
        val text = "$a$b"
        repeat(1_000) { marks.markFor("picture $it", text) }
        assertEquals(listOf("a", "b"), marks.imagesIn(text))
    }

    @Test
    fun `inserted pictures have lines of their own`() {
        assertEquals("$a\n$b\n", insert("", 0))
        assertEquals("hi\n$a\n$b\n", insert("hi", 2))
        assertEquals("one\n$a\n$b\ntwo", insert("onetwo", 3))
        assertEquals("one\n$a\n$b\ntwo", insert("one\ntwo", 3))
        assertEquals("one\n$a\n$b\ntwo", insert("one\ntwo", 4))
    }

    @Test
    fun `a removed picture takes its line along`() {
        assertEquals("one\ntwo", remove("one\n$a\ntwo"))
        assertEquals("one", remove("one\n$a"))
        assertEquals("onetwo", remove("one${a}two"))
        assertEquals("two", remove("$a\ntwo"))
        assertEquals("", remove("$a"))
    }

    @Test
    fun `drafts are the text alone`() {
        assertEquals("one\ntwo", withoutPictures("one\n$a\n$b\ntwo"))
        assertEquals("", withoutPictures("$a\n$b\n"))
        assertEquals("text\n", withoutPictures("text\n"))
    }

    @Test
    fun `the uploaded pictures are sent where they are in the text`() {
        assertEquals("one\n#(pic,b,3,4)\ntwo\n#(pic,a,1,2)", fill("one\n$b\ntwo\n$a\n"))
        assertEquals("#(pic,a,1,2)\n\n#(滑稽)", fill("$a\n\n#(滑稽)"))
    }

    @Test
    fun `a picture in the middle of a line gets its own one`() {
        assertEquals("one\n#(pic,a,1,2)\n#(pic,b,3,4)\ntwo", fill("one$a${b}two"))
    }

    @Test
    fun `at the end the content is the same as without places`() {
        assertEquals("hi\n#(pic,a,1,2)\n#(pic,b,3,4)", fill(insert("hi", 2)))
    }

    @Test
    fun `marks without an uploaded picture are never sent`() {
        val unknown = '\uEDFF'
        assertEquals("one\ntwo", fill("one$unknown\ntwo"))
        assertEquals("\ntext ", fill("\ntext "))
    }
}
