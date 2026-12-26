package com.huanchengfly.tieba.post.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MentionsTest {
    private val address =
        "https://gss0.bdstatic.com/6LZ1/sys/portrait/item/tb.1.0123abcd.Ab-c_D?t=1700000000.jpg"

    @Test
    fun `writes a mention like the official app`() {
        assertEquals("#(at, tb.1.a.b, Nick) ", Mentions.textOf("tb.1.a.b", "Nick", "user"))
        assertEquals("#(at, tb.1.a.b, user) ", Mentions.textOf("tb.1.a.b?t=1", "", "user"))
    }

    @Test
    fun `takes the ID out of an address`() {
        assertEquals("tb.1.0123abcd.Ab-c_D", Mentions.portraitId(address))
        assertEquals("tb.1.a.b", Mentions.portraitId("tb.1.a.b"))
    }

    @Test
    fun `brackets in a name do not end the mention`() {
        val text = Mentions.textOf("tb.1.a.b", "A(B)C", "user")!!
        assertEquals("#(at, tb.1.a.b, ABC) ", text)
        assertEquals("ABC", Mentions.PATTERN.find(text)!!.groupValues[2])
        assertEquals("#(at, tb.1.a.b, user) ", Mentions.textOf("tb.1.a.b", "()", "user"))
    }

    @Test
    fun `a user who cannot be found is not mentioned`() {
        assertNull(Mentions.textOf("", "Nick", "user"))
        assertNull(Mentions.textOf("tb.1.a.b", "", " "))
    }

    @Test
    fun `finds every mention between text and emoticons`() {
        val text = "hi #(at, tb.1.a.b, 甲, 乙) #(滑稽)#(at, tb.1.c.d, 丙) end"
        val names = Mentions.PATTERN.findAll(text).map { it.groupValues[2] }.toList()
        assertEquals(listOf("甲, 乙", "丙"), names)
    }

    @Test
    fun `typing an at sign is noticed`() {
        assertTrue(Mentions.isTyped("@", start = 0, before = 0, count = 1))
        assertTrue(Mentions.isTyped("hi@ there", start = 2, before = 0, count = 1))
        assertTrue(Mentions.isTyped("\uFF20", start = 0, before = 0, count = 1))
        // Some keyboards replace the whole word they are working on
        assertTrue(Mentions.isTyped("tql@", start = 0, before = 3, count = 4))
    }

    @Test
    fun `other changes are not typed at signs`() {
        assertFalse(Mentions.isTyped("a", start = 0, before = 0, count = 1))
        assertFalse(Mentions.isTyped("@a", start = 1, before = 0, count = 1))
        // Deleting what was behind it, pasting, and finishing a word
        assertFalse(Mentions.isTyped("@", start = 1, before = 1, count = 0))
        assertFalse(Mentions.isTyped("mail@", start = 0, before = 0, count = 5))
        assertFalse(Mentions.isTyped("@", start = 0, before = 1, count = 1))
        assertFalse(Mentions.isTyped("", start = 0, before = 0, count = 0))
    }
}
