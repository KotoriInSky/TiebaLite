package com.huanchengfly.tieba.post.components.voice

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceUploaderTest {
    @Test
    fun `a voice is cut into numbered parts`() {
        val voice = "abcdefg".toByteArray()
        val parts = voiceParts(voice, partSize = 3)
        assertArrayEquals(voice, parts.fold(ByteArray(0)) { all, part -> all + part.bytes })
        assertEquals(listOf("1", "2", "3"), parts.map { it.fields["chunk_no"] })
        assertEquals(listOf("0", "3", "6"), parts.map { it.fields["offset"] })
        assertEquals(listOf("3", "3", "1"), parts.map { it.fields["length"] })
        assertEquals(setOf("7"), parts.map { it.fields["total_length"] }.toSet())
        assertEquals(setOf("3"), parts.map { it.fields["total_num"] }.toSet())
        val md5 = setOf("7ac66c0f148de9519b8bd264312c4d64")
        assertEquals(md5, parts.map { it.fields["voice_md5"] }.toSet())
        assertEquals(md5, parts.map { it.fields["chunk_md5"] }.toSet())
    }

    @Test
    fun `there is no empty part at the end`() {
        assertEquals(2, voiceParts(ByteArray(6), partSize = 3).size)
        assertEquals(1, voiceParts(ByteArray(1), partSize = 3).size)
    }
}
